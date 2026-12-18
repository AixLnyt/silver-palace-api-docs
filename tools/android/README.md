# 破幕紀錄匯出（sp-gacha-export）

《白銀之城》破幕紀錄（抽卡歷史）的非官方匯出工具，Android 版。從遊戲內嵌瀏覽器的錯誤畫面複製文字，自動取出連結、抓取全部分頁，並儲存為 JSON。

API 的運作方式見[抽卡紀錄 API 文件](../../docs/gacha.md)。

> [!WARNING]
> 本專案與遊戲官方無關，並非官方工具。連結內的 `ticket`、`sign` 在有效期內等同登入憑證，請勿公開貼出。本 App 不儲存憑證，僅在記憶體中使用，且只會連線到 `silverpalacegame.com` 網域。

## 使用方式

1. 安裝 [Rethink](https://github.com/celzero/rethink-app)，於「防火牆 → 網域規則」新增並封鎖 `pd-release-asia-gacha.silverpalacegame.com`，回首頁按「開始」啟動。
   在 Rethink 的「應用程式」清單找到本 App，設為略過（Bypass），否則本 App 的連線也會被封鎖。
2. 完全關閉遊戲後重開，打開破幕紀錄，畫面會顯示「網頁無法使用」。
3. 長按該段文字，全選並複製。整段複製即可，不必手動整理。
4. 切回本 App。App 會自動讀取剪貼簿並抓取；也可以貼在輸入框後按「開始」。
5. 顯示「抓取成功」後，按「儲存 JSON」選擇儲存位置。
6. 匯出完成後，關閉 Rethink 的封鎖。

每個破幕類型需要各複製一次。連結只能使用一次，失敗時請回遊戲重新打開破幕紀錄。

## 匯出格式

見[匯出格式說明](../../docs/export-format.md)。

## 建置

推送到 GitHub 後，GitHub Actions 會自動建置除錯版 APK：於 Actions 頁面下載 artifact；若推送 `v` 開頭的標籤（例如 `v0.1.0`），APK 會附在 Releases。

本機建置需要 JDK 17 與 Android SDK，在本目錄執行 `gradle assembleDebug`。

## 授權

MIT，詳見[專案授權](../../LICENSE)。
