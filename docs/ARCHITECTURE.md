# Architecture — MsgFlow

**MsgFlow** (`com.monir.msgflow`) is a standalone, offline-first Android application for contact management, spreadsheet import/export, and sequential single-SIM SMS campaigns.

---

## 1. Platform & Stack

- **Language:** Java 17 (compiled targeting Java 17 bytecode)
- **UI Framework:** AndroidX Views + Material 3 (`Theme.Material3.*.NoActionBar`), `DrawerLayout`, 5-tab `BottomNavigationView`, Android 12+ `SplashScreen`
- **SDK Configuration:** `minSdk 26` (Android 8.0), `targetSdk 35`, `compileSdk 35`
- **Persistence:** Room SQLite (`msgflow.db`, WAL mode, schema v1 exported under `app/schemas/`)
- **Spreadsheets:**
  - `.xls` / `.xlsx` — Apache POI (`poi`, `poi-ooxml`) with `NumberToTextConverter.toText()` scientific-notation protection and cached formula evaluation
  - `.ods` — Streaming `ZipInputStream` + Android `XmlPullParser`
  - `.csv` — Custom RFC-4180 UTF-8 parser with BOM handling
  - Export — UTF-8 BOM CSV and `@`-text-formatted XLSX
- **Markdown Rendering:** Markwon (`io.noties.markwon:core`, `ext-tables`) for local raw documentation (Privacy, Disclaimer, Help, Licenses)
- **Network Footprint:** Zero `INTERNET` permission, zero analytics, zero cloud SDKs

---

## 2. Package Layout (`com.monir.msgflow`)

| Package | Responsibility |
|---|---|
| `db/` | `AppDatabase`, `DatabaseMigrations`, `DatabaseBackupManager`, 6 entities (`ContactEntity`, `ContactListEntity`, `ContactListMemberEntity`, `CampaignEntity`, `SmsQueueEntity`, `SmsHistoryEntity`), 5 DAOs |
| `data/` | `ContactRepository`, `CampaignRepository`, `SpreadsheetImportAnalyzer`, `ImportSessionHolder`, `CampaignDraftHolder`, `TemplateManager`, `SettingManager` (including `batchLimit`), `Settings`, `DataCleaner`, `CsvSpreadsheetParser` |
| `services/` | `SimManager`, `SmsDispatcher`, `SmsStatusReceiver`, `SmsQueueEngine` (with configurable `batchLimit`), `CampaignSendingService`, `CampaignScheduleManager`, `CampaignReminderReceiver`, `CampaignRecoveryManager`, `BootRecoveryReceiver` |
| `fragments/` | `DashboardFragment`, `ContactsFragment`, `CampaignsFragment`, `ExcelImportFragment`, `SmsHistoryFragment`, `SettingFrag` |
| `activities/` | `MainActivity`, `ContactEditActivity`, `ContactDetailActivity`, `ContactListDetailActivity`, `ImportPreviewActivity`, `CampaignCreateActivity`, `CampaignPreviewActivity`, `CampaignDetailActivity`, `CampaignReportActivity`, `AboutActivity`, `MarkdownActivity` |
| `adapters/` | RecyclerView adapters for contacts, lists, campaigns, queue items, and SMS history |
| `util/` | `PhoneNumberUtils`, `NumberPasteParser`, `PhoneContactPicker`, `SmsSegmentCalculator`, `SpreadsheetReader`, `SpreadsheetParser`, `PoiSpreadsheetParser`, `OdsSpreadsheetParser`, `SpreadsheetExporter`, `TextParser`, `FileUtil`, `LocaleUtils` (English & Bengali `values-bn`), `MarkwonFactory`, `ToastUtil`, `AppExecutors` |
| `exception/` | `DataLoadFailed` |

---

## 3. Core SMS Queue Lifecycle

1. User imports a spreadsheet or selects contacts/lists in `CampaignCreateActivity`.
2. `CampaignPreviewActivity` validates recipients, counts segments (GSM-7 / UCS-2), locks one SIM subscription ID, and requires explicit user confirmation (**never** auto-sends).
3. `CampaignRepository` persists `CampaignEntity` and `SmsQueueEntity` rows (`PENDING`) atomically inside Room.
4. `CampaignSendingService` (`foregroundServiceType="dataSync"`) runs `SmsQueueEngine`, pulling **one** `PENDING` row at a time:
   - Marks `SENDING` in Room.
   - Verifies the locked SIM subscription is still active (pauses without switching SIMs if lost).
   - Submits via `SmsDispatcher` with per-session tokenized `SMS_SENT` and `SMS_DELIVERED` `PendingIntent`s.
   - Waits for all multipart `SMS_SENT` callbacks (timeout → `UNKNOWN`).
   - Updates `SmsQueueEntity` and appends `SmsHistoryEntity`, separating submission (`SENT`) from carrier delivery receipts (`DELIVERED`).
   - Sleeps for the configured delay (optionally randomized) before advancing.
5. On process kill, reboot (`BootRecoveryReceiver`), or package replacement, `CampaignRecoveryManager` pauses `RUNNING` campaigns and converts interrupted `SENDING` rows to `UNKNOWN` — never auto-resending.

---

## 4. Permissions

Only 6 minimal permissions are declared in `AndroidManifest.xml`:
- `SEND_SMS`
- `READ_PHONE_STATE`
- `POST_NOTIFICATIONS`
- `FOREGROUND_SERVICE`
- `FOREGROUND_SERVICE_DATA_SYNC`
- `RECEIVE_BOOT_COMPLETED`

`INTERNET`, `READ_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `READ_CONTACTS`, and `WRITE_EXTERNAL_STORAGE` are **not** requested.
