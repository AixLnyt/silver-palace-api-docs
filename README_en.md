# Silver Palace (白銀之城) Unofficial Tools and Docs

![status](https://img.shields.io/badge/status-unofficial-orange)
![game](https://img.shields.io/badge/game-Silver_Palace-8A2BE2)
![docs](https://img.shields.io/badge/docs-zh--TW_%7C_EN-blue)
![last verified](https://img.shields.io/badge/last_verified-2026--12-brightgreen)
![license](https://img.shields.io/github/license/AixLnyt/silver-palace-toolkit)

[繁體中文](README.md) | **English**

An unofficial write-up of how the game's in-game web pages work, together with export tools built on it. Based on observing the author's own account, for learning and research only.

> [!WARNING]
> These endpoints are **not publicly documented** by the publisher and may change or stop working at any time. This project is not affiliated with the publisher. Whether using them complies with the game's terms of service is for you to judge, at your own risk.

> [!CAUTION]
> A `ticket`, `sign`, or `token` is equivalent to the account's login credential while it is valid. Never post one publicly (issues, screenshots, chat). When reporting problems, replace them with `<...>` placeholders.

## Contents

| Item | Description | Status |
|---|---|---|
| [Gacha Record API Docs](docs/gacha_en.md) ([繁體中文](docs/gacha.md)) | Authentication flow, endpoints, parameters, response structure, and limits of the Revelation Records page | ✅ Done |
| [Android export app](tools/android/) | Copy text from the in-game error screen; the app fetches and exports JSON | ✅ Tested with Rethink; 🚧 built-in interception not yet tested |
| [Export JSON format](docs/export-format.md) (Traditional Chinese) | File format shared by both export tools | ✅ Defined |
| [Windows export script](tools/windows/) | PowerShell script that exports JSON | 🚧 Output format updated, not yet tested |
| Account game data | How other endpoints are obtained, and their docs | ❌ Not started |

Status: ✅ done / supported, 🚧 in progress, ❌ not supported / not done. (The docs under `docs/` use ✅ verified, 🔶 inferred, ❓ unverified separately, to show how reliable each fact is.)

## Downloads

- **Android app**: download `sp-gacha-export.apk` from the [latest build page](https://github.com/AixLnyt/silver-palace-toolkit/releases/tag/latest) (rebuilt automatically on every update). Installing requires allowing apps from unknown sources.
- **Windows script**: [`tools/windows/sp_gacha.ps1`](tools/windows/sp_gacha.ps1). See the [guide](tools/windows/README.md) (Traditional Chinese).

## Layout

```
.
├── docs/            API docs
├── tools/
│   ├── android/     Android export app (Kotlin)
│   └── windows/     Windows export script (PowerShell)
└── .github/workflows/   Android build
```

## License

[MIT License](LICENSE). Rights to the game's name, trademarks, and related content belong to their owners and are not covered by this license.
