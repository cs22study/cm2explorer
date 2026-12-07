package com.cs22study.cm2explorer.ui

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cs22study.cm2explorer.BuildConfig
import com.cs22study.cm2explorer.data.AppSettings
import com.cs22study.cm2explorer.data.CustomGestureBinding
import com.cs22study.cm2explorer.data.DeviceDiagnostics

@Composable
fun SettingsScreen(
    settings: AppSettings,
    diagnostics: DeviceDiagnostics,
    customGestures: List<CustomGestureBinding>,
    onPickSourceParent: () -> Unit,
    onPickTargetDirect: () -> Unit,
    onPickTargetSaf: () -> Unit,
    onAutoDetectTarget: () -> Unit,
    onSaveRequiredFiles: (List<String>) -> Unit,
    onUpdateFlags: (
        autoSnapshot: Boolean?,
        confirmSwitch: Boolean?,
        autoLaunch: Boolean?,
        gestureOPaste: Boolean?,
    ) -> Unit,
    onTestBuiltInGestures: () -> Unit,
    onDeleteCustomGesture: (String) -> Unit,
    onRequestPermission: () -> Unit,
    onRequestShizuku: () -> Unit,
    onOpenShizukuApp: () -> Unit,
    onOpenAboutAndUpdate: () -> Unit,
    onToggleAutoCheckUpdate: (Boolean) -> Unit,
) {
    var requiredFilesText by remember(settings.requiredFiles) {
        mutableStateOf(settings.requiredFiles.joinToString(", "))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Path Configuration
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("1. 路徑與一鍵複製目標設定", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("第 1 分頁母資料夾區（帳號分類根目錄）：", style = MaterialTheme.typography.labelMedium, color = Cm2Colors.PrimaryBlue)
                Text(settings.sourceParentDir, style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(onClick = onPickSourceParent, modifier = Modifier.fillMaxWidth()) {
                    Text("瀏覽並更換第 1 分頁母資料夾")
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                Text("目標遊戲 files 資料夾：", style = MaterialTheme.typography.labelMedium, color = Cm2Colors.PrimaryBlue)
                Text(settings.targetFilesDir.ifBlank { "尚未設定" }, style = MaterialTheme.typography.bodySmall)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onAutoDetectTarget, modifier = Modifier.weight(1f)) {
                        Text("自動偵測", maxLines = 1)
                    }
                    OutlinedButton(onClick = onPickTargetDirect, modifier = Modifier.weight(1f)) {
                        Text("本機瀏覽", maxLines = 1)
                    }
                    Button(onClick = onPickTargetSaf, modifier = Modifier.weight(1f)) {
                        Text("SAF授權", maxLines = 1)
                    }
                }
                if (diagnostics.sdkInt >= Build.VERSION_CODES.R) {
                    Spacer(modifier = Modifier.height(6.dp))
                    if (diagnostics.shizukuStatus.isServiceConnected) {
                        Text(
                            text = "✓ Shizuku 已連線，可直接「自動偵測」或「本機瀏覽」進入 Android/data",
                            style = MaterialTheme.typography.labelSmall,
                            color = Cm2Colors.SuccessGreen,
                        )
                    } else {
                        Text(
                            text = "※ Android 13～15 / 小米 HyperOS 系統會封鎖 SAF 選取 Android/data，請改用 Shizuku 授權：",
                            style = MaterialTheme.typography.labelSmall,
                            color = Cm2Colors.AmberGold,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            if (diagnostics.shizukuStatus.isInstalled && !diagnostics.shizukuStatus.isBinderAlive) {
                                OutlinedButton(onClick = onOpenShizukuApp, modifier = Modifier.weight(1f)) {
                                    Text("開啟 Shizuku 啟動服務", maxLines = 1)
                                }
                            } else if (diagnostics.shizukuStatus.isInstalled) {
                                Button(onClick = onRequestShizuku, modifier = Modifier.weight(1f)) {
                                    Text("向 Shizuku 請求授權 / 連線", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                OutlinedTextField(
                    value = requiredFilesText,
                    onValueChange = { requiredFilesText = it },
                    label = { Text("要複製覆蓋的目標檔名（逗號分隔）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = {
                        val list = requiredFilesText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        if (list.isNotEmpty()) onSaveRequiredFiles(list)
                    },
                ) {
                    Text("儲存目標檔名規則")
                }
            }
        }

        // Behavioral Switches
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("2. 切換安全與手勢行為", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SettingSwitchRow(
                    title = "覆蓋前自動建立快照備份",
                    subtitle = "建議開啟：出錯可一鍵還原上一個帳號檔案",
                    checked = settings.autoSnapshotBeforeOverwrite,
                    onCheckedChange = { onUpdateFlags(it, null, null, null) },
                )
                SettingSwitchRow(
                    title = "一鍵切換前顯示確認視窗",
                    subtitle = "關閉後點選帳號卡片將立即複製覆蓋",
                    checked = settings.confirmBeforeQuickSwitch,
                    onCheckedChange = { onUpdateFlags(null, it, null, null) },
                )
                SettingSwitchRow(
                    title = "切換成功後自動開啟《神魔之塔》",
                    subtitle = "自動偵測並啟動已安裝的 com.madhead.tos.*",
                    checked = settings.autoLaunchGameAfterSwitch,
                    onCheckedChange = { onUpdateFlags(null, null, it, null) },
                )
                SettingSwitchRow(
                    title = "畫「O」手勢後自動彈出貼上確認",
                    subtitle = "剪貼簿有檔案時跳至目標 files 並立即提示覆蓋",
                    checked = settings.gestureOAutoPastePrompt,
                    onCheckedChange = { onUpdateFlags(null, null, null, it) },
                )
            }
        }

        // Gesture Pad & Custom Gestures
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("3. 手勢引擎測試", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "內建手勢：「一」跳轉帳號母資料夾 ｜ 「O」跳轉目標遊戲 files 資料夾",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray,
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(onClick = onTestBuiltInGestures) {
                    Text("開啟手勢畫板測試")
                }
                if (customGestures.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    customGestures.forEach { g ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${g.template.label} -> ${g.targetPath}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onDeleteCustomGesture(g.template.id) }) { Text("刪除") }
                        }
                    }
                }
            }
        }

        // Device Diagnostics & Zero-Ad Guarantee
        Card(
            colors = CardDefaults.cardColors(containerColor = Cm2Colors.LightBlueSurface),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("4. 裝置相容性與權限診斷", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Cm2Colors.PrimaryBlue)
                Spacer(modifier = Modifier.height(4.dp))
                Text("系統版本：${diagnostics.androidVersionLabel}", style = MaterialTheme.typography.bodySmall)
                Text("儲存權限：${if (diagnostics.hasStorageAccess) "✅ 已授權" else "❌ 未授權"}", style = MaterialTheme.typography.bodySmall)
                Text("Shizuku 狀態：${diagnostics.shizukuStatus.summaryText}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "偵測到神魔之塔：${diagnostics.detectedTosPackages.joinToString(", ").ifBlank { "未偵測到（可手動指定目標資料夾）" }}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text("紀錄檔目錄：${settings.dataRootDir}", style = MaterialTheme.typography.bodySmall)
                Text(
                    "版本：v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) · 純淨無廣告",
                    style = MaterialTheme.typography.bodySmall,
                    color = Cm2Colors.SuccessGreen,
                )
                if (diagnostics.sdkInt >= Build.VERSION_CODES.R && diagnostics.shizukuStatus.isInstalled) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "小米 HyperOS 提示：1) 開發者選項請開「無線偵錯」與「USB 偵錯（安全設定）」；2) 首次點下方請求授權後，cm2explorer 才會出現在 Shizuku「已授權應用程式」清單；3) 省電策略請設「無限制」。",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.DarkGray,
                    )
                }
                if (!diagnostics.hasStorageAccess || (diagnostics.sdkInt >= Build.VERSION_CODES.R && diagnostics.shizukuStatus.isInstalled && !diagnostics.shizukuStatus.isServiceConnected)) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (!diagnostics.hasStorageAccess) {
                            Button(onClick = onRequestPermission, modifier = Modifier.weight(1f)) {
                                Text("授予儲存權限", maxLines = 1)
                            }
                        }
                        if (diagnostics.sdkInt >= Build.VERSION_CODES.R && diagnostics.shizukuStatus.isInstalled && !diagnostics.shizukuStatus.isServiceConnected) {
                            if (!diagnostics.shizukuStatus.isBinderAlive) {
                                OutlinedButton(onClick = onOpenShizukuApp, modifier = Modifier.weight(1f)) {
                                    Text("開啟 Shizuku", maxLines = 1)
                                }
                            } else {
                                Button(onClick = onRequestShizuku, modifier = Modifier.weight(1f)) {
                                    Text("向 Shizuku 請求授權", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        // About APP & Updates Card
        Card(
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = BorderStroke(1.dp, Color(0xFFE0E6ED)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text("5. 關於 APP 與更新設定", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                SettingSwitchRow(
                    title = "啟動時自動檢查 GitHub 更新",
                    subtitle = "上次狀態：${settings.lastUpdateCheckSummary}",
                    checked = settings.autoCheckUpdateOnLaunch,
                    onCheckedChange = onToggleAutoCheckUpdate,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(onClick = onOpenAboutAndUpdate, modifier = Modifier.fillMaxWidth()) {
                    Text("關於 cm2explorer / 手動檢查更新")
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
