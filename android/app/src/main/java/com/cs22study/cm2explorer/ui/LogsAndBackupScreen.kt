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
import com.cs22study.cm2explorer.core.logger.SwitchLogEntry
import com.cs22study.cm2explorer.core.snapshot.SnapshotRecord
import com.cs22study.cm2explorer.core.snapshot.TrashRecord

@Composable
fun LogsAndBackupScreen(
    logs: List<SwitchLogEntry>,
    snapshots: List<SnapshotRecord>,
    trashEntries: List<TrashRecord>,
    csvPath: String,
    markdownPath: String,
    markdownPreviewText: String,
    onRestoreSnapshot: (SnapshotRecord) -> Unit,
    onRestoreTrash: (TrashRecord) -> Unit,
    onPurgeTrash: (TrashRecord) -> Unit,
    onShareLogText: (title: String, content: String) -> Unit,
    onRefresh: () -> Unit,
) {
    var subTab by remember { mutableIntStateOf(0) }
    var showMarkdownModal by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = subTab) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("切換紀錄 (${logs.size})") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("快照還原 (${snapshots.size})") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("回收筒 (${trashEntries.size})") })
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

            2 -> {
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
