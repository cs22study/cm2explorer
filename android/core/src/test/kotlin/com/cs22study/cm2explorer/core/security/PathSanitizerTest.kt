package com.cs22study.cm2explorer.core.security

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

class PathSanitizerTest {

    @TempDir
    lateinit var tempDir: Path

    @Test
    fun `rejects blank, null byte, traversal, and protected OS paths`() {
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafePath("   ") }
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafePath("/tmp/a\u0000b") }
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafePath("/storage/emulated/0/../etc/passwd") }
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafePath("/system/bin/sh") }
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafePath("/proc/self/maps") }
    }

    @Test
    fun `requireWithinRoot prevents escaping allowed root`() {
        val rootFile = tempDir.toFile()
        val inside = tempDir.resolve("005.竹蜻蜓/MPPB.dat").toFile()
        val normalized = PathSanitizer.requireWithinRoot(inside, rootFile)
        assertTrue(normalized.absolutePath.startsWith(rootFile.canonicalPath))

        val outside = tempDir.parent.resolve("outside.dat").toFile()
        assertThrows(IllegalArgumentException::class.java) {
            PathSanitizer.requireWithinRoot(outside, rootFile)
        }
    }

    @Test
    fun `protects core Tower of Saviors asset directories`() {
        assertTrue(PathSanitizer.isProtectedGameAssetDir("bundlev2"))
        assertTrue(PathSanitizer.isProtectedGameAssetDir("IL2CPP"))
        assertTrue(PathSanitizer.isProtectedGameAssetDir("scripts"))
        assertTrue(PathSanitizer.isProtectedGameAssetDir("Unity"))
        assertTrue(PathSanitizer.isProtectedGameAssetDir("Cookies"))
        assertFalse(PathSanitizer.isProtectedGameAssetDir("MPPB.dat"))
    }

    @Test
    fun `requireSafeFileName rejects separators and dots`() {
        assertEquals("MPPB.dat.n12", PathSanitizer.requireSafeFileName("MPPB.dat.n12"))
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafeFileName("a/b") }
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafeFileName("..") }
    }

    @Test
    fun `requireSafeLocation accepts whitelisted SAF URI and rejects untrusted authority`() {
        val validSaf = "content://com.android.externalstorage.documents/tree/primary%3AAndroid%2Fdata%2Fcom.madhead.tos.zh%2Ffiles"
        assertEquals(validSaf, PathSanitizer.requireSafeLocation(validSaf))
        assertEquals("files", PathSanitizer.extractDisplayName(validSaf))

        val untrusted = "content://com.evil.provider/tree/secret"
        assertThrows(IllegalArgumentException::class.java) { PathSanitizer.requireSafeLocation(untrusted) }
    }
}
