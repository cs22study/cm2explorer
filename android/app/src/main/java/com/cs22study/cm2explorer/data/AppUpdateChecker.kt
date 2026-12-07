package com.cs22study.cm2explorer.data

import com.cs22study.cm2explorer.BuildConfig
import com.cs22study.cm2explorer.core.update.VersionComparator
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val currentVersion: String,
        val releaseUrl: String,
        val apkDownloadUrl: String?,
        val releaseNotes: String,
    ) : UpdateCheckResult()

    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class NoReleaseYet(val repoUrl: String) : UpdateCheckResult()
    data class Error(val reason: String) : UpdateCheckResult()
}

/**
 * Checks GitHub Releases via read-only HTTPS GET for cm2explorer updates.
 * Zero user/device data is ever transmitted.
 */
object AppUpdateChecker {

    const val REPO_URL = "https://github.com/cs22study/cm2explorer"
    private const val LATEST_RELEASE_API =
        "https://api.github.com/repos/cs22study/cm2explorer/releases/latest"

    fun checkLatestRelease(currentVersion: String = BuildConfig.VERSION_NAME): UpdateCheckResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(LATEST_RELEASE_API)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "cm2explorer/$currentVersion")
            }

            val code = conn.responseCode
            if (code == 404) {
                return UpdateCheckResult.NoReleaseYet(REPO_URL)
            }
            if (code !in 200..299) {
                return UpdateCheckResult.Error("GitHub 回應狀態碼：$code")
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val htmlUrl = json.optString("html_url", REPO_URL).trim()
            val releaseNotes = json.optString("body", "").take(600)

            var apkUrl: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    val downloadUrl = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) &&
                        VersionComparator.isTrustedUpdateUrl(downloadUrl)
                    ) {
                        apkUrl = downloadUrl
                        break
                    }
                }
            }

            val safeReleaseUrl = if (VersionComparator.isTrustedUpdateUrl(htmlUrl)) htmlUrl else REPO_URL
            if (tagName.isNotBlank() && VersionComparator.isNewerVersion(tagName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = tagName,
                    currentVersion = currentVersion,
                    releaseUrl = safeReleaseUrl,
                    apkDownloadUrl = apkUrl,
                    releaseNotes = releaseNotes,
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (ex: Exception) {
            UpdateCheckResult.Error(ex.message ?: ex.javaClass.simpleName)
        } finally {
            conn?.disconnect()
        }
    }
}
