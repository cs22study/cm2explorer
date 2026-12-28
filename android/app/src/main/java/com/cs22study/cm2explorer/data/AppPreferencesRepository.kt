package com.cs22study.cm2explorer.data

import android.content.Context
import android.os.Environment
import com.cs22study.cm2explorer.core.gesture.CustomGestureTemplate
import com.cs22study.cm2explorer.core.gesture.GesturePoint
import org.json.JSONArray
import org.json.JSONObject

data class CustomGestureBinding(
    val template: CustomGestureTemplate,
    val targetPath: String,
    val actionLabel: String,
)

data class AppSettings(
    val sourceParentDir: String,
    val targetFilesDir: String,
    val dataRootDir: String,
    val requiredFiles: List<String>,
    val autoSnapshotBeforeOverwrite: Boolean,
    val confirmBeforeQuickSwitch: Boolean,
    val autoLaunchGameAfterSwitch: Boolean,
    val gestureOAutoPastePrompt: Boolean,
    val firstRunSetupDone: Boolean,
    val autoCheckUpdateOnLaunch: Boolean,
    val lastUpdateCheckSummary: String,
)

/**
 * Local SharedPreferences repository (offline-only, zero telemetry).
 */
class AppPreferencesRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val defaultParent = PermissionHelper.findSuggestedAccountParentDir()
            ?: Environment.getExternalStorageDirectory()?.absolutePath
            ?: context.filesDir.absolutePath
        val defaultTarget = PermissionHelper.detectDirectTosFilesDir(context) ?: ""
        val defaultDataRoot = PermissionHelper.getDefaultDataRoot(context)

        val requiredRaw = prefs.getString(KEY_REQUIRED_FILES, "MPPB.dat,MPPB.dat.n12")
            ?: "MPPB.dat,MPPB.dat.n12"
        val requiredList = requiredRaw.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("MPPB.dat", "MPPB.dat.n12") }

        return AppSettings(
            sourceParentDir = prefs.getString(KEY_SOURCE_PARENT, defaultParent) ?: defaultParent,
            targetFilesDir = prefs.getString(KEY_TARGET_FILES, defaultTarget) ?: defaultTarget,
            dataRootDir = prefs.getString(KEY_DATA_ROOT, defaultDataRoot) ?: defaultDataRoot,
            requiredFiles = requiredList,
            autoSnapshotBeforeOverwrite = prefs.getBoolean(KEY_AUTO_SNAPSHOT, true),
            confirmBeforeQuickSwitch = prefs.getBoolean(KEY_CONFIRM_SWITCH, true),
            autoLaunchGameAfterSwitch = prefs.getBoolean(KEY_AUTO_LAUNCH, false),
            gestureOAutoPastePrompt = prefs.getBoolean(KEY_GESTURE_O_PASTE, true),
            firstRunSetupDone = prefs.getBoolean(KEY_FIRST_RUN_DONE, false),
            autoCheckUpdateOnLaunch = prefs.getBoolean(KEY_AUTO_CHECK_UPDATE, true),
            lastUpdateCheckSummary = prefs.getString(KEY_LAST_UPDATE_SUMMARY, "尚未檢查") ?: "尚未檢查",
        )
    }

    fun saveSourceParentDir(path: String, markFirstRunDone: Boolean = true) {
        prefs.edit()
            .putString(KEY_SOURCE_PARENT, path)
            .apply {
                if (markFirstRunDone) putBoolean(KEY_FIRST_RUN_DONE, true)
            }
            .apply()
    }

    fun saveTargetFilesDir(location: String) {
        prefs.edit().putString(KEY_TARGET_FILES, location).apply()
    }

    fun saveRequiredFiles(files: List<String>) {
        prefs.edit().putString(KEY_REQUIRED_FILES, files.joinToString(",")).apply()
    }

    fun updateFlags(
        autoSnapshot: Boolean? = null,
        confirmSwitch: Boolean? = null,
        autoLaunch: Boolean? = null,
        gestureOPaste: Boolean? = null,
        firstRunDone: Boolean? = null,
        autoCheckUpdate: Boolean? = null,
    ) {
        prefs.edit().apply {
            autoSnapshot?.let { putBoolean(KEY_AUTO_SNAPSHOT, it) }
            confirmSwitch?.let { putBoolean(KEY_CONFIRM_SWITCH, it) }
            autoLaunch?.let { putBoolean(KEY_AUTO_LAUNCH, it) }
            gestureOPaste?.let { putBoolean(KEY_GESTURE_O_PASTE, it) }
            firstRunDone?.let { putBoolean(KEY_FIRST_RUN_DONE, it) }
            autoCheckUpdate?.let { putBoolean(KEY_AUTO_CHECK_UPDATE, it) }
        }.apply()
    }

    fun saveLastUpdateSummary(summary: String) {
        prefs.edit().putString(KEY_LAST_UPDATE_SUMMARY, summary).apply()
    }

    fun loadHighlightedAccounts(): Set<String> {
        val raw = prefs.getString(KEY_HIGHLIGHTED_ACCOUNTS, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length())
                .map { arr.optString(it) }
                .filter { it.isNotBlank() }
                .toSet()
        }.getOrDefault(emptySet())
    }

    fun saveHighlightedAccounts(accountNames: Set<String>) {
        val arr = JSONArray()
        accountNames.sorted().forEach { arr.put(it) }
        prefs.edit().putString(KEY_HIGHLIGHTED_ACCOUNTS, arr.toString()).apply()
    }

    fun loadCustomGestures(): List<CustomGestureBinding> {
        val raw = prefs.getString(KEY_CUSTOM_GESTURES, "[]") ?: "[]"
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                val ptsArr = obj.getJSONArray("points")
                val pts = (0 until ptsArr.length()).map { pIdx ->
                    val pt = ptsArr.getJSONObject(pIdx)
                    GesturePoint(pt.getDouble("x").toFloat(), pt.getDouble("y").toFloat())
                }
                CustomGestureBinding(
                    template = CustomGestureTemplate(
                        id = obj.getString("id"),
                        label = obj.getString("label"),
                        resampledPoints = pts,
                    ),
                    targetPath = obj.getString("targetPath"),
                    actionLabel = obj.optString("actionLabel", "跳轉資料夾"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomGestures(bindings: List<CustomGestureBinding>) {
        val arr = JSONArray()
        bindings.forEach { b ->
            val ptsArr = JSONArray()
            b.template.resampledPoints.forEach { p ->
                ptsArr.put(JSONObject().put("x", p.x).put("y", p.y))
            }
            arr.put(
                JSONObject()
                    .put("id", b.template.id)
                    .put("label", b.template.label)
                    .put("targetPath", b.targetPath)
                    .put("actionLabel", b.actionLabel)
                    .put("points", ptsArr),
            )
        }
        prefs.edit().putString(KEY_CUSTOM_GESTURES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "cm2explorer_prefs"
        private const val KEY_SOURCE_PARENT = "source_parent_dir"
        private const val KEY_TARGET_FILES = "target_files_dir"
        private const val KEY_DATA_ROOT = "data_root_dir"
        private const val KEY_REQUIRED_FILES = "required_files"
        private const val KEY_AUTO_SNAPSHOT = "auto_snapshot"
        private const val KEY_CONFIRM_SWITCH = "confirm_switch"
        private const val KEY_AUTO_LAUNCH = "auto_launch"
        private const val KEY_GESTURE_O_PASTE = "gesture_o_paste"
        private const val KEY_FIRST_RUN_DONE = "first_run_done"
        private const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
        private const val KEY_LAST_UPDATE_SUMMARY = "last_update_summary"
        private const val KEY_HIGHLIGHTED_ACCOUNTS = "highlighted_accounts"
        private const val KEY_CUSTOM_GESTURES = "custom_gestures"
    }
}
