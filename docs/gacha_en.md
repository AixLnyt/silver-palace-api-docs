# Silver Palace (白銀之城) Gacha Record API Docs

![status](https://img.shields.io/badge/status-unofficial-orange)
![game](https://img.shields.io/badge/game-Silver_Palace-8A2BE2)
![platform](https://img.shields.io/badge/platform-PC-blue)
![type](https://img.shields.io/badge/type-API_docs-informational)
![docs](https://img.shields.io/badge/docs-zh--TW_%7C_EN-blue)
![last verified](https://img.shields.io/badge/last_verified-2026--12-brightgreen)
![license](https://img.shields.io/github/license/AixLnyt/silver-palace-api-docs)

[繁體中文](gacha.md) | **English**

[← Back to the project home](../README_en.md)

An unofficial write-up of the endpoints behind the in-game "Revelation Records" (破幕紀錄) page: authentication flow, endpoints, parameters, response structure, and limits. Based on observing the author's own account and on reading the page's front-end script `gacha.js`, for learning and research only.

> [!WARNING]
> These endpoints are **not publicly documented** by the publisher and may change or stop working at any time. Whether using them complies with the game's terms of service is for you to judge, at your own risk.

> [!CAUTION]
> A `ticket`, `sign`, or `token` is equivalent to the account's login credential while it is valid. Never post one publicly (issues, screenshots, chat). When reporting problems, replace them with `<...>` placeholders.

> [!NOTE]
> **Legend**
> - ✅ Verified: the request was made and behaved as described, or it is stated directly in the front-end script
> - 🔶 Inferred: deduced from data or code, not directly verified
> - ❓ Unverified: observed, but the cause or behavior is unclear
>
> Observed on: PC client, Google launcher build (2026-12). Front-end script version: `gacha.js?v=d27f4829`. Every `<...>` is a placeholder.

---

## Scope

This document covers only the Revelation Records (gacha history) endpoints. Login, account, game data, and redeem-code endpoints are not documented yet.

## Domains

| Domain | Purpose | Status |
|---|---|---|
| `pd-release-asia-gacha.silverpalacegame.com` | Revelation Records web page and API | ✅ |
| `cs.elementagames.com` | Customer service / FAQ pages (opened in-game) | ✅ Seen only; out of scope |
| `p7m2vn8h.elementagames.com`, `a3f9k2xq.leyuansu.com` | Launcher resources (banner images, announcements) under `/lch/...` | 🔶 |
| `launch-server-ob.silverpalacegame.com` | Launcher server | ❓ Domain seen in files only |

---

## Flow Overview

```
Game client
   │  1. Opening or switching the "Revelation Type" makes the client build
   │     a link carrying a ticket and a sign
   ▼
GET /gacha/redirect?...&ticket=<TICKET>&sign=<SIGN>
   │  2a. Valid   → 200, the returned HTML contains GACHA_ACCESS_TOKEN
   │  2b. Invalid → redirect to /<lang>/gacha?result=<error> (token is empty)
   ▼
GET /server/index.php/gacha/get_list?page=<n>&cursor=<cursor>&t=<ms>
   Authorization: Bearer <TOKEN>
   │  3. Cursor-based paging; the first page uses an empty cursor
   ▼
{ code, data: { log_data[], total_page, next_cursor } }
```

---

## Credentials

> [!IMPORTANT]
> A ticket stops working once the game client loads the link (🔶 likely single-use, and it expires within about 1.5 minutes). It must be captured **before** the client uses it and exchanged for a token within a few dozen seconds. See [Obtaining the Link](#obtaining-the-link).

| Credential | Source | Lifetime | Notes |
|---|---|---|---|
| `ticket` | Built by the client, in the redirect link | ✅ Worked at 24 s; failed after about 1.5 min | 🔶 Likely single-use: once the game's browser loads the link, the same ticket fails within 1 s |
| `sign` | Same | Same as ticket | 32 hex characters; algorithm unknown |
| `GACHA_ACCESS_TOKEN` | HTML of the page after a successful redirect | ❓ Not measured; paging for about 20 s worked | 43 characters; read only once at page load (✅ front-end script); 🔶 bound to a single Revelation Type |
| Cookie | None | — | ✅ No cookies were set at any point; authentication relies on the Bearer token only |

- 🔶 `sign` presumably covers link parameters such as `pool_id`. What happens when parameters are altered was **not tested**.
- 🔶 Why the token appears bound to a Revelation Type: `get_list` has no pool parameter, yet a token obtained for one type returns only that type's records. A separate link and token are therefore needed for each type.

---

## Endpoints

### 1. Validate and obtain a token

```
GET https://pd-release-asia-gacha.silverpalacegame.com/gacha/redirect
```

**Query parameters**

| Parameter | Example | Description |
|---|---|---|
| `inapp` | `1` | Fixed (opened inside the game) |
| `lang` | `c_zhtw` | Language code. ✅ 12 values, see [Languages](#languages) |
| `packtype` | `release` | Fixed |
| `pool_id` | `2001` | Revelation Type ID, see [Pool IDs](#pool-ids) |
| `region` | `asia` | Fixed |
| `role_id` | `<UID>` | Character UID (numeric), same as shown at the bottom-left of the game screen |
| `ticket` | `<32 hex>` | Short-lived credential |
| `timeoffset` | `28800` | Timezone offset in seconds (UTC+8) |
| `timestamp` | `<unix seconds>` | When the ticket was created; useful for judging how fresh it is |
| `udid` | `<36 hex>` | Device identifier |
| `user_id` | `<account ID>` | Platform account ID, alphanumeric |
| `world_id` | `<number>` | Server ID |
| `sign` | `<32 hex>` | Signature |

**Response**

| Case | Behavior |
|---|---|
| ✅ Success | HTTP 200, final URL stays `/gacha/redirect`, HTML contains `GACHA_ACCESS_TOKEN` |
| ✅ Failure | Redirect to `/<lang>/gacha?result=<error>`; `GACHA_ACCESS_TOKEN` in the page is an empty string |

**Error codes (`result`)**

When the URL carries a `result` other than `success`, the front-end script shows the matching message and stops, without calling the API.

| Value | Meaning | Status |
|---|---|---|
| `invalid_ticket` | Login verification failed (ticket expired or already used) | ✅ Encountered |
| `invalid_sign` | Signature error (for example, the link was truncated or modified) | ✅ Encountered |
| `invalid_lang` | Invalid language parameter | Listed in the script, not encountered |
| `invalid_params` | Invalid parameters | Listed in the script, not encountered |
| `invalid_time` | Time error | Listed in the script, not encountered; ❓ trigger unknown |
| `gacha_login_expired` | Login expired | Listed in the script; also appears as `desc` from `get_list` |

### 2. Record page and injected variables

```
GET https://pd-release-asia-gacha.silverpalacegame.com/<lang>/gacha
```

The server injects these globals into the HTML. The front-end script (`/static/gacha/gacha.js`) uses them to call the API:

```js
GACHA_LANG         = "c_zhtw"
GACHA_LIST_URL     = "/server/index.php/gacha/get_list"
GACHA_ACCESS_TOKEN = "<TOKEN>"          // "" when validation failed
GACHA_PAGE_PATH    = "/c_zhtw/gacha"
```

The script also reads `GACHA_GAMEPAD_ENABLED` (boolean) and `GAMEPAD_TYPE` (`XBOX` or `PS`) for controller button hints; they are unrelated to the data.

### 3. Get record list

```
GET https://pd-release-asia-gacha.silverpalacegame.com/server/index.php/gacha/get_list
```

**Query parameters**

| Parameter | Description |
|---|---|
| `page` | Page number, starting at `1` |
| `cursor` | Paging cursor. Empty string for page 1; afterwards, the `next_cursor` from the previous response |
| `t` | Millisecond timestamp; ✅ the front end uses it as a cache buster |

**Headers**

```
Authorization: Bearer <TOKEN>
Referer: https://pd-release-asia-gacha.silverpalacegame.com/c_zhtw/gacha
User-Agent: <a regular browser UA>
```

✅ These three headers worked. The front-end script explicitly sets only `Authorization`; the browser adds the rest by itself. Whether `Referer` or `User-Agent` can be omitted was not tested.

**Example request**

```bash
curl 'https://pd-release-asia-gacha.silverpalacegame.com/server/index.php/gacha/get_list?page=1&cursor=&t=1700000000000' \
  -H 'Authorization: Bearer <TOKEN>' \
  -H 'Referer: https://pd-release-asia-gacha.silverpalacegame.com/c_zhtw/gacha' \
  -H 'User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36'
```

**Response structure** (values are illustrative)

```json
{
  "code": 0,
  "data": {
    "log_data": [
      {
        "date": "<YYYY-MM-DD HH:mm:ss>",
        "item_type_name": "<item type>",
        "item_name": "<name>",
        "level": 0,
        "pool_type_name": "<Revelation Type>"
      }
    ],
    "total_page": 12,
    "next_cursor": "<opaque>"
  }
}
```

**`log_data[]` fields**

| Field | Description |
|---|---|
| `date` | Time of the pull. The front end shows it as-is without any conversion, so it is a string the server has already formatted in the server's timezone (✅ front-end script) |
| `item_type_name` | Item type. ✅ Two kinds observed: "動機" (Motive) and "角色" (character) |
| `item_name` | Item name |
| `level` | Rarity code (see below) |
| `pool_type_name` | Revelation Type name, for example "限時劇目" |

**`level` rarity**

The front end uses `level` as an index into the style names below (✅ `levelClasses` in the script); out-of-range values fall back to `normal`.

| Value | Style name | Meaning |
|---|---|---|
| `0` | `normal` | 3-star |
| `1` | `purple` | 4-star |
| `2` | `purple-up` | Featured 4-star |
| `3` | `yellow` | 5-star |
| `4` | `yellow-up` | Featured 5-star |

✅ In actual records, `2` and `4` appear only in Limited-Time types; the same item is `1` in a Standard type and `2` when featured in a Limited-Time type (few samples for `4`). 🔶 Star counts are inferred from record distribution and public sources.

**Error response**

The front end treats a response as successful when the HTTP status is OK, `code === 0`, and `data` exists. On failure it uses `desc`, then `message`, as the message key, and falls back to a "network busy" message.

| `code` | `desc` | Case |
|---|---|---|
| `-7399` | `gacha_login_expired` | ✅ Missing, invalid, or expired token |

### 4. Static assets

```
GET /static/gacha/gacha.js?v=<hash>
GET /static/gacha/gacha.css?v=<hash>
```

---

## Front-End Behavior

Summarized from `gacha.js`, which helps explain how the API is meant to be used:

1. On load it reads `GACHA_LANG` (default `c_en`) and `GACHA_ACCESS_TOKEN`.
2. If the URL has a `result` other than `success`, it shows the error and stops without calling the API.
3. It requests page 1 of `get_list` and takes the total page count from **page 1 only**.
4. After each page, the response's `next_cursor` is stored as the cursor for the next page, so pages **must be fetched in order**.
5. After rendering page 1 it prefetches the next 3 pages and caches fetched pages.
6. The table uses only five fields: `item_type_name`, `item_name`, `pool_type_name`, `date`, and `level`.

---

## Pool IDs

The entries of the in-game "Revelation Type" drop-down map to `pool_id` as follows:

| `pool_id` | Type (zh-TW) | English | Purpose | Status |
|---|---|---|---|---|
| `2001` | 限時劇目 | Limited-Time Repertoire | Limited character pool | ✅ |
| `3001` | 限時獨白 | Limited-Time Monologue | Limited weapon pool | ✅ |
| `1001` | 固定劇目 | Standard Repertoire | Standard character pool | ✅ |
| `1002` | 固定獨白 | Standard Monologue | Standard weapon pool | ✅ |
| `4001` | 首演劇目 | Debut Performance | Beginner character pool | ✅ |

- ✅ means the link was compared with the game screen (the type selected in the drop-down versus the `pool_id` in the link).
- The "Purpose" column is supplementary information and is not data returned by the API.
- ✅ `4001` is verified by the `pool_id` in the link and by actual records. Accounts that have not completed the Debut Performance pool see the entry in the menu; **after completion the drop-down only lists the other 4 types**, so its records can no longer be viewed.
- The `pool_type_name` in the response is authoritative.

---

## Data Fields and Limits

| Item | Notes |
|---|---|
| Page size | ✅ 5 records |
| Paging style | ✅ Cursor-based. Pages must be fetched in order; you cannot jump to page N |
| Retention | ✅ Revelation history for the last 6 months can be queried |
| Delay | ✅ History queries lag by roughly 1 hour |
| Timezone | ✅ Times shown follow the timezone of the account's server |
| Order | ✅ Newest first |
| 10-pull batches | ✅ The 10 records of one 10-pull share an identical `date`, and there is no unique ID, so the order inside a batch cannot be recovered |
| Name language | ✅ `pool_type_name`, `item_name`, and similar names vary with `lang`; keep this in mind when merging data fetched in different languages |

> Because there is no unique ID, merging data from different runs cannot de-duplicate on time and name alone. Using "the n-th record with the same `date`, `item_type_name`, `item_name`, and `level`" as a helper key works.

---

## Languages

`lang` and the page path `/<lang>/gacha` take one of 12 codes (✅ the front-end script ships 12 sets of text). The in-game language menu also has 12 entries.

| `lang` | In-game language menu | Page title | Status |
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

All 12 languages have been checked against the in-game language menu.

---

## Obtaining the Link

A ticket becomes useless once the client loads the link, so it has to be captured **before** the client uses it. Known approaches, described conceptually:

1. **Make the game's browser fail to load it**: use the system proxy setting to make that domain unreachable. The embedded browser then prints the full link in its error text (✅ verified; the error is `ERR_PROXY_CONNECTION_FAILED`). It must be used within a few dozen seconds of copying.
2. **Intercept HTTPS traffic**: use a decrypting proxy or TLS key logging to see the request the browser actually sends. 🔶 Not verified for this game.
3. **Read the local cache or history**: ✅ The embedded browser's `History` and cache do record the links, but by then the ticket has been used. You can see the URL format, but **cannot exchange it for a token**.

> In the error text, `&reg` and `&times` are rendered as `®` and `×` (for example `®ion=` and `×tamp=`). Restore them to `&region=` and `&timestamp=` before use.

---

## Terminology

The Revelation-related terms come from the page's front-end script and the in-game menu.

| 中文 | English | 日本語 | Source |
|---|---|---|---|
| 破幕紀錄 | Revelation Records | 撃幕履歴 | ✅ Front-end script |
| 破幕 | Revelation | 撃幕 | ✅ Front-end script |
| 破幕類型 | Revelation Type | 撃幕タイプ | ✅ Front-end script |
| 破幕時間 | Revelation Time | 撃幕時刻 | ✅ Front-end script |
| 限時劇目 | Limited-Time Repertoire | 期間限定演目 | ✅ In-game menu |
| 限時獨白 | Limited-Time Monologue | 期間限定モノローグ | ✅ In-game menu |
| 固定劇目 | Standard Repertoire | 常設演目 | ✅ In-game menu |
| 固定獨白 | Standard Monologue | 常設モノローグ | ✅ In-game menu |
| 首演劇目 | Debut Performance | 初舞台の演目 | ✅ Game menu and responses; not in the menu after completion |
| 動機 | Motive | モーティヴ | ✅ `item_type_name` in responses; means weapon |
| 角色 | Character | キャラクター | ✅ `item_type_name` in responses |

---

## Known Gaps

- ❓ Token lifetime, and whether it can be used only once
- ❓ Whether a ticket is strictly single-use or simply very short-lived
- 🔶 After one successful retrieval, further attempts often return `invalid_ticket` until the game is restarted (observed; cause unconfirmed)
- ❓ Which fields `sign` covers, and its algorithm
- ❓ What triggers `invalid_time`
- ❓ Whether the mobile and emulator versions use the same endpoints

Issues and PRs are welcome. Before reporting, replace `ticket`, `sign`, `token`, `udid`, `user_id`, and `role_id` with placeholders.

---

## Disclaimer

- This is an unofficial write-up and is not affiliated with the game's developer or publisher.
- These endpoints are not publicly documented and may change at any time. Whether using them complies with the game's terms of service is for you to judge, at your own risk.
- This document concerns **your own account** only. Do not use it to access anyone else's account, and avoid high-frequency requests.
- If the developer or publisher asks, this will be adjusted or taken down.

---

## License

This documentation is released under the [MIT License](../LICENSE). Game names, trademarks, and related content belong to their respective owners and are not covered by this license.
