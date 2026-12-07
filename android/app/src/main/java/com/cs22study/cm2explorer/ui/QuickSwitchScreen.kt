package com.cs22study.cm2explorer.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.switcher.AccountFolderStatus
import com.cs22study.cm2explorer.core.switcher.TargetFilesSummary
import com.cs22study.cm2explorer.data.AppSettings
import com.cs22study.cm2explorer.data.StorageStats
import com.cs22study.cm2explorer.shizuku.ShizukuStatus

@Composable
fun QuickSwitchScreen(
    settings: AppSettings,
    hasStoragePermission: Boolean,
    shizukuStatus: ShizukuStatus,
    storageStats: StorageStats,
    accounts: List<AccountFolderStatus>,
    targetSummary: TargetFilesSummary,
    activeAccountName: String?,
    hasLatestSnapshot: Boolean,
    onRequestPermission: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPickSourceParent: () -> Unit,
    onPickTargetDir: () -> Unit,
    onRefresh: () -> Unit,
    onSwitchAccount: (AccountFolderStatus) -> Unit,
    onBackupTargetToAccount: (AccountFolderStatus) -> Unit,
    onRestoreLatestSnapshot: () -> Unit,
    onLaunchGame: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var pendingConfirmAccount by remember { mutableStateOf<AccountFolderStatus?>(null) }
    var showWriteBackDialog by remember { mutableStateOf(false) }

    val filteredAccounts = remember(accounts, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) accounts else accounts.filter { it.folderName.lowercase().contains(q) }
    }

    val activeAccountObj = remember(accounts, activeAccountName) {
        accounts.firstOrNull { it.folderName == activeAccountName }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        val needsShizukuForTarget = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            shizukuStatus.isInstalled &&
            !shizukuStatus.isServiceConnected &&
            (settings.targetFilesDir.isBlank() || settings.targetFilesDir.contains("/Android/data", ignoreCase = true))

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
                ) {
                    OutlinedButton(
                        onClick = onRestoreLatestSnapshot,
                        enabled = hasLatestSnapshot,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(3.dp))
                        Text("還原快照", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    Button(
                        onClick = { showWriteBackDialog = true },
                        enabled = settings.targetFilesDir.isNotBlank() && accounts.isNotEmpty() && targetSummary.existsAll,
                        colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.PrimaryBlue),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.3f),
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("目標回寫母資料", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    Button(
                        onClick = onLaunchGame,
                        colors = ButtonDefaults.buttonColors(containerColor = Cm2Colors.AccentTeal),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("開遊戲", style = MaterialTheme.typography.labelMedium, maxLines = 1)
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
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜尋帳號名稱（共 ${accounts.size} 組）", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onRefresh) {
                Icon(Icons.Filled.Refresh, contentDescription = "重新掃描", tint = Cm2Colors.PrimaryBlue)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (filteredAccounts.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 155.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(filteredAccounts, key = { it.folderPath }) { account ->
                    AccountGridCard(
                        account = account,
                        onClick = {
                            if (settings.confirmBeforeQuickSwitch) {
                                pendingConfirmAccount = account
                            } else {
                                onSwitchAccount(account)
                            }
                        },
                    )
                }
            }
        }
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

@Composable
private fun AccountGridCard(
    account: AccountFolderStatus,
    onClick: () -> Unit,
) {
    val borderColor = when {
        account.isActive -> Cm2Colors.AccentTeal
        !account.isReady -> Cm2Colors.AmberGold
        else -> Color(0xFFDCE3EB)
    }
    val containerColor = when {
        account.isActive -> Cm2Colors.SuccessBg
        !account.isReady -> Cm2Colors.AmberBg
        else -> Color.White
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (account.isActive) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                    tint = if (account.isActive) Cm2Colors.AccentTeal else Cm2Colors.FolderBlue,
                    modifier = Modifier.size(28.dp),
                )
                if (account.isActive) {
                    Surface(color = Cm2Colors.AccentTeal, shape = MaterialTheme.shapes.extraSmall) {
                        Text(
                            text = "使用中",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                } else if (account.isReady) {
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

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = account.folderName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = if (account.isReady) {
                    "就緒 · ${formatBytes(account.totalBytes)}"
                } else {
                    "缺：${account.missingOrEmptyFiles.joinToString(", ")}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (account.isReady) Color.Gray else Cm2Colors.DangerRed,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
