package com.cs22study.cm2explorer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.core.content.FileProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cs22study.cm2explorer.core.explorer.ClipboardMode
import com.cs22study.cm2explorer.core.explorer.ClipboardPayload
import com.cs22study.cm2explorer.core.explorer.FileOperationsUseCase
import com.cs22study.cm2explorer.core.explorer.SortField
import com.cs22study.cm2explorer.core.gesture.BuiltInGesture
import com.cs22study.cm2explorer.core.gesture.GestureMatchResult
import com.cs22study.cm2explorer.core.gesture.GestureRecognizer
import com.cs22study.cm2explorer.core.logger.LocalHistoryLogger
import com.cs22study.cm2explorer.core.logger.LogAction
import com.cs22study.cm2explorer.core.logger.LogStatus
import com.cs22study.cm2explorer.core.logger.LongPressStatEntry
import com.cs22study.cm2explorer.core.logger.LongPressStatsManager
import com.cs22study.cm2explorer.core.logger.SwitchLogEntry
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.snapshot.SnapshotManager
import com.cs22study.cm2explorer.core.snapshot.SnapshotRecord
import com.cs22study.cm2explorer.core.snapshot.TrashRecord
import com.cs22study.cm2explorer.core.storage.FileEntry
import com.cs22study.cm2explorer.core.switcher.AccountFolderStatus
import com.cs22study.cm2explorer.core.switcher.OneTapSwitchUseCase
import com.cs22study.cm2explorer.core.switcher.TargetFilesSummary
import com.cs22study.cm2explorer.core.update.VersionComparator
import com.cs22study.cm2explorer.data.AppPreferencesRepository
import com.cs22study.cm2explorer.data.AppUpdateChecker
import com.cs22study.cm2explorer.data.CrashGuard
import com.cs22study.cm2explorer.data.HybridStoragePort
import com.cs22study.cm2explorer.data.PermissionHelper
import com.cs22study.cm2explorer.data.UpdateCheckResult
import com.cs22study.cm2explorer.shizuku.ShizukuActionResult
import com.cs22study.cm2explorer.shizuku.ShizukuManager
import com.cs22study.cm2explorer.ui.AboutAndUpdateDialog
import com.cs22study.cm2explorer.ui.Cm2Colors
import com.cs22study.cm2explorer.ui.Cm2Theme
import com.cs22study.cm2explorer.ui.ExplorerTab
import com.cs22study.cm2explorer.ui.FileExplorerScreen
import com.cs22study.cm2explorer.ui.FolderPickerDialog
import com.cs22study.cm2explorer.ui.GesturePadOverlay
import com.cs22study.cm2explorer.ui.LogsAndBackupScreen
import com.cs22study.cm2explorer.ui.QuickSwitchScreen
import com.cs22study.cm2explorer.ui.SettingsScreen
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashGuard.install(this)
        ShizukuManager.init(this)
        setContent {
            Cm2Theme {
                Cm2ExplorerApp()
            }
        }
    }
}

