package com.cs22study.cm2explorer.core.switcher

import com.cs22study.cm2explorer.core.logger.LocalHistoryLogger
import com.cs22study.cm2explorer.core.logger.LogAction
import com.cs22study.cm2explorer.core.logger.LogStatus
import com.cs22study.cm2explorer.core.logger.SwitchLogEntry
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.snapshot.SnapshotManager
import com.cs22study.cm2explorer.core.snapshot.SnapshotRecord
import com.cs22study.cm2explorer.core.storage.AtomicCopyResult
import com.cs22study.cm2explorer.core.storage.StoragePort

data class AccountFolderStatus(
    val folderName: String,
    val folderPath: String,
    val isReady: Boolean,
    val missingOrEmptyFiles: List<String>,
    val isActive: Boolean,
    val totalBytes: Long,
    val latestModifiedEpochMs: Long = 0L,
)

data class TargetFilesSummary(
    val existsAll: Boolean,
    val missingOrEmptyFiles: List<String>,
    val totalBytes: Long,
    val latestModifiedEpochMs: Long,
)

data class SwitchResult(
    val success: Boolean,
    val accountName: String,
    val copiedFiles: List<AtomicCopyResult>,
    val snapshot: SnapshotRecord?,
    val rolledBack: Boolean,
    val durationMs: Long,
    val errorMessage: String? = null,
)

/**
 * Core One-Tap Switch engine for Tower of Saviors multi-account management:
 * - Scans user-selected parent folder for account subdirectories
 * - Creates pre-overwrite snapshot before modifying target files
 * - Atomically copies & SHA-256 verifies MPPB.dat and MPPB.dat.n12
 * - Automatically rolls back on partial failure
 * - Persists local CSV & Markdown logs
 */
