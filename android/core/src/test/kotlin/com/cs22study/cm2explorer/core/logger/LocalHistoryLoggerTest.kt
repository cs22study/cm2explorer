package com.cs22study.cm2explorer.core.logger

import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class LocalHistoryLoggerTest {

    @TempDir
    lateinit var tempDir: Path

    private val storage = LocalFileStoragePort()

    @Test
    fun `writes UTF-8 BOM CSV and Markdown and finds last active account`() {
        val logDir = tempDir.resolve("logs").toString()
        val logger = LocalHistoryLogger(storage, logDir)

        logger.append(
            SwitchLogEntry(
                timestamp = "2026-12-06 16:20:00",
                action = LogAction.SWITCH_ACCOUNT,
                accountName = "001.霖霖",
                sourceDir = "/sdcard/Download/001.霖霖",
                targetDir = "/sdcard/Android/data/com.madhead.tos.zh/files",
                files = listOf("MPPB.dat", "MPPB.dat.n12"),
                sha256Summary = "MPPB.dat:abcdef123456",
                snapshotPath = "/sdcard/snapshots/snap1",
                status = LogStatus.SUCCESS,
                durationMs = 35,
            ),
        )

        logger.append(
            SwitchLogEntry(
                timestamp = "2026-12-06 16:25:00",
                action = LogAction.SWITCH_ACCOUNT,
                accountName = "005.竹蜻蜓",
                sourceDir = "/sdcard/Download/005.竹蜻蜓",
                targetDir = "/sdcard/Android/data/com.madhead.tos.zh/files",
                files = listOf("MPPB.dat", "MPPB.dat.n12"),
                sha256Summary = "MPPB.dat:112233445566",
                snapshotPath = "/sdcard/snapshots/snap2",
                status = LogStatus.SUCCESS,
                durationMs = 28,
            ),
        )

        val csvRaw = Files.readString(Path.of(logger.csvFilePath))
        assertTrue(csvRaw.startsWith("\uFEFFtimestamp,action,"))
        val mdRaw = Files.readString(Path.of(logger.markdownFilePath))
        assertTrue("## 2026-12-06" in mdRaw)
        assertTrue("005.竹蜻蜓" in mdRaw)

        assertEquals("005.竹蜻蜓", logger.findLastActiveAccount())
        val recent = logger.readRecentLogs(limit = 10)
        assertEquals(2, recent.size)
        assertEquals("005.竹蜻蜓", recent[0].accountName)
        assertEquals("001.霖霖", recent[1].accountName)
    }

    @Test
    fun `neutralizes CSV formula injection and escapes Markdown XSS`() {
        val logDir = tempDir.resolve("logs").toString()
        val logger = LocalHistoryLogger(storage, logDir)

        logger.append(
            SwitchLogEntry(
                timestamp = "2026-12-06 16:30:00",
                action = LogAction.MANUAL_COPY_PASTE,
                accountName = "=cmd|'/C calc'!A0<script>alert(1)</script>",
                sourceDir = "/sdcard/src",
                targetDir = "/sdcard/dst",
                files = listOf("MPPB.dat"),
                sha256Summary = "abc",
                snapshotPath = "",
                status = LogStatus.FAILED,
                durationMs = 10,
                message = "+SUM(1,2)",
            ),
        )

        val csvRaw = Files.readString(Path.of(logger.csvFilePath))
        assertTrue("'=cmd|" in csvRaw)
        assertTrue("'+SUM(1,2)" in csvRaw)

        val mdRaw = Files.readString(Path.of(logger.markdownFilePath))
        assertFalse("<script>" in mdRaw)
        assertTrue("&lt;script&gt;" in mdRaw)

        val parsed = logger.readRecentLogs()
        assertEquals(1, parsed.size)
        assertEquals("=cmd|'/C calc'!A0<script>alert(1)</script>", parsed.first().accountName)
    }
}
