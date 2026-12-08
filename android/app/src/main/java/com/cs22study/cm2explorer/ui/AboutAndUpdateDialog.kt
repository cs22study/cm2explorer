package com.cs22study.cm2explorer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cs22study.cm2explorer.BuildConfig
import com.cs22study.cm2explorer.R
import com.cs22study.cm2explorer.data.AppUpdateChecker
import com.cs22study.cm2explorer.data.UpdateCheckResult

@Composable
fun AboutAndUpdateDialog(
    autoCheckUpdate: Boolean,
    lastCheckSummary: String,
    isChecking: Boolean,
    isDownloadingApk: Boolean,
    downloadProgressPercent: Int?,
    latestResult: UpdateCheckResult?,
    onToggleAutoCheck: (Boolean) -> Unit,
    onManualCheckUpdate: () -> Unit,
    onDownloadAndInstallApk: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_app_logo),
                    contentDescription = "cm2explorer Logo",
                    modifier = Modifier.size(44.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text("關於 cm2explorer", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        text = "版本 v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodySmall,
                        color = Cm2Colors.PrimaryBlue,
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "專為多帳號遊戲存檔切換設計的無廣告一鍵複製貼上檔案管理工具。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Surface(
                    color = Cm2Colors.LightBlueSurface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("• 零廣告 SDK、離線本機 CSV/Markdown 操作紀錄", style = MaterialTheme.typography.labelSmall)
                        Text("• 覆蓋前自動建立快照，支援隨時一鍵回滾與軟刪除", style = MaterialTheme.typography.labelSmall)
                        Text("• 支援「一」「O」手勢快捷與目標存檔回寫母資料夾", style = MaterialTheme.typography.labelSmall)
                        Text("• 開源專案：${AppUpdateChecker.REPO_URL}", style = MaterialTheme.typography.labelSmall, color = Cm2Colors.PrimaryBlue)
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("啟動時自動檢查更新", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text("透過 GitHub Releases 檢查是否有新版 APK", style = MaterialTheme.typography.labelSmall, color = Color.Gray)
                    }
                    Switch(checked = autoCheckUpdate, onCheckedChange = onToggleAutoCheck)
                }

                Text(
                    text = "檢查狀態：$lastCheckSummary",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.DarkGray,
                )

                if (latestResult is UpdateCheckResult.UpdateAvailable) {
                    Surface(
                        color = Cm2Colors.SuccessBg,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "發現新版本：${latestResult.latestVersion}（目前 ${latestResult.currentVersion}）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Cm2Colors.SuccessGreen,
                            )
                            if (latestResult.releaseNotes.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(latestResult.releaseNotes, style = MaterialTheme.typography.bodySmall, maxLines = 4)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (isDownloadingApk) {
                                Text(
                                    text = if (downloadProgressPercent != null) {
                                        "正在下載更新檔：$downloadProgressPercent%"
                                    } else {
                                        "正在下載更新檔..."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Cm2Colors.PrimaryBlue,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                if (downloadProgressPercent != null) {
                                    LinearProgressIndicator(
                                        progress = { downloadProgressPercent / 100f },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            } else {
                                val apkUrl = latestResult.apkDownloadUrl
                                if (apkUrl != null) {
                                    Button(
                                        onClick = { onDownloadAndInstallApk(apkUrl) },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("APP 內下載並直接安裝更新")
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                }
                                OutlinedButton(
                                    onClick = { onOpenUrl(apkUrl ?: latestResult.releaseUrl) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("改用瀏覽器下載新版 APK")
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "※ v0.2.6 起採用統一簽章，後續版本可直接覆蓋「更新」並保留設定（首次跨簽章版本需先移除舊版一次）。",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.DarkGray,
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onManualCheckUpdate,
                        enabled = !isChecking,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (isChecking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("手動檢查更新")
                    }
                    OutlinedButton(
                        onClick = { onOpenUrl(AppUpdateChecker.REPO_URL) },
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("GitHub")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("關閉")
            }
        },
    )
}
