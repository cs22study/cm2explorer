package com.cs22study.cm2explorer.core.switcher

import com.cs22study.cm2explorer.core.logger.LocalHistoryLogger
import com.cs22study.cm2explorer.core.logger.LogStatus
import com.cs22study.cm2explorer.core.snapshot.SnapshotManager
import com.cs22study.cm2explorer.core.storage.AtomicCopyResult
import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import com.cs22study.cm2explorer.core.storage.StoragePort
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

class OneTapSwitchUseCaseTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `scans 14 account folders in natural order and executes atomic one-tap switch`() {
        val accountsRoot = tempDir.resolve("001神魔切換2025")
        val targetFilesDir = tempDir.resolve("Android/data/com.madhead.tos.zh/files")
        val dataRoot = tempDir.resolve("cm2explorer_data")
        val snapshotRoot = dataRoot.resolve("snapshots")
        val logDir = dataRoot.resolve("logs")

        val folderNames = listOf(
            "001.霖霖",
            "002.HCX絃絃",
            "003.蜂蜜",
            "004.雲中月",
            "005.竹蜻蜓",
            "006.任意門",
            "007.00113",
            "008.小樹",
            "009.005-尼祿普羅二葉松",
            "010.010-普羅AE567",
            "011.002-尼祿普羅林黛玉0303",
            "012.011-普羅小松果",
            "013.008-尼祿小鬆獅",
            "014.006-尼祿普羅青峰",
        )
        folderNames.forEach { name ->
            val dir = accountsRoot.resolve(name)
            Files.createDirectories(dir)
            Files.writeString(dir.resolve("MPPB.dat"), "MAIN_$name")
            Files.writeString(dir.resolve("MPPB.dat.n12"), "N12_$name")
        }

        // Pre-existing game files & protected asset dir
        Files.createDirectories(targetFilesDir.resolve("bundlev2"))
        Files.writeString(targetFilesDir.resolve("bundlev2/asset.bin"), "DO_NOT_TOUCH")
        Files.writeString(targetFilesDir.resolve("MPPB.dat"), "MAIN_001.霖霖")
        Files.writeString(targetFilesDir.resolve("MPPB.dat.n12"), "N12_001.霖霖")

        val storage = LocalFileStoragePort()
        val snapshotManager = SnapshotManager(storage)
        val logger = LocalHistoryLogger(storage, logDir.toString())
        val useCase = OneTapSwitchUseCase(storage, snapshotManager, logger)

        val scanned = useCase.scanAccountFolders(accountsRoot.toString())
        assertEquals(14, scanned.size)
        assertEquals("001.霖霖", scanned.first().folderName)
        assertEquals("014.006-尼祿普羅青峰", scanned.last().folderName)
        assertTrue(scanned.all { it.isReady })

        // Switch to 005.竹蜻蜓
        val result = useCase.switchAccount(
            accountFolderPath = accountsRoot.resolve("005.竹蜻蜓").toString(),
            targetFilesDir = targetFilesDir.toString(),
            snapshotRoot = snapshotRoot.toString(),
        )

        assertTrue(result.success)
        assertEquals(2, result.copiedFiles.size)
        assertNotNull(result.snapshot)
        assertEquals("MAIN_005.竹蜻蜓", Files.readString(targetFilesDir.resolve("MPPB.dat")))
        assertEquals("N12_005.竹蜻蜓", Files.readString(targetFilesDir.resolve("MPPB.dat.n12")))
        assertEquals("DO_NOT_TOUCH", Files.readString(targetFilesDir.resolve("bundlev2/asset.bin")))

