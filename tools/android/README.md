# 破幕紀錄匯出（sp-gacha-export）

《白銀之城》破幕紀錄（抽卡歷史）的非官方匯出工具，Android 版。從遊戲內嵌瀏覽器的錯誤畫面複製文字，自動取出連結、抓取全部分頁，並儲存為 JSON。

API 的運作方式見[抽卡紀錄 API 文件](../../docs/gacha.md)。

> [!WARNING]
> 本專案與遊戲官方無關，並非官方工具。連結內的 `ticket`、`sign` 在有效期內等同登入憑證，請勿公開貼出。本 App 不儲存憑證，僅在記憶體中使用，且只會連線到 `silverpalacegame.com` 網域。

## 使用方式

1. 開啟本 App，按「開始攔截」，第一次需同意系統的 VPN 提示。
   攔截只作用於《白銀之城》這個 App（預設套件名稱 `com.elementagames.silverpalace.google`，其他安裝來源可在欄位修改），本 App 與其他 App 不受影響。手機一次只能開一個 VPN，若 Rethink 正在執行請先停止。
2. 完全關閉遊戲後重開，打開破幕紀錄，畫面會顯示「網頁無法使用」。
3. 長按該段文字，全選並複製。整段複製即可，不必手動整理。
4. 切回本 App。App 會自動讀取剪貼簿並抓取；也可以貼在輸入框後按「開始抓取」。
5. 顯示「抓取成功」後，攔截會自動停止。按「儲存 JSON」選擇儲存位置。

每個破幕類型需要各複製一次（重新按「開始攔截」）。連結只能使用一次，失敗時請回遊戲重新打開破幕紀錄。

## 攔截原理

內建的攔截是一個只作用於遊戲 App 的本機 VPN，且只路由虛擬 DNS 位址：遊戲查詢抽卡網域時，回覆 `0.0.0.0`；其他查詢轉給原本的 DNS；其餘流量完全不經過本 App。遊戲內嵌瀏覽器因此連不上抽卡網域，並在錯誤畫面顯示完整連結。

此功能需要 `QUERY_ALL_PACKAGES` 權限，用來確認遊戲已安裝並只對它套用攔截。App 不會上傳任何資料，只會連線到 `silverpalacegame.com`。

### 替代做法：使用 Rethink

也可以不用內建攔截，改用 [Rethink](https://github.com/celzero/rethink-app)：在「應用程式」找到《白銀之城》，點「網域規則」，新增 `pd-release-asia-gacha.silverpalacegame.com` 並選「攔截」，再回首頁按「啟動」。規則請只設在遊戲上，不要設成全域規則：全域規則會連本 App 一起擋住，實測「繞過」、「無條件放行」、「排除」都無法解決。

## 匯出格式

見[匯出格式說明](../../docs/export-format.md)。

## 建置

推送到 GitHub 後，GitHub Actions 會自動建置除錯版 APK：於 Actions 頁面下載 artifact；若推送 `v` 開頭的標籤（例如 `v0.1.0`），APK 會附在 Releases。

本機建置需要 JDK 17 與 Android SDK，在本目錄執行 `gradle assembleDebug`。

## 授權

MIT，詳見[專案授權](../../LICENSE)。
