# Security & Privacy Policy

## Offline-First Guarantee

**MsgFlow** (`com.monir.msgflow`) does **not** request `android.permission.INTERNET`. All contacts, custom lists, spreadsheets, campaigns, SMS queue records, and SMS history stay exclusively inside your device's private app storage (`msgflow.db`).

- No backend servers, cloud accounts, analytics, crash trackers, or third-party data uploads.
- Spreadsheet imports and report/backup exports use Android's Storage Access Framework (SAF) only when initiated by the user.
- Local database backups run `PRAGMA wal_checkpoint(TRUNCATE)`, and restores validate the SQLite magic header plus all 6 required MsgFlow tables before replacing the active database.
- Debug log exports redact Bangladeshi mobile number patterns (`(?:\+?880|0)1[3-9]\d{8}`) before writing to temporary cache.

---

## Supported Versions

| Version | Supported |
|---|---|
| `1.0.x` | Yes |

---

## Reporting a Vulnerability

If you discover a security or privacy vulnerability (for example: unintended PII leakage, broadcast spoofing, backup validation bypass, or duplicate SMS sending bug):

1. **Do not** open a public issue containing real phone numbers, SMS bodies, or exploit details.
2. Please use GitHub's **Private Vulnerability Reporting** (if enabled on the repository) or open a minimal GitHub issue requesting a private contact channel without disclosing sensitive details.
3. Include the affected MsgFlow version, Android API level, reproduction steps using dummy data, and suggested remediation if available.

We aim to acknowledge reports promptly and release fixes with regression tests.
