# 匯出 JSON 格式

```json
{
  "schema_version": "1.0",
  "game": "silver-palace",
  "source": { "app": "sp-gacha-export", "app_version": "0.1.0", "platform": "android" },
  "exported_at": "2026-12-18T10:00:00+08:00",
  "uid": "<role_id>",
  "lang": "c_zhtw",
  "pool_id": 2001,
  "date_timezone": "server",
  "total": 1,
  "records": [
    {
      "date": "2026-12-17 12:24:48",
      "pool_type_name": "限時劇目",
      "item_type_name": "角色",
      "item_name": "法索",
      "level": 2,
      "occ": 1
    }
  ]
}
```

| 欄位 | 說明 |
|---|---|
| `source.platform` | 產生檔案的平台：`android` 或 `windows` |
| `uid` | 帳號的 `role_id` |
| `lang` | 取得資料時的語言代碼，名稱會隨語言變動 |
| `pool_id` | 卡池編號 |
| `date_timezone` | `date` 為伺服器時區，未做轉換 |
| `records` | 由新到舊，欄位名稱沿用 API 回應 |
| `level` | 稀有度代碼，意義見 API 文件 |
| `occ` | 相同 `date`、類型、名稱、`level` 的第幾筆。API 沒有唯一 ID，合併資料時以此去重 |

Android 版與 Windows 版匯出的檔案使用同一種格式（`schema_version` 1.0）。Android 每次匯出一個檔案；Windows 版會與同卡池的舊檔合併、累積保存。

檔案不包含 `ticket`、`token`、`sign`、`user_id`、`udid`。

