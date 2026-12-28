package com.cs22study.cm2explorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cs22study.cm2explorer.core.logger.LogStatus
import com.cs22study.cm2explorer.core.logger.LongPressStatEntry
import com.cs22study.cm2explorer.core.logger.SwitchLogEntry
import com.cs22study.cm2explorer.core.snapshot.SnapshotRecord
import com.cs22study.cm2explorer.core.snapshot.TrashRecord

@Composable
fun LogsAndBackupScreen(
    logs: List<SwitchLogEntry>,
    snapshots: List<SnapshotRecord>,
    trashEntries: List<TrashRecord>,
    longPressStats: List<LongPressStatEntry>,
    csvPath: String,
    markdownPath: String,
    longPressCsvPath: String,
    longPressHtmlPath: String,
    markdownPreviewText: String,
    onRestoreSnapshot: (SnapshotRecord) -> Unit,
    onRestoreTrash: (TrashRecord) -> Unit,
    onPurgeTrash: (TrashRecord) -> Unit,
    onShareLogText: (title: String, content: String) -> Unit,
    onOpenLongPressHtml: () -> Unit,
    onShareLongPressReport: () -> Unit,
    onRefresh: () -> Unit,
) {
    var subTab by remember { mutableIntStateOf(0) }
    var showMarkdownModal by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("切換 (${logs.size})", maxLines = 1) })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("長按統計 (${longPressStats.size})", maxLines = 1) })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("快照 (${snapshots.size})", maxLines = 1) })
            Tab(selected = subTab == 3, onClick = { subTab = 3 }, text = { Text("回收筒 (${trashEntries.size})", maxLines = 1) })
        }

        when (subTab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                ) {
                    Surface(
                        color = Cm2Colors.LightBlueSurface,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("本機紀錄檔位置：", style = MaterialTheme.typography.labelSmall, color = Cm2Colors.PrimaryBlue)
                            Text("CSV：$csvPath", style = MaterialTheme.typography.bodySmall)
                            Text("MD ：$markdownPath", style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showMarkdownModal = true }) {
                                    Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("檢視 Markdown")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onShareLogText("cm2_switch_log.md", markdownPreviewText)
                                    },
                                    enabled = markdownPreviewText.isNotBlank(),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("匯出分享")
                                }
                                TextButton(onClick = onRefresh) {
                                    Text("重新載入")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (logs.isEmpty()) {
                        Text("尚無切換或複製貼上紀錄。", color = Color.Gray, modifier = Modifier.padding(16.dp))
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(logs) { entry ->
                                val statusColor = when (entry.status) {
                                    LogStatus.SUCCESS -> Cm2Colors.SuccessGreen
                                    LogStatus.ROLLED_BACK -> Cm2Colors.AmberGold
                                    LogStatus.FAILED -> Cm2Colors.DangerRed
                                }
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(entry.accountName, fontWeight = FontWeight.Bold)
                                            Text(entry.status.name, color = statusColor, style = MaterialTheme.typography.labelMedium)
                                        }
                                        Text(
                                            "${entry.timestamp} · ${entry.action.name} · ${entry.durationMs}ms",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.Gray,
                                        )
                                        Text(
                                            "檔案：${entry.files.joinToString(", ")}",
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                        if (entry.message.isNotBlank()) {
                                            Text(
                                                "備註：${entry.message}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Cm2Colors.DangerRed,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                val totalPresses = remember(longPressStats) { longPressStats.sumOf { it.longPressCount } }
                val highlightedCount = remember(longPressStats) { longPressStats.count { it.isHighlighted } }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                ) {
                    Surface(
                        color = Color(0xFFFFEBEE),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, Color(0xFFEF9A9A)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "長按紅色提醒統計（總計 $totalPresses 次 · 提醒中 $highlightedCount 組）",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFC62828),
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("HTML（手機/平板瀏覽器直開）：$longPressHtmlPath", style = MaterialTheme.typography.bodySmall)
                            Text("CSV（試算表查閱）：$longPressCsvPath", style = MaterialTheme.typography.bodySmall)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = onOpenLongPressHtml,
                                    enabled = longPressStats.isNotEmpty(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("瀏覽器開啟")
                                }
                                OutlinedButton(
                                    onClick = onShareLongPressReport,
                                    enabled = longPressStats.isNotEmpty(),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("分享")
                                }
                                TextButton(onClick = onRefresh) {
                                    Text("重整")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (longPressStats.isEmpty()) {
                        Text(
                            "尚無長按統計紀錄。至「一鍵切換」頁長按任一帳號資料夾即可切換紅色粗體提醒並自動累計次數。",
                            color = Color.Gray,
                            modifier = Modifier.padding(16.dp),
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(longPressStats, key = { it.accountName }) { stat ->
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (stat.isHighlighted) Color(0xFFFFEBEE) else Color.White,
                                    ),
                                    border = BorderStroke(
                                        width = if (stat.isHighlighted) 2.dp else 1.dp,
                                        color = if (stat.isHighlighted) Color(0xFFC62828) else Color(0xFFE0E6ED),
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                stat.accountName,
                                                fontWeight = if (stat.isHighlighted) FontWeight.ExtraBold else FontWeight.Bold,
                                                color = if (stat.isHighlighted) Color(0xFFB71C1C) else Color.Unspecified,
                                            )
                                            Text(
                                                "最後長按：${stat.lastLongPressedAt}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.Gray,
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                "${stat.longPressCount} 次",
                                                fontWeight = FontWeight.ExtraBold,
                                                color = if (stat.isHighlighted) Color(0xFFC62828) else Cm2Colors.PrimaryBlue,
                                            )
                                            Text(
                                                if (stat.isHighlighted) "紅色提醒中" else "原色",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (stat.isHighlighted) FontWeight.Bold else FontWeight.Normal,
                                                color = if (stat.isHighlighted) Color(0xFFC62828) else Color.Gray,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (snapshots.isEmpty()) {
                        item { Text("尚無覆蓋前備份快照。", color = Color.Gray, modifier = Modifier.padding(16.dp)) }
                    }
                    items(snapshots, key = { it.snapshotId }) { snap ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(snap.accountLabel, fontWeight = FontWeight.Bold)
                                    Text(snap.createdAtIso, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                    Text("備份檔案：${snap.backedUpFiles.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                                }
                                Button(onClick = { onRestoreSnapshot(snap) }) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("還原")
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (trashEntries.isEmpty()) {
                        item { Text("軟刪除回收筒目前為空。", color = Color.Gray, modifier = Modifier.padding(16.dp)) }
                    }
                    items(trashEntries, key = { it.trashId }) { trash ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(trash.itemName, fontWeight = FontWeight.Bold)
                                Text("原路徑：${trash.originalPath}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Text("刪除時間：${trash.deletedAtIso}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = { onRestoreTrash(trash) }) {
                                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("還原")
                                    }
                                    OutlinedButton(
                                        onClick = { onPurgeTrash(trash) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Cm2Colors.DangerRed),
                                    ) {
                                        Icon(Icons.Filled.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("永久移除")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMarkdownModal) {
        AlertDialog(
            onDismissRequest = { showMarkdownModal = false },
            title = { Text("cm2_switch_log.md 預覽") },
            text = {
                Column(
                    modifier = Modifier
                        .height(320.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = markdownPreviewText.ifBlank { "（尚無 Markdown 紀錄）" },
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showMarkdownModal = false }) { Text("關閉") }
            },
        )
    }
}
