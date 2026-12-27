# Changelog

All notable changes to **MsgFlow** are documented in this file.
Format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), with semantic versioning.

## [1.0.0] — 2026-12-27

Initial standalone **MsgFlow** release (`com.monir.msgflow`, `GPL-3.0-or-later`).

### Added
- **Branding & Material 3 Identity:** Sapphire-to-cyan MsgFlow logo across adaptive launcher icons (`mdpi`–`xxxhdpi`), Android 13+ monochrome themed icon, Android 12+ splash screen (`Theme.MsgFlow.Splash`), Dashboard, Drawer Header, and About screen.
- **Offline Room Database (`msgflow.db` v1):** 6 entities (`contacts`, `contact_lists`, `contact_list_members`, `campaigns`, `sms_queue`, `sms_history`), 5 DAOs, exported schema JSON (`app/schemas/com.monir.msgflow.db.AppDatabase/1.json`), non-destructive migration registry, and WAL-checkpointed SAF backup/restore (`DatabaseBackupManager`).
- **Contacts & Custom Lists:** Full offline CRUD preserving Bangladeshi leading zeros (`013`–`019`) as strings, duplicate detection (skip / update / manual review), unlimited many-to-many lists, duplicate-free list merge, search, alphabetical sorting, and CSV/XLSX SAF export.
- **Spreadsheet Import & Export:** Native `.xls`, `.xlsx` (Apache POI + `NumberToTextConverter`), streaming `.ods` (ZIP + `XmlPullParser`), and `.csv` parsers supporting up to 5,000 rows (50 MB), Bangla UTF-8 text, auto/manual column mapping, inline preview/editing, separate Contact and Campaign import modes, and UTF-8 BOM CSV + `@`-formatted XLSX exporters.
- **Campaigns & Single-SIM Sequential Engine:** 4 sources (All Contacts, List, Selected Contacts, Excel Import), Same (`{var}` / `${var}`) and Individual message modes, GSM-7 / Bangla UCS-2 segment estimator, explicit confirmation preview (never auto-sends after import), `SmsQueueEngine` strict 1-by-1 sending locked to one SIM, multipart `SMS_SENT` and separate `SMS_DELIVERED` tracking, timeout → `UNKNOWN`, Pause/Resume/Cancel (preserving history), and selective `FAILED`-only retry.
- **Background Service & Recovery:** `CampaignSendingService` (`dataSync` foreground service with Pause/Resume notification actions, live `SubscriptionManager` watcher, and API 34/35 `onTimeout`), `CampaignRecoveryManager`, and `BootRecoveryReceiver`.
- **Dashboard, SMS History, Reports & Settings:** Live Room-backed `DashboardFragment`, `SmsHistoryFragment` (`All`/`Sent`/`Failed`/`Pending`/`Unknown` filters + search + export), `CampaignReportActivity` (CSV + multi-sheet XLSX), Default SIM setting, Light/Dark theme, Open Source Licenses viewer, phone-number redaction in exported debug logs, and complete documentation suite.
- **Minimal Permissions & Security:** Requests only `SEND_SMS`, `READ_PHONE_STATE`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, and `RECEIVE_BOOT_COMPLETED`. **Zero `INTERNET` permission** verified in merged debug and release manifests.
- **Clean CI/CD & Quality:** Automated GitHub Actions CI (`lintDebug`, `testDebugUnitTest`, `assembleDebug`) and tag-triggered release workflow (`assembleRelease`, `bundleRelease`, v2+v3 APK signing). Zero disabled lint checks.
