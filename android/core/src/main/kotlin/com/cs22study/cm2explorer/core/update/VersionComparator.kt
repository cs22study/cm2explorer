package com.cs22study.cm2explorer.core.update

/**
 * Semantic version parser/comparator and trusted GitHub URL validator
 * for manual and automatic app update checks.
 */
object VersionComparator {

    private val TRUSTED_GITHUB_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
    )

    fun parseNumericParts(rawVersion: String): List<Int> {
        val cleaned = rawVersion.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').map { part ->
            part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun isNewerVersion(latestVersion: String, currentVersion: String): Boolean {
        val latest = parseNumericParts(latestVersion)
        val current = parseNumericParts(currentVersion)
        if (latest.isEmpty() || current.isEmpty()) return false
        val maxLen = maxOf(latest.size, current.size)
        for (i in 0 until maxLen) {
            val l = latest.getOrElse(i) { 0 }
            val c = current.getOrElse(i) { 0 }
            if (l != c) return l > c
        }
        return false
    }

    fun isTrustedUpdateUrl(rawUrl: String): Boolean {
        if (!rawUrl.startsWith("https://", ignoreCase = true)) return false
        val withoutScheme = rawUrl.substring("https://".length)
        val host = withoutScheme.substringBefore('/').substringBefore(':').lowercase()
        return host in TRUSTED_GITHUB_HOSTS
    }
}
