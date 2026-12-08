package com.cs22study.cm2explorer.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.cs22study.cm2explorer.BuildConfig
import com.cs22study.cm2explorer.core.update.VersionComparator
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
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

    fun downloadApk(
        context: Context,
        apkUrl: String,
        onProgress: (Int?) -> Unit,
    ): Result<File> {
        return runCatching {
            require(VersionComparator.isTrustedUpdateUrl(apkUrl)) {
                "非信任的 APK 下載來源：$apkUrl"
            }

            var currentUrl = apkUrl
            var conn: HttpURLConnection? = null
            try {
                for (hop in 0..5) {
                    val c = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = 15000
                        readTimeout = 30000
                        setRequestProperty("User-Agent", "cm2explorer/${BuildConfig.VERSION_NAME}")
                    }
                    val code = c.responseCode
                    if (code in 300..399) {
                        val location = c.getHeaderField("Location")
                            ?: error("下載重新導向缺少 Location 標頭")
                        c.disconnect()
                        require(VersionComparator.isTrustedUpdateUrl(location)) {
                            "重新導向至非信任網址：$location"
                        }
                        currentUrl = location
                        continue
                    }
                    conn = c
                    break
                }

                val activeConn = conn ?: error("下載重新導向次數過多")
                val code = activeConn.responseCode
                check(code in 200..299) { "下載失敗（HTTP $code）" }

                val baseCache = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                    context.externalCacheDir ?: context.cacheDir
                } else {
                    context.cacheDir
                }
                val updatesDir = File(baseCache, "updates").apply { mkdirs() }
                updatesDir.listFiles()?.forEach { old ->
                    if (old.isFile) old.delete()
                }

                val tmpFile = File(updatesDir, "cm2explorer-update.apk.tmp")
                val finalFile = File(updatesDir, "cm2explorer-update.apk")
                val totalBytes = activeConn.contentLength.toLong()
                var downloaded = 0L
                var lastPct = -1

                activeConn.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16384)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct)
                                }
                            } else if (lastPct == -1) {
                                lastPct = 0
                                onProgress(null)
                            }
                        }
                        output.fd.sync()
                    }
                }

                check(tmpFile.length() > 1024L) { "下載檔案異常過小" }
                val magic = tmpFile.inputStream().use { ins ->
                    val hdr = ByteArray(2)
                    if (ins.read(hdr) == 2) hdr else ByteArray(0)
                }
                check(magic.size == 2 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()) {
                    "下載內容不是有效的 APK 安裝檔"
                }

                if (finalFile.exists()) finalFile.delete()
                check(tmpFile.renameTo(finalFile)) { "無法儲存更新檔" }
                finalFile
            } finally {
                conn?.disconnect()
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun buildUnknownSourcesIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        } else {
            Uri.fromFile(apkFile)
        }
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
