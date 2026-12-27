<div align="center">

<img src="app/src/main/ic_launcher_msgflow.png" alt="MsgFlow Logo" width="112" />

# MsgFlow

**Import. Organize. Send.**

An offline-first **Smart SMS & Contact Management** Android application built with Material 3, Room Database, Apache POI, and a single-SIM sequential SMS queue engine.

[![CI](https://github.com/monirdhk/MsgFlow/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/monirdhk/MsgFlow/actions/workflows/ci.yml)
[![Latest Release](https://img.shields.io/github/v/release/monirdhk/MsgFlow?label=Release&color=1565C0)](https://github.com/monirdhk/MsgFlow/releases/latest)
![Android API](https://img.shields.io/badge/Android%20API-26%E2%80%9335-3DDC84?logo=android&logoColor=white)
![Java](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Material 3](https://img.shields.io/badge/UI-Material%203-1565C0?logo=materialdesign&logoColor=white)
![Room DB](https://img.shields.io/badge/Database-Room%20SQLite-006874)
![Offline Only](https://img.shields.io/badge/Network-Zero%20INTERNET-1B7F3A)
![Languages](https://img.shields.io/badge/Languages-English%20%7C%20%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE-006874)
[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)

[Download](#download--install) · [Features](#features) · [Architecture](#architecture) · [Sample Formats](#sample-spreadsheet-formats) · [Build & Test](#build-lint--test) · [Documentation](#documentation) · [License](#license)

</div>

---

> [!IMPORTANT]
> **Responsible Use Notice:** MsgFlow is built for internal-use and personal SMS communication directly from your device's SIM card. It does **not** bypass carrier limits, does **not** use cloud relays, and must only be used to message recipients for whom you have appropriate permission or another lawful basis.

---

## Download & Install

1. Download the signed universal APK from the [**Latest Release**](https://github.com/monirdhk/MsgFlow/releases/latest) (**Android 8.0 / API 26+**).
2. Open the `.apk` file on your Android device and allow installation from unknown apps if prompted.
3. Grant `SEND_SMS`, `READ_PHONE_STATE`, and `POST_NOTIFICATIONS` only when starting a campaign (zero `INTERNET` permission requested).

---

## Features

| Section | Capabilities |
|---|---|
| **Dashboard** | Live Room-backed statistics (Total Contacts, Contact Lists, Campaigns, SMS Sent, Pending, Failed), active campaign banner, delivery success-rate indicator, 5 quick actions (including Phone Contact Picker), and recent activity cards (recent campaigns, recent SMS, latest contact list, recent failures). |
| **Contacts & Custom Lists** | Offline CRUD storing phone numbers as **strings** (preserving Bangladeshi leading zeros such as `013`–`019`), single-contact import via Android system **Phone Contact Picker (`ACTION_PICK`)** without `READ_CONTACTS`, duplicate detection (skip / update / manual review), unlimited many-to-many lists, duplicate-free list merging, search, alphabetical sorting, and CSV/XLSX export. |
| **Excel / ODS / CSV Import & Export** | Parses `.xls`, `.xlsx`, `.ods`, and `.csv` up to **5,000 rows** (50 MB), Bangla UTF-8 text, scientific-notation prevention via `NumberToTextConverter`, auto/manual column mapping, preview & inline editing, and UTF-8 BOM CSV / `@`-formatted XLSX exports. Never auto-sends after import. |
| **Campaign Management** | Create campaigns from **5 sources**: **All Contacts**, a **Contact List**, **Selected Contacts**, **Paste Numbers** (newline/comma/`Name, Number`, Bangla digits, deduplication), or **Excel Import**. Includes reusable **SMS Templates**, **Campaign Reuse**, **Offline Scheduled Reminders** (`AlarmManager`), **Same Message** (`{var}` and `${var}` templates) and **Individual Message** modes, GSM-7 / Bangla UCS-2 segment estimator, explicit SIM selection, and confirmation preview. |
| **Single-SIM Sequential Sending** | Persistent `sms_queue` processes **one SMS at a time** with configurable **Batch Limit** (auto-pause after `N` messages per run), waiting for all multipart `SMS_SENT` callbacks before advancing. Tracks `SMS_DELIVERED` separately so `SENT` is never misrepresented as confirmed delivery. Locked strictly to one SIM (auto-pauses if SIM becomes unavailable; never silently switches SIMs). |
| **Controls, Background & Recovery** | `CampaignSendingService` (`dataSync` foreground service with Pause/Resume notification actions, live `SubscriptionManager` watcher, and API 34/35 `onTimeout`), boot rescheduling of pending reminders (`CampaignScheduleManager`), selective `FAILED`-only retry, Cancel preserving history, and crash/reboot recovery (`SENDING → UNKNOWN`, `RUNNING → PAUSED`; never auto-resends). |
| **SMS History, Reports, Localization & Backup** | Full **English & Bengali (`বাংলা`)** in-app language switcher, `All` / `Sent` / `Failed` / `Pending` / `Unknown` filters (via `UNION ALL` live queue view), search by name/mobile/campaign, Campaign Reports (CSV & multi-sheet XLSX), Default SIM setting, Light/Dark theme, Open Source Licenses viewer, phone-number redaction in exported debug logs, and WAL-checkpointed SAF database backup/restore. |

---

## Architecture

```mermaid
flowchart TD
    A["Contacts & Custom Lists / Excel, ODS & CSV Import"] --> B["Room SQLite Database (msgflow.db)"]
    B --> C["Campaign Create & Preview (Segment Calc, SIM Lock, Confirm)"]
    C --> D["Persistent SmsQueue (PENDING)"]
    D --> E["CampaignSendingService (Foreground dataSync)"]
    E --> F["SmsQueueEngine (1-by-1 Sequential Loop)"]
    F --> G["SmsDispatcher → Locked Single-SIM SmsManager"]
    G --> H["SmsStatusReceiver (Multipart SMS_SENT / SMS_DELIVERED)"]
    H --> B
    B --> I["Dashboard · SMS History · CSV/XLSX Campaign Reports"]
    J["App Startup / BootRecoveryReceiver"] --> K["CampaignRecoveryManager (SENDING → UNKNOWN, RUNNING → PAUSED)"]
    K --> B
```

### Project Structure

```text
MsgFlow/
├── app/
│   ├── schemas/com.monir.msgflow.db.AppDatabase/1.json   # Exported Room schema v1
│   ├── src/main/java/com/monir/msgflow/
│   │   ├── activities/    # Main, Contact/List, ImportPreview, Campaign Create/Preview/Detail/Report, About, Markdown
│   │   ├── adapters/      # Contact, ContactList, Campaign, SmsQueue, SmsHistory
│   │   ├── data/          # Repositories, TemplateManager, Session/Draft holders, SettingManager, SpreadsheetImportAnalyzer
│   │   ├── db/            # AppDatabase, DatabaseMigrations, DatabaseBackupManager, 6 entities, 5 DAOs
│   │   ├── fragments/     # Dashboard, Contacts, Campaigns, ExcelImport, SmsHistory, Settings
│   │   ├── services/      # SimManager, SmsDispatcher, SmsStatusReceiver, SmsQueueEngine, SendingService, Reminders, Recovery
│   │   └── util/          # PhoneNumberUtils, NumberPasteParser, PhoneContactPicker, SegmentCalc, Spreadsheet, TextParser
│   └── src/test/java/com/monir/msgflow/   # 49 JUnit + Robolectric (SDK 34) unit & integration tests (14 test classes)
├── docs/                  # Architecture, schema, testing, Play policy, compliance, limitations, release guide
├── sample-templates/      # Ready-to-test UTF-8 CSV contact & campaign templates
├── .github/               # CI/CD workflows & Issue/PR templates
├── CODE_OF_CONDUCT.md     # Community code of conduct (Contributor Covenant v2.1)
├── NOTICE.md              # Copyright & third-party dependency notices
├── CHANGELOG.md           # Version history
├── CONTRIBUTING.md        # Contribution guidelines
├── SECURITY.md            # Privacy & vulnerability reporting policy
└── LICENSE                # Complete GNU GPL v3.0 text
```

---

## Permissions (Zero `INTERNET`)

| Permission | Purpose | Runtime Prompt |
|---|---|---|
| `SEND_SMS` | Submit queued SMS via Android `SmsManager` | Yes (at send time) |
| `READ_PHONE_STATE` | Identify active SIM subscriptions for single-SIM lock | Yes (at SIM selection/send) |
| `POST_NOTIFICATIONS` | Foreground progress, Pause/Resume actions, recovery alerts | Yes (API 33+) |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | Continue user-initiated sending when backgrounded | Install-time |
| `RECEIVE_BOOT_COMPLETED` | Safely pause interrupted campaigns after reboot (never auto-sends) | Install-time |

**Not requested:** `INTERNET`, `READ_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `READ_CONTACTS`, `WRITE_EXTERNAL_STORAGE` (imports/exports use Android Storage Access Framework).

---

## Sample Spreadsheet Formats

Ready-to-use UTF-8 sample templates are included in [`sample-templates/`](sample-templates/):

- [`sample-templates/contacts_sample.csv`](sample-templates/contacts_sample.csv) — Contacts import (`Name`, `Mobile`, `Employee ID`, `Designation`, `Department`, `Organization`, `Email`, `Notes`)
- [`sample-templates/campaign_sample.csv`](sample-templates/campaign_sample.csv) — Personalized campaign import (`Mobile`, `Message`, `Name`, `Department`) with Bangla & English demo rows

> Tip: When editing mobile numbers in Excel, format the **Mobile** column as **Text** (`@`) so leading zeros (`013`–`019`) are preserved. MsgFlow also restores common 10-digit Bangladeshi numeric values and prevents scientific notation during import.

---

## Build, Lint & Test

Prerequisites: **JDK 17+**, **Android SDK (`compileSdk 35`, `minSdk 26`)**.

```bash
# Run Android Lint (0 errors, zero disabled checks)
./gradlew lintDebug --no-daemon

# Run unit & Robolectric integration tests
./gradlew testDebugUnitTest --no-daemon

# Build Debug APK
./gradlew assembleDebug --no-daemon

# Build Release APK (signed when keystore.properties is present)
./gradlew assembleRelease --no-daemon
# (Optional) Build Android App Bundle locally if needed: ./gradlew bundleRelease --no-daemon
```

See [`docs/BUILD_AND_RELEASE.md`](docs/BUILD_AND_RELEASE.md) for signing setup via `keystore.properties` and pre-distribution checks.

---

## Documentation

| Document | Description |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Standalone MsgFlow module & data-flow architecture |
| [`docs/DATABASE_SCHEMA.md`](docs/DATABASE_SCHEMA.md) | Room entities, foreign keys, indexes, migrations, and WAL backup/restore |
| [`docs/TESTING_REPORT.md`](docs/TESTING_REPORT.md) | Traceability matrix for automated tests + physical-device checklist |
| [`docs/GOOGLE_PLAY_POLICY.md`](docs/GOOGLE_PLAY_POLICY.md) | `SEND_SMS` Play Store policy review & internal APK sideload guidance |
| [`docs/KNOWN_LIMITATIONS.md`](docs/KNOWN_LIMITATIONS.md) | Carrier limits, Android 15 FGS timeout, signing notes, test scope |
| [`docs/BUILD_AND_RELEASE.md`](docs/BUILD_AND_RELEASE.md) | Gradle commands, `keystore.properties` signing, and verification |
| [`docs/LICENSE_COMPLIANCE.md`](docs/LICENSE_COMPLIANCE.md) | GPL-3.0 compliance & distribution checklist |
| [`docs/PHASE_PROGRESS.md`](docs/PHASE_PROGRESS.md) | Development milestone record |
| [`CHANGELOG.md`](CHANGELOG.md) | Release notes and change history |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Development rules and PR checklist |
| [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md) | Community code of conduct (Contributor Covenant v2.1) |
| [`SECURITY.md`](SECURITY.md) | Offline privacy guarantees and reporting vulnerabilities |
| [`NOTICE.md`](NOTICE.md) | Copyright and third-party dependency licenses |

---

## License

**MsgFlow** (`com.monir.msgflow`) is copyright (C) 2026 **Monir Hossain / MsgFlow contributors** and licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [`LICENSE`](LICENSE). Third-party dependency notices are listed in [`NOTICE.md`](NOTICE.md).
