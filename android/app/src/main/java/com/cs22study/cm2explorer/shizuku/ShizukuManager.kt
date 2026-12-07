package com.cs22study.cm2explorer.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import com.cs22study.cm2explorer.BuildConfig
import com.cs22study.cm2explorer.core.security.HashVerifier
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.AtomicCopyResult
import com.cs22study.cm2explorer.core.storage.FileEntry
import com.cs22study.cm2explorer.core.storage.LocalFileStoragePort
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

data class ShizukuStatus(
    val isSupportedDevice: Boolean,
    val isInstalled: Boolean,
    val isBinderAlive: Boolean,
    val hasPermission: Boolean,
    val isServiceConnected: Boolean,
    val serviceUid: Int?,
    val summaryText: String,
) {
    val canAttemptBind: Boolean
        get() = isSupportedDevice && isInstalled && isBinderAlive && hasPermission
}

sealed class ShizukuActionResult {
    data object PermissionRequested : ShizukuActionResult()
    data object AlreadyConnected : ShizukuActionResult()
    data object BindingStarted : ShizukuActionResult()
    data object NotInstalled : ShizukuActionResult()
    data object ServiceNotRunning : ShizukuActionResult()
    data object UnsupportedSdk : ShizukuActionResult()
    data class Error(val message: String) : ShizukuActionResult()
}

/**
 * Manages Shizuku binder lifecycle, permission requests (so cm2explorer appears in Shizuku's
 * Authorized Applications list), and privileged [IShizukuFileService] UserService binding.
 */
object ShizukuManager {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE_PERMISSION = 2201
    private const val CHUNK_SIZE = 128 * 1024

    private val initialized = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val statusListeners = CopyOnWriteArraySet<() -> Unit>()
    private val bindLock = Any()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var fileService: IShizukuFileService? = null

    @Volatile
    private var cachedUid: Int? = null

    @Volatile
    private var isBinding: Boolean = false

    @Volatile
    private var connectLatch: CountDownLatch? = null

    private var userServiceArgs: Shizuku.UserServiceArgs? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val proxy = if (binder != null && binder.pingBinder()) {
                IShizukuFileService.Stub.asInterface(binder)
            } else {
                null
            }
            fileService = proxy
            isBinding = false
            cachedUid = runCatching { proxy?.getUid() }.getOrNull()
            connectLatch?.countDown()
            notifyListeners()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            fileService = null
            cachedUid = null
            isBinding = false
            notifyListeners()
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        if (!initialized.compareAndSet(false, true)) return

