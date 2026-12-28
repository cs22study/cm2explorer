package com.cs22study.cm2explorer.core.logger

import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class LongPressStatsManagerTest {

    @TempDir
    lateinit var tempDir: Path

    private val storage = LocalFileStoragePort()

    @Test
    fun `counts toggles per account, sorts descending, and writes CSV and HTML`() {
        var clock = 1_766_900_000_000L
        val logDir = tempDir.resolve("logs").toString()
        val manager = LongPressStatsManager(storage, logDir) { clock }

        manager.recordToggle("001.霖霖", isHighlightedNow = true)
        clock += 5_000L
        manager.recordToggle("005.竹蜻蜓", isHighlightedNow = true)
        clock += 5_000L
        val result = manager.recordToggle("001.霖霖", isHighlightedNow = false)

        assertEquals(2, result.size)
        assertEquals("001.霖霖", result[0].accountName)
        assertEquals(2, result[0].longPressCount)
        assertFalse(result[0].isHighlighted)
        assertEquals("005.竹蜻蜓", result[1].accountName)
        assertEquals(1, result[1].longPressCount)
        assertTrue(result[1].isHighlighted)

        val reloaded = manager.loadStats()
        assertEquals(result, reloaded)

        val csvRaw = Files.readString(Path.of(manager.csvFilePath))
        assertTrue(csvRaw.startsWith("\uFEFFaccount_name,long_press_count,"))
        assertTrue("001.霖霖,2,原色," in csvRaw)
        assertTrue("005.竹蜻蜓,1,紅色提醒," in csvRaw)

        val htmlRaw = Files.readString(Path.of(manager.htmlFilePath))
        assertTrue("<!DOCTYPE html>" in htmlRaw)
        assertTrue("帳號資料夾長按統計報表" in htmlRaw)
        assertTrue("紅色提醒中" in htmlRaw)
        assertTrue("001.霖霖" in htmlRaw)
        assertTrue("005.竹蜻蜓" in htmlRaw)
    }

    @Test
    fun `escapes XSS in HTML report and neutralizes CSV formula injection`() {
        val logDir = tempDir.resolve("logs").toString()
        val manager = LongPressStatsManager(storage, logDir) { 1_766_900_000_000L }

        val evilName = "=cmd|'/C calc'!A0<script>alert(1)</script>"
        manager.recordToggle(evilName, isHighlightedNow = true)

        val csvRaw = Files.readString(Path.of(manager.csvFilePath))
        assertTrue("'=cmd|" in csvRaw)

        val htmlRaw = Files.readString(Path.of(manager.htmlFilePath))
        assertFalse("<script>" in htmlRaw)
        assertTrue("&lt;script&gt;" in htmlRaw)

        val reloaded = manager.loadStats()
        assertEquals(1, reloaded.size)
        assertEquals(evilName, reloaded[0].accountName)
    }
}
