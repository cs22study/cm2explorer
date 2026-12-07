package com.cs22study.cm2explorer.core.snapshot

import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.atomic.AtomicLong

class SnapshotManagerTest {

    @TempDir
    lateinit var tempDir: Path

    private val storage = LocalFileStoragePort()

    @Test
    fun `creates pre-overwrite snapshot and restores exact original bytes`() {
        val targetDir = tempDir.resolve("files")
        val snapshotRoot = tempDir.resolve("snapshots")
        Files.createDirectories(targetDir)

        val originalMain = "OLD_ACCOUNT_DATA_001".toByteArray()
        val originalN12 = "OLD_ACCOUNT_N12_001".toByteArray()
        Files.write(targetDir.resolve("MPPB.dat"), originalMain)
        Files.write(targetDir.resolve("MPPB.dat.n12"), originalN12)

        val manager = SnapshotManager(storage)
        val snapshot = manager.createPreOverwriteSnapshot(
            targetDir = targetDir.toString(),
            fileNames = listOf("MPPB.dat", "MPPB.dat.n12"),
            accountLabel = "001.霖霖",
            snapshotRoot = snapshotRoot.toString(),
        )
        assertNotNull(snapshot)

        // Simulate overwriting with new account data
        Files.write(targetDir.resolve("MPPB.dat"), "NEW_ACCOUNT_005".toByteArray())
        Files.write(targetDir.resolve("MPPB.dat.n12"), "NEW_N12_005".toByteArray())

        // Restore snapshot
        manager.restoreSnapshot(snapshot!!.snapshotId, snapshotRoot.toString())

        assertArrayEquals(originalMain, Files.readAllBytes(targetDir.resolve("MPPB.dat")))
        assertArrayEquals(originalN12, Files.readAllBytes(targetDir.resolve("MPPB.dat.n12")))
    }

    @Test
    fun `prunes snapshots beyond maxSnapshotsToKeep`() {
        val targetDir = tempDir.resolve("files")
        val snapshotRoot = tempDir.resolve("snapshots")
        Files.createDirectories(targetDir)
        Files.write(targetDir.resolve("MPPB.dat"), "DATA".toByteArray())

        val counter = AtomicLong(1_796_544_765_000L)
        val manager = SnapshotManager(
            storage,
            timeProviderMillis = { counter.getAndAdd(100) },
            maxSnapshotsToKeep = 3,
        )
        repeat(5) { idx ->
            manager.createPreOverwriteSnapshot(
                targetDir = targetDir.toString(),
                fileNames = listOf("MPPB.dat"),
                accountLabel = "acc_$idx",
                snapshotRoot = snapshotRoot.toString(),
            )
        }

        val remaining = manager.listSnapshots(snapshotRoot.toString())
        assertEquals(3, remaining.size)
        assertTrue(remaining.first().accountLabel == "acc_4")
    }

    @Test
    fun `softDelete moves file to trash and restoreFromTrash puts it back`() {
        val accountDir = tempDir.resolve("005.竹蜻蜓")
        val trashRoot = tempDir.resolve(".cm2_trash")
        Files.createDirectories(accountDir)
        val targetFile = accountDir.resolve("notes.txt")
        Files.writeString(targetFile, "important memo")

        val manager = SnapshotManager(storage)
        val trashRecord = manager.softDelete(targetFile.toString(), trashRoot.toString())

        assertFalse(Files.exists(targetFile))
        assertEquals(1, manager.listTrashEntries(trashRoot.toString()).size)

        manager.restoreFromTrash(trashRecord.trashId, trashRoot.toString())
        assertTrue(Files.exists(targetFile))
        assertEquals("important memo", Files.readString(targetFile))
        assertTrue(manager.listTrashEntries(trashRoot.toString()).isEmpty())
    }

    @Test
    fun `softDelete refuses to delete protected game directories`() {
        val protectedDir = tempDir.resolve("il2cpp")
        val trashRoot = tempDir.resolve(".cm2_trash")
        Files.createDirectories(protectedDir)

        val manager = SnapshotManager(storage)
        assertThrows(IllegalArgumentException::class.java) {
            manager.softDelete(protectedDir.toString(), trashRoot.toString())
        }
    }
}
