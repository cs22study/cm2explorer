package com.cs22study.cm2explorer.core.logger

import com.cs22study.cm2explorer.core.security.PathSanitizer
import com.cs22study.cm2explorer.core.storage.StoragePort
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class LogAction {
    SWITCH_ACCOUNT,
    BACKUP_TO_ACCOUNT,
    RESTORE_SNAPSHOT,
    MANUAL_COPY_PASTE,
    SOFT_DELETE,
    DIRECT_DELETE,
}

enum class LogStatus {
    SUCCESS,
    FAILED,
    ROLLED_BACK,
}

data class SwitchLogEntry(
    val timestamp: String,
    val action: LogAction,
    val accountName: String,
    val sourceDir: String,
    val targetDir: String,
    val files: List<String>,
    val sha256Summary: String,
    val snapshotPath: String,
    val status: LogStatus,
    val durationMs: Long,
    val message: String = "",
)

/**
 * Persists switch and file-operation history to local CSV (`cm2_switch_log.csv`)
 * and Markdown (`cm2_switch_log.md`) files with formula-injection and XSS sanitization.
 */
class LocalHistoryLogger(
    private val storage: StoragePort,
    private val logDir: String,
    private val timeProviderMillis: () -> Long = { System.currentTimeMillis() },
) {
    val csvFilePath: String
        get() = File(PathSanitizer.requireSafePath(logDir), CSV_FILE_NAME).absolutePath

    val markdownFilePath: String
        get() = File(PathSanitizer.requireSafePath(logDir), MD_FILE_NAME).absolutePath

    fun append(entry: SwitchLogEntry) {
        storage.mkdirs(PathSanitizer.requireSafePath(logDir).absolutePath)
        appendCsv(entry)
        appendMarkdown(entry)
    }

    fun newTimestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timeProviderMillis()))

    /**
     * Reads recent log entries from the local CSV file (newest first).
     */
    fun readRecentLogs(limit: Int = 50): List<SwitchLogEntry> {
        if (!storage.isRegularFile(csvFilePath)) return emptyList()
        val raw = storage.readText(csvFilePath).removePrefix(UTF8_BOM)
        val lines = raw.lineSequence()
            .filter { it.isNotBlank() }
            .drop(1)
            .toList()

        return lines.asReversed()
            .take(limit)
            .mapNotNull { line -> parseCsvRow(line) }
    }

    /**
     * Finds the most recent account name that was successfully switched into the game.
     */
    fun findLastActiveAccount(): String? {
        return readRecentLogs(limit = 200)
            .firstOrNull { it.action == LogAction.SWITCH_ACCOUNT && it.status == LogStatus.SUCCESS }
            ?.accountName
    }

    private fun appendCsv(entry: SwitchLogEntry) {
        val isNew = !storage.isRegularFile(csvFilePath)
        val builder = StringBuilder()
        if (isNew) {
            builder.append(UTF8_BOM)
            builder.append(CSV_HEADER).append('\n')
        }
        val fields = listOf(
            entry.timestamp,
            entry.action.name,
            entry.accountName,
            entry.sourceDir,
            entry.targetDir,
            entry.files.joinToString(";"),
            entry.sha256Summary,
            entry.snapshotPath,
            entry.status.name,
            entry.durationMs.toString(),
            entry.message,
        )
        builder.append(fields.joinToString(",") { escapeCsvCell(it) }).append('\n')
        storage.writeText(csvFilePath, builder.toString(), append = !isNew)
    }

    private fun appendMarkdown(entry: SwitchLogEntry) {
        val isNew = !storage.isRegularFile(markdownFilePath)
        val datePart = entry.timestamp.take(10)
        val timePart = entry.timestamp.drop(11).ifBlank { entry.timestamp }
        val statusBadge = when (entry.status) {
            LogStatus.SUCCESS -> "成功"
            LogStatus.FAILED -> "失敗"
            LogStatus.ROLLED_BACK -> "已回滾"
        }

        val existing = if (isNew) "" else storage.readText(markdownFilePath)
        val sectionHeader = "## $datePart"
        val sb = StringBuilder()
        if (isNew) {
            sb.append("# cm2explorer 本機操作紀錄\n\n")
        }
        if (sectionHeader !in existing) {
            if (!isNew && existing.isNotEmpty() && !existing.endsWith("\n\n")) {
                sb.append('\n')
            }
            sb.append(sectionHeader).append('\n')
        }

        val safeAccount = escapeMarkdown(entry.accountName)
        val safeFiles = escapeMarkdown(entry.files.joinToString(", "))
        val safeMsg = if (entry.message.isNotBlank()) " | 備註：${escapeMarkdown(entry.message)}" else ""
        val snapInfo = if (entry.snapshotPath.isNotBlank()) {
            val snapName = File(entry.snapshotPath).name.ifBlank { entry.snapshotPath }
            " | 快照：`@${escapeMarkdown(snapName)}`"
        } else {
            ""
        }

        sb.append("- **").append(escapeMarkdown(timePart)).append("**")
            .append(" | 動作：`").append(entry.action.name).append("`")
            .append(" | 帳號：`").append(safeAccount).append("`")
            .append(" | 檔案：`").append(safeFiles).append("`")
            .append(" | 狀態：").append(statusBadge).append(" (").append(entry.durationMs).append("ms)")
            .append(snapInfo)
            .append(safeMsg)
            .append('\n')

        storage.writeText(markdownFilePath, sb.toString(), append = !isNew)
    }

    private fun parseCsvRow(line: String): SwitchLogEntry? {
        val cols = splitCsvLine(line)
        if (cols.size < 10) return null
        val action = runCatching { LogAction.valueOf(unescapeFormulaPrefix(cols[1])) }.getOrNull() ?: return null
        val status = runCatching { LogStatus.valueOf(unescapeFormulaPrefix(cols[8])) }.getOrNull() ?: return null
        return SwitchLogEntry(
            timestamp = unescapeFormulaPrefix(cols[0]),
            action = action,
            accountName = unescapeFormulaPrefix(cols[2]),
            sourceDir = unescapeFormulaPrefix(cols[3]),
            targetDir = unescapeFormulaPrefix(cols[4]),
            files = unescapeFormulaPrefix(cols[5]).split(";").filter { it.isNotBlank() },
            sha256Summary = unescapeFormulaPrefix(cols[6]),
            snapshotPath = unescapeFormulaPrefix(cols[7]),
            status = status,
            durationMs = cols[9].toLongOrNull() ?: 0L,
            message = cols.getOrNull(10)?.let(::unescapeFormulaPrefix) ?: "",
        )
    }

    companion object {
        const val CSV_FILE_NAME = "cm2_switch_log.csv"
        const val MD_FILE_NAME = "cm2_switch_log.md"
        private const val UTF8_BOM = "\uFEFF"
        private const val CSV_HEADER =
            "timestamp,action,account_name,source_dir,target_dir,files,sha256_summary,snapshot_path,status,duration_ms,message"

        /**
         * Guards against CSV Formula Injection (=, +, -, @, tab, CR) and applies RFC 4180 quoting.
         */
        fun escapeCsvCell(raw: String): String {
            val cleaned = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
            val neutralized = if (cleaned.isNotEmpty() && cleaned[0] in charArrayOf('=', '+', '-', '@', '\t')) {
                "'$cleaned"
            } else {
                cleaned
            }
            val needsQuote = neutralized.any { it == ',' || it == '"' }
            return if (needsQuote) {
                "\"${neutralized.replace("\"", "\"\"")}\""
            } else {
                neutralized
            }
        }

        fun escapeMarkdown(raw: String): String {
            return raw
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("`", "\\`")
                .replace("|", "\\|")
                .replace("\r", " ")
                .replace("\n", " ")
        }

        private fun unescapeFormulaPrefix(value: String): String {
            return if (value.startsWith("'") && value.length > 1 && value[1] in charArrayOf('=', '+', '-', '@', '\t')) {
                value.substring(1)
            } else {
                value
            }
        }

        fun splitCsvLine(line: String): List<String> {
            val result = mutableListOf<String>()
            val current = StringBuilder()
            var inQuotes = false
            var i = 0
            while (i < line.length) {
                val c = line[i]
                if (inQuotes) {
                    if (c == '"') {
                        if (i + 1 < line.length && line[i + 1] == '"') {
                            current.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        current.append(c)
                    }
                } else {
                    when (c) {
                        '"' -> inQuotes = true
                        ',' -> {
                            result.add(current.toString())
                            current.clear()
                        }
                        else -> current.append(c)
                    }
                }
                i++
            }
            result.add(current.toString())
            return result
        }
    }
}
