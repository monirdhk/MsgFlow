# MsgFlow Development Milestones

| Phase | Title | Status | Notes |
|---|---|---|---|
| 1 | Architecture & Environment Setup | Completed | Offline-first Java 17 Android Gradle project (`compileSdk 35`, `minSdk 26`). |
| 2 | MsgFlow Branding & Material 3 Identity | Completed | `com.monir.msgflow`, custom sapphire-to-cyan adaptive logo, monochrome icon, splash screen, light/dark blue M3 theme. |
| 3 | Room Database & Contact Management | Completed | `msgflow.db` v1 with exported schema (`app/schemas/.../1.json`), CRUD preserving Bangladeshi leading zeros as strings. |
| 4 | Custom Contact Lists | Completed | Many-to-many membership, duplicate prevention, list merge preserving contacts, search & sort. |
| 5 | Excel / ODS / CSV Import & Export | Completed | Apache POI (`.xls`/`.xlsx`), streaming `.ods`, RFC-4180 `.csv`, Bangla UTF-8, scientific-notation guard, preview/edit, SAF export. |
| 6 | Campaign Creation & Preview | Completed | 4 sources, Same (`{var}`/`${var}`) & Individual modes, GSM-7/UCS-2 segment calculator, SIM picker, explicit preview confirmation. |
| 7 | Persistent SMS Queue | Completed | Transaction-safe `SmsQueueDao` + `SmsQueueEntity` + `SmsHistoryDao`. |
| 8 | Single SIM Sequential Sending Engine | Completed | `SmsDispatcher`, `SmsStatusReceiver`, `SmsQueueEngine` 1-by-1 loop, SIM lock, timeout → `UNKNOWN`, multipart sent & delivery tracking. |
| 9 | Campaign Controls (Pause, Resume, Cancel, Retry) | Completed | `CampaignDetailActivity`, dynamic controls, selective `FAILED`-only retry, `UNKNOWN` review dialog. |
| 10 | Background Processing & Recovery | Completed | `CampaignSendingService` (`dataSync` FGS + Pause/Resume actions + SIM watcher + API 35 `onTimeout`), `CampaignRecoveryManager`, `BootRecoveryReceiver`. |
| 11 | Dashboard, SMS History & Campaign Reports | Completed | Live Room stats, `All`/`Sent`/`Failed`/`Pending`/`Unknown` filters, CSV & multi-sheet XLSX reports, SAF DB backup/restore. |
| 12 | UI Polish & Accessibility | Completed | Standardized Material 3 layouts, accessibility labels, 24 Material vector icons, clean English resources, and documentation under GPL-3.0. |
| 13 | Automated Testing & Verification | Completed | `44/44` unit & Robolectric integration tests passing (`0` failures, `0` errors) across 12 test classes; see `docs/TESTING_REPORT.md`. |
| 14 | Standalone Release (APK + AAB) | Completed | `lintDebug` `0` errors (`0` disabled checks), `lintVitalRelease` pass, Debug APK (`15.82 MB`), Release APK (`12.99 MB`), AAB (`12.40 MB`), zero `INTERNET` permission verified in debug & release manifests. |
