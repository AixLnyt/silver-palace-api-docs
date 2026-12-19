# 白銀之城（Silver Palace）非官方工具與文件

![status](https://img.shields.io/badge/status-unofficial-orange)
![game](https://img.shields.io/badge/game-Silver_Palace-8A2BE2)
![docs](https://img.shields.io/badge/docs-zh--TW_%7C_EN-blue)
![last verified](https://img.shields.io/badge/last_verified-2026--12-brightgreen)
![license](https://img.shields.io/github/license/AixLnyt/silver-palace-toolkit)

**繁體中文** | [English](README_en.md)

非官方整理《白銀之城》遊戲內網頁介面的運作方式，並提供對應的匯出工具。內容來自對自己帳號的觀察，僅供學習與研究。

> [!WARNING]
> 這些是官方**未公開**的介面，可能隨時改版或失效。本專案與遊戲官方無關，是否符合遊戲服務條款請自行判斷，風險自負。

> [!CAUTION]
> `ticket`、`sign`、`token` 在有效期內等同帳號的登入憑證。請勿貼到公開場合（Issue、截圖、聊天室）；回報問題時請換成 `<...>` 佔位符號。

## 內容

| 項目 | 說明 | 狀態 |
|---|---|---|
| [抽卡紀錄 API 文件](docs/gacha.md)（[English](docs/gacha_en.md)） | 破幕紀錄的驗證流程、端點、參數、回應結構與限制 | ✅ 已完成 |
| [Android 匯出 App](tools/android/) | 從遊戲錯誤畫面複製文字，自動抓取並匯出 JSON | ✅ 已實測（搭配 Rethink）；🚧 內建攔截尚未實測 |
| [匯出 JSON 格式](docs/export-format.md) | 兩個匯出工具共用的檔案格式 | ✅ 已定義 |
| [Windows 匯出腳本](tools/windows/) | PowerShell 腳本，匯出 JSON | 🚧 輸出格式已更新，尚未實測 |
| 帳號遊戲資料 | 其他端點的取得方式與文件 | ❌ 尚未開始 |

狀態標記：✅ 已完成 / 支援、🚧 開發中、❌ 不支援 / 未完成。（`docs/` 內的文件另以 ✅ 已驗證、🔶 推定、❓ 未驗證標示資訊的可靠程度。）

## 下載

- **Android App**：至[最新版下載頁](https://github.com/AixLnyt/silver-palace-toolkit/releases/tag/latest)下載 `sp-gacha-export.apk`（每次更新自動建置）。安裝時需允許安裝未知來源的應用程式。
- **Windows 腳本**：[`tools/windows/sp_gacha.ps1`](tools/windows/sp_gacha.ps1)，使用方式見[說明](tools/windows/README.md)。

## 專案結構

```
.
├── docs/            API 文件與匯出格式說明
├── tools/
│   ├── android/     Android 匯出 App（Kotlin）
│   └── windows/     Windows 匯出腳本（PowerShell）
└── .github/workflows/   Android 自動建置
```

## 授權

[MIT License](LICENSE)。遊戲名稱、商標及相關內容的權利屬於其權利人，不在本授權範圍內。
