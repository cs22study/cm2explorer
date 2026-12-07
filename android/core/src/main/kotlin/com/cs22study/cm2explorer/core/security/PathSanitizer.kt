package com.cs22study.cm2explorer.core.security

import java.io.File
import java.net.URLDecoder

/**
 * Validates and sanitizes file paths and names to prevent path traversal,
 * accidental system modifications, and destructive operations on protected game folders.
 * Uses pure java.io.File so it runs identically from Android 5.0 (API 21) to Android 15+.
 */
object PathSanitizer {

    private val PROTECTED_OS_PREFIXES = listOf(
        "/system",
        "/vendor",
        "/proc",
        "/dev",
        "/sys",
        "/apex",
        "/sbin",
        "/bin",
    )

    private val PROTECTED_TOS_SUBDIRS = setOf(
        "bundlev2",
        "cookies",
        "il2cpp",
        "scripts",
        "unity",
    )

    private val ALLOWED_SAF_AUTHORITIES = setOf(
        "com.android.externalstorage.documents",
        "com.android.providers.downloads.documents",
    )

    fun isSafContentUri(rawPath: String): Boolean =
        rawPath.startsWith("content://", ignoreCase = true)

    /**
     * Validates either a local filesystem path OR a whitelisted Android SAF content:// URI.
     */
    fun requireSafeLocation(rawPath: String): String {
        require(rawPath.isNotBlank()) { "Location must not be blank." }
        require('\u0000' !in rawPath) { "Location must not contain null bytes." }
        if (isSafContentUri(rawPath)) {
            val withoutScheme = rawPath.substring("content://".length)
            val authority = withoutScheme.substringBefore('/').lowercase()
            require(authority in ALLOWED_SAF_AUTHORITIES) {
                "Untrusted SAF authority: $authority"
            }
            require(".." !in withoutScheme.split('/')) {
                "Path traversal ('..') is forbidden in SAF URI: $rawPath"
            }
            return rawPath
        }
        return requireSafePath(rawPath).absolutePath
    }

    /**
     * Extracts a readable leaf name from either a filesystem path or an encoded SAF URI.
     */
    fun extractDisplayName(location: String): String {
        if (!isSafContentUri(location)) {
            return File(location).name.ifBlank { location }
        }
        if ("#cm2child=" in location) {
            return location.substringAfterLast("#cm2child=").ifBlank { "SAF項目" }
        }
        val decoded = URLDecoder.decode(location, "UTF-8")
        val tail = decoded.substringAfterLast('/').substringAfterLast(':')
        return tail.ifBlank { "SAF資料夾" }
    }

    /**
     * Ensures [rawPath] is non-blank, contains no null bytes or traversal (`..`) segments,
     * and does not point into protected OS directories.
     */
    fun requireSafePath(rawPath: String): File {
        require(rawPath.isNotBlank()) { "Path must not be blank." }
        require('\u0000' !in rawPath) { "Path must not contain null bytes." }

        val segments = rawPath.replace('\\', '/').split('/')
        require(segments.none { it == ".." }) { "Path traversal ('..') is forbidden: $rawPath" }

        val normalized = normalizeAbsoluteFile(rawPath)
        val rawUnix = rawPath.replace('\\', '/').trim().lowercase()
        val normUnixNoDrive = normalized.absolutePath
            .replace('\\', '/')
            .lowercase()
            .replace(Regex("^[a-z]:"), "")
        for (prefix in PROTECTED_OS_PREFIXES) {
            val hitsRaw = rawUnix == prefix || rawUnix.startsWith("$prefix/")
            val hitsNorm = normUnixNoDrive == prefix || normUnixNoDrive.startsWith("$prefix/")
            require(!hitsRaw && !hitsNorm) {
                "Access to protected OS path is forbidden: $rawPath"
            }
        }
        return normalized
    }

    /**
     * Verifies [candidate] resolves strictly inside [allowedRoot] (or equals it when [allowEqual] is true).
     */
    fun requireWithinRoot(candidate: File, allowedRoot: File, allowEqual: Boolean = true): File {
        val normCandidate = requireSafePath(candidate.absolutePath)
        val normRoot = requireSafePath(allowedRoot.absolutePath)
        val cPath = normCandidate.absolutePath
        val rPath = normRoot.absolutePath
        if (allowEqual && cPath == rPath) return normCandidate
        val sep = File.separator
        val prefix = if (rPath.endsWith(sep)) rPath else "$rPath$sep"
        require(cPath.startsWith(prefix)) {
            "Path '$cPath' escapes allowed root '$rPath'."
        }
        return normCandidate
    }

    /**
     * Ensures [fileName] is a single safe filename without path separators or traversal tokens.
     */
    fun requireSafeFileName(fileName: String): String {
        require(fileName.isNotBlank()) { "File name must not be blank." }
        require('\u0000' !in fileName) { "File name must not contain null bytes." }
        require('/' !in fileName && '\\' !in fileName) {
            "File name must not contain path separators: $fileName"
        }
        require(fileName != "." && fileName != "..") {
            "Invalid relative file name: $fileName"
        }
        return fileName
    }

    /**
     * Converts an arbitrary label (e.g. account folder name) into a safe directory-name component.
     */
    fun sanitizeLabelForFileName(label: String): String {
        val cleaned = label.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .replace("..", "_")
            .take(64)
        return cleaned.ifBlank { "unnamed" }
    }

    /**
     * Returns true if [entryName] is a core Tower of Saviors asset directory that One-Tap Switch
     * must never modify or delete.
     */
    fun isProtectedGameAssetDir(entryName: String): Boolean {
        return entryName.trim().lowercase() in PROTECTED_TOS_SUBDIRS
    }

    private fun normalizeAbsoluteFile(rawPath: String): File {
        val file = File(rawPath).absoluteFile
        return runCatching { file.canonicalFile }.getOrElse { file }
    }
}
