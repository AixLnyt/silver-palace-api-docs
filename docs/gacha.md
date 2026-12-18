# 白銀之城（Silver Palace）抽卡紀錄 API 文件

![status](https://img.shields.io/badge/status-unofficial-orange)
![game](https://img.shields.io/badge/game-Silver_Palace-8A2BE2)
![platform](https://img.shields.io/badge/platform-PC-blue)
![type](https://img.shields.io/badge/type-API_docs-informational)
![docs](https://img.shields.io/badge/docs-zh--TW_%7C_EN-blue)
![last verified](https://img.shields.io/badge/last_verified-2026--12-brightgreen)
![license](https://img.shields.io/github/license/AixLnyt/silver-palace-api-docs)

**繁體中文** | [English](gacha_en.md)

[← 回到專案首頁](../README.md)

非官方整理 PC 版遊戲內「破幕紀錄」網頁使用的介面：驗證流程、端點、參數、回應結構與限制。內容來自對自己帳號的觀察，以及該頁面前端程式 `gacha.js` 的閱讀，僅供學習與研究。

> [!WARNING]
> 這些是官方**未公開**的介面，可能隨時改版或失效。是否符合遊戲服務條款請自行判斷，風險自負。

> [!CAUTION]
> `ticket`、`sign`、`token` 在有效期內等同帳號的登入憑證。請勿貼到公開場合（Issue、截圖、聊天室）；回報問題時請換成 `<...>` 佔位符號。

> [!NOTE]
> **標記說明**
> - ✅ 已驗證：實際請求得到預期結果，或直接寫在前端程式裡
> - 🔶 推定：由資料或程式碼推得，未直接驗證
> - ❓ 未驗證：只觀察到現象，原因或行為不明
>
> 觀察環境：PC 版、Google 版啟動器（2026-12）。前端程式版本為 `gacha.js?v=d27f4829`。文中所有 `<...>` 皆為佔位符號。

---

## 範圍

本文只涵蓋「破幕紀錄（抽卡歷史）」這一組介面。登入、帳號、遊戲資料、兌換碼等其他介面尚未整理。

## Domains

| Domain | 用途 | 狀態 |
|---|---|---|
| `pd-release-asia-gacha.silverpalacegame.com` | 破幕紀錄網頁與 API | ✅ |
| `cs.elementagames.com` | 客服 / FAQ 網頁（遊戲內開啟） | ✅ 僅觀察到存在，不在本文範圍 |
| `p7m2vn8h.elementagames.com`、`a3f9k2xq.leyuansu.com` | 啟動器資源（橫幅圖片、公告），路徑為 `/lch/...` | 🔶 |
| `launch-server-ob.silverpalacegame.com` | 啟動器伺服器 | ❓ 只在檔案中看到網域 |

---

## 流程總覽

```
遊戲客戶端
   │  1. 打開或切換「破幕類型」時，客戶端產生一條帶 ticket 與 sign 的連結
   ▼
GET /gacha/redirect?...&ticket=<TICKET>&sign=<SIGN>
   │  2a. 驗證成功 → 200，回傳的 HTML 內含 GACHA_ACCESS_TOKEN
   │  2b. 驗證失敗 → 轉址到 /<lang>/gacha?result=<錯誤代碼>（token 為空）
   ▼
GET /server/index.php/gacha/get_list?page=<n>&cursor=<cursor>&t=<ms>
   Authorization: Bearer <TOKEN>
   │  3. 以游標逐頁取得；第 1 頁 cursor 為空字串
   ▼
{ code, data: { log_data[], total_page, next_cursor } }
```

---

## 憑證

> [!IMPORTANT]
> ticket 在遊戲客戶端載入連結後即失效（🔶 推定為單次使用，且約 1.5 分鐘內過期）。必須在客戶端使用它**之前**取得，並在數十秒內換成 token。取得方式見[取得連結的方式](#取得連結的方式)。

| 憑證 | 來源 | 有效期 | 說明 |
|---|---|---|---|
| `ticket` | 客戶端產生，在 redirect 連結中 | ✅ 24 秒內可用；約 1.5 分鐘後失效 | 🔶 推定為單次使用：遊戲瀏覽器載入連結後，同一 ticket 在 1 秒內即失效 |
| `sign` | 同上 | 同 ticket | 32 位十六進位字串，演算法未知 |
| `GACHA_ACCESS_TOKEN` | redirect 成功後的頁面 HTML | ❓ 未量測；實測連續翻頁約 20 秒內正常 | 長度 43 字元；頁面載入時只讀取一次（✅ 前端程式）；🔶 綁定單一破幕類型 |
| Cookie | 無 | — | ✅ 全程未設定任何 cookie，驗證完全靠 Bearer token |

- 🔶 `sign` 應涵蓋 `pool_id` 等連結參數，竄改參數的行為**未測試**。
- 🔶 token 綁定破幕類型的依據：`get_list` 沒有任何卡池參數，但使用某類型的 token 只會得到該類型的紀錄。因此每個類型都需要各自取得一次連結與 token。

---

## 端點

### 1. 驗證並取得 token

```
GET https://pd-release-asia-gacha.silverpalacegame.com/gacha/redirect
```

**Query 參數**

| 參數 | 範例 | 說明 |
|---|---|---|
| `inapp` | `1` | 固定值（遊戲內開啟） |
| `lang` | `c_zhtw` | 語言代碼，✅ 共 12 種，見[語言](#語言) |
| `packtype` | `release` | 固定值 |
| `pool_id` | `2001` | 破幕類型編號，見[卡池編號](#卡池編號) |
| `region` | `asia` | 固定值 |
| `role_id` | `<UID>` | 角色 UID，數字，與遊戲畫面左下角顯示的相同 |
| `ticket` | `<32 hex>` | 短效憑證 |
| `timeoffset` | `28800` | 時區偏移秒數（UTC+8） |
| `timestamp` | `<unix 秒>` | ticket 產生時間，可用來判斷 ticket 的新舊 |
| `udid` | `<36 hex>` | 裝置識別碼 |
| `user_id` | `<帳號 ID>` | 平台帳號 ID，英數字串 |
| `world_id` | `<數字>` | 伺服器編號 |
| `sign` | `<32 hex>` | 簽名 |

**回應**

| 情況 | 行為 |
|---|---|
| ✅ 成功 | HTTP 200，最終網址仍為 `/gacha/redirect`，HTML 內含 `GACHA_ACCESS_TOKEN` |
| ✅ 失敗 | 轉址到 `/<lang>/gacha?result=<錯誤代碼>`，頁面中 `GACHA_ACCESS_TOKEN` 為空字串 |

**錯誤代碼（`result`）**

前端程式會在網址帶有 `result` 且不是 `success` 時，直接顯示對應訊息並停止，不再呼叫 API。

| 值 | 意義 | 狀態 |
|---|---|---|
| `invalid_ticket` | 登入驗證失敗（ticket 過期或已被使用） | ✅ 實際遇過 |
| `invalid_sign` | 簽名有誤（例如連結被截斷或改動） | ✅ 實際遇過 |
| `invalid_lang` | 語言參數有誤 | 前端程式列出，未遇過 |
| `invalid_params` | 參數有誤 | 前端程式列出，未遇過 |
| `invalid_time` | 時間有誤 | 前端程式列出，未遇過；❓ 觸發條件不明 |
| `gacha_login_expired` | 登入已過期 | 前端程式列出；也會出現在 `get_list` 的 `desc` |

### 2. 紀錄頁面與注入變數

```
GET https://pd-release-asia-gacha.silverpalacegame.com/<lang>/gacha
```

伺服器在 HTML 中注入下列全域變數，前端程式（`/static/gacha/gacha.js`）據此呼叫 API：

```js
GACHA_LANG         = "c_zhtw"
GACHA_LIST_URL     = "/server/index.php/gacha/get_list"
GACHA_ACCESS_TOKEN = "<TOKEN>"          // 驗證失敗時為 ""
GACHA_PAGE_PATH    = "/c_zhtw/gacha"
```

另外前端程式還會讀取 `GACHA_GAMEPAD_ENABLED`（布林）與 `GAMEPAD_TYPE`（`XBOX` 或 `PS`），用於手把操作的按鍵提示，與資料無關。

### 3. 取得紀錄列表

```
GET https://pd-release-asia-gacha.silverpalacegame.com/server/index.php/gacha/get_list
```

**Query 參數**

| 參數 | 說明 |
|---|---|
| `page` | 頁碼，從 `1` 開始 |
| `cursor` | 分頁游標。第 1 頁傳空字串；之後傳入上一頁回應的 `next_cursor` |
| `t` | 毫秒時間戳，✅ 前端用作避免快取 |

**Headers**

```
Authorization: Bearer <TOKEN>
Referer: https://pd-release-asia-gacha.silverpalacegame.com/c_zhtw/gacha
User-Agent: <一般瀏覽器 UA>
```

✅ 以上三個標頭可以成功。前端程式只明確設定 `Authorization`，其餘由瀏覽器自動帶上；省略 `Referer` 或 `User-Agent` 是否仍可行未測試。

**範例請求**

```bash
curl 'https://pd-release-asia-gacha.silverpalacegame.com/server/index.php/gacha/get_list?page=1&cursor=&t=1700000000000' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Referer: https://pd-release-asia-gacha.silverpalacegame.com/c_zhtw/gacha' \
  -H 'User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36'
```

**回應結構**（數值為示意）

```json
{
  "code": 0,
  "data": {
    "log_data": [
      {
        "date": "<YYYY-MM-DD HH:mm:ss>",
        "item_type_name": "<項目類型>",
        "item_name": "<名稱>",
        "level": 0,
        "pool_type_name": "<破幕類型>"
      }
    ],
    "total_page": 12,
    "next_cursor": "<opaque>"
  }
}
```

**`log_data[]` 欄位**

| 欄位 | 說明 |
|---|---|
| `date` | 破幕時間。前端不做任何轉換，直接顯示，因此是伺服器已格式化好、以伺服器時區表示的字串（✅ 前端程式） |
| `item_type_name` | 項目類型。✅ 觀察到「動機」與「角色」兩類 |
| `item_name` | 項目名稱 |
| `level` | 稀有度代碼（見下） |
| `pool_type_name` | 破幕類型名稱，例如「限時劇目」 |

**`level` 稀有度**

前端以 `level` 當索引，對應到下列樣式名稱（✅ 前端程式的 `levelClasses`）；超出範圍時視為 `normal`。

| 值 | 樣式名稱 | 意義 |
|---|---|---|
| `0` | `normal` | 三星 |
| `1` | `purple` | 四星 |
| `2` | `purple-up` | 四星 UP |
| `3` | `yellow` | 五星 |
| `4` | `yellow-up` | 五星 UP |

✅ 實際紀錄中，`2` 與 `4` 只出現在限時類型；同一項目在固定類型為 `1`、在限時類型 UP 時為 `2`（樣本中 `4` 的筆數較少）。🔶 星級數字依紀錄分布與公開資料推定。

**失敗回應**

前端判斷成功的條件是：HTTP 狀態正常、`code === 0`、且有 `data`。失敗時依序用 `desc`、`message` 當作訊息代碼，都沒有則顯示「網路繁忙」。

| `code` | `desc` | 情況 |
|---|---|---|
| `-7399` | `gacha_login_expired` | ✅ 沒帶 token、token 無效或已過期 |

### 4. 靜態資源

```
GET /static/gacha/gacha.js?v=<hash>
GET /static/gacha/gacha.css?v=<hash>
```

---

## 前端行為

整理自 `gacha.js`，有助於理解 API 的使用方式：

1. 頁面載入時讀取 `GACHA_LANG`（缺省為 `c_en`）與 `GACHA_ACCESS_TOKEN`。
2. 若網址帶有 `result` 且不是 `success`，顯示錯誤訊息並停止，不呼叫 API。
3. 呼叫 `get_list` 取第 1 頁，並只從**第 1 頁**的 `total_page` 取得總頁數。
4. 每取得一頁，就把該頁的 `next_cursor` 記為下一頁的游標，因此**必須依序翻頁**。
5. 顯示第 1 頁後，會預先抓取目前頁之後的 3 頁，並快取已取得的頁面。
6. 表格只用到 `item_type_name`、`item_name`、`pool_type_name`、`date` 與 `level` 五個欄位。

---

## 卡池編號

遊戲介面「破幕類型」下拉選單的項目與 `pool_id` 對應如下：

| `pool_id` | 破幕類型 | English | 用途 | 狀態 |
|---|---|---|---|---|
| `2001` | 限時劇目 | Limited-Time Repertoire | 限定角色池 | ✅ |
| `3001` | 限時獨白 | Limited-Time Monologue | 限定武器池 | ✅ |
| `1001` | 固定劇目 | Standard Repertoire | 常駐角色池 | ✅ |
| `1002` | 固定獨白 | Standard Monologue | 常駐武器池 | ✅ |
| `4001` | 首演劇目 | Debut Performance | 新手角色池 | ✅ |

- ✅ 表示該類型的連結與遊戲畫面（選單顯示的類型、連結中的 `pool_id`）已經對照過。
- 「用途」欄為補充說明，並非 API 回傳的資料。
- ✅ `4001` 已由連結中的 `pool_id` 與實際紀錄驗證。尚未完成首演劇目的帳號，選單會顯示該項目；**完成後下拉選單只剩其餘 4 項**，無法再查看該類型的紀錄。
- 實際名稱以回應中的 `pool_type_name` 為準。

---

## 資料欄位與限制

| 項目 | 說明 |
|---|---|
| 每頁筆數 | ✅ 5 筆 |
| 分頁方式 | ✅ 游標式，必須依序翻頁，無法直接跳到第 N 頁 |
| 保存期限 | ✅ 可查詢最近 6 個月的破幕歷史紀錄 |
| 資料延遲 | ✅ 歷史紀錄查詢約有1小時左右延遲 |
| 時區 | ✅ 顯示的時間以帳號所在伺服器的時區為準 |
| 排序 | ✅ 由新到舊 |
| 十連批次 | ✅ 同一次十連的 10 筆 `date` 完全相同，回應中沒有唯一 ID，批次內的先後順序無法還原 |
| 名稱語言 | ✅ `pool_type_name`、`item_name` 等名稱隨 `lang` 變動，合併不同語言的資料時需要注意 |

> 因為沒有唯一 ID，合併多次取得的資料時，不能只用時間與名稱去重。建議以「相同 `date`、`item_type_name`、`item_name`、`level` 的第幾筆」作為輔助鍵。

---

## 語言

`lang` 與頁面路徑 `/<lang>/gacha` 共有 12 種代碼（✅ 前端程式內建 12 組文字）。遊戲語言選單同樣是 12 項。

| `lang` | 遊戲語言選單 | 頁面標題 | 狀態 |
|---|---|---|---|
| `c_zh` | 简体中文 | 破幕记录 | ✅ |
| `c_zhtw` | 繁體中文 | 破幕紀錄 | ✅ |
| `c_en` | English | Revelation Records | ✅ |
| `c_ja` | 日本語 | 撃幕履歴 | ✅ |
| `c_ko` | 한국어 | 개막 기록 | ✅ |
| `c_fr` | Français | Historique des révélations | ✅ |
| `c_de` | Deutsch | Enthüllungsprotokoll | ✅ |
| `c_ru` | Русский | История откровений | ✅ |
| `c_th` | ภาษาไทย | ประวัติเปิดม่านความจริง | ✅ |
| `c_es` | Español LATAM | Registros de Revelaciones | ✅ |
| `c_pt` | Português brasileiro | Histórico de Revelações | ✅ |
| `c_id` | Bahasa Indonesia | Riwayat Revelation | ✅ |

12 種語言均已與遊戲語言選單對照確認。

---

## 取得連結的方式

ticket 在連結被客戶端載入後即失效，所以必須在客戶端使用它**之前**取得。以下是已知的概念性做法：

1. **讓遊戲瀏覽器載入失敗**：用系統代理設定讓該網域連不上，內嵌瀏覽器會把完整連結顯示在錯誤文字中（✅ 已驗證，錯誤訊息為 `ERR_PROXY_CONNECTION_FAILED`）。複製後須在數十秒內使用。
2. **攔截 HTTPS 流量**：以可解密的代理或金鑰記錄方式，取得瀏覽器實際送出的請求。🔶 尚未驗證遊戲是否接受。
3. **讀取本機快取 / 歷史**：✅ 內嵌瀏覽器的 `History` 與快取確實會記錄連結，但此時 ticket 已被使用，只能看到網址格式，**無法用來換 token**。

> 錯誤畫面的文字中，`&reg` 與 `&times` 會被顯示成 `®` 與 `×`（例如 `®ion=`、`×tamp=`），使用前需還原成 `&region=`、`&timestamp=`。

---

## 術語對照

破幕相關詞彙取自頁面前端程式與遊戲選單的官方文字。

| 中文 | English | 日本語 | 來源 |
|---|---|---|---|
| 破幕紀錄 | Revelation Records | 撃幕履歴 | ✅ 前端程式 |
| 破幕 | Revelation | 撃幕 | ✅ 前端程式 |
| 破幕類型 | Revelation Type | 撃幕タイプ | ✅ 前端程式 |
| 破幕時間 | Revelation Time | 撃幕時刻 | ✅ 前端程式 |
| 限時劇目 | Limited-Time Repertoire | 期間限定演目 | ✅ 遊戲選單 |
| 限時獨白 | Limited-Time Monologue | 期間限定モノローグ | ✅ 遊戲選單 |
| 固定劇目 | Standard Repertoire | 常設演目 | ✅ 遊戲選單 |
| 固定獨白 | Standard Monologue | 常設モノローグ | ✅ 遊戲選單 |
| 首演劇目 | Debut Performance | 初舞台の演目 | ✅ 遊戲選單與回應；完成後不在選單中 |
| 動機 | Motive | モーティヴ | ✅ 回應的 `item_type_name`；即武器 |
| 角色 | Character | キャラクター | ✅ 回應的 `item_type_name` |

---

## 已知限制與待確認

- ❓ `token` 的有效期、是否只能使用一次
- ❓ `ticket` 是否為嚴格單次使用，或只是有效期很短
- 🔶 成功取得一次紀錄後，再次取得常回傳 `invalid_ticket`，重新開啟遊戲後恢復（實測觀察，原因未確認）
- ❓ `sign` 涵蓋的欄位與演算法
- ❓ `invalid_time` 的觸發條件
- ❓ 手機版與模擬器版是否使用相同介面

歡迎以 Issue 或 PR 補充。回報時請先把 `ticket`、`sign`、`token`、`udid`、`user_id`、`role_id` 換成佔位符號。

---

## 免責聲明

- 本文為非官方整理，與遊戲開發商、發行商無關。
- 這些是官方未公開的介面，可能隨時變更。是否符合遊戲服務條款，請自行判斷，風險自負。
- 本文只涉及**自己帳號**的資料。請勿用於存取他人帳號，也請避免高頻率請求。
- 如開發商或發行商要求，將配合調整或下架。

---

## 授權

本文件採用 [MIT License](../LICENSE)。遊戲名稱、商標及相關內容的權利屬於其權利人，不在本授權範圍內。
