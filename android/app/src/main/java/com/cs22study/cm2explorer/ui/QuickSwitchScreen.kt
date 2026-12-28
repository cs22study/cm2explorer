package com.cs22study.cm2explorer.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.switcher.AccountFolderStatus
import com.cs22study.cm2explorer.core.switcher.TargetFilesSummary
import com.cs22study.cm2explorer.core.time.TaipeiClockHelper
import com.cs22study.cm2explorer.core.time.TaipeiTimeTier
import com.cs22study.cm2explorer.core.ui.ScrollbarCalculator
import com.cs22study.cm2explorer.data.AppSettings
import com.cs22study.cm2explorer.data.StorageStats
import com.cs22study.cm2explorer.shizuku.ShizukuStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun QuickSwitchScreen(
    settings: AppSettings,
    hasStoragePermission: Boolean,
    shizukuStatus: ShizukuStatus,
    storageStats: StorageStats,
    accounts: List<AccountFolderStatus>,
    targetSummary: TargetFilesSummary,
    activeAccountName: String?,
    highlightedAccounts: Set<String>,
    longPressCounts: Map<String, Int>,
    hasLatestSnapshot: Boolean,
    onRequestPermission: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPickSourceParent: () -> Unit,
    onPickTargetDir: () -> Unit,
    onRefresh: () -> Unit,
    onSwitchAccount: (AccountFolderStatus) -> Unit,
    onToggleAccountHighlight: (AccountFolderStatus) -> Unit,
    onBackupTargetToAccount: (AccountFolderStatus) -> Unit,
    onRestoreLatestSnapshot: () -> Unit,
    onLaunchGame: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    fun dismissSearchFocus() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        runCatching {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchDialog by remember { mutableStateOf(false) }
    var pendingConfirmAccount by remember { mutableStateOf<AccountFolderStatus?>(null) }
    var showWriteBackDialog by remember { mutableStateOf(false) }
    var clockSnapshot by remember { mutableStateOf(TaipeiClockHelper.snapshot()) }
    var batteryPercent by remember { mutableIntStateOf(-1) }
    var isCharging by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState()

    DisposableEffect(context) {
        fun updateFromIntent(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            if (level >= 0 && scale > 0) {
                batteryPercent = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
            }
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                updateFromIntent(intent)
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val initial = runCatching { context.registerReceiver(receiver, filter) }.getOrNull()
        updateFromIntent(initial)

        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(Unit) {
        dismissSearchFocus()
        while (true) {
            clockSnapshot = TaipeiClockHelper.snapshot()
            val millisUntilNextSecond = (1000L - (System.currentTimeMillis() % 1000L)).coerceIn(100L, 1000L)
            delay(millisUntilNextSecond)
        }
    }

    LaunchedEffect(gridState.isScrollInProgress) {
        if (gridState.isScrollInProgress) {
            dismissSearchFocus()
        }
    }

    val filteredAccounts = remember(accounts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) accounts else accounts.filter { it.folderName.lowercase().contains(q) }
    }

    val activeAccountObj = remember(accounts, activeAccountName) {
        accounts.firstOrNull { it.folderName == activeAccountName }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { dismissSearchFocus() })
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        val isCompactHeight = maxHeight < 520.dp
        val needsShizukuForTarget = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            shizukuStatus.isInstalled &&
            !shizukuStatus.isServiceConnected &&
            (settings.targetFilesDir.isBlank() || settings.targetFilesDir.contains("/Android/data", ignoreCase = true))

        Column(modifier = Modifier.fillMaxSize()) {
            // (1) Taipei 24-hour Clock Banner (centered) + Battery % (right) pinned at the very top
            TaipeiClockBanner(
                formattedTime = clockSnapshot.formattedTime,
                tier = clockSnapshot.tier,
                batteryPercent = batteryPercent,
                isCharging = isCharging,
            )
            Spacer(modifier = Modifier.height(8.dp))

            val bodyModifier = if (isCompactHeight) {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            }

            Column(modifier = bodyModifier) {
                // Permission or First-Time Setup Onboarding Card
                if (!hasStoragePermission || !settings.firstRunSetupDone || settings.targetFilesDir.isBlank() || needsShizukuForTarget) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Cm2Colors.AmberBg),
                        border = BorderStroke(1.dp, Cm2Colors.AmberGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (needsShizukuForTarget && hasStoragePermission) {
                                    "Android 11+ / HyperOS 需授權 Shizuku 存取 Android/data"
                                } else {
                                    "初次使用快速設定"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Cm2Colors.AmberGold,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!hasStoragePermission) {
                                    Button(
                                        onClick = onRequestPermission,
                                        colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.AmberGold),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("1. 授予儲存權限", maxLines = 1)
                                    }
                                }
                                if (needsShizukuForTarget) {
                                    Button(
                                        onClick = onRequestShizuku,
                                        colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.PrimaryBlue),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("授權 Shizuku", maxLines = 1)
                                    }
                                }
                                if (!settings.firstRunSetupDone) {
                                    OutlinedButton(
                                        onClick = onPickSourceParent,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("選第1分頁母資料夾", maxLines = 1)
                                    }
                                }
                                if (settings.targetFilesDir.isBlank()) {
                                    OutlinedButton(
                                        onClick = onPickTargetDir,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("選目標 files", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Account & Quick Actions Card
                Card(
                    colors = CardDefaults.cardColors(containerColor = Cm2Colors.LightBlueSurface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "目前套用中帳號",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Cm2Colors.PrimaryBlue,
                                )
                                Text(
                                    text = activeAccountName ?: "尚未切換（請點選下方帳號）",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (targetSummary.existsAll) {
                                    Text(
                                        text = "目標遊戲檔更新時間：${formatEpochMs(targetSummary.latestModifiedEpochMs)} (${formatBytes(targetSummary.totalBytes)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.DarkGray,
                                    )
                                }
                            }
                            Surface(
                                color = if (storageStats.usedPercent >= 90) Cm2Colors.DangerBg else Color.White,
                                shape = MaterialTheme.shapes.small,
                            ) {
                                Text(
                                    text = "內部空間 ${storageStats.usedPercent}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (storageStats.usedPercent >= 90) Cm2Colors.DangerRed else Cm2Colors.PrimaryBlue,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedButton(
                                onClick = onRestoreLatestSnapshot,
                                enabled = hasLatestSnapshot,
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("還原快照", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                            }
                            Button(
                                onClick = { showWriteBackDialog = true },
                                enabled = settings.targetFilesDir.isNotBlank() && accounts.isNotEmpty() && targetSummary.existsAll,
                                colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.PrimaryBlue),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Text("目標回寫母資料", fontSize = 11.sp, maxLines = 1, softWrap = false)
                                }
                            }
                            Button(
                                onClick = onLaunchGame,
                                colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.AccentTeal),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(58.dp),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                    Text("開遊戲", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Path summary bar + Search
                Surface(
                    color = Color.White,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "母資料夾：${settings.sourceParentDir}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onPickSourceParent, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text("更換", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val targetLabel = if (settings.targetFilesDir.isBlank()) {
                                "尚未設定（請點右側選擇）"
                            } else {
                                PathSanitizer.extractDisplayName(settings.targetFilesDir) + " (" + settings.targetFilesDir.takeLast(32) + ")"
                            }
                            Text(
                                text = "目標區：$targetLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (settings.targetFilesDir.isBlank()) Cm2Colors.DangerRed else Color.DarkGray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onPickTargetDir, contentPadding = PaddingValues(horizontal = 6.dp)) {
                                Text("指定", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Non-focusable clickable search bar: prevents sticky cursor / trapped soft keyboard on ColorOS & Android 7-9
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(
                            width = if (searchQuery.isNotBlank()) 1.5.dp else 1.dp,
                            color = if (searchQuery.isNotBlank()) Cm2Colors.PrimaryBlue else Color(0xFFB0BEC5),
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clickable { showSearchDialog = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = if (searchQuery.isNotBlank()) Cm2Colors.PrimaryBlue else Color.Gray,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (searchQuery.isBlank()) {
                                    "搜尋帳號名稱（共 ${accounts.size} 組）"
                                } else {
                                    "篩選：$searchQuery（${filteredAccounts.size}/${accounts.size}）"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (searchQuery.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (searchQuery.isNotBlank()) Cm2Colors.PrimaryBlue else Color.Gray,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = {
                                        searchQuery = ""
                                        dismissSearchFocus()
                                    },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "清除搜尋",
                                        tint = Color.Gray,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = {
                            dismissSearchFocus()
                            onRefresh()
                        },
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "重新掃描", tint = Cm2Colors.PrimaryBlue)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                val listAreaModifier = if (isCompactHeight) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (filteredAccounts.isEmpty()) 120.dp else 220.dp, max = 360.dp)
                } else {
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                }

                if (filteredAccounts.isEmpty()) {
                    Box(modifier = listAreaModifier, contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = Color.Gray,
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "找不到帳號子資料夾，請確認母資料夾路徑或儲存權限。",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.Gray,
                            )
                        }
                    }
                } else {
                    val isScrollable by remember {
                        derivedStateOf { gridState.canScrollForward || gridState.canScrollBackward }
                    }
                    Box(modifier = listAreaModifier) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 155.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(end = if (isScrollable) 16.dp else 0.dp, bottom = 6.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(filteredAccounts, key = { it.folderPath }) { account ->
                                AccountGridCard(
                                    account = account,
                                    isHighlighted = account.folderName in highlightedAccounts,
                                    longPressCount = longPressCounts[account.folderName] ?: 0,
                                    onClick = {
                                        dismissSearchFocus()
                                        if (settings.confirmBeforeQuickSwitch) {
                                            pendingConfirmAccount = account
                                        } else {
                                            onSwitchAccount(account)
                                        }
                                    },
                                    onLongClick = {
                                        dismissSearchFocus()
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleAccountHighlight(account)
                                    },
                                )
                            }
                        }
                        if (isScrollable) {
                            VerticalLazyGridScrollbar(
                                gridState = gridState,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .fillMaxHeight()
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSearchDialog) {
        var draftQuery by remember(searchQuery) { mutableStateOf(searchQuery) }
        AlertDialog(
            onDismissRequest = {
                dismissSearchFocus()
                showSearchDialog = false
            },
            title = { Text("搜尋帳號名稱", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftQuery,
                    onValueChange = { draftQuery = it },
                    placeholder = { Text("輸入關鍵字（共 ${accounts.size} 組）") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = if (draftQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { draftQuery = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "清除")
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            searchQuery = draftQuery
                            dismissSearchFocus()
                            showSearchDialog = false
                        },
                        onDone = {
                            searchQuery = draftQuery
                            dismissSearchFocus()
                            showSearchDialog = false
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        searchQuery = draftQuery
                        dismissSearchFocus()
                        showSearchDialog = false
                    },
                ) {
                    Text("確定")
                }
            },
            dismissButton = {
                Row {
                    if (searchQuery.isNotEmpty() || draftQuery.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                draftQuery = ""
                                dismissSearchFocus()
                                showSearchDialog = false
                            },
                        ) {
                            Text("清除全部")
                        }
                    }
                    TextButton(
                        onClick = {
                            dismissSearchFocus()
                            showSearchDialog = false
                        },
                    ) {
                        Text("取消")
                    }
                }
            },
        )
    }

    pendingConfirmAccount?.let { account ->
        AlertDialog(
            onDismissRequest = { pendingConfirmAccount = null },
            title = { Text("確認切換帳號？", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("來源帳號：${account.folderName}")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("將會複製 ${settings.requiredFiles.joinToString("、")} 並覆蓋目標遊戲資料夾。")
                    if (settings.autoSnapshotBeforeOverwrite) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("✓ 已開啟覆蓋前自動快照備份", color = Cm2Colors.SuccessGreen, style = MaterialTheme.typography.bodySmall)
                    }
                    if (!account.isReady) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "警告：缺少或為空檔案 ${account.missingOrEmptyFiles.joinToString(", ")}",
                            color = Cm2Colors.DangerRed,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingConfirmAccount = null
                        onSwitchAccount(account)
                    },
                    enabled = account.isReady && settings.targetFilesDir.isNotBlank(),
                ) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("一鍵複製覆蓋")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmAccount = null }) {
                    Text("取消")
                }
            },
        )
    }

    if (showWriteBackDialog) {
        WriteBackAccountDialog(
            accounts = accounts,
            defaultSelected = activeAccountObj,
            targetSummary = targetSummary,
            requiredFiles = settings.requiredFiles,
            onDismiss = { showWriteBackDialog = false },
            onConfirmWriteBack = { targetAccount ->
                showWriteBackDialog = false
                onBackupTargetToAccount(targetAccount)
            },
        )
    }
}

@Composable
private fun WriteBackAccountDialog(
    accounts: List<AccountFolderStatus>,
    defaultSelected: AccountFolderStatus?,
    targetSummary: TargetFilesSummary,
    requiredFiles: List<String>,
    onDismiss: () -> Unit,
    onConfirmWriteBack: (AccountFolderStatus) -> Unit,
) {
    var selectedAccount by remember(defaultSelected, accounts) {
        mutableStateOf(defaultSelected ?: accounts.firstOrNull())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("目標遊戲檔案回寫母資料夾", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "將目前目標區 ${requiredFiles.joinToString("、")} (${formatBytes(targetSummary.totalBytes)}，${formatEpochMs(targetSummary.latestModifiedEpochMs)}) 回寫覆蓋至指定帳號：",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(accounts, key = { it.folderPath }) { account ->
                    val isSelected = selectedAccount?.folderPath == account.folderPath
                    val targetIsNewer = targetSummary.latestModifiedEpochMs > account.latestModifiedEpochMs
                    Surface(
                        color = if (isSelected) Cm2Colors.LightBlueSurface else Color.White,
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Cm2Colors.PrimaryBlue else Color(0xFFE0E6ED),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedAccount = account },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.Folder,
                                contentDescription = null,
                                tint = if (isSelected) Cm2Colors.PrimaryBlue else Cm2Colors.FolderBlue,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = account.folderName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) Cm2Colors.PrimaryBlue else Color.Black,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (account.latestModifiedEpochMs > 0L) {
                                        "原存檔：${formatEpochMs(account.latestModifiedEpochMs)} · ${formatBytes(account.totalBytes)}"
                                    } else {
                                        "原存檔：尚無檔案"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Gray,
                                )
                            }
                            if (targetIsNewer) {
                                Surface(color = Cm2Colors.SuccessBg, shape = MaterialTheme.shapes.extraSmall) {
                                    Text(
                                        text = "目標較新",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Cm2Colors.SuccessGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedAccount?.let(onConfirmWriteBack) },
                enabled = selectedAccount != null,
            ) {
                Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("確認回寫覆蓋（含快照）")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AccountGridCard(
    account: AccountFolderStatus,
    isHighlighted: Boolean,
    longPressCount: Int,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val highlightRed = Color(0xFFD32F2F)
    val highlightBorder = Color(0xFFC62828)
    val highlightBg = Color(0xFFFFEBEE)
    val highlightText = Color(0xFFB71C1C)

    val borderColor = when {
        isHighlighted -> highlightBorder
        account.isActive -> Cm2Colors.AccentTeal
        !account.isReady -> Cm2Colors.AmberGold
        else -> Color(0xFFDCE3EB)
    }
    val containerColor = when {
        isHighlighted -> highlightBg
        account.isActive -> Cm2Colors.SuccessBg
        !account.isReady -> Cm2Colors.AmberBg
        else -> Color.White
    }
    val folderTint = when {
        isHighlighted -> highlightRed
        account.isActive -> Cm2Colors.AccentTeal
        else -> Cm2Colors.FolderBlue
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = when {
                isHighlighted -> 2.5.dp
                account.isActive -> 2.dp
                else -> 1.dp
            },
            color = borderColor,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.Folder,
                    contentDescription = null,
                    tint = folderTint,
                    modifier = Modifier.size(28.dp),
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isHighlighted) {
                        Surface(color = highlightBorder, shape = MaterialTheme.shapes.extraSmall) {
                            Text(
                                text = "提醒",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                    if (account.isActive) {
                        Surface(color = Cm2Colors.AccentTeal, shape = MaterialTheme.shapes.extraSmall) {
                            Text(
                                text = "使用中",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    } else if (!isHighlighted) {
                        if (account.isReady) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "就緒",
                                tint = Cm2Colors.SuccessGreen,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Warning,
                                contentDescription = "缺檔",
                                tint = Cm2Colors.AmberGold,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = account.folderName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isHighlighted) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = if (isHighlighted) highlightText else Color.Unspecified,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(4.dp))

            val baseSubtitle = if (account.isReady) {
                "就緒 · ${formatBytes(account.totalBytes)}"
            } else {
                "缺：${account.missingOrEmptyFiles.joinToString(", ")}"
            }
            val fullSubtitle = if (longPressCount > 0) {
                "$baseSubtitle · 長按${longPressCount}次"
            } else {
                baseSubtitle
            }
            Text(
                text = fullSubtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (account.isReady) Color.Gray else Cm2Colors.DangerRed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TaipeiClockBanner(
    formattedTime: String,
    tier: TaipeiTimeTier,
    batteryPercent: Int,
    isCharging: Boolean,
) {
    val timeColor = when (tier) {
        TaipeiTimeTier.NORMAL_YELLOW -> Color(0xFFFFEB3B)
        TaipeiTimeTier.WARNING_ORANGE -> Color(0xFFFF9800)
        TaipeiTimeTier.URGENT_RED -> Color(0xFFFF5252)
    }
    val statusHint = when (tier) {
        TaipeiTimeTier.NORMAL_YELLOW -> "24H"
        TaipeiTimeTier.WARNING_ORANGE -> "22時"
        TaipeiTimeTier.URGENT_RED -> "23時"
    }
    val batteryColor = when {
        isCharging -> Color(0xFF69F0AE)
        batteryPercent in 0..19 -> Color(0xFFFF5252)
        batteryPercent in 20..49 -> Color(0xFFFFD54F)
        else -> Color(0xFFFFFFFF)
    }
    val batteryIcon = when {
        isCharging -> Icons.Filled.BatteryChargingFull
        batteryPercent in 0..19 -> Icons.Filled.BatteryAlert
        else -> Icons.Filled.BatteryFull
    }
    val batteryText = if (batteryPercent >= 0) "${batteryPercent}%" else "--%"

    Surface(
        color = Color(0xFF102A43),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, timeColor.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            // Left: compact Taipei clock label + status pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    imageVector = Icons.Filled.AccessTime,
                    contentDescription = null,
                    tint = timeColor,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Surface(
                    color = timeColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text(
                        text = statusHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = timeColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            // Center: slightly larger Taipei 24H time
            Text(
                text = formattedTime,
                color = timeColor,
                fontSize = 27.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.align(Alignment.Center),
            )

            // Right: device battery percentage in matching larger font
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd),
            ) {
                Icon(
                    imageVector = batteryIcon,
                    contentDescription = "電量",
                    tint = batteryColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = batteryText,
                    color = batteryColor,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun VerticalLazyGridScrollbar(
    gridState: LazyGridState,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val minThumbPx = with(density) { 36.dp.toPx() }

    BoxWithConstraints(
        modifier = modifier.width(14.dp),
    ) {
        if (constraints.maxHeight <= 0) return@BoxWithConstraints
        val trackHeightPx = constraints.maxHeight.toFloat()
        val layoutInfo = gridState.layoutInfo
        val totalItems = layoutInfo.totalItemsCount
        val visibleItems = layoutInfo.visibleItemsInfo

        if (totalItems <= 0 || visibleItems.isEmpty()) return@BoxWithConstraints

        val firstItem = visibleItems.first()
        val columnsCount = visibleItems.count { it.row == firstItem.row }.coerceAtLeast(1)
        val totalRows = ((totalItems + columnsCount - 1) / columnsCount).coerceAtLeast(1)
        val avgItemHeight = visibleItems.map { it.size.height }.average().toFloat().coerceAtLeast(1f)
        val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
        val estimatedContentHeight = totalRows * avgItemHeight
        val currentScrollOffsetPx = (firstItem.row * avgItemHeight - firstItem.offset.y).coerceAtLeast(0f)

        val metrics = ScrollbarCalculator.compute(
            trackHeightPx = trackHeightPx,
            minThumbPx = minThumbPx,
            viewportHeightPx = viewportHeight,
            estimatedContentHeightPx = estimatedContentHeight,
            currentScrollOffsetPx = currentScrollOffsetPx,
        )
        if (!metrics.visible) return@BoxWithConstraints

        val thumbHeightPx = metrics.thumbHeightPx
        val maxThumbTravelPx = metrics.maxThumbTravelPx
        val thumbTopPx = metrics.thumbTopPx

        fun scrollToTrackY(yPx: Float) {
            val fraction = ((yPx - thumbHeightPx / 2f) / maxThumbTravelPx).coerceIn(0f, 1f)
            val targetItem = (fraction * (totalItems - 1)).roundToInt().coerceIn(0, totalItems - 1)
            coroutineScope.launch {
                gridState.scrollToItem(targetItem)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(totalItems, trackHeightPx, thumbHeightPx) {
                    detectTapGestures { offset ->
                        scrollToTrackY(offset.y)
                    }
                }
                .pointerInput(totalItems, trackHeightPx, thumbHeightPx) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        scrollToTrackY(change.position.y)
                    }
                },
            contentAlignment = Alignment.TopCenter,
        ) {
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(Color(0x22000000), RoundedCornerShape(3.dp)),
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, thumbTopPx.roundToInt()) }
                    .width(6.dp)
                    .height(with(density) { thumbHeightPx.toDp() })
                    .background(Cm2Colors.PrimaryBlue.copy(alpha = 0.78f), RoundedCornerShape(3.dp)),
            )
        }
    }
}
