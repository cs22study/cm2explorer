package com.cs22study.cm2explorer.core.snapshot

import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.StoragePort
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties

data class SnapshotRecord(
    val snapshotId: String,
    val snapshotDir: String,
    val targetDir: String,
    val accountLabel: String,
    val createdAtIso: String,
    val backedUpFiles: List<String>,
)

data class TrashRecord(
    val trashId: String,
    val trashItemDir: String,
    val originalPath: String,
    val itemName: String,
    val deletedAtIso: String,
)

/**
 * Provides Principle 3 (Always Recoverable):
 * 1) Automatic snapshots before overwriting target game files.
 * 2) Soft-delete trash bin with one-click restoration.
 */
class SnapshotManager(
    private val storage: StoragePort,
    private val timeProviderMillis: () -> Long = { System.currentTimeMillis() },
    private val maxSnapshotsToKeep: Int = 20,
) {
    init {
        require(maxSnapshotsToKeep >= 1) { "maxSnapshotsToKeep must be >= 1" }
    }

    /**
     * Snapshots existing [fileNames] in [targetDir] into [snapshotRoot] prior to overwriting.
     * Returns null if none of the specified files currently exist in [targetDir].
     */
    fun createPreOverwriteSnapshot(
        targetDir: String,
        fileNames: List<String>,
        accountLabel: String,
        snapshotRoot: String,
    ): SnapshotRecord? {
        val safeTarget = PathSanitizer.requireSafeLocation(targetDir)
        val safeRoot = PathSanitizer.requireSafePath(snapshotRoot)
        val existingFiles = fileNames
            .map { PathSanitizer.requireSafeFileName(it) }
            .filter { name ->
                val candidate = storage.resolveChild(safeTarget, name)
                storage.isRegularFile(candidate)
            }

        if (existingFiles.isEmpty()) return null

        val nowMs = timeProviderMillis()
        val stamp = formatIdStamp(nowMs)
        val safeLabel = PathSanitizer.sanitizeLabelForFileName(accountLabel)
        val snapshotId = "${stamp}_$safeLabel"
        val snapshotDirPath = File(safeRoot, snapshotId)
        val filesBackupDir = File(snapshotDirPath, "files")
        storage.mkdirs(filesBackupDir.absolutePath)

        for (fileName in existingFiles) {
            val src = storage.resolveChild(safeTarget, fileName)
            val dst = File(filesBackupDir, fileName).absolutePath
            storage.copyAtomic(src, dst)
        }

        val createdAtIso = formatIsoStamp(nowMs)
        val props = Properties().apply {
            setProperty("snapshotId", snapshotId)
            setProperty("targetDir", safeTarget)
            setProperty("accountLabel", accountLabel)
            setProperty("createdAtIso", createdAtIso)
            setProperty("files", existingFiles.joinToString(";"))
        }
        val writer = StringWriter()
        props.store(writer, "cm2explorer pre-overwrite snapshot")
        storage.writeText(File(snapshotDirPath, META_FILE_NAME).absolutePath, writer.toString())

        pruneOldSnapshots(safeRoot.absolutePath)

        return SnapshotRecord(
            snapshotId = snapshotId,
            snapshotDir = snapshotDirPath.absolutePath,
            targetDir = safeTarget,
            accountLabel = accountLabel,
            createdAtIso = createdAtIso,
            backedUpFiles = existingFiles,
        )
    }

    /**
     * Restores all files saved in [snapshotId] back into its original target directory.
     */
    fun restoreSnapshot(snapshotId: String, snapshotRoot: String): SnapshotRecord {
        val safeId = PathSanitizer.requireSafeFileName(snapshotId)
        val safeRoot = PathSanitizer.requireSafePath(snapshotRoot)
        val snapshotDir = PathSanitizer.requireWithinRoot(File(safeRoot, safeId), safeRoot, allowEqual = false)
        val metaPath = File(snapshotDir, META_FILE_NAME).absolutePath
        require(storage.isRegularFile(metaPath)) { "Snapshot metadata not found: $metaPath" }

        val record = parseSnapshotMeta(snapshotDir.absolutePath, storage.readText(metaPath))
        val targetLoc = PathSanitizer.requireSafeLocation(record.targetDir)
        val filesBackupDir = File(snapshotDir, "files")

        for (fileName in record.backedUpFiles) {
            val safeFile = PathSanitizer.requireSafeFileName(fileName)
            val src = File(filesBackupDir, safeFile).absolutePath
            val dst = storage.resolveChild(targetLoc, safeFile)
            storage.copyAtomic(src, dst)
        }
        return record
    }

    /**
     * Lists all snapshots inside [snapshotRoot], newest first.
     */
    fun listSnapshots(snapshotRoot: String): List<SnapshotRecord> {
        val safeRoot = PathSanitizer.requireSafePath(snapshotRoot)
        if (!storage.isDirectory(safeRoot.absolutePath)) return emptyList()

        return storage.listEntries(safeRoot.absolutePath)
            .filter { it.isDirectory }
            .mapNotNull { dir ->
                val metaPath = File(dir.path, META_FILE_NAME).absolutePath
                if (!storage.isRegularFile(metaPath)) return@mapNotNull null
                runCatching {
                    parseSnapshotMeta(dir.path, storage.readText(metaPath))
                }.getOrNull()
            }
            .sortedByDescending { it.snapshotId }
    }

    fun restoreLatestSnapshot(snapshotRoot: String): SnapshotRecord? {
        val latest = listSnapshots(snapshotRoot).firstOrNull() ?: return null
        return restoreSnapshot(latest.snapshotId, snapshotRoot)
    }

    /**
     * Soft-deletes [targetPath] by moving it into [trashRoot] with restoration metadata.
     */
    fun softDelete(targetPath: String, trashRoot: String): TrashRecord {
        val safeTarget = PathSanitizer.requireSafePath(targetPath)
        val safeTrashRoot = PathSanitizer.requireSafePath(trashRoot)
        require(storage.exists(safeTarget.absolutePath)) { "Target to delete does not exist: ${safeTarget.absolutePath}" }

        val itemName = safeTarget.name.ifBlank { "item" }
        require(!PathSanitizer.isProtectedGameAssetDir(itemName)) {
            "Refusing to delete protected game asset directory: $itemName"
        }

        val nowMs = timeProviderMillis()
        val trashId = "${formatIdStamp(nowMs)}_${PathSanitizer.sanitizeLabelForFileName(itemName)}"
        val trashItemDir = File(safeTrashRoot, trashId)
        val payloadDir = File(trashItemDir, "payload")
        val payloadPath = File(payloadDir, itemName)
        storage.mkdirs(payloadDir.absolutePath)
        storage.moveTo(safeTarget.absolutePath, payloadPath.absolutePath)

        val deletedAtIso = formatIsoStamp(nowMs)
        val props = Properties().apply {
            setProperty("trashId", trashId)
            setProperty("originalPath", safeTarget.absolutePath)
            setProperty("itemName", itemName)
            setProperty("deletedAtIso", deletedAtIso)
        }
        val writer = StringWriter()
        props.store(writer, "cm2explorer soft-delete metadata")
        storage.writeText(File(trashItemDir, TRASH_META_FILE_NAME).absolutePath, writer.toString())

        return TrashRecord(
            trashId = trashId,
            trashItemDir = trashItemDir.absolutePath,
            originalPath = safeTarget.absolutePath,
            itemName = itemName,
            deletedAtIso = deletedAtIso,
        )
    }

    /**
     * Restores a soft-deleted entry from [trashRoot] back to its original path.
     */
    fun restoreFromTrash(trashId: String, trashRoot: String): TrashRecord {
        val safeId = PathSanitizer.requireSafeFileName(trashId)
        val safeTrashRoot = PathSanitizer.requireSafePath(trashRoot)
        val trashItemDir = PathSanitizer.requireWithinRoot(File(safeTrashRoot, safeId), safeTrashRoot, allowEqual = false)
        val metaPath = File(trashItemDir, TRASH_META_FILE_NAME).absolutePath
        require(storage.isRegularFile(metaPath)) { "Trash metadata not found: $metaPath" }

        val props = Properties().apply { load(StringReader(storage.readText(metaPath))) }
        val originalPath = PathSanitizer.requireSafePath(props.getProperty("originalPath"))
        val itemName = PathSanitizer.requireSafeFileName(props.getProperty("itemName"))
        val deletedAtIso = props.getProperty("deletedAtIso") ?: ""

        val payloadPath = File(File(trashItemDir, "payload"), itemName)
        require(storage.exists(payloadPath.absolutePath)) { "Trash payload missing: ${payloadPath.absolutePath}" }
        storage.moveTo(payloadPath.absolutePath, originalPath.absolutePath)
        storage.deleteRecursively(trashItemDir.absolutePath)

        return TrashRecord(
            trashId = safeId,
            trashItemDir = trashItemDir.absolutePath,
            originalPath = originalPath.absolutePath,
            itemName = itemName,
            deletedAtIso = deletedAtIso,
        )
    }

    fun listTrashEntries(trashRoot: String): List<TrashRecord> {
        val safeTrashRoot = PathSanitizer.requireSafePath(trashRoot)
        if (!storage.isDirectory(safeTrashRoot.absolutePath)) return emptyList()

        return storage.listEntries(safeTrashRoot.absolutePath)
            .filter { it.isDirectory }
            .mapNotNull { dir ->
                val metaPath = File(dir.path, TRASH_META_FILE_NAME).absolutePath
                if (!storage.isRegularFile(metaPath)) return@mapNotNull null
                runCatching {
                    val props = Properties().apply { load(StringReader(storage.readText(metaPath))) }
                    TrashRecord(
                        trashId = props.getProperty("trashId"),
                        trashItemDir = dir.path,
                        originalPath = props.getProperty("originalPath"),
                        itemName = props.getProperty("itemName"),
                        deletedAtIso = props.getProperty("deletedAtIso") ?: "",
                    )
                }.getOrNull()
            }
            .sortedByDescending { it.trashId }
    }

    private fun pruneOldSnapshots(snapshotRoot: String) {
        val all = listSnapshots(snapshotRoot)
        if (all.size <= maxSnapshotsToKeep) return
        val safeRoot = PathSanitizer.requireSafePath(snapshotRoot)
        all.drop(maxSnapshotsToKeep).forEach { obsolete ->
            val dir = PathSanitizer.requireWithinRoot(File(obsolete.snapshotDir), safeRoot, allowEqual = false)
            storage.deleteRecursively(dir.absolutePath)
        }
    }

    private fun parseSnapshotMeta(snapshotDir: String, rawMeta: String): SnapshotRecord {
        val props = Properties().apply { load(StringReader(rawMeta)) }
        val filesRaw = props.getProperty("files") ?: ""
        return SnapshotRecord(
            snapshotId = props.getProperty("snapshotId"),
            snapshotDir = snapshotDir,
            targetDir = props.getProperty("targetDir"),
            accountLabel = props.getProperty("accountLabel") ?: "",
            createdAtIso = props.getProperty("createdAtIso") ?: "",
            backedUpFiles = filesRaw.split(";").filter { it.isNotBlank() },
        )
    }

    private fun formatIdStamp(epochMs: Long): String =
        SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(epochMs))

    private fun formatIsoStamp(epochMs: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date(epochMs))

    companion object {
        private const val META_FILE_NAME = "snapshot_meta.properties"
        private const val TRASH_META_FILE_NAME = "trash_meta.properties"
    }
}
