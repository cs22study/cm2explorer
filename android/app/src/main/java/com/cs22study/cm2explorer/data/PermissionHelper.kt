package com.cs22study.cm2explorer.data

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.cs22study.cm2explorer.core.storage.StoragePort
import com.cs22study.cm2explorer.shizuku.ShizukuManager
import com.cs22study.cm2explorer.shizuku.ShizukuStatus
import java.io.File

data class StorageStats(
    val usedBytes: Long,
    val totalBytes: Long,
    val usedPercent: Int,
)

data class DeviceDiagnostics(
    val androidVersionLabel: String,
    val sdkInt: Int,
    val hasStorageAccess: Boolean,
    val isAllFilesAccessGranted: Boolean,
    val isShizukuInstalled: Boolean,
    val shizukuStatus: ShizukuStatus,
    val detectedTosPackages: List<String>,
    val directTosFilesDir: String?,
)

/**
 * Handles Android 5.0 (API 21) through Android 15+ (API 35) storage permissions,
 * SAF initial URIs for Android/data, Shizuku presence check,
 * and Tower of Saviors package detection (Play Store & APK editions).
 */
object PermissionHelper {

    val LEGACY_PERMISSIONS = arrayOf(
        Manifest.permission.READ_EXTERNAL_STORAGE,
        Manifest.permission.WRITE_EXTERNAL_STORAGE,
    )

    private val KNOWN_TOS_PACKAGES = listOf(
        "com.madhead.tos.zh.ex",
        "com.medhead.tos.zh.ex",
        "com.madhead.tos.zh",
        "com.madhead.tos.en",
    )

    fun hasBasicStorageAccess(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val readOk = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
                val writeOk = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ) == PackageManager.PERMISSION_GRANTED
                readOk && writeOk
            } else {
                true
            }
        }.getOrDefault(false)
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return ShizukuManager.isShizukuInstalled(context)
    }

    fun buildManageAllFilesIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
    }

    fun buildSafTreeIntent(initialRelativePath: String = "Android/data/com.madhead.tos.zh.ex/files"): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val encoded = Uri.encode("primary:$initialRelativePath")
            val initialUri = Uri.parse("content://com.android.externalstorage.documents/document/$encoded")
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initialUri)
        }
        return intent
    }

    fun detectInstalledTosPackages(context: Context): List<String> {
        return runCatching {
            val pm = context.packageManager
            val found = mutableListOf<String>()
            for (pkg in KNOWN_TOS_PACKAGES) {
                if (pm.getLaunchIntentForPackage(pkg) != null) {
                    found.add(pkg)
                }
            }
            found
        }.getOrDefault(emptyList())
    }

    fun detectDirectTosFilesDir(context: Context, storage: StoragePort? = null): String? {
        return runCatching {
            val extRoot = Environment.getExternalStorageDirectory() ?: return null
            val roots = mutableListOf(extRoot.absolutePath)
            // Support Xiaomi Dual Apps / Second Space (/storage/emulated/999) when accessible via Shizuku
            val dualAppRoot = "/storage/emulated/999"
            if (storage != null && runCatching { storage.isDirectory("$dualAppRoot/Android/data") }.getOrDefault(false)) {
                roots.add(dualAppRoot)
            }

            val candidates = mutableListOf<String>()
            val installed = detectInstalledTosPackages(context)
            for (root in roots) {
                installed.forEach { pkg ->
                    candidates.add("$root/Android/data/$pkg/files")
                }
                KNOWN_TOS_PACKAGES.forEach { pkg ->
                    val path = "$root/Android/data/$pkg/files"
                    if (path !in candidates) candidates.add(path)
                }

                // Also scan Android/data for any folder containing tos / madhead / medhead
                val androidDataPath = "$root/Android/data"
                if (storage != null) {
                    runCatching {
                        if (storage.isDirectory(androidDataPath)) {
                            storage.listEntries(androidDataPath).forEach { pkgDir ->
                                val nameLower = pkgDir.name.lowercase()
                                if (pkgDir.isDirectory && ("tos" in nameLower || "madhead" in nameLower || "medhead" in nameLower)) {
                                    val filesPath = "${pkgDir.path.trimEnd('/')}/files"
                                    if (filesPath !in candidates) candidates.add(filesPath)
                                }
                            }
                        }
                    }
                } else {
                    val androidData = File(androidDataPath)
                    if (androidData.exists() && androidData.isDirectory && androidData.canRead()) {
                        androidData.listFiles()?.forEach { pkgDir ->
                            val nameLower = pkgDir.name.lowercase()
                            if (pkgDir.isDirectory && ("tos" in nameLower || "madhead" in nameLower || "medhead" in nameLower)) {
                                val filesPath = File(pkgDir, "files").absolutePath
                                if (filesPath !in candidates) candidates.add(filesPath)
                            }
                        }
                    }
                }
            }

            for (candidate in candidates) {
                if (storage != null) {
                    if (runCatching { storage.isDirectory(candidate) }.getOrDefault(false)) {
                        return@runCatching candidate
                    }
                } else {
                    val dir = File(candidate)
                    if (dir.exists() && dir.isDirectory && dir.canRead()) {
                        return@runCatching dir.absolutePath
                    }
                }
            }
            null
        }.getOrNull()
    }

    fun findSuggestedAccountParentDir(): String? {
        return runCatching {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && downloadDir.exists() && downloadDir.isDirectory) {
                val matching = downloadDir.listFiles()?.firstOrNull {
                    it.isDirectory && (it.name.contains("神魔") || it.name.startsWith("001"))
                }
                if (matching != null) return@runCatching matching.absolutePath
                return@runCatching downloadDir.absolutePath
            }
            Environment.getExternalStorageDirectory()?.absolutePath
        }.getOrNull()
    }

    fun getDefaultDataRoot(context: Context): String {
        return runCatching {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (downloadDir != null && downloadDir.exists() && downloadDir.canWrite()) {
                return@runCatching File(downloadDir, "cm2explorer_data").absolutePath
            }
            val appExt = context.getExternalFilesDir(null) ?: context.filesDir
            File(appExt, "cm2explorer_data").absolutePath
        }.getOrElse {
            File(context.filesDir, "cm2explorer_data").absolutePath
        }
    }

    fun launchTowerOfSaviors(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            val pkg = detectInstalledTosPackages(context).firstOrNull() ?: return false
            val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun getInternalStorageStats(): StorageStats {
        return runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            val used = (total - avail).coerceAtLeast(0L)
            val pct = if (total > 0L) ((used * 100.0) / total).toInt().coerceIn(0, 100) else 0
            StorageStats(usedBytes = used, totalBytes = total, usedPercent = pct)
        }.getOrDefault(StorageStats(0L, 0L, 0))
    }

    fun collectDiagnostics(context: Context, storage: StoragePort? = null): DeviceDiagnostics {
        val shizukuStatus = ShizukuManager.getStatus(context)
        return DeviceDiagnostics(
            androidVersionLabel = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            sdkInt = Build.VERSION.SDK_INT,
            hasStorageAccess = hasBasicStorageAccess(context),
            isAllFilesAccessGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
            } else {
                hasBasicStorageAccess(context)
            },
            isShizukuInstalled = shizukuStatus.isInstalled,
            shizukuStatus = shizukuStatus,
            detectedTosPackages = detectInstalledTosPackages(context),
            directTosFilesDir = detectDirectTosFilesDir(context, storage),
        )
    }
}