        // Active badge & logs updated
        val rescanned = useCase.scanAccountFolders(accountsRoot.toString())
        assertTrue(rescanned.first { it.folderName == "005.竹蜻蜓" }.isActive)
        assertTrue(Files.exists(Path.of(logger.csvFilePath)))
        assertTrue(Files.exists(Path.of(logger.markdownFilePath)))
    }

    @Test
    fun `aborts switch safely when source account is missing MPPB_dat_n12`() {
        val accountDir = tempDir.resolve("002.HCX絃絃")
        val targetFilesDir = tempDir.resolve("files")
        val snapshotRoot = tempDir.resolve("snapshots")
        val logDir = tempDir.resolve("logs")

        Files.createDirectories(accountDir)
        Files.createDirectories(targetFilesDir)
        Files.writeString(accountDir.resolve("MPPB.dat"), "ONLY_ONE_FILE")
        Files.writeString(targetFilesDir.resolve("MPPB.dat"), "SAFE_ORIGINAL")
        Files.writeString(targetFilesDir.resolve("MPPB.dat.n12"), "SAFE_ORIGINAL_N12")

        val storage = LocalFileStoragePort()
        val useCase = OneTapSwitchUseCase(storage, SnapshotManager(storage), LocalHistoryLogger(storage, logDir.toString()))

        val result = useCase.switchAccount(
            accountFolderPath = accountDir.toString(),
            targetFilesDir = targetFilesDir.toString(),
            snapshotRoot = snapshotRoot.toString(),
        )

        assertFalse(result.success)
        assertEquals("SAFE_ORIGINAL", Files.readString(targetFilesDir.resolve("MPPB.dat")))
        assertEquals("SAFE_ORIGINAL_N12", Files.readString(targetFilesDir.resolve("MPPB.dat.n12")))
    }

    @Test
    fun `automatically rolls back target files if copy fails mid-way`() {
        val accountDir = tempDir.resolve("005.竹蜻蜓")
        val targetFilesDir = tempDir.resolve("files")
        val snapshotRoot = tempDir.resolve("snapshots")
        val logDir = tempDir.resolve("logs")

        Files.createDirectories(accountDir)
        Files.createDirectories(targetFilesDir)
        Files.writeString(accountDir.resolve("MPPB.dat"), "NEW_MAIN")
        Files.writeString(accountDir.resolve("MPPB.dat.n12"), "NEW_N12")
        Files.writeString(targetFilesDir.resolve("MPPB.dat"), "PREV_MAIN")
        Files.writeString(targetFilesDir.resolve("MPPB.dat.n12"), "PREV_N12")

        val realStorage = LocalFileStoragePort()
        val failingOnSecondFile = object : StoragePort by realStorage {
            override fun copyAtomic(sourceFilePath: String, targetFilePath: String): AtomicCopyResult {
                if (sourceFilePath.startsWith(accountDir.toString()) && sourceFilePath.endsWith("MPPB.dat.n12")) {
                    throw IOException("Simulated I/O failure on second file")
                }
                return realStorage.copyAtomic(sourceFilePath, targetFilePath)
            }
        }

        val logger = LocalHistoryLogger(realStorage, logDir.toString())
        val useCase = OneTapSwitchUseCase(failingOnSecondFile, SnapshotManager(failingOnSecondFile), logger)

        val result = useCase.switchAccount(
            accountFolderPath = accountDir.toString(),
            targetFilesDir = targetFilesDir.toString(),
            snapshotRoot = snapshotRoot.toString(),
        )

        assertFalse(result.success)
        assertTrue(result.rolledBack)
        assertEquals("PREV_MAIN", Files.readString(targetFilesDir.resolve("MPPB.dat")))
        assertEquals("PREV_N12", Files.readString(targetFilesDir.resolve("MPPB.dat.n12")))
        assertEquals(LogStatus.ROLLED_BACK, logger.readRecentLogs().first().status)
    }

    @Test
    fun `backupCurrentToAccount snapshots account first then saves current target progress`() {
        val accountDir = tempDir.resolve("005.竹蜻蜓")
        val targetFilesDir = tempDir.resolve("files")
        val snapshotRoot = tempDir.resolve("snapshots")
        val logDir = tempDir.resolve("logs")

        Files.createDirectories(accountDir)
        Files.createDirectories(targetFilesDir)
        Files.writeString(accountDir.resolve("MPPB.dat"), "OLD_SAVE")
        Files.writeString(accountDir.resolve("MPPB.dat.n12"), "OLD_SAVE_N12")
        Files.writeString(targetFilesDir.resolve("MPPB.dat"), "UPDATED_GAME_PROGRESS")
        Files.writeString(targetFilesDir.resolve("MPPB.dat.n12"), "UPDATED_N12")

        val storage = LocalFileStoragePort()
        val snapshotManager = SnapshotManager(storage)
        val useCase = OneTapSwitchUseCase(storage, snapshotManager, LocalHistoryLogger(storage, logDir.toString()))

        val res = useCase.backupCurrentToAccount(
            accountFolderPath = accountDir.toString(),
            targetFilesDir = targetFilesDir.toString(),
            snapshotRoot = snapshotRoot.toString(),
        )

        assertTrue(res.success)
        assertNotNull(res.snapshot)
        assertArrayEquals("UPDATED_GAME_PROGRESS".toByteArray(), Files.readAllBytes(accountDir.resolve("MPPB.dat")))
        assertArrayEquals("UPDATED_N12".toByteArray(), Files.readAllBytes(accountDir.resolve("MPPB.dat.n12")))

        val summary = useCase.inspectTargetFiles(targetFilesDir.toString())
        assertTrue(summary.existsAll)
        assertTrue(summary.totalBytes > 0L)
        assertTrue(summary.latestModifiedEpochMs > 0L)
    }
}
