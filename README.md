# cm2explorer

無廣告、純淨離線優先的 Android 檔案管理與一鍵複製貼上快速切換工具（支援 Android 5.0 ～ 15+）。

## 核心功能

- **一鍵切換中心**：自選第 1 分頁帳號母資料夾，點選帳號卡片自動快照備份原檔案並原子複製 `MPPB.dat` 與 `MPPB.dat.n12`，附帶 SHA-256 校驗與失敗自動回滾。
- **目標回寫母資料**：當遊戲目錄產出較新進度時，可一鍵比對時間戳並將較新的目標檔案回寫覆蓋至指定母資料夾帳號（回寫前同樣自動建立快照）。
- **經典檔案管理 + 手勢快捷**：多標籤頁、網格/列表切換、多選複製/剪下/軟刪除/改名，支援畫 **`一`** 跳轉帳號母資料夾、畫 **`O`** 跳轉遊戲 `files/` 並自動提示貼上覆蓋。
- **可復原性與本機紀錄**：每次操作自動記錄於本機 `cm2_switch_log.csv` 與 `cm2_switch_log.md`，支援覆蓋前快照還原與 `.cm2_trash` 軟刪除回收筒。
- **全版本儲存與 Shizuku 支援**：相容 Android 5.0～10 直接檔案存取、Android 11～12 SAF，並於 `v0.2.5` 整合 **Shizuku API 與 UserService**（支援 Android 13～15+ / 小米 HyperOS `Android/data` 讀寫與就地截斷覆寫保留 UID/inode）。
- **關於 APP 與更新檢查**：支援手動檢查與啟動時自動檢查 GitHub Releases 新版本。

## 建置與自動化測試

```bash
cd android
./gradlew :core:test :app:assembleDebug
```

設計與交接文件詳見 `docs/` 目錄（含開發者架構/交接工作日誌 `01`～`06`，以及一般使用者圖文操作手冊 `cm2explorer_一般使用者操作手冊.docx` / `.pdf`）。