class OneTapSwitchUseCase(
    private val storage: StoragePort,
    private val snapshotManager: SnapshotManager,
    private val logger: LocalHistoryLogger,
) {

    fun scanAccountFolders(
        sourceParentDir: String,
        requiredFiles: List<String> = DEFAULT_REQUIRED_FILES,
    ): List<AccountFolderStatus> {
        val safeParent = PathSanitizer.requireSafeLocation(sourceParentDir)
        if (!storage.isDirectory(safeParent)) return emptyList()

        val activeAccount = logger.findLastActiveAccount()
        val sanitizedRequired = requiredFiles.map { PathSanitizer.requireSafeFileName(it) }

        return storage.listEntries(safeParent)
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .map { dirEntry ->
                val missingOrEmpty = mutableListOf<String>()
                var totalBytes = 0L
                var latestModified = 0L

                for (req in sanitizedRequired) {
                    val filePath = storage.resolveChild(dirEntry.path, req)
                    if (!storage.isRegularFile(filePath)) {
                        missingOrEmpty.add(req)
                    } else {
                        val size = storage.fileSize(filePath)
                        if (size <= 0L) {
                            missingOrEmpty.add(req)
                        } else {
                            totalBytes += size
                            val mod = storage.lastModifiedMillis(filePath)
                            if (mod > latestModified) latestModified = mod
                        }
                    }
                }

                AccountFolderStatus(
                    folderName = dirEntry.name,
                    folderPath = dirEntry.path,
                    isReady = missingOrEmpty.isEmpty(),
                    missingOrEmptyFiles = missingOrEmpty,
                    isActive = dirEntry.name == activeAccount,
                    totalBytes = totalBytes,
                    latestModifiedEpochMs = latestModified,
                )
            }
    }

    /**
     * Inspects current target game files so the UI can compare freshness before writing back to mother folder.
     */
    fun inspectTargetFiles(
        targetFilesDir: String,
        requiredFiles: List<String> = DEFAULT_REQUIRED_FILES,
    ): TargetFilesSummary {
        if (targetFilesDir.isBlank()) {
            return TargetFilesSummary(false, requiredFiles, 0L, 0L)
        }
        val safeTarget = PathSanitizer.requireSafeLocation(targetFilesDir)
        val sanitizedRequired = validateRequiredFileNames(requiredFiles)
        val missing = mutableListOf<String>()
        var totalBytes = 0L
        var latestModified = 0L

        for (req in sanitizedRequired) {
            val filePath = storage.resolveChild(safeTarget, req)
            if (!storage.isRegularFile(filePath)) {
                missing.add(req)
            } else {
                val size = storage.fileSize(filePath)
                if (size <= 0L) {
                    missing.add(req)
                } else {
                    totalBytes += size
                    val mod = storage.lastModifiedMillis(filePath)
                    if (mod > latestModified) latestModified = mod
                }
            }
        }

        return TargetFilesSummary(
            existsAll = missing.isEmpty(),
            missingOrEmptyFiles = missing,
            totalBytes = totalBytes,
            latestModifiedEpochMs = latestModified,
        )
    }

    fun switchAccount(
        accountFolderPath: String,
        targetFilesDir: String,
        snapshotRoot: String,
        requiredFiles: List<String> = DEFAULT_REQUIRED_FILES,
        createSnapshot: Boolean = true,
    ): SwitchResult {
        val startMs = System.currentTimeMillis()
        val safeSource = PathSanitizer.requireSafeLocation(accountFolderPath)
        val safeTarget = PathSanitizer.requireSafeLocation(targetFilesDir)
        val accountName = PathSanitizer.extractDisplayName(safeSource)
        val sanitizedRequired = validateRequiredFileNames(requiredFiles)

        // Pre-flight validation: verify all required files exist and are non-empty
        val missing = sanitizedRequired.filter { name ->
            val src = storage.resolveChild(safeSource, name)
            !storage.isRegularFile(src) || storage.fileSize(src) <= 0L
        }
        if (missing.isNotEmpty()) {
            val err = "來源帳號缺少或為空檔案: ${missing.joinToString(", ")}"
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.SWITCH_ACCOUNT,
                    accountName = accountName,
                    sourceDir = safeSource,
                    targetDir = safeTarget,
                    files = sanitizedRequired,
                    sha256Summary = "",
                    snapshotPath = "",
                    status = LogStatus.FAILED,
                    durationMs = duration,
                    message = err,
                ),
            )
            return SwitchResult(
                success = false,
                accountName = accountName,
                copiedFiles = emptyList(),
                snapshot = null,
                rolledBack = false,
                durationMs = duration,
                errorMessage = err,
            )
        }

        storage.mkdirs(safeTarget)

        val snapshot = if (createSnapshot) {
            snapshotManager.createPreOverwriteSnapshot(
                targetDir = safeTarget,
                fileNames = sanitizedRequired,
                accountLabel = "before_$accountName",
                snapshotRoot = snapshotRoot,
            )
        } else {
            null
        }

        val copiedResults = mutableListOf<AtomicCopyResult>()
        try {
            for (fileName in sanitizedRequired) {
                val src = storage.resolveChild(safeSource, fileName)
                val dst = storage.resolveChild(safeTarget, fileName)
                copiedResults.add(storage.copyAtomic(src, dst))
            }

            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            val hashSummary = copiedResults.joinToString(";") {
                "${PathSanitizer.extractDisplayName(it.targetPath)}:${it.sha256.take(12)}"
            }
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.SWITCH_ACCOUNT,
                    accountName = accountName,
                    sourceDir = safeSource,
                    targetDir = safeTarget,
                    files = sanitizedRequired,
                    sha256Summary = hashSummary,
                    snapshotPath = snapshot?.snapshotDir ?: "",
                    status = LogStatus.SUCCESS,
                    durationMs = duration,
                ),
            )

            return SwitchResult(
                success = true,
                accountName = accountName,
                copiedFiles = copiedResults,
                snapshot = snapshot,
                rolledBack = false,
                durationMs = duration,
            )
        } catch (ex: Exception) {
            var rolledBack = false
            if (snapshot != null) {
                rolledBack = runCatching {
                    snapshotManager.restoreSnapshot(snapshot.snapshotId, snapshotRoot)
                }.isSuccess
            }
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            val status = if (rolledBack) LogStatus.ROLLED_BACK else LogStatus.FAILED
            logger.append(
                SwitchLogEntry(
                    timestamp = logger.newTimestamp(),
                    action = LogAction.SWITCH_ACCOUNT,
                    accountName = accountName,
                    sourceDir = safeSource,
                    targetDir = safeTarget,
                    files = sanitizedRequired,
                    sha256Summary = "",
                    snapshotPath = snapshot?.snapshotDir ?: "",
                    status = status,
                    durationMs = duration,
                    message = ex.message ?: "複製失敗",
                ),
            )
            return SwitchResult(
                success = false,
                accountName = accountName,
                copiedFiles = copiedResults,
                snapshot = snapshot,
                rolledBack = rolledBack,
                durationMs = duration,
                errorMessage = ex.message,
            )
        }
    }

    /**
     * Reverse backup: snapshots the account folder first, then saves current target files back into [accountFolderPath].
     */
    fun backupCurrentToAccount(
        accountFolderPath: String,
        targetFilesDir: String,
        snapshotRoot: String,
        requiredFiles: List<String> = DEFAULT_REQUIRED_FILES,
    ): SwitchResult {
        val startMs = System.currentTimeMillis()
        val safeAccount = PathSanitizer.requireSafeLocation(accountFolderPath)
        val safeTarget = PathSanitizer.requireSafeLocation(targetFilesDir)
        val accountName = PathSanitizer.extractDisplayName(safeAccount)
        val sanitizedRequired = validateRequiredFileNames(requiredFiles)

        val missing = sanitizedRequired.filter { name ->
            val src = storage.resolveChild(safeTarget, name)
            !storage.isRegularFile(src) || storage.fileSize(src) <= 0L
        }
        if (missing.isNotEmpty()) {
            val err = "目標目錄缺少或為空檔案: ${missing.joinToString(", ")}"
            val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
            return SwitchResult(
                success = false,
                accountName = accountName,
                copiedFiles = emptyList(),
                snapshot = null,
                rolledBack = false,
                durationMs = duration,
                errorMessage = err,
            )
        }

        storage.mkdirs(safeAccount)
        val snapshot = snapshotManager.createPreOverwriteSnapshot(
            targetDir = safeAccount,
            fileNames = sanitizedRequired,
            accountLabel = "backup_account_$accountName",
            snapshotRoot = snapshotRoot,
        )

        val copiedResults = mutableListOf<AtomicCopyResult>()
        for (fileName in sanitizedRequired) {
            val src = storage.resolveChild(safeTarget, fileName)
            val dst = storage.resolveChild(safeAccount, fileName)
            copiedResults.add(storage.copyAtomic(src, dst))
        }

        val duration = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
        val hashSummary = copiedResults.joinToString(";") {
            "${PathSanitizer.extractDisplayName(it.targetPath)}:${it.sha256.take(12)}"
        }
        logger.append(
            SwitchLogEntry(
                timestamp = logger.newTimestamp(),
                action = LogAction.BACKUP_TO_ACCOUNT,
                accountName = accountName,
                sourceDir = safeTarget,
                targetDir = safeAccount,
                files = sanitizedRequired,
                sha256Summary = hashSummary,
                snapshotPath = snapshot?.snapshotDir ?: "",
                status = LogStatus.SUCCESS,
                durationMs = duration,
            ),
        )

        return SwitchResult(
            success = true,
            accountName = accountName,
            copiedFiles = copiedResults,
            snapshot = snapshot,
            rolledBack = false,
            durationMs = duration,
        )
    }

    private fun validateRequiredFileNames(fileNames: List<String>): List<String> {
        require(fileNames.isNotEmpty()) { "At least one required file must be specified." }
        return fileNames.map { raw ->
            val safeName = PathSanitizer.requireSafeFileName(raw)
            require(!PathSanitizer.isProtectedGameAssetDir(safeName)) {
                "Refusing to operate on protected game asset name: $safeName"
            }
            safeName
        }
    }

    companion object {
        val DEFAULT_REQUIRED_FILES = listOf("MPPB.dat", "MPPB.dat.n12")
    }
}
