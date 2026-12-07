# 05. Android 13+（小米平板）與 Shizuku 整合設計注意事項

> **適用機型**：小米平板 Note / MIUI / HyperOS（Android 13 / 14 / 15+）  
> **目標路徑**：`/storage/emulated/0/Android/data/com.madhead.tos.zh.ex/files`（或 `com.medhead.tos.zh.ex`）

---

## 一、為什麼小米平板 Android 13+ 不能只靠傳統權限或 SAF？

| Android 版本 | 適用機制 | 說明 |
| :--- | :--- | :--- |
| **Android 5.0 ～ 10**（如 SM-T713 LineageOS 16、OPPO R11s Plus） | `DirectFile`（`READ/WRITE_EXTERNAL_STORAGE`） | 授權後可直接透過 `java.io.File` 讀寫 `Android/data/.../files`，不需 Shizuku。 |
| **Android 11 ～ 12** | `MANAGE_EXTERNAL_STORAGE` + `SAF`（`ACTION_OPEN_DOCUMENT_TREE`） | 針對 `Android/data/com.madhead.tos.*/files` 單獨進行一次 SAF 授權即可長期讀寫。 |
| **Android 13 ～ 15+**（如小米平板 Note） | **Shizuku API（`UserService` / Shell UID 2000）** | Google 封鎖 `Files` App 對 `Android/data` 的選取與一般 `File` API 存取，必須透過 **Shizuku 無線偵錯授權** 取得 Shell 層級 I/O 能力（免 Root）。 |

---

## 二、改用 `cm2explorer` 搭配 Shizuku 必須留意的 5 大設計要點

### 1. 保留檔案擁有者（UID / inode）— 最關鍵！
- Shizuku 的 `UserService` 是以 `shell`（UID `2000`）身分執行。
- **風險**：若直接刪除原本遊戲建立的 `MPPB.dat` 再重新寫入新檔，新檔案的擁有者會變成 `shell` 而非《神魔之塔》App 的 `u0_aXXX`，在部分 Android 13/14 FUSE 掛載下可能導致遊戲無法回寫存檔。
- **解法（設計規範）**：在 `ShizukuStorageAdapter` 覆蓋既有 `MPPB.dat` / `MPPB.dat.n12` 時，優先採用**就地截斷覆寫（`truncate + write` 原檔案或 `cat src > dst`）**或顯式保留權限 `chmod 660`，確保《神魔之塔》可正常讀寫進度。

### 2. 小米 MIUI / HyperOS 系統專屬權限陷阱
1. **開發者選項必須開齊 2 項**：
   - 「無線偵錯」（用於免電腦啟動 Shizuku）
   - **「USB 偵錯（安全設定）」**：小米系統若未開啟此項，透過 Shizuku 進行跨 App 權限操作或模擬授權容易失敗。
2. **省電策略與背景凍結**：
   - 必須將 **Shizuku** 與 **cm2explorer** 的省電策略皆設為「無限制」並開啟「自啟動」，避免玩完一輪神魔切換回來時 Shizuku 服務已被小米系統殺掉。
3. **通知樣式建議**：
   - 進行無線偵錯配對輸入 6 位數配對碼時，小米「原生通知樣式」比「MIUI 樣式」更容易正常顯示輸入框。

### 3. 雙開空間 / 多使用者路徑差異
- 若小米平板有開啟「手機雙開」或「第二空間」，遊戲資料夾可能不在 `/storage/emulated/0/Android/data/...`，而是在 `/storage/emulated/999/Android/data/...`。
- 本工具設定頁支援**手動指定目標路徑**與動態掃描，可自由對應不同 User ID 路徑。

### 4. 架構無痛接軌設計（已於 `v0.2.5` 實作並實機驗證通過）
- `:core` 業務邏輯（`OneTapSwitchUseCase`、`SnapshotManager`、`LocalHistoryLogger`、`FileOperationsUseCase`）全數透過 `StoragePort` 介面運作，與底層實作完全解耦。
- 已於 `app/` 實作 `ShizukuManager` + `IShizukuFileService`（純 Kotlin Binder IPC）+ `ShizukuFileUserService`（Shell UID 2000，覆蓋既有遊戲檔時採就地截斷寫入保留 UID/inode）並注入 `HybridStoragePort`，讓《一鍵切換》、《目標回寫》、《手勢跳轉》與《自動快照》在 Android 13～15 / 小米 HyperOS 2.0（Redmi Pad SE）可直接透過 Shizuku 操作 `Android/data`。

### 5. APK 版《神魔之塔》套件名稱識別
- Google Play 版通常為 `com.madhead.tos.zh`；APK 獨立安裝版可能為 `com.madhead.tos.zh.ex` 或 `com.medhead.tos.zh.ex`。
- 自 `v0.2.1` 起已同時於 `AndroidManifest.xml` `<queries>` 與 `PermissionHelper` 支援上述全部套件名稱與 `Android/data/*tos*` 動態掃描。