private enum class PickerPurpose {
    NONE,
    SOURCE_PARENT,
    TARGET_FILES,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Cm2ExplorerApp() {
    val context = LocalContext.current
    val view = LocalView.current
    val clipboardManager = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val ioExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    var lastCrashReport by remember { mutableStateOf(CrashGuard.consumeLastCrashReport(context)) }

    val prefsRepo = remember { AppPreferencesRepository(context) }
    val storage = remember { HybridStoragePort(context) }
    val snapshotManager = remember { SnapshotManager(storage) }

    var settings by remember { mutableStateOf(prefsRepo.loadSettings()) }
    var customGestures by remember { mutableStateOf(prefsRepo.loadCustomGestures()) }
    var diagnostics by remember { mutableStateOf(PermissionHelper.collectDiagnostics(context)) }
    var storageStats by remember { mutableStateOf(PermissionHelper.getInternalStorageStats()) }

    val snapshotRoot = remember(settings.dataRootDir) { File(settings.dataRootDir, "snapshots").absolutePath }
    val trashRoot = remember(settings.dataRootDir) { File(settings.dataRootDir, ".cm2_trash").absolutePath }
    val logDir = remember(settings.dataRootDir) { File(settings.dataRootDir, "logs").absolutePath }

    val logger = remember(logDir) { LocalHistoryLogger(storage, logDir) }
    val longPressStatsManager = remember(logDir) { LongPressStatsManager(storage, logDir) }
    val switchUseCase = remember(logger) { OneTapSwitchUseCase(storage, snapshotManager, logger) }
    val fileOps = remember(logger) { FileOperationsUseCase(storage, snapshotManager, logger) }
    val gestureRecognizer = remember(customGestures) {
        GestureRecognizer(customTemplates = customGestures.map { it.template })
    }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 4 })
    var isCenterDotGestureActive by remember { mutableStateOf(false) }
    var pendingAutoLaunchJob by remember { mutableStateOf<Job?>(null) }
    var accounts by remember { mutableStateOf<List<AccountFolderStatus>>(emptyList()) }
    var targetSummary by remember { mutableStateOf(TargetFilesSummary(false, emptyList(), 0L, 0L)) }
    var activeAccountName by remember { mutableStateOf<String?>(null) }
    var highlightedAccounts by remember { mutableStateOf(prefsRepo.loadHighlightedAccounts()) }
    var longPressStats by remember { mutableStateOf<List<LongPressStatEntry>>(emptyList()) }
    val longPressCounts = remember(longPressStats) {
        longPressStats.associate { it.accountName to it.longPressCount }
    }
    var logs by remember { mutableStateOf<List<SwitchLogEntry>>(emptyList()) }
    var snapshots by remember { mutableStateOf<List<SnapshotRecord>>(emptyList()) }
    var trashEntries by remember { mutableStateOf<List<TrashRecord>>(emptyList()) }
    var markdownText by remember { mutableStateOf("") }
    var showAboutDialog by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var isDownloadingApk by remember { mutableStateOf(false) }
    var downloadProgressPercent by remember { mutableStateOf<Int?>(null) }
    var pendingInstallApk by remember { mutableStateOf<File?>(null) }
    var latestUpdateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    // Classic File Explorer State
    var explorerTabs by remember(settings.sourceParentDir, settings.targetFilesDir) {
        val list = mutableListOf(
            ExplorerTab(
                id = "tab1",
                title = "母資料夾",
                path = settings.sourceParentDir,
            ),
        )
        if (settings.targetFilesDir.isNotBlank()) {
            list.add(
                ExplorerTab(
                    id = "tab2",
                    title = "目標files",
                    path = settings.targetFilesDir,
                ),
            )
        }
        mutableStateOf<List<ExplorerTab>>(list)
    }
    var activeExplorerTabIndex by remember { mutableIntStateOf(0) }
    var explorerEntries by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var clipboard by remember { mutableStateOf<ClipboardPayload?>(null) }
    var sortField by remember { mutableStateOf(SortField.NAME) }
    var sortAscending by remember { mutableStateOf(true) }
    var isGridView by remember { mutableStateOf(true) }
    var showGesturePad by remember { mutableStateOf(false) }
    var showPastePromptBanner by remember { mutableStateOf(false) }
    var pickerPurpose by remember { mutableStateOf(PickerPurpose.NONE) }

    fun showToast(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun reloadAllData() {
        val curSettings = settings
        val curTabPath = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: curSettings.sourceParentDir
        ioExecutor.execute {
            val scanned = runCatching {
                switchUseCase.scanAccountFolders(curSettings.sourceParentDir, curSettings.requiredFiles)
            }.getOrDefault(emptyList())
            val tSummary = runCatching {
                switchUseCase.inspectTargetFiles(curSettings.targetFilesDir, curSettings.requiredFiles)
            }.getOrDefault(TargetFilesSummary(false, curSettings.requiredFiles, 0L, 0L))
            val lastActive = runCatching { logger.findLastActiveAccount() }.getOrNull()
            val recentLogs = runCatching { logger.readRecentLogs(100) }.getOrDefault(emptyList())
            val lpStats = runCatching { longPressStatsManager.loadStats() }.getOrDefault(emptyList())
            val snaps = runCatching { snapshotManager.listSnapshots(snapshotRoot) }.getOrDefault(emptyList())
            val trash = runCatching { snapshotManager.listTrashEntries(trashRoot) }.getOrDefault(emptyList())
            val md = runCatching {
                if (storage.isRegularFile(logger.markdownFilePath)) storage.readText(logger.markdownFilePath) else ""
            }.getOrDefault("")
            val entries = runCatching {
                if (curTabPath.isNotBlank()) fileOps.listAndSort(curTabPath, sortField, sortAscending) else emptyList()
            }.getOrDefault(emptyList())
            val diag = PermissionHelper.collectDiagnostics(context, storage)
            val stats = PermissionHelper.getInternalStorageStats()

            mainHandler.post {
                accounts = scanned
                targetSummary = tSummary
                activeAccountName = lastActive
                logs = recentLogs
                longPressStats = lpStats
                snapshots = snaps
                trashEntries = trash
                markdownText = md
                explorerEntries = entries
                diagnostics = diag
                storageStats = stats
            }
        }
    }

    LaunchedEffect(
        settings.sourceParentDir,
        settings.targetFilesDir,
        activeExplorerTabIndex,
        explorerTabs,
        sortField,
        sortAscending,
    ) {
        reloadAllData()
    }

    LaunchedEffect(pagerState.currentPage) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
        isCenterDotGestureActive = false
        if (pagerState.currentPage == 2) {
            reloadAllData()
        }
    }

    fun switchMainTab(page: Int) {
        scope.launch {
            pagerState.animateScrollToPage(page.coerceIn(0, 3))
        }
    }

    fun runUpdateCheck(manual: Boolean) {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        ioExecutor.execute {
            val res = AppUpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
            val summary = when (res) {
                is UpdateCheckResult.UpdateAvailable -> "發現新版 ${res.latestVersion}"
                is UpdateCheckResult.UpToDate -> "已是最新 (${res.currentVersion})"
                is UpdateCheckResult.NoReleaseYet -> "GitHub 尚無正式 Release"
                is UpdateCheckResult.Error -> "檢查失敗：${res.reason}"
            }
            prefsRepo.saveLastUpdateSummary(summary)
            mainHandler.post {
                isCheckingUpdate = false
                latestUpdateResult = res
                settings = prefsRepo.loadSettings()
                if (res is UpdateCheckResult.UpdateAvailable) {
                    showAboutDialog = true
                } else if (manual) {
                    showToast(summary)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (settings.autoCheckUpdateOnLaunch) {
            runUpdateCheck(manual = false)
        }
    }

    DisposableEffect(Unit) {
        val listener: () -> Unit = {
            ioExecutor.execute {
                val diag = PermissionHelper.collectDiagnostics(context, storage)
                val currentTarget = prefsRepo.loadSettings().targetFilesDir
                val autoTarget = if (currentTarget.isBlank() && diag.shizukuStatus.isServiceConnected) {
                    diag.directTosFilesDir
                } else {
                    null
                }
                if (autoTarget != null) {
                    prefsRepo.saveTargetFilesDir(autoTarget)
                }
                mainHandler.post {
                    diagnostics = diag
                    if (autoTarget != null) {
                        settings = prefsRepo.loadSettings()
                        showToast("Shizuku 已連線並自動偵測目標：$autoTarget")
                    }
                    reloadAllData()
                }
            }
        }
        ShizukuManager.addStatusListener(listener)
        onDispose {
            ShizukuManager.removeStatusListener(listener)
        }
    }

    // Permission & SAF Launchers
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        diagnostics = PermissionHelper.collectDiagnostics(context)
        if (diagnostics.hasStorageAccess) {
            showToast("儲存權限已授予")
            reloadAllData()
        } else {
            showToast("未取得儲存權限，部分資料夾將無法讀取")
        }
    }

    val allFilesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        diagnostics = PermissionHelper.collectDiagnostics(context)
        reloadAllData()
    }

    val safTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri: Uri? = result.data?.data
        if (uri != null) {
            val takeFlags = (result.data?.flags ?: 0) and
                (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val flagsToKeep = if (takeFlags != 0) takeFlags else {
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            }
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, flagsToKeep)
            }
            prefsRepo.saveTargetFilesDir(uri.toString())
            settings = prefsRepo.loadSettings()
            showToast("已授權 SAF 目標資料夾：${PathSanitizer.extractDisplayName(uri.toString())}")
            reloadAllData()
        }
    }

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        val pending = pendingInstallApk
        if (pending != null && pending.exists() && AppUpdateChecker.canInstallPackages(context)) {
            pendingInstallApk = null
            runCatching {
                context.startActivity(AppUpdateChecker.buildInstallApkIntent(context, pending))
            }.onFailure { ex ->
                showToast("啟動安裝程式失敗：${ex.message ?: ex.javaClass.simpleName}")
            }
        }
    }

    fun launchApkInstaller(apkFile: File) {
        if (!AppUpdateChecker.canInstallPackages(context)) {
            pendingInstallApk = apkFile
            showToast("請先允許 cm2explorer「安裝未知應用程式」，授權後將自動安裝")
            runCatching {
                unknownSourcesLauncher.launch(AppUpdateChecker.buildUnknownSourcesIntent(context))
            }.onFailure { ex ->
                showToast("無法開啟安裝權限設定：${ex.message ?: ex.javaClass.simpleName}")
            }
            return
        }
        runCatching {
            context.startActivity(AppUpdateChecker.buildInstallApkIntent(context, apkFile))
        }.onFailure { ex ->
            showToast("啟動安裝程式失敗：${ex.message ?: ex.javaClass.simpleName}")
        }
    }

    fun installSelectedApk(entry: FileEntry) {
        selectedPaths = emptySet()
        val isDirectLocal = !PathSanitizer.isSafContentUri(entry.path) &&
            !storage.isRestrictedScopedPath(entry.path)
        if (isDirectLocal) {
            val directFile = File(entry.path)
            if (directFile.exists() && directFile.isFile) {
                val canProvideDirectly = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    runCatching {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", directFile)
                    }.isSuccess
                } else {
                    true
                }
                if (canProvideDirectly) {
                    launchApkInstaller(directFile)
                    return
                }
            }
        }

        showToast("正在準備安裝 ${entry.name}...")
        ioExecutor.execute {
            val stagedResult = runCatching {
                val baseCache = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                    context.externalCacheDir ?: context.cacheDir
                } else {
                    context.cacheDir
                }
                val updatesDir = File(baseCache, "updates").apply { mkdirs() }
                val stagedFile = File(updatesDir, "selected_install.apk")
                if (stagedFile.exists()) stagedFile.delete()
                storage.copyAtomic(entry.path, stagedFile.absolutePath)
                stagedFile
            }
            mainHandler.post {
                stagedResult.onSuccess { stagedFile ->
                    launchApkInstaller(stagedFile)
                }.onFailure { ex ->
                    showToast("準備 APK 安裝失敗：${ex.message ?: ex.javaClass.simpleName}")
                }
            }
        }
    }

    fun downloadAndInstallApk(apkUrl: String) {
        if (isDownloadingApk) return
        isDownloadingApk = true
        downloadProgressPercent = 0
        ioExecutor.execute {
            val result = AppUpdateChecker.downloadApk(context, apkUrl) { pct ->
                mainHandler.post { downloadProgressPercent = pct }
            }
            mainHandler.post {
                isDownloadingApk = false
                downloadProgressPercent = null
                result.onSuccess { apkFile ->
                    launchApkInstaller(apkFile)
                }.onFailure { ex ->
                    showToast("下載失敗：${ex.message ?: ex.javaClass.simpleName}")
                }
            }
        }
    }

    fun requestStoragePermission() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val intent = PermissionHelper.buildManageAllFilesIntent(context)
                if (intent != null) allFilesLauncher.launch(intent)
            } else {
                legacyPermLauncher.launch(PermissionHelper.LEGACY_PERMISSIONS)
            }
        }.onFailure { ex ->
            showToast("開啟權限設定失敗：${ex.message ?: ex.javaClass.simpleName}")
        }
    }

    fun launchSafTreePicker() {
        runCatching {
            safTreeLauncher.launch(PermissionHelper.buildSafTreeIntent())
        }.onFailure { ex ->
            showToast("系統不支援 SAF 資料夾授權：${ex.message ?: ex.javaClass.simpleName}")
        }
    }

    fun openShizukuApp() {
        if (!ShizukuManager.openShizukuApp(context)) {
            showToast("找不到 Shizuku APP，請先安裝 Shizuku")
        }
    }

    fun requestShizukuPermission() {
        when (val res = ShizukuManager.requestPermissionAndBind(context)) {
            ShizukuActionResult.PermissionRequested -> {
                showToast("已發送 Shizuku 授權請求，請在彈窗點選「永遠允許」")
            }
            ShizukuActionResult.AlreadyConnected -> {
                showToast("Shizuku 檔案服務已連線")
                reloadAllData()
            }
            ShizukuActionResult.BindingStarted -> {
                showToast("Shizuku 已授權，正在連線服務...")
                reloadAllData()
            }
            ShizukuActionResult.NotInstalled -> {
                showToast("尚未安裝 Shizuku，請先安裝 Shizuku APP")
            }
            ShizukuActionResult.ServiceNotRunning -> {
                showToast("Shizuku 服務尚未啟動，請先開啟 Shizuku 並以無線偵錯啟動")
                openShizukuApp()
            }
            ShizukuActionResult.UnsupportedSdk -> {
                showToast("此 Android 版本無需 Shizuku")
            }
            is ShizukuActionResult.Error -> {
                showToast("Shizuku 授權失敗：${res.message}")
            }
        }
    }

    fun navigateExplorerTab(newLocation: String, tabIdx: Int = activeExplorerTabIndex) {
        val updated = explorerTabs.toMutableList()
        val current = updated.getOrNull(tabIdx) ?: return
        val label = PathSanitizer.extractDisplayName(newLocation).take(12)
        updated[tabIdx] = current.copy(path = newLocation, title = label)
        explorerTabs = updated
        selectedPaths = emptySet()
    }

    fun handleGestureMatched(match: GestureMatchResult) {
        when (match) {
            is GestureMatchResult.BuiltIn -> {
                showGesturePad = false
                when (match.gesture) {
                    BuiltInGesture.HORIZONTAL_LINE -> {
                        switchMainTab(1)
                        activeExplorerTabIndex = 0
                        navigateExplorerTab(settings.sourceParentDir, 0)
                        showPastePromptBanner = false
                        showToast("手勢「一」➔ 已跳轉至帳號母資料夾")
                    }
                    BuiltInGesture.CIRCLE -> {
                        if (settings.targetFilesDir.isBlank()) {
                            showToast("尚未設定目標 files 資料夾，請先至設定頁指定")
                            return
                        }
                        switchMainTab(1)
                        val targetTabIndex = explorerTabs.indexOfFirst { it.id == "tab2" }.let {
                            if (it >= 0) it else {
                                explorerTabs = explorerTabs + ExplorerTab("tab2", "目標files", settings.targetFilesDir)
                                explorerTabs.lastIndex
                            }
                        }
                        activeExplorerTabIndex = targetTabIndex
                        navigateExplorerTab(settings.targetFilesDir, targetTabIndex)
                        if (clipboard != null && settings.gestureOAutoPastePrompt) {
                            showPastePromptBanner = true
                        }
                        showToast("手勢「O」➔ 已進入目標遊戲 files 資料夾")
                    }
                }
            }
            is GestureMatchResult.Custom -> {
                showGesturePad = false
                val binding = customGestures.firstOrNull { it.template.id == match.template.id }
                if (binding != null) {
                    switchMainTab(1)
                    navigateExplorerTab(binding.targetPath)
                    showToast("手勢「${binding.template.label}」➔ 已跳轉")
                }
            }
            GestureMatchResult.Unrecognized -> Unit
        }
    }

    lastCrashReport?.let { crashText ->
        Surface(modifier = Modifier.fillMaxSize(), color = Cm2Colors.PageBg) {
            AlertDialog(
                onDismissRequest = { lastCrashReport = null },
                title = { Text("偵測到上次異常閃退紀錄", fontWeight = FontWeight.Bold) },
                text = {
                    Column(
                        modifier = Modifier
                            .height(260.dp)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = crashText,
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(crashText))
                            lastCrashReport = null
                        },
                    ) { Text("複製錯誤報告") }
                },
                dismissButton = {
                    TextButton(onClick = { lastCrashReport = null }) { Text("關閉") }
                },
            )
        }
        return
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Cm2Colors.PrimaryBlue,
                    titleContentColor = Color.White,
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text("cm2explorer", fontWeight = FontWeight.Bold)
                            Text(
                                text = "一鍵複製貼上 · 無廣告 v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFE3F2FD),
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        color = Color(0x33FFFFFF),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text(
                            text = when {
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                                    diagnostics.hasStorageAccess &&
                                    diagnostics.shizukuStatus.isServiceConnected -> "Shizuku就緒"
                                diagnostics.hasStorageAccess -> "權限正常"
                                else -> "需授權"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    IconButton(onClick = { showAboutDialog = true }) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = "關於與檢查更新",
                            tint = Color.White,
                        )
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = pagerState.currentPage == 0,
                    onClick = { switchMainTab(0) },
                    icon = { Icon(Icons.Filled.Bolt, contentDescription = null) },
                    label = { Text("一鍵切換") },
                )
                NavigationBarItem(
                    selected = pagerState.currentPage == 1,
                    onClick = { switchMainTab(1) },
                    icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                    label = { Text("檔案管理") },
                )
                NavigationBarItem(
                    selected = pagerState.currentPage == 2,
                    onClick = {
                        switchMainTab(2)
                        reloadAllData()
                    },
                    icon = { Icon(Icons.Filled.History, contentDescription = null) },
                    label = { Text("紀錄備份") },
                )
                NavigationBarItem(
                    selected = pagerState.currentPage == 3,
                    onClick = { switchMainTab(3) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("設定") },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = !isCenterDotGestureActive,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                when (page) {
                    0 -> QuickSwitchScreen(
                        settings = settings,
                        hasStoragePermission = diagnostics.hasStorageAccess,
                        shizukuStatus = diagnostics.shizukuStatus,
                        storageStats = storageStats,
                        accounts = accounts,
                        targetSummary = targetSummary,
                        activeAccountName = activeAccountName,
                        highlightedAccounts = highlightedAccounts,
                        longPressCounts = longPressCounts,
                        hasLatestSnapshot = snapshots.isNotEmpty(),
                        onRequestPermission = { requestStoragePermission() },
                        onRequestShizuku = { requestShizukuPermission() },
                        onPickSourceParent = { pickerPurpose = PickerPurpose.SOURCE_PARENT },
                        onPickTargetDir = { pickerPurpose = PickerPurpose.TARGET_FILES },
                        onRefresh = { reloadAllData() },
                        onToggleAccountHighlight = { account ->
                            val isNowHighlighted = account.folderName !in highlightedAccounts
                            val nextSet = if (isNowHighlighted) {
                                highlightedAccounts + account.folderName
                            } else {
                                highlightedAccounts - account.folderName
                            }
                            highlightedAccounts = nextSet
                            prefsRepo.saveHighlightedAccounts(nextSet)
                            ioExecutor.execute {
                                val updated = runCatching {
                                    longPressStatsManager.recordToggle(account.folderName, isNowHighlighted)
                                }
                                mainHandler.post {
                                    updated.onSuccess { statsList ->
                                        longPressStats = statsList
                                        val count = statsList.firstOrNull { it.accountName == account.folderName }?.longPressCount ?: 1
                                        val label = if (isNowHighlighted) "已標記紅色提醒" else "已恢復原色"
                                        showToast("「${account.folderName}」$label（長按累計 $count 次）")
                                    }.onFailure { ex ->
                                        showToast("統計寫入失敗：${ex.message ?: ex.javaClass.simpleName}")
                                    }
                                }
                            }
                        },
                        onSwitchAccount = { account ->
                            pendingAutoLaunchJob?.cancel()
                            ioExecutor.execute {
                                val attempt = runCatching {
                                    switchUseCase.switchAccount(
                                        accountFolderPath = account.folderPath,
                                        targetFilesDir = settings.targetFilesDir,
                                        snapshotRoot = snapshotRoot,
                                        requiredFiles = settings.requiredFiles,
                                        createSnapshot = settings.autoSnapshotBeforeOverwrite,
                                    )
                                }
                                mainHandler.post {
                                    attempt.onSuccess { res ->
                                        if (res.success) {
                                            // Immediately reflect the active green badge & header before async disk reload
                                            activeAccountName = res.accountName
                                            accounts = accounts.map {
                                                it.copy(isActive = it.folderName == res.accountName)
                                            }
                                            reloadAllData()
                                            if (settings.autoLaunchGameAfterSwitch) {
                                                showToast("已切換至「${res.accountName}」(${res.durationMs}ms)，1秒後自動開啟神魔之塔...")
                                                pendingAutoLaunchJob = scope.launch {
                                                    delay(1200L)
                                                    if (!PermissionHelper.launchTowerOfSaviors(context)) {
                                                        showToast("未偵測到神魔之塔 APP，請手動開啟")
                                                    }
                                                }
                                            } else {
                                                showToast("已切換至「${res.accountName}」(${res.durationMs}ms)")
                                            }
                                        } else {
                                            reloadAllData()
                                            val rb = if (res.rolledBack) "（已自動回滾原檔案）" else ""
                                            showToast("切換失敗$rb：${res.errorMessage ?: "未知錯誤"}")
                                        }
                                    }.onFailure { ex ->
                                        reloadAllData()
                                        showToast("切換異常：${ex.message ?: ex.javaClass.simpleName}")
                                    }
                                }
                            }
                        },
                    onBackupTargetToAccount = { account ->
                        ioExecutor.execute {
                            val attempt = runCatching {
                                switchUseCase.backupCurrentToAccount(
                                    accountFolderPath = account.folderPath,
                                    targetFilesDir = settings.targetFilesDir,
                                    snapshotRoot = snapshotRoot,
                                    requiredFiles = settings.requiredFiles,
                                )
                            }
                            mainHandler.post {
                                reloadAllData()
                                attempt.onSuccess { res ->
                                    if (res.success) {
                                        showToast("已將目標區檔案回寫覆蓋至「${res.accountName}」")
                                    } else {
                                        showToast("回寫失敗：${res.errorMessage}")
                                    }
                                }.onFailure { ex ->
                                    showToast("回寫異常：${ex.message ?: ex.javaClass.simpleName}")
                                }
                            }
                        }
                    },
                    onRestoreLatestSnapshot = {
                        ioExecutor.execute {
                            val restored = runCatching {
                                val rec = snapshotManager.restoreLatestSnapshot(snapshotRoot)
                                if (rec != null) {
                                    runCatching {
                                        logger.append(
                                            SwitchLogEntry(
                                                timestamp = logger.newTimestamp(),
                                                action = LogAction.RESTORE_SNAPSHOT,
                                                accountName = rec.accountLabel,
                                                sourceDir = rec.snapshotDir,
                                                targetDir = rec.targetDir,
                                                files = rec.backedUpFiles,
                                                sha256Summary = "restored",
                                                snapshotPath = rec.snapshotDir,
                                                status = LogStatus.SUCCESS,
                                                durationMs = 0L,
                                            ),
                                        )
                                    }
                                }
                                rec
                            }
                            mainHandler.post {
                                restored.onSuccess { rec ->
                                    if (rec != null) {
                                        showToast("已還原快照：${rec.accountLabel}")
                                        reloadAllData()
                                    } else {
                                        showToast("沒有可還原的快照")
                                    }
                                }.onFailure { ex ->
                                    showToast("還原失敗：${ex.message ?: ex.javaClass.simpleName}")
                                }
                            }
                        }
                    },
                    onLaunchGame = {
                        if (!PermissionHelper.launchTowerOfSaviors(context)) {
                            showToast("找不到已安裝的神魔之塔套件 (com.madhead.tos.* / com.medhead.tos.*)")
                        }
                    },
                )

                1 -> FileExplorerScreen(
                    tabs = explorerTabs,
                    activeTabIndex = activeExplorerTabIndex,
                    entries = explorerEntries,
                    selectedPaths = selectedPaths,
                    clipboard = clipboard,
                    sortField = sortField,
                    sortAscending = sortAscending,
                    isGridView = isGridView,
                    showPastePromptBanner = showPastePromptBanner,
                    recognizer = gestureRecognizer,
                    onSelectTab = { idx ->
                        activeExplorerTabIndex = idx
                        selectedPaths = emptySet()
                    },
                    onAddTab = {
                        val newIdx = explorerTabs.size
                        val defaultPath = Environment.getExternalStorageDirectory()?.absolutePath ?: settings.sourceParentDir
                        explorerTabs = explorerTabs + ExplorerTab("tab_${System.currentTimeMillis()}", "本機", defaultPath)
                        activeExplorerTabIndex = newIdx
                    },
                    onCloseTab = { idx ->
                        if (explorerTabs.size > 1) {
                            val updated = explorerTabs.toMutableList().apply { removeAt(idx) }
                            explorerTabs = updated
                            activeExplorerTabIndex = activeExplorerTabIndex.coerceAtMost(updated.lastIndex)
                        }
                    },
                    onNavigateTo = { path -> navigateExplorerTab(path) },
                    onGoUp = {
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        if (!PathSanitizer.isSafContentUri(cur)) {
                            val parent = File(cur).parentFile ?: return@FileExplorerScreen
                            ioExecutor.execute {
                                val canEnter = runCatching { storage.isDirectory(parent.absolutePath) }.getOrDefault(false)
                                if (canEnter) {
                                    mainHandler.post { navigateExplorerTab(parent.absolutePath) }
                                }
                            }
                        }
                    },
                    onGoHome = { navigateExplorerTab(settings.sourceParentDir) },
                    onRefresh = { reloadAllData() },
                    onToggleGridView = { isGridView = !isGridView },
                    onChangeSort = { field, asc ->
                        sortField = field
                        sortAscending = asc
                    },
                    onToggleSelect = { path ->
                        selectedPaths = if (path in selectedPaths) selectedPaths - path else selectedPaths + path
                    },
                    onSelectAll = { selectedPaths = explorerEntries.map { it.path }.toSet() },
                    onClearSelection = { selectedPaths = emptySet() },
                    onCopySelected = {
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        val chosen = explorerEntries.filter { it.path in selectedPaths }
                        if (chosen.isNotEmpty()) {
                            clipboard = ClipboardPayload(ClipboardMode.COPY, cur, chosen)
                            selectedPaths = emptySet()
                            showToast("已複製 ${chosen.size} 個項目（畫「O」可快速跳至目標資料夾）")
                        }
                    },
                    onCutSelected = {
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        val chosen = explorerEntries.filter { it.path in selectedPaths }
                        if (chosen.isNotEmpty()) {
                            clipboard = ClipboardPayload(ClipboardMode.CUT, cur, chosen)
                            selectedPaths = emptySet()
                            showToast("已剪下 ${chosen.size} 個項目")
                        }
                    },
                    onSoftDeleteSelected = {
                        val chosen = explorerEntries.filter { it.path in selectedPaths }
                        ioExecutor.execute {
                            var okCount = 0
                            var errMsg: String? = null
                            for (item in chosen) {
                                runCatching {
                                    snapshotManager.softDelete(item.path, trashRoot)
                                }.onSuccess { okCount++ }.onFailure { errMsg = it.message }
                            }
                            mainHandler.post {
                                selectedPaths = emptySet()
                                reloadAllData()
                                if (errMsg != null) {
                                    showToast("部分刪除失敗：$errMsg")
                                } else {
                                    showToast("已將 $okCount 個項目移至軟刪除回收筒")
                                }
                            }
                        }
                    },
                    onDirectDeleteSelected = {
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        val chosen = explorerEntries.filter { it.path in selectedPaths }
                        ioExecutor.execute {
                            var okCount = 0
                            var errMsg: String? = null
                            for (item in chosen) {
                                runCatching {
                                    fileOps.directDeleteEntry(cur, item)
                                }.onSuccess { okCount++ }.onFailure { errMsg = it.message }
                            }
                            mainHandler.post {
                                selectedPaths = emptySet()
                                reloadAllData()
                                if (errMsg != null) {
                                    showToast("部分直接刪除失敗：$errMsg")
                                } else {
                                    showToast("已永久直接刪除 $okCount 個項目並釋放空間")
                                }
                            }
                        }
                    },
                    onInstallApk = { apkEntry -> installSelectedApk(apkEntry) },
                    onRenameEntry = { entry, newName ->
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        ioExecutor.execute {
                            val res = runCatching { fileOps.renameEntry(cur, entry, newName) }
                            mainHandler.post {
                                selectedPaths = emptySet()
                                reloadAllData()
                                res.onSuccess { showToast("已重新命名為 $newName") }
                                    .onFailure { showToast("改名失敗：${it.message}") }
                            }
                        }
                    },
                    onCreateFolder = { folderName ->
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        ioExecutor.execute {
                            val res = runCatching { fileOps.createFolder(cur, folderName) }
                            mainHandler.post {
                                reloadAllData()
                                res.onSuccess { showToast("已建立資料夾：$folderName") }
                                    .onFailure { showToast("建立失敗：${it.message}") }
                            }
                        }
                    },
                    onPasteHere = { overwrite ->
                        val payload = clipboard ?: return@FileExplorerScreen
                        val cur = explorerTabs.getOrNull(activeExplorerTabIndex)?.path ?: return@FileExplorerScreen
                        ioExecutor.execute {
                            val attempt = runCatching {
                                fileOps.pasteClipboard(
                                    payload = payload,
                                    targetDir = cur,
                                    overwrite = overwrite,
                                    snapshotRoot = snapshotRoot,
                                    createSnapshot = settings.autoSnapshotBeforeOverwrite,
                                )
                            }
                            mainHandler.post {
                                attempt.onSuccess { res ->
                                    if (res.success) {
                                        if (payload.mode == ClipboardMode.CUT) clipboard = null
                                        showPastePromptBanner = false
                                        showToast("貼上完成：成功 ${res.pastedCount}，略過 ${res.skippedCount}")
                                    } else {
                                        showToast("貼上失敗：${res.errorMessage}")
                                    }
                                }.onFailure { ex ->
                                    showToast("貼上異常：${ex.message ?: ex.javaClass.simpleName}")
                                }
                                reloadAllData()
                            }
                        }
                    },
                    onClearClipboard = {
                        clipboard = null
                        showPastePromptBanner = false
                    },
                    onDismissPastePrompt = { showPastePromptBanner = false },
                    onOpenGesturePad = { showGesturePad = true },
                    onGestureMatched = { handleGestureMatched(it) },
                    onGestureUnrecognized = { showToast("未辨識出有效手勢，可從中間圓點畫「一」或「O」") },
                    onCenterDotGestureActiveChanged = { active -> isCenterDotGestureActive = active },
                )

                2 -> LogsAndBackupScreen(
                    logs = logs,
                    snapshots = snapshots,
                    trashEntries = trashEntries,
                    longPressStats = longPressStats,
                    csvPath = logger.csvFilePath,
                    markdownPath = logger.markdownFilePath,
                    longPressCsvPath = longPressStatsManager.csvFilePath,
                    longPressHtmlPath = longPressStatsManager.htmlFilePath,
                    markdownPreviewText = markdownText,
                    onRestoreSnapshot = { snap ->
                        ioExecutor.execute {
                            val res = runCatching { snapshotManager.restoreSnapshot(snap.snapshotId, snapshotRoot) }
                            mainHandler.post {
                                reloadAllData()
                                res.onSuccess { showToast("已還原快照：${snap.accountLabel}") }
                                    .onFailure { showToast("還原失敗：${it.message}") }
                            }
                        }
                    },
                    onRestoreTrash = { trash ->
                        ioExecutor.execute {
                            val res = runCatching { snapshotManager.restoreFromTrash(trash.trashId, trashRoot) }
                            mainHandler.post {
                                reloadAllData()
                                res.onSuccess { showToast("已還原：${trash.itemName}") }
                                    .onFailure { showToast("還原失敗：${it.message}") }
                            }
                        }
                    },
                    onPurgeTrash = { trash ->
                        ioExecutor.execute {
                            runCatching { storage.deleteRecursively(trash.trashItemDir) }
                            mainHandler.post {
                                reloadAllData()
                                showToast("已永久移除：${trash.itemName}")
                            }
                        }
                    },
                    onShareLogText = { title, content ->
                        runCatching {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, title)
                                putExtra(Intent.EXTRA_TEXT, content)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "分享紀錄檔"))
                        }.onFailure { ex ->
                            showToast("無法開啟分享視窗：${ex.message ?: ex.javaClass.simpleName}")
                        }
                    },
                    onOpenLongPressHtml = {
                        runCatching {
                            val htmlFile = File(longPressStatsManager.htmlFilePath)
                            if (!htmlFile.exists()) {
                                showToast("尚未產生長按統計 HTML 檔")
                                return@runCatching
                            }
                            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", htmlFile)
                            } else {
                                Uri.fromFile(htmlFile)
                            }
                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "text/html")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(viewIntent, "開啟長按統計報表"))
                        }.onFailure { ex ->
                            showToast("無法開啟報表：${ex.message ?: ex.javaClass.simpleName}")
                        }
                    },
                    onShareLongPressReport = {
                        runCatching {
                            val htmlFile = File(longPressStatsManager.htmlFilePath)
                            if (htmlFile.exists() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", htmlFile)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/html"
                                    putExtra(Intent.EXTRA_SUBJECT, "cm2_long_press_stats.html")
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "分享長按統計報表"))
                            } else {
                                val summary = longPressStats.joinToString("\n") {
                                    "${it.accountName}：${it.longPressCount} 次（${if (it.isHighlighted) "紅色提醒中" else "原色"}，最後：${it.lastLongPressedAt}）"
                                }
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "cm2explorer 長按統計")
                                    putExtra(Intent.EXTRA_TEXT, summary)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "分享長按統計"))
                            }
                        }.onFailure { ex ->
                            showToast("無法分享報表：${ex.message ?: ex.javaClass.simpleName}")
                        }
                    },
                    onRefresh = { reloadAllData() },
                )

                3 -> SettingsScreen(
                    settings = settings,
                    diagnostics = diagnostics,
                    customGestures = customGestures,
                    onPickSourceParent = { pickerPurpose = PickerPurpose.SOURCE_PARENT },
                    onPickTargetDirect = { pickerPurpose = PickerPurpose.TARGET_FILES },
                    onPickTargetSaf = { launchSafTreePicker() },
                    onAutoDetectTarget = {
                        ioExecutor.execute {
                            val detected = PermissionHelper.detectDirectTosFilesDir(context, storage)
                            mainHandler.post {
                                if (detected != null) {
                                    prefsRepo.saveTargetFilesDir(detected)
                                    settings = prefsRepo.loadSettings()
                                    showToast("已自動偵測到：$detected")
                                    reloadAllData()
                                } else {
                                    val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !diagnostics.shizukuStatus.isServiceConnected) {
                                        "未能讀取 Android/data，請先點「向 Shizuku 請求授權 / 連線」後再試"
                                    } else {
                                        "未偵測到神魔之塔 files 資料夾，請點「本機瀏覽」手動指定"
                                    }
                                    showToast(hint)
                                }
                            }
                        }
                    },
                    onSaveRequiredFiles = { list ->
                        prefsRepo.saveRequiredFiles(list)
                        settings = prefsRepo.loadSettings()
                        showToast("已更新目標檔名：${list.joinToString(", ")}")
                    },
                    onUpdateFlags = { autoSnap, confirmSw, autoLaunch, gesturePaste ->
                        prefsRepo.updateFlags(autoSnap, confirmSw, autoLaunch, gesturePaste)
                        settings = prefsRepo.loadSettings()
                    },
                    onTestBuiltInGestures = { showGesturePad = true },
                    onDeleteCustomGesture = { id ->
                        val next = customGestures.filterNot { it.template.id == id }
                        prefsRepo.saveCustomGestures(next)
                        customGestures = next
                    },
                    onRequestPermission = { requestStoragePermission() },
                    onRequestShizuku = { requestShizukuPermission() },
                    onOpenShizukuApp = { openShizukuApp() },
                    onOpenAboutAndUpdate = { showAboutDialog = true },
                    onToggleAutoCheckUpdate = { enabled ->
                        prefsRepo.updateFlags(autoCheckUpdate = enabled)
                        settings = prefsRepo.loadSettings()
                    },
                )
                }
            }
        }
    }

    // Built-in Visual Folder Picker Dialog
    if (pickerPurpose != PickerPurpose.NONE) {
        val initial = if (pickerPurpose == PickerPurpose.SOURCE_PARENT) {
            settings.sourceParentDir
        } else {
            settings.targetFilesDir
        }
        FolderPickerDialog(
            title = if (pickerPurpose == PickerPurpose.SOURCE_PARENT) {
                "選擇第 1 分頁母資料夾（帳號分類區）"
            } else {
                "選擇目標遊戲 files 資料夾"
            },
            initialPath = initial,
            storage = storage,
            hasStoragePermission = diagnostics.hasStorageAccess,
            shizukuStatus = diagnostics.shizukuStatus,
            onRequestPermission = { requestStoragePermission() },
            onRequestShizuku = { requestShizukuPermission() },
            onOpenShizukuApp = { openShizukuApp() },
            onDismiss = { pickerPurpose = PickerPurpose.NONE },
            onSelectFolder = { chosenPath ->
                if (pickerPurpose == PickerPurpose.SOURCE_PARENT) {
                    prefsRepo.saveSourceParentDir(chosenPath, markFirstRunDone = true)
                    settings = prefsRepo.loadSettings()
                    showToast("已設定第 1 分頁母資料夾：${PathSanitizer.extractDisplayName(chosenPath)}")
                } else {
                    prefsRepo.saveTargetFilesDir(chosenPath)
                    settings = prefsRepo.loadSettings()
                    showToast("已設定目標資料夾：${PathSanitizer.extractDisplayName(chosenPath)}")
                }
                pickerPurpose = PickerPurpose.NONE
                reloadAllData()
            },
        )
    }

    if (showGesturePad) {
        GesturePadOverlay(
            recognizer = gestureRecognizer,
            onDismiss = { showGesturePad = false },
            onGestureMatched = { handleGestureMatched(it) },
        )
    }

    if (showAboutDialog) {
        AboutAndUpdateDialog(
            autoCheckUpdate = settings.autoCheckUpdateOnLaunch,
            lastCheckSummary = settings.lastUpdateCheckSummary,
            isChecking = isCheckingUpdate,
            isDownloadingApk = isDownloadingApk,
            downloadProgressPercent = downloadProgressPercent,
            latestResult = latestUpdateResult,
            onToggleAutoCheck = { enabled ->
                prefsRepo.updateFlags(autoCheckUpdate = enabled)
                settings = prefsRepo.loadSettings()
            },
            onManualCheckUpdate = { runUpdateCheck(manual = true) },
            onDownloadAndInstallApk = { apkUrl -> downloadAndInstallApk(apkUrl) },
            onOpenUrl = { rawUrl ->
                if (!VersionComparator.isTrustedUpdateUrl(rawUrl)) {
                    showToast("已阻擋非信任的外部網址")
                } else {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rawUrl)))
                    }.onFailure { ex ->
                        showToast("無法開啟瀏覽器：${ex.message ?: ex.javaClass.simpleName}")
                    }
                }
            },
            onDismiss = { showAboutDialog = false },
        )
    }
}
