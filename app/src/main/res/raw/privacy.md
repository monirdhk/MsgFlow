**Last Updated: December 27, 2026**

MsgFlow is an offline-first Android SMS and contact management application licensed under GNU GPL-3.0 (`GPL-3.0-or-later`). All contact lists, imported spreadsheets, campaigns, queue entries, and SMS history stay exclusively on your device.

### 1. Core Principle: Zero Network Access
MsgFlow **does not request the `INTERNET` permission**.
- Contacts, custom lists, spreadsheet contents, phone numbers, messages, and campaign reports are **never** uploaded to any external server, cloud account, or third party.
- All parsing, template substitution, duplicate checks, queue processing, and report exports run locally on your device.

### 2. Permissions Used (Minimum Required)
- **Send SMS (`SEND_SMS`)**: Required only when you explicitly confirm and start sending an SMS campaign via your device's native `SmsManager`.
- **Read Phone State (`READ_PHONE_STATE`)**: Used to detect installed SIM subscriptions so you can choose a single SIM for a campaign and verify it remains available while sending.
- **Post Notifications (`POST_NOTIFICATIONS`)**: Displays ongoing campaign progress, pause/resume controls, and recovery alerts on Android 13+.
- **Foreground Service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`)**: Keeps a user-initiated campaign running reliably in the background while showing progress.
- **Receive Boot Completed (`RECEIVE_BOOT_COMPLETED`)**: Allows MsgFlow to safely pause any campaign interrupted by a device restart and mark uncertain in-flight messages as `UNKNOWN` for manual review. MsgFlow **never** auto-resends SMS after a reboot.

### 3. Local Storage & Lifecycle
- **Database (`msgflow.db`)**: Contacts, lists, campaigns, SMS queue, and history are stored persistently in Android's private app database directory. Clearing temporary cache **does not** delete your database.
- **Backup & Restore**: You can export or restore a local backup file directly to a folder you choose via Android's Storage Access Framework.
- **Logs**: Operational logs avoid recording full message contents and redact Bangladeshi mobile numbers when exported. Logs leave your device only if you explicitly export and share them.

### 4. Lawful & Permitted Use
Only send messages to recipients for whom you have appropriate permission or another lawful basis. MsgFlow is intended for personal and internal communication management.

### 5. Third-Party SDKs & Tracking
MsgFlow contains **no** analytics SDKs, advertising SDKs, crash reporters, or cloud trackers.