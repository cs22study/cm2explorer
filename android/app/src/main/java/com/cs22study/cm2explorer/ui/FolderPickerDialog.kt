package com.cs22study.cm2explorer.ui

import android.os.Build
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.cs22study.cm2explorer.core.storage.FileEntry
import com.cs22study.cm2explorer.core.storage.StoragePort
import com.cs22study.cm2explorer.shizuku.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Crash-safe built-in directory picker supporting Direct File, Shizuku (Android 11-15+ Android/data),
 * and manual path input with distinct visual selection highlighting.
 */
@Composable
fun FolderPickerDialog(
    title: String,
    initialPath: String,
    storage: StoragePort,
    hasStoragePermission: Boolean,
    shizukuStatus: ShizukuStatus,
    onRequestPermission: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onDismiss: () -> Unit,
    onSelectFolder: (String) -> Unit,
) {
    val rootDefault = remember {
        runCatching { Environment.getExternalStorageDirectory()?.absolutePath }.getOrNull()
            ?: "/storage/emulated/0"
    }
    val downloadDefault = remember {
        runCatching { Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)?.absolutePath }.getOrNull()
            ?: "$rootDefault/Download"
    }
    val androidDataDefault = remember { "$rootDefault/Android/data" }

    var currentPath by remember(initialPath) {
        val valid = initialPath.takeIf { it.isNotBlank() && !it.startsWith("content://") }
        mutableStateOf(valid ?: rootDefault)
    }
    var highlightedFolderPath by remember(currentPath) { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(false) }
    var subFolders by remember { mutableStateOf<List<FileEntry>>(emptyList()) }
    var listError by remember { mutableStateOf<String?>(null) }

    val effectiveSelectedPath = highlightedFolderPath ?: currentPath

    val isScopedAndroidData = remember(currentPath) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@remember false
        val norm = currentPath.replace('\\', '/').trimEnd('/').lowercase()
        norm.endsWith("/android/data") ||
            norm.contains("/android/data/") ||
            norm.endsWith("/android/obb") ||
            norm.contains("/android/obb/")
    }

    LaunchedEffect(
        currentPath,
        hasStoragePermission,
        shizukuStatus.isServiceConnected,
        shizukuStatus.hasPermission,
        reloadTick,
    ) {
        isLoading = true
        listError = null
        val outcome = withContext(Dispatchers.IO) {
            runCatching {
                if (isScopedAndroidData && !shizukuStatus.canAttemptBind) {
                    val file = File(currentPath)
                    if (file.exists() && file.isDirectory && file.canRead()) {
                        val entries = storage.listEntries(currentPath).filter { it.isDirectory }
                        if (entries.isNotEmpty()) return@runCatching entries
                    }
                    error("Android 11+ 存取 Android/data 需透過 Shizuku 授權")
                }
                if (!storage.exists(currentPath) || !storage.isDirectory(currentPath)) {
                    emptyList()
                } else {
                    storage.listEntries(currentPath).filter { it.isDirectory }
                }
            }
        }
        isLoading = false
        subFolders = outcome.getOrDefault(emptyList())
        listError = outcome.exceptionOrNull()?.message
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = effectiveSelectedPath,
                    onValueChange = {
                        currentPath = it
                        highlightedFolderPath = null
                    },
                    label = { Text("目前選中或手動輸入路徑") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    AssistChip(onClick = { currentPath = rootDefault; highlightedFolderPath = null }, label = { Text("內部儲存") })
                    AssistChip(onClick = { currentPath = downloadDefault; highlightedFolderPath = null }, label = { Text("Download") })
                    AssistChip(onClick = { currentPath = androidDataDefault; highlightedFolderPath = null }, label = { Text("Android/data") })
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(
                        onClick = {
                            val parent = runCatching { File(currentPath).parentFile }.getOrNull()
                            if (parent != null && parent.absolutePath.isNotBlank()) {
                                currentPath = parent.absolutePath
                                highlightedFolderPath = null
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("上一層")
                    }
                    if (!hasStoragePermission && !isScopedAndroidData) {
                        OutlinedButton(onClick = onRequestPermission) {
                            Text("授予權限")
                        }
                    } else if (isScopedAndroidData && shizukuStatus.isServiceConnected) {
                        Text(
                            text = "Shizuku 已連線 · 點「進入」開子層",
                            style = MaterialTheme.typography.labelSmall,
                            color = Cm2Colors.SuccessGreen,
                        )
                    } else {
                        Text(
                            text = "單擊高亮選取 · 點「進入」開子層",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.Gray,
                        )
                    }
                }
                HorizontalDivider()

                if (listError != null) {
                    Surface(
                        color = Cm2Colors.AmberBg,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "無法讀取列表：$listError",
                                style = MaterialTheme.typography.bodySmall,
                                color = Cm2Colors.AmberGold,
                            )
                            if (isScopedAndroidData) {
                                Spacer(modifier = Modifier.height(6.dp))
                                if (!shizukuStatus.isInstalled) {
                                    Text(
                                        text = "請先安裝 Shizuku APP，或直接上方貼上完整路徑後按「確定選取」。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.DarkGray,
                                    )
                                } else if (!shizukuStatus.isBinderAlive) {
                                    OutlinedButton(onClick = onOpenShizukuApp) {
                                        Text("開啟 Shizuku（請先啟動無線偵錯服務）")
                                    }
                                } else if (!shizukuStatus.hasPermission) {
                                    Button(onClick = onRequestShizuku) {
                                        Text("立即向 Shizuku 請求授權")
                                    }
                                } else {
                                    OutlinedButton(onClick = { reloadTick++ }) {
                                        Text("重新連線 Shizuku 列表")
                                    }
                                }
                            }
                        }
                    }
                }

                if (isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("正在讀取目錄...", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        contentPadding = PaddingValues(vertical = 6.dp),
                    ) {
                        if (subFolders.isEmpty() && listError == null) {
                            item {
                                Text(
                                    text = "（此層無子資料夾，可直接點選下方「確定選取」）",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                        items(subFolders, key = { it.path }) { folder ->
                            val isSelected = highlightedFolderPath == folder.path
                            Surface(
                                color = if (isSelected) Cm2Colors.LightBlueSurface else Color.White,
                                shape = MaterialTheme.shapes.small,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 0.5.dp,
                                    color = if (isSelected) Cm2Colors.PrimaryBlue else Color(0xFFE0E6ED),
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        highlightedFolderPath = folder.path
                                    },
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
                                        tint = if (isSelected) Cm2Colors.PrimaryBlue else Cm2Colors.AmberGold,
                                        modifier = Modifier.size(24.dp),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) Cm2Colors.PrimaryBlue else Color.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isSelected) {
                                        Surface(
                                            color = Cm2Colors.PrimaryBlue,
                                            shape = MaterialTheme.shapes.extraSmall,
                                            modifier = Modifier.padding(end = 6.dp),
                                        ) {
                                            Text(
                                                text = "已選",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            currentPath = folder.path
                                            highlightedFolderPath = null
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    ) {
                                        Text("進入", style = MaterialTheme.typography.labelSmall)
                                        Icon(
                                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                            contentDescription = "進入子資料夾",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSelectFolder(effectiveSelectedPath.trim()) },
                enabled = effectiveSelectedPath.isNotBlank(),
            ) {
                val leafName = PathSanitizer.extractDisplayName(effectiveSelectedPath)
                Text("確定選取：${leafName.take(14)}")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
