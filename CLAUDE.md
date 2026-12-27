# CLAUDE.md

Guidance for AI coding agents working in the **MsgFlow** repository (`com.monir.msgflow`).

## Project Overview

**MsgFlow** is a standalone offline-first Smart SMS & Contact Management Android application (`GPL-3.0-or-later`). Written in **Java 17** using AndroidX Views, Material 3, Room SQLite, and Apache POI. It requests **zero `INTERNET` permission** (`compileSdk 35`, `targetSdk 35`, `minSdk 26`, current version `1.0.0` / `versionCode 10000`).

## Build, Lint & Test

```bash
./gradlew lintDebug --no-daemon
./gradlew testDebugUnitTest --no-daemon
./gradlew assembleDebug --no-daemon
./gradlew assembleRelease bundleRelease --no-daemon
./gradlew testDebugUnitTest --tests "com.monir.msgflow.services.SmsQueueEngineTest"
```

- Output APKs follow `MsgFlow-{versionName}-{abi}-{buildType}.apk`.
- Room schema is exported to `app/schemas/com.monir.msgflow.db.AppDatabase/1.json`.
- `minifyEnabled false` is kept intentionally to avoid reflection issues inside Apache POI/XMLBeans; Room/POI keep rules live in `app/proguard-rules.pro`.
- Android Lint runs with **zero disabled checks**.

## Architecture

### Package: `com.monir.msgflow`

- **`db/`**: Room database (`msgflow.db`, WAL mode, version 1) with 6 entities (`ContactEntity`, `ContactListEntity`, `ContactListMemberEntity`, `CampaignEntity`, `SmsQueueEntity`, `SmsHistoryEntity`), 5 DAOs, `DatabaseMigrations` (explicit, non-destructive), and `DatabaseBackupManager` (WAL-checkpointed SAF backup/restore).
- **`data/`**: `ContactRepository`, `CampaignRepository`, `SpreadsheetImportAnalyzer`, `ImportSessionHolder`, `CampaignDraftHolder`, `TemplateManager`, `SettingManager` (including `batchLimit`), `Settings`, `DataCleaner`.
- **`services/`**:
  - `SimManager`: safe active SIM subscription discovery & permission checks (never crashes/exits on denied permissions or missing SIM).
  - `SmsDispatcher`: `SmsTransport` abstraction + `AndroidSmsTransport` with multipart `ACTION_SMS_SENT` and `ACTION_SMS_DELIVERED` PendingIntents.
  - `SmsStatusReceiver`: tracks multipart sent & delivery parts separately using session-token validation (`handleBroadcast(intent, resultCode)` extracted for unit tests).
  - `SmsQueueEngine`: pure sequential 1-by-1 queue processor (`PENDING → SENDING → submit → wait SMS_SENT → DB/History → delay → next`) with configurable `batchLimit`. Locked to one SIM; pauses on SIM loss; callback timeout marks `UNKNOWN`.
  - `CampaignSendingService`: `dataSync` foreground service with Pause/Resume notification actions, live `SubscriptionManager.OnSubscriptionsChangedListener`, and API 34/35 `onTimeout`.
  - `CampaignScheduleManager` & `CampaignReminderReceiver`: offline `AlarmManager` campaign reminder notifications rescheduled after reboot.
  - `CampaignRecoveryManager` & `BootRecoveryReceiver`: on startup/reboot/package replace, marks interrupted `SENDING` rows as `UNKNOWN`, pauses `RUNNING` campaigns — **never** auto-resends — and reschedules pending reminders.
- **`fragments/`**: `DashboardFragment`, `ContactsFragment`, `CampaignsFragment`, `ExcelImportFragment`, `SmsHistoryFragment`, `SettingFrag`.
- **`activities/`**: `MainActivity` (Drawer + 5-tab BottomNav + SplashScreen), `ContactEditActivity`, `ContactDetailActivity`, `ContactListDetailActivity`, `ImportPreviewActivity`, `CampaignCreateActivity`, `CampaignPreviewActivity`, `CampaignDetailActivity`, `CampaignReportActivity`, `AboutActivity`, `MarkdownActivity`.
- **`util/`**: `PhoneNumberUtils` (Bangla digits, BD leading-zero preservation, scientific-notation guard), `NumberPasteParser` (newline/comma/`Name, Number` parser with deduplication), `PhoneContactPicker` (single-contact `ACTION_PICK` without `READ_CONTACTS`), `SpreadsheetReader` + `PoiSpreadsheetParser` + `OdsSpreadsheetParser` + `CsvSpreadsheetParser` + `SpreadsheetExporter`, `SmsSegmentCalculator` (GSM-7 & UCS-2), `TextParser` (`{var}` + `${var}`), `FileUtil`, `LocaleUtils` (English + Bengali `values-bn/strings.xml`), `MarkwonFactory`, `ToastUtil`.

## Key Safety & Compliance Rules

1. Never add `android.permission.INTERNET` or any analytics/network SDK.
2. Store all phone numbers as `String` (preserve leading zeros `013`–`019`).
3. Never auto-send after spreadsheet import; always require explicit preview confirmation.
4. Never silently switch SIMs if the locked SIM becomes unavailable.
5. Never auto-retry `SENT` or `UNKNOWN` queue entries (`resetSelectedFailedToPending` strictly targets `FAILED` rows only).
6. Never log raw phone numbers or full SMS message bodies in release/exported logs.
7. Retain `LICENSE`, `NOTICE.md`, and GPL-3.0-or-later copyright headers (`Copyright (C) 2026 Monir Hossain / MsgFlow contributors`).
