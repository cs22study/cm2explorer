package com.cs22study.cm2explorer.core.explorer

import com.cs22study.cm2explorer.core.logger.LocalHistoryLogger
import com.cs22study.cm2explorer.core.logger.LogAction
import com.cs22study.cm2explorer.core.snapshot.SnapshotManager
import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class FileOperationsUseCaseTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `copies and pastes selected MPPB files with snapshot and logs`() {
        val srcDir = tempDir.resolve("005.竹蜻蜓")
        val dstDir = tempDir.resolve("files")
        val snapshotRoot = tempDir.resolve("snapshots")
        val logDir = tempDir.resolve("logs")

        Files.createDirectories(srcDir)
        Files.createDirectories(dstDir)
        Files.writeString(srcDir.resolve("MPPB.dat"), "NEW_005")
        Files.writeString(srcDir.resolve("MPPB.dat.n12"), "NEW_005_N12")
        Files.writeString(dstDir.resolve("MPPB.dat"), "OLD_001")
        Files.writeString(dstDir.resolve("MPPB.dat.n12"), "OLD_001_N12")

        val storage = LocalFileStoragePort()
        val logger = LocalHistoryLogger(storage, logDir.toString())
        val ops = FileOperationsUseCase(storage, SnapshotManager(storage), logger)

        val entries = ops.listAndSort(srcDir.toString())
        assertEquals(2, entries.size)

        val result = ops.pasteClipboard(
            payload = ClipboardPayload(ClipboardMode.COPY, srcDir.toString(), entries),
            targetDir = dstDir.toString(),
            overwrite = true,
            snapshotRoot = snapshotRoot.toString(),
        )

        assertTrue(result.success)
        assertEquals(2, result.pastedCount)
        assertNotNull(result.snapshot)
        assertEquals("NEW_005", Files.readString(dstDir.resolve("MPPB.dat")))
        assertEquals(LogAction.MANUAL_COPY_PASTE, logger.readRecentLogs().first().action)
    }

    @Test
    fun `cuts file, creates folder, renames entry, and searches recursively`() {
        val root = tempDir.resolve("workspace")
        val storage = LocalFileStoragePort()
        val ops = FileOperationsUseCase(
            storage,
            SnapshotManager(storage),
            LocalHistoryLogger(storage, tempDir.resolve("logs").toString()),
        )

        val folderA = ops.createFolder(root.toString(), "001.霖霖")
        val folderB = ops.createFolder(root.toString(), "002.HCX")
        Files.writeString(Path.of(folderA).resolve("MPPB.dat"), "DATA_A")

        val itemsA = ops.listAndSort(folderA)
        val cutResult = ops.pasteClipboard(
            payload = ClipboardPayload(ClipboardMode.CUT, folderA, itemsA),
            targetDir = folderB,
            overwrite = true,
            snapshotRoot = tempDir.resolve("snapshots").toString(),
        )
        assertTrue(cutResult.success)
        assertFalse(Files.exists(Path.of(folderA).resolve("MPPB.dat")))
        assertTrue(Files.exists(Path.of(folderB).resolve("MPPB.dat")))

        val movedEntry = ops.listAndSort(folderB).first()
        ops.renameEntry(folderB, movedEntry, "MPPB_renamed.dat")
        assertTrue(Files.exists(Path.of(folderB).resolve("MPPB_renamed.dat")))

        val searchHits = ops.searchEntries(root.toString(), "renamed")
        assertEquals(1, searchHits.size)
        assertEquals("MPPB_renamed.dat", searchHits.first().name)
    }

    @Test
    fun `refuses to rename protected Tower of Saviors directories`() {
        val filesDir = tempDir.resolve("files")
        val il2cpp = filesDir.resolve("il2cpp")
        Files.createDirectories(il2cpp)

        val storage = LocalFileStoragePort()
        val ops = FileOperationsUseCase(
            storage,
            SnapshotManager(storage),
            LocalHistoryLogger(storage, tempDir.resolve("logs").toString()),
        )

        val entry = ops.listAndSort(filesDir.toString()).first()
        assertThrows(IllegalArgumentException::class.java) {
            ops.renameEntry(filesDir.toString(), entry, "il2cpp_bak")
        }
    }

    @Test
    fun `directDeleteEntry permanently removes file and logs DIRECT_DELETE while protecting game assets`() {
        val workDir = tempDir.resolve("work")
        val il2cppDir = workDir.resolve("il2cpp")
        Files.createDirectories(il2cppDir)
        val tempApk = workDir.resolve("test_release.apk")
        Files.writeString(tempApk, "APK_BYTES")

        val storage = LocalFileStoragePort()
        val logger = LocalHistoryLogger(storage, tempDir.resolve("logs").toString())
        val ops = FileOperationsUseCase(storage, SnapshotManager(storage), logger)

        val entries = ops.listAndSort(workDir.toString())
        val apkEntry = entries.first { it.name == "test_release.apk" }
        val protectedEntry = entries.first { it.name == "il2cpp" }

        ops.directDeleteEntry(workDir.toString(), apkEntry)
        assertFalse(Files.exists(tempApk))
        assertEquals(LogAction.DIRECT_DELETE, logger.readRecentLogs().first().action)

        assertThrows(IllegalArgumentException::class.java) {
            ops.directDeleteEntry(workDir.toString(), protectedEntry)
        }
        assertTrue(Files.exists(il2cppDir))
    }
}
