package com.cs22study.cm2explorer.core.explorer

import com.cs22study.cm2explorer.core.logger.LocalHistoryLogger
import com.cs22study.cm2explorer.core.logger.LogAction
import com.cs22study.cm2explorer.core.logger.LogStatus
import com.cs22study.cm2explorer.core.logger.SwitchLogEntry
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.snapshot.SnapshotManager
import com.cs22study.cm2explorer.core.snapshot.SnapshotRecord
import com.cs22study.cm2explorer.core.storage.FileEntry
import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import com.cs22study.cm2explorer.core.storage.StoragePort

enum class SortField {
    NAME,
    MODIFIED_TIME,
    SIZE,
}

enum class ClipboardMode {
    COPY,
    CUT,
}

data class ClipboardPayload(
    val mode: ClipboardMode,
    val sourceDir: String,
    val items: List<FileEntry>,
)

data class PasteResult(
    val success: Boolean,
    val pastedCount: Int,
    val skippedCount: Int,
    val snapshot: SnapshotRecord?,
    val errorMessage: String? = null,
)

/**
 * General File Manager operations used by the Classic Explorer tab:
 * sorting, bounded recursive search, folder creation, rename, and clipboard copy/cut/paste
 * with automatic pre-overwrite snapshot & CSV/MD audit logging.
 */
