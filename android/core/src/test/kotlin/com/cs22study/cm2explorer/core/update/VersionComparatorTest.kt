package com.cs22study.cm2explorer.core.update

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VersionComparatorTest {

    @Test
    fun `correctly compares semantic versions with or without v prefix`() {
        assertTrue(VersionComparator.isNewerVersion("v0.2.3", "0.2.2"))
        assertTrue(VersionComparator.isNewerVersion("1.0.0", "0.9.9"))
        assertTrue(VersionComparator.isNewerVersion("0.2.2.1", "0.2.2"))
        assertFalse(VersionComparator.isNewerVersion("v0.2.2", "0.2.2"))
        assertFalse(VersionComparator.isNewerVersion("0.2.1", "0.2.2"))
        assertFalse(VersionComparator.isNewerVersion("v0.2.2-beta", "0.2.2"))
    }

    @Test
    fun `validates trusted https GitHub release URLs only`() {
        assertTrue(VersionComparator.isTrustedUpdateUrl("https://github.com/cs22study/cm2explorer/releases/tag/v0.2.2"))
        assertTrue(VersionComparator.isTrustedUpdateUrl("https://objects.githubusercontent.com/some/apk"))
        assertFalse(VersionComparator.isTrustedUpdateUrl("http://github.com/cs22study/cm2explorer"))
        assertFalse(VersionComparator.isTrustedUpdateUrl("https://evil.example.com/app.apk"))
    }
}
