package com.cs22study.cm2explorer.core.logger

import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.StoragePort
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class LongPressStatEntry(
    val accountName: String,
    val longPressCount: Int,
    val isHighlighted: Boolean,
    val lastLongPressedAt: String,
)

/**
 * Tracks per-account folder long-press reminder toggles and persists them to:
 * 1) `cm2_long_press_stats.csv` (UTF-8 BOM, formula-injection safe, source of truth)
 * 2) `cm2_long_press_stats.html` (self-contained responsive HTML table, easy to open on phone/tablet)
 *
 * Pure JDK / API 21+ compatible (no java.time or java.nio.file).
 */
class LongPressStatsManager(
    private val storage: StoragePort,
    private val logDir: String,
    private val timeProviderMillis: () -> Long = { System.currentTimeMillis() },
) {
    val csvFilePath: String
        get() = File(PathSanitizer.requireSafePath(logDir), CSV_FILE_NAME).absolutePath

    val htmlFilePath: String
        get() = File(PathSanitizer.requireSafePath(logDir), HTML_FILE_NAME).absolutePath

    fun loadStats(): List<LongPressStatEntry> {
        if (!storage.isRegularFile(csvFilePath)) return emptyList()
        val raw = storage.readText(csvFilePath).removePrefix(UTF8_BOM)
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .drop(1)
            .mapNotNull { parseCsvRow(it) }
            .sortedWith(compareByDescending<LongPressStatEntry> { it.longPressCount }.thenBy { it.accountName })
            .toList()
    }

    fun recordToggle(accountName: String, isHighlightedNow: Boolean): List<LongPressStatEntry> {
        val cleanedName = accountName.trim()
        require(cleanedName.isNotEmpty()) { "帳號資料夾名稱不可為空" }

        val nowStr = formatTaipeiNow()
        val map = loadStats().associateBy { it.accountName }.toMutableMap()
        val existing = map[cleanedName]
        map[cleanedName] = LongPressStatEntry(
            accountName = cleanedName,
            longPressCount = (existing?.longPressCount ?: 0) + 1,
            isHighlighted = isHighlightedNow,
            lastLongPressedAt = nowStr,
        )

        val sorted = map.values
            .sortedWith(compareByDescending<LongPressStatEntry> { it.longPressCount }.thenBy { it.accountName })
        persist(sorted, updatedAt = nowStr)
        return sorted
    }

    fun buildHtmlReport(entries: List<LongPressStatEntry>, updatedAt: String = formatTaipeiNow()): String {
        val totalPresses = entries.sumOf { it.longPressCount }
        val highlightedCount = entries.count { it.isHighlighted }

        val rowsHtml = if (entries.isEmpty()) {
            """<tr><td colspan="4" class="empty">目前尚無長按統計紀錄</td></tr>"""
        } else {
            entries.joinToString("\n") { entry ->
                val statusHtml = if (entry.isHighlighted) {
                    """<span class="badge red">紅色提醒中</span>"""
                } else {
                    """<span class="badge normal">原色</span>"""
                }
                val nameClass = if (entry.isHighlighted) "name red" else "name"
                """
                <tr>
                    <td class="$nameClass">${escapeHtml(entry.accountName)}</td>
                    <td class="num">${entry.longPressCount}</td>
                    <td class="center">$statusHtml</td>
                    <td class="time">${escapeHtml(entry.lastLongPressedAt)}</td>
                </tr>
                """.trimIndent()
            }
        }

        return """
            <!DOCTYPE html>
            <html lang="zh-Hant">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>cm2explorer 帳號長按統計報表</title>
              <style>
                body {
                  margin: 0;
                  padding: 16px;
                  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "Noto Sans TC", sans-serif;
                  background: #f5f7fa;
                  color: #102a43;
                }
                .card {
                  max-width: 720px;
                  margin: 0 auto;
                  background: #ffffff;
                  border-radius: 12px;
                  box-shadow: 0 2px 8px rgba(16, 42, 67, 0.08);
                  overflow: hidden;
                }
                .header {
                  background: #1565c0;
                  color: #ffffff;
                  padding: 16px 18px;
                }
                .header h1 {
                  margin: 0 0 4px 0;
                  font-size: 20px;
                }
                .header .meta {
                  font-size: 13px;
                  opacity: 0.9;
                }
                .summary {
                  display: flex;
                  gap: 10px;
                  padding: 14px 18px;
                  background: #e3f2fd;
                  flex-wrap: wrap;
                }
                .stat {
                  flex: 1;
                  min-width: 100px;
                  background: #ffffff;
                  border-radius: 8px;
                  padding: 10px 12px;
                  text-align: center;
                }
                .stat .val {
                  font-size: 22px;
                  font-weight: 800;
                  color: #1565c0;
                }
                .stat.red .val {
                  color: #c62828;
                }
                .stat .lbl {
                  font-size: 12px;
                  color: #486581;
                  margin-top: 2px;
                }
                .table-wrap {
                  overflow-x: auto;
                  padding: 8px 12px 16px 12px;
                }
                table {
                  width: 100%;
                  border-collapse: collapse;
                  font-size: 15px;
                }
                th, td {
                  padding: 10px 8px;
                  border-bottom: 1px solid #e0e6ed;
                  text-align: left;
                }
                th {
                  font-size: 13px;
                  color: #486581;
                  background: #f8fafc;
                  white-space: nowrap;
                }
                td.num, th.num {
                  text-align: right;
                  font-weight: 700;
                  font-variant-numeric: tabular-nums;
                  white-space: nowrap;
                }
                td.center, th.center {
                  text-align: center;
                  white-space: nowrap;
                }
                td.time {
                  font-size: 13px;
                  color: #627d98;
                  white-space: nowrap;
                }
                td.name {
                  font-weight: 600;
                  word-break: break-all;
                }
                td.name.red {
                  color: #b71c1c;
                  font-weight: 800;
                }
                td.empty {
                  text-align: center;
                  color: #829ab1;
                  padding: 24px 8px;
                }
                .badge {
                  display: inline-block;
                  padding: 2px 8px;
                  border-radius: 999px;
                  font-size: 12px;
                  font-weight: 700;
                }
                .badge.red {
                  background: #ffebee;
                  color: #c62828;
                  border: 1px solid #ef9a9a;
                }
                .badge.normal {
                  background: #f0f4f8;
                  color: #486581;
                }
                .footer {
                  padding: 10px 18px 14px 18px;
                  font-size: 12px;
                  color: #829ab1;
                  text-align: center;
                }
              </style>
            </head>
            <body>
              <div class="card">
                <div class="header">
                  <h1>帳號資料夾長按統計報表</h1>
                  <div class="meta">最後更新（台北時間）：${escapeHtml(updatedAt)}</div>
                </div>
                <div class="summary">
                  <div class="stat">
                    <div class="val">${entries.size}</div>
                    <div class="lbl">已記錄帳號數</div>
                  </div>
                  <div class="stat">
                    <div class="val">$totalPresses</div>
                    <div class="lbl">累積長按總次數</div>
                  </div>
                  <div class="stat red">
                    <div class="val">$highlightedCount</div>
                    <div class="lbl">紅色提醒中</div>
                  </div>
                </div>
                <div class="table-wrap">
                  <table>
                    <thead>
                      <tr>
                        <th>帳號資料夾名稱</th>
                        <th class="num">長按次數</th>
                        <th class="center">目前顏色</th>
                        <th>最後長按時間</th>
                      </tr>
                    </thead>
                    <tbody>
                      $rowsHtml
                    </tbody>
                  </table>
                </div>
                <div class="footer">由 cm2explorer 本機自動產生（離線儲存 · 同時提供 CSV 檔）</div>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun persist(entries: List<LongPressStatEntry>, updatedAt: String) {
        val safeDir = PathSanitizer.requireSafePath(logDir).absolutePath
        storage.mkdirs(safeDir)

        val csv = buildString {
            append(UTF8_BOM)
            append(CSV_HEADER).append('\n')
            entries.forEach { entry ->
                val fields = listOf(
                    entry.accountName,
                    entry.longPressCount.toString(),
                    if (entry.isHighlighted) "紅色提醒" else "原色",
                    entry.lastLongPressedAt,
                )
                append(fields.joinToString(",") { LocalHistoryLogger.escapeCsvCell(it) }).append('\n')
            }
        }
        storage.writeText(csvFilePath, csv, append = false)
        storage.writeText(htmlFilePath, buildHtmlReport(entries, updatedAt), append = false)
    }

    private fun parseCsvRow(line: String): LongPressStatEntry? {
        val cols = LocalHistoryLogger.splitCsvLine(line)
        if (cols.size < 4) return null
        val name = unescapeFormulaPrefix(cols[0])
        val count = cols[1].toIntOrNull() ?: return null
        val highlighted = cols[2] == "紅色提醒" || cols[2] == "橘黃提醒" || cols[2].equals("true", ignoreCase = true)
        val lastAt = unescapeFormulaPrefix(cols[3])
        if (name.isBlank()) return null
        return LongPressStatEntry(
            accountName = name,
            longPressCount = count,
            isHighlighted = highlighted,
            lastLongPressedAt = lastAt,
        )
    }

    private fun formatTaipeiNow(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TAIPEI_TZ
        }.format(Date(timeProviderMillis()))
    }

    companion object {
        const val CSV_FILE_NAME = "cm2_long_press_stats.csv"
        const val HTML_FILE_NAME = "cm2_long_press_stats.html"
        private const val UTF8_BOM = "\uFEFF"
        private const val CSV_HEADER = "account_name,long_press_count,current_status,last_long_pressed_at"
        private val TAIPEI_TZ: TimeZone = TimeZone.getTimeZone("Asia/Taipei")

        fun escapeHtml(raw: String): String {
            return raw
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;")
        }

        private fun unescapeFormulaPrefix(value: String): String {
            return if (value.startsWith("'") && value.length > 1 && value[1] in charArrayOf('=', '+', '-', '@', '\t')) {
                value.substring(1)
            } else {
                value
            }
        }
    }
}