class FileOperationsUseCase(
    private val storage: StoragePort,
    private val snapshotManager: SnapshotManager,
    private val logger: LocalHistoryLogger,
) {

    fun listAndSort(
        dirLocation: String,
        sortField: SortField = SortField.NAME,
        ascending: Boolean = true,
        showHidden: Boolean = false,
    ): List<FileEntry> {
        val safeLoc = PathSanitizer.requireSafeLocation(dirLocation)
        val raw = storage.listEntries(safeLoc)
            .filter { showHidden || !it.name.startsWith(".") }

        val comparator = Comparator<FileEntry> { a, b ->
            if (a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }
            val base = when (sortField) {
                SortField.NAME -> LocalFileStoragePort.compareNatural(a.name, b.name)
                SortField.MODIFIED_TIME -> a.lastModifiedEpochMs.compareTo(b.lastModifiedEpochMs)
                SortField.SIZE -> a.sizeBytes.compareTo(b.sizeBytes)
            }
            if (ascending) base else -base
        }
        return raw.sortedWith(comparator)
    }

    fun createFolder(parentLocation: String, folderName: String): String {
        val safeParent = PathSanitizer.requireSafeLocation(parentLocation)
        val safeName = PathSanitizer.requireSafeFileName(folderName.trim())
        val childLoc = storage.resolveChild(safeParent, safeName)
        require(!storage.exists(childLoc)) { "目標名稱已存在：$safeName" }
        storage.mkdirs(childLoc)
        return childLoc
    }

    fun renameEntry(parentLocation: String, entry: FileEntry, newName: String): String {
        val safeParent = PathSanitizer.requireSafeLocation(parentLocation)
        val safeOldName = PathSanitizer.requireSafeFileName(entry.name)
        val safeNewName = PathSanitizer.requireSafeFileName(newName.trim())
        require(!PathSanitizer.isProtectedGameAssetDir(safeOldName)) {
            "受保護的遊戲資料夾不可重新命名：$safeOldName"
        }
        val targetPath = storage.resolveChild(safeParent, safeNewName)
        require(!storage.exists(targetPath)) { "目標名稱已存在：$safeNewName" }
        storage.moveTo(entry.path, targetPath)
        return targetPath
    }

    fun directDeleteEntry(parentLocation: String, entry: FileEntry) {
        val safeParent = PathSanitizer.requireSafeLocation(parentLocation)
        val safeName = PathSanitizer.requireSafeFileName(entry.name)
        val safeTarget = PathSanitizer.requireSafeLocation(entry.path)
        require(!PathSanitizer.isProtectedGameAssetDir(safeName)) {
            "受保護的遊戲資料夾不可直接刪除：$safeName"
        }
        val startMs = System.currentTimeMillis()
        try {
            storage.deleteRecursively(safeTarget)
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.DIRECT_DELETE,
                    accountName = PathSanitizer.extractDisplayName(safeParent),
                    sourceDir = safeParent,
                    targetDir = safeTarget,
                    files = listOf(safeName),
                    sha256Summary = "permanent_delete",
                    snapshotPath = "",
                    status = LogStatus.SUCCESS,
                    durationMs = duration,
                ),
            )
        } catch (ex: Exception) {
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.DIRECT_DELETE,
                    accountName = PathSanitizer.extractDisplayName(safeParent),
                    sourceDir = safeParent,
                    targetDir = safeTarget,
                    files = listOf(safeName),
                    sha256Summary = "",
                    snapshotPath = "",
                    status = LogStatus.FAILED,
                    durationMs = duration,
                    message = ex.message ?: "直接刪除失敗",
                ),
            )
            throw ex
        }
    }

    fun pasteClipboard(
        payload: ClipboardPayload,
        targetDir: String,
        overwrite: Boolean,
        snapshotRoot: String,
        createSnapshot: Boolean = true,
    ): PasteResult {
        val startMs = System.currentTimeMillis()
        val safeTarget = PathSanitizer.requireSafeLocation(targetDir)
        require(payload.items.isNotEmpty()) { "剪貼簿是空的" }

        storage.mkdirs(safeTarget)

        val regularFileNames = payload.items
            .filter { !it.isDirectory }
            .map { PathSanitizer.requireSafeFileName(it.name) }

        val snapshot = if (overwrite && createSnapshot && regularFileNames.isNotEmpty()) {
            snapshotManager.createPreOverwriteSnapshot(
                targetDir = safeTarget,
                fileNames = regularFileNames,
                accountLabel = "paste_${PathSanitizer.extractDisplayName(payload.sourceDir)}",
                snapshotRoot = snapshotRoot,
            )
        } else {
            null
        }

        var pasted = 0
        var skipped = 0
        val pastedNames = mutableListOf<String>()

        return try {
            for (item in payload.items) {
                val safeName = PathSanitizer.requireSafeFileName(item.name)
                if (item.path == storage.resolveChild(safeTarget, safeName)) {
                    skipped++
                    continue
                }
                if (item.isDirectory) {
                    require(!PathSanitizer.isProtectedGameAssetDir(safeName)) {
                        "不可覆蓋受保護的遊戲資產目錄：$safeName"
                    }
                    copyDirectoryRecursive(item.path, storage.resolveChild(safeTarget, safeName), overwrite)
                    if (payload.mode == ClipboardMode.CUT) {
                        storage.deleteRecursively(item.path)
                    }
                    pasted++
                    pastedNames.add("$safeName/")
                } else {
                    val dst = storage.resolveChild(safeTarget, safeName)
                    if (storage.exists(dst) && !overwrite) {
                        skipped++
                        continue
                    }
                    storage.copyAtomic(item.path, dst)
                    if (payload.mode == ClipboardMode.CUT) {
                        storage.deleteRecursively(item.path)
                    }
                    pasted++
                    pastedNames.add(safeName)
                }
            }

            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.MANUAL_COPY_PASTE,
                    accountName = PathSanitizer.extractDisplayName(payload.sourceDir),
                    sourceDir = payload.sourceDir,
                    targetDir = safeTarget,
                    files = pastedNames,
                    sha256Summary = "mode=${payload.mode.name};pasted=$pasted;skipped=$skipped",
                    snapshotPath = snapshot?.snapshotDir ?: "",
                    status = LogStatus.SUCCESS,
                    durationMs = duration,
                ),
            )

            PasteResult(
                success = true,
                pastedCount = pasted,
                skippedCount = skipped,
                snapshot = snapshot,
            )
        } catch (ex: Exception) {
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.MANUAL_COPY_PASTE,
                    accountName = PathSanitizer.extractDisplayName(payload.sourceDir),
                    sourceDir = payload.sourceDir,
                    targetDir = safeTarget,
                    files = payload.items.map { it.name },
                    sha256Summary = "",
                    snapshotPath = snapshot?.snapshotDir ?: "",
                    status = LogStatus.FAILED,
                    durationMs = duration,
                    message = ex.message ?: "貼上失敗",
                ),
            )
            PasteResult(
                success = false,
                pastedCount = pasted,
                skippedCount = skipped,
                snapshot = snapshot,
                errorMessage = ex.message,
            )
        }
    }

    fun searchEntries(
        rootLocation: String,
        query: String,
        maxResults: Int = 100,
        maxDepth: Int = 4,
    ): List<FileEntry> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val safeRoot = PathSanitizer.requireSafeLocation(rootLocation)
        val results = mutableListOf<FileEntry>()
        searchRecursive(safeRoot, trimmed.lowercase(), depth = 0, maxDepth = maxDepth, maxResults = maxResults, out = results)
        return results
    }

    private fun searchRecursive(
        dirLocation: String,
        lowerQuery: String,
        depth: Int,
        maxDepth: Int,
        maxResults: Int,
        out: MutableList<FileEntry>,
    ) {
        if (depth > maxDepth || out.size >= maxResults) return
        val children = storage.listEntries(dirLocation)
        for (entry in children) {
            if (out.size >= maxResults) return
            if (entry.name.startsWith(".")) continue
            if (entry.name.lowercase().contains(lowerQuery)) {
                out.add(entry)
            }
            if (entry.isDirectory && depth < maxDepth) {
                searchRecursive(entry.path, lowerQuery, depth + 1, maxDepth, maxResults, out)
            }
        }
    }

    private fun copyDirectoryRecursive(srcDir: String, dstDir: String, overwrite: Boolean) {
        storage.mkdirs(dstDir)
        for (child in storage.listEntries(srcDir)) {
            val childDst = storage.resolveChild(dstDir, child.name)
            if (child.isDirectory) {
                copyDirectoryRecursive(child.path, childDst, overwrite)
            } else if (overwrite || !storage.exists(childDst)) {
                storage.copyAtomic(child.path, childDst)
            }
        }
    }
}