        runCatching {
            Shizuku.addBinderReceivedListenerSticky {
                val ctx = appContext ?: return@addBinderReceivedListenerSticky
                if (hasShizukuPermission()) {
                    bindServiceIfNeeded(ctx)
                }
                notifyListeners()
            }
            Shizuku.addBinderDeadListener {
                fileService = null
                cachedUid = null
                isBinding = false
                notifyListeners()
            }
            Shizuku.addRequestPermissionResultListener { requestCode, grantResult ->
                if (requestCode == REQUEST_CODE_PERMISSION) {
                    val ctx = appContext
                    if (grantResult == PackageManager.PERMISSION_GRANTED && ctx != null) {
                        bindServiceIfNeeded(ctx)
                    }
                    notifyListeners()
                }
            }
        }
    }

    fun addStatusListener(listener: () -> Unit) {
        statusListeners.add(listener)
    }

    fun removeStatusListener(listener: () -> Unit) {
        statusListeners.remove(listener)
    }

    private fun notifyListeners() {
        mainHandler.post {
            statusListeners.forEach { listener ->
                runCatching { listener() }
            }
        }
    }

    fun isShizukuInstalled(context: Context): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    SHIZUKU_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            }
            true
        }.getOrDefault(false)
    }

    fun isBinderAlive(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        return runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    }

    fun hasShizukuPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        return runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun isServiceConnected(): Boolean {
        val svc = fileService ?: return false
        return runCatching { svc.asBinder().isBinderAlive }.getOrDefault(false)
    }

    fun getStatus(context: Context): ShizukuStatus {
        init(context)
        val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
        val installed = isShizukuInstalled(context)
        val binderAlive = supported && installed && isBinderAlive()
        val permGranted = binderAlive && hasShizukuPermission()
        val connected = permGranted && isServiceConnected()
        val uid = if (connected) cachedUid else null

        val summary = when {
            !supported -> "系統版本低於 Android 6.0，無需 Shizuku"
            !installed -> "未安裝 Shizuku"
            !binderAlive -> "已安裝 Shizuku，但服務尚未啟動（請先在 Shizuku 內以無線偵錯啟動）"
            !permGranted -> "Shizuku 運行中，尚未授權 cm2explorer（點下方按鈕請求授權）"
            !connected -> "Shizuku 已授權，正在連線檔案服務..."
            uid == 0 -> "✅ Shizuku 檔案服務已連線 (Root UID 0)"
            uid == 2000 -> "✅ Shizuku 檔案服務已連線 (Shell UID 2000)"
            else -> "✅ Shizuku 檔案服務已連線 (UID ${uid ?: "?"})"
        }

        return ShizukuStatus(
            isSupportedDevice = supported,
            isInstalled = installed,
            isBinderAlive = binderAlive,
            hasPermission = permGranted,
            isServiceConnected = connected,
            serviceUid = uid,
            summaryText = summary,
        )
    }

    fun requestPermissionAndBind(context: Context): ShizukuActionResult {
        init(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return ShizukuActionResult.UnsupportedSdk
        }
        if (!isShizukuInstalled(context)) {
            return ShizukuActionResult.NotInstalled
        }
        if (!isBinderAlive()) {
            return ShizukuActionResult.ServiceNotRunning
        }
        return try {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                if (isServiceConnected()) {
                    ShizukuActionResult.AlreadyConnected
                } else {
                    bindServiceIfNeeded(context)
                    ShizukuActionResult.BindingStarted
                }
            } else {
                Shizuku.requestPermission(REQUEST_CODE_PERMISSION)
                ShizukuActionResult.PermissionRequested
            }
        } catch (ex: Exception) {
            ShizukuActionResult.Error(ex.message ?: ex.javaClass.simpleName)
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        return runCatching {
            val launch = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return false
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            true
        }.getOrDefault(false)
    }

    fun bindServiceIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        if (!hasShizukuPermission()) return
        if (isServiceConnected()) return

        synchronized(bindLock) {
            if (isServiceConnected() || isBinding) return
            isBinding = true
            val latch = CountDownLatch(1)
            connectLatch = latch
            val args = userServiceArgs ?: Shizuku.UserServiceArgs(
                ComponentName(context.packageName, ShizukuFileUserService::class.java.name),
            )
                .daemon(false)
                .processNameSuffix("file_service")
                .tag("cm2_file_service")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)
                .also { userServiceArgs = it }

            runCatching {
                Shizuku.bindUserService(args, serviceConnection)
            }.onFailure {
                isBinding = false
                latch.countDown()
            }
        }
    }

    fun getOrBindService(context: Context, waitTimeoutMs: Long = 2500L): IShizukuFileService? {
        init(context)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        val existing = fileService
        if (existing != null && runCatching { existing.asBinder().isBinderAlive }.getOrDefault(false)) {
            return existing
        }
        if (!hasShizukuPermission()) return null

        bindServiceIfNeeded(context)
        val isMainThread = Looper.myLooper() == Looper.getMainLooper()
        if (!isMainThread && waitTimeoutMs > 0L) {
            runCatching {
                connectLatch?.await(waitTimeoutMs, TimeUnit.MILLISECONDS)
            }
        }
        return fileService?.takeIf { runCatching { it.asBinder().isBinderAlive }.getOrDefault(false) }
    }

    // ---- Privileged Storage Operations ----

    fun listEntries(context: Context, dirPath: String): List<FileEntry> {
        val svc = getOrBindService(context) ?: return emptyList()
        val raw = svc.listEntriesJson(dirPath)
        val json = JSONObject(raw)
        if (!json.optBoolean("ok", false)) {
            error(json.optString("error", "Shizuku 無法讀取目錄：$dirPath"))
        }
        val arr = json.optJSONArray("entries") ?: return emptyList()
        val out = ArrayList<FileEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            out.add(
                FileEntry(
                    name = obj.getString("name"),
                    path = obj.getString("path"),
                    isDirectory = obj.getBoolean("isDirectory"),
                    sizeBytes = obj.getLong("sizeBytes"),
                    lastModifiedEpochMs = obj.getLong("lastModifiedEpochMs"),
                ),
            )
        }
        return out.sortedWith(LocalFileStoragePort.NATURAL_ENTRY_COMPARATOR)
    }

    fun copyDirectInService(
        context: Context,
        sourcePath: String,
        targetPath: String,
    ): AtomicCopyResult {
        val svc = getOrBindService(context) ?: error("Shizuku 檔案服務未連線")
        val raw = svc.copyFileAtomic(sourcePath, targetPath)
        val json = JSONObject(raw)
        if (!json.optBoolean("ok", false)) {
            error(json.optString("error", "Shizuku 複製失敗"))
        }
        return AtomicCopyResult(
            sourcePath = json.optString("sourcePath", sourcePath),
            targetPath = json.optString("targetPath", targetPath),
            bytesCopied = json.getLong("bytesCopied"),
            sha256 = json.getString("sha256"),
        )
    }

    fun moveInService(context: Context, sourcePath: String, targetPath: String) {
        val svc = getOrBindService(context) ?: error("Shizuku 檔案服務未連線")
        val raw = svc.movePath(sourcePath, targetPath)
        val json = JSONObject(raw)
        if (!json.optBoolean("ok", false)) {
            error(json.optString("error", "Shizuku 移動失敗"))
        }
    }

    fun readViaChunks(context: Context, sourcePath: String, output: OutputStream): Long {
        val svc = getOrBindService(context) ?: error("Shizuku 檔案服務未連線")
        var offset = 0L
        while (true) {
            val chunk = svc.readChunk(sourcePath, offset, CHUNK_SIZE)
                ?: error("Shizuku 讀取檔案失敗：$sourcePath")
            if (chunk.isEmpty()) break
            output.write(chunk)
            offset += chunk.size
        }
        output.flush()
        return offset
    }

    fun writeAtomicViaChunks(
        context: Context,
        input: InputStream,
        expectedSize: Long,
        expectedSha256: String,
        targetPath: String,
    ): AtomicCopyResult {
        val svc = getOrBindService(context) ?: error("Shizuku 檔案服務未連線")
        val safeTarget = PathSanitizer.requireSafePath(targetPath)
        val parent = safeTarget.parentFile?.absolutePath
            ?: error("Missing parent directory for $targetPath")
        check(svc.mkdirs(parent)) { "Shizuku 無法建立目錄：$parent" }

        val tempPath = "${parent.trimEnd('/')}/${safeTarget.name}.cm2tmp.${UUID.randomUUID()}"
        var offset = 0L
        val buffer = ByteArray(CHUNK_SIZE)
        try {
            var first = true
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                val payload = if (read == buffer.size) buffer else buffer.copyOf(read)
                check(svc.writeChunk(tempPath, offset, payload, first)) {
                    "Shizuku 寫入暫存檔失敗：$tempPath"
                }
                first = false
                offset += read
            }
            if (first) {
                // Empty file edge case
                check(svc.writeChunk(tempPath, 0L, ByteArray(0), true)) {
                    "Shizuku 建立空暫存檔失敗：$tempPath"
                }
            }
            val raw = svc.finalizeTargetFromTemp(tempPath, safeTarget.absolutePath, expectedSha256)
            val json = JSONObject(raw)
            if (!json.optBoolean("ok", false)) {
                error(json.optString("error", "Shizuku 寫入驗證失敗"))
            }
            return AtomicCopyResult(
                sourcePath = "",
                targetPath = safeTarget.absolutePath,
                bytesCopied = json.optLong("bytesCopied", expectedSize),
                sha256 = json.getString("sha256"),
            )
        } catch (ex: Exception) {
            runCatching { svc.deleteRecursively(tempPath) }
            throw ex
        }
    }

    fun readText(context: Context, filePath: String): String {
        val svc = getOrBindService(context) ?: error("Shizuku 檔案服務未連線")
        val out = java.io.ByteArrayOutputStream()
        var offset = 0L
        while (true) {
            val chunk = svc.readChunk(filePath, offset, CHUNK_SIZE)
                ?: error("Shizuku 讀取文字檔失敗：$filePath")
            if (chunk.isEmpty()) break
            out.write(chunk)
            offset += chunk.size
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun writeText(context: Context, filePath: String, content: String, append: Boolean) {
        val svc = getOrBindService(context) ?: error("Shizuku 檔案服務未連線")
        val bytes = content.toByteArray(Charsets.UTF_8)
        if (append && svc.isRegularFile(filePath)) {
            val currentSize = svc.fileSize(filePath)
            var pos = 0
            while (pos < bytes.size) {
                val end = minOf(pos + CHUNK_SIZE, bytes.size)
                val slice = bytes.copyOfRange(pos, end)
                check(svc.writeChunk(filePath, currentSize + pos, slice, false)) {
                    "Shizuku 附加寫入失敗：$filePath"
                }
                pos = end
            }
        } else {
            val expectedHash = HashVerifier.sha256(bytes.inputStream())
            writeAtomicViaChunks(
                context = context,
                input = bytes.inputStream(),
                expectedSize = bytes.size.toLong(),
                expectedSha256 = expectedHash,
                targetPath = filePath,
            )
        }
    }
}
