# Android Permissions & Google Play Policy Assessment

## 1. Permissions Used by MsgFlow

MsgFlow requests the minimum permissions required for single-SIM sequential SMS campaign execution:

| Permission | Purpose | Runtime Prompt? |
|---|---|---|
| `android.permission.SEND_SMS` | Submit queued SMS messages via Android `SmsManager` | Yes (at send time only) |
| `android.permission.READ_PHONE_STATE` | Enumerate active SIM subscriptions so the user can lock a campaign to one SIM | Yes (when selecting SIM / sending) |
| `android.permission.POST_NOTIFICATIONS` | Display ongoing sending progress, Pause/Resume actions, and recovery alerts (API 33+) | Yes (API 33+ at send time) |
| `android.permission.FOREGROUND_SERVICE` | Run user-initiated campaign sending reliably when app is backgrounded | Install-time |
| `android.permission.FOREGROUND_SERVICE_DATA_SYNC` | Required foreground service type declaration on Android 14+ (API 34+) | Install-time |
| `android.permission.RECEIVE_BOOT_COMPLETED` | Trigger `BootRecoveryReceiver` to safely pause interrupted campaigns after reboot (never auto-sends) | Install-time |

**Explicitly NOT requested:**
- `INTERNET` (completely offline; no cloud servers, telemetry, ads, or remote uploads)
- `READ_SMS`, `RECEIVE_SMS`, `RECEIVE_MMS`, `READ_CONTACTS`, `WRITE_EXTERNAL_STORAGE` (uses Storage Access Framework `OPEN_DOCUMENT` / `CREATE_DOCUMENT`)

If SMS or Phone permissions are denied, MsgFlow **never crashes or force-exits**; contact management, lists, spreadsheet import/export, campaign drafting, and history review remain fully usable offline.

---

## 2. Google Play Store Restricted Permissions Assessment

Google Play strictly limits `SEND_SMS` (and related SMS/Call Log permissions) to apps whose **core functionality** matches an approved exception:

1. **Default SMS Handler:** Apps selected as the user's primary SMS/MMS messaging client. MsgFlow is **not** a full default SMS handler (no inbox, no `RECEIVE_SMS`, no MMS).
2. **Narrow Permitted Exceptions:** Cross-device sync, backup/restore, caller ID/spam blocking, physical security/automation under strict criteria, or carrier-only utilities.

### Eligibility Conclusion
**Internal/personal bulk/campaign SMS management generally does NOT qualify for Google Play `SEND_SMS` permission approval.** Submitting an internal-use campaign sender without qualifying for a permitted use case will normally be rejected during Play Console Permissions Declaration review.

MsgFlow **must NOT** attempt to bypass Google Play SMS restrictions (e.g., via obfuscated intents, accessibility abuse, or undocumented APIs).

---

## 3. Recommended Distribution Strategy

1. **Internal APK Sideloading (Primary):** Distribute the signed **Release APK** directly to authorized internal staff devices (via internal MDM, private file server, or USB/enterprise installer) with explicit user consent.
2. **Android App Bundle (`AAB`):** Built in Phase 14 solely for compatibility/archiving or managed private Google Play / Enterprise EMM workflows if your organization holds an eligible distribution approval.
3. **Compliance Reminder:** Only send SMS messages to recipients for whom the sender has appropriate permission or another lawful basis, and respect mobile operator throughput limits.
