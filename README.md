# TabAgent v2 — Sprint 1 Walking Skeleton (`v0.1`)

Ultra-lean, sub-11 MB on-device Android voice & accessibility agent built for Realme tablets with a zero-laptop GitHub Actions CI pipeline.

## Architecture Highlights (Sprint 1)
- **Zero-Bloat Stack:** Pure Kotlin + XML Views, `HttpURLConnection`, raw `SQLiteOpenHelper` (FTS5 + 5 MB watchdog), manual DI (`ServiceLocator`). No Compose, Room, OkHttp, Retrofit, or Hilt.
- **50-Command Offline Pack:** Instant (<100 ms) Tier 0 English & Tanglish local reflexes (`back po`, `niruthu`, `split screen`, `volume`, etc.).
- **Live-Overlay Setup Wizard:** Floating guide pill that stays visible over Realme Settings to walk through Restricted Settings, Accessibility, Overlay, Mic, and Battery Whitelist.
- **1-Tap Deep Link Setup:** Import your Gemini API key via `tabagent://setup?key=YOUR_KEY`.
- **Zero-Token Crash Triage:** Isolated `:crash` process opens a prefilled GitHub Issue URL via `ACTION_VIEW`.
- **GitHub-Only CI:** Persistent PKCS12 signing (`generate-keystore.yml`), `arm64-v8a` R8 Full Mode builds, APK size gate, and 80-line failure digests (`release.yml`).

## Quick Start (Zero Laptop)
1. Push this repository to GitHub.
2. Run **Actions → Generate Signing Keystore** once, then add `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` to **Settings → Secrets and variables → Actions**.
3. Run **Actions → Build & Release TabAgent APK** (or push a `v*` tag).
4. Download the signed `arm64-v8a` APK from **Releases** on your Realme tablet.
