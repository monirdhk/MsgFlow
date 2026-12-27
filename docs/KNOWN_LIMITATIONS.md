# Known Limitations — MsgFlow

This document transparently lists technical, platform, regulatory, and environment limitations of **MsgFlow v1.0.0** (`com.monir.msgflow`).

---

## 1. Telephony & Mobile Carrier Constraints

- **Carrier SMS Limits & Spam Filtering:** Mobile operators enforce hourly/daily SMS quotas, rate limits, and content filtering. Even with MsgFlow's conservative default delay (`3.0s` randomized), carriers may throttle, fail (`RESULT_ERROR_LIMIT_EXCEEDED` / `RESULT_ERROR_GENERIC_FAILURE`), or temporarily suspend SMS service on high-volume campaigns. MsgFlow does not attempt to bypass carrier restrictions.
- **Delivery Report Reliability:** `SMS_DELIVERED` broadcasts depend on carrier support, recipient phone state, and roaming status. Many carriers return `SMS_SENT` (handset-to-carrier submission) without ever sending a delivery receipt. MsgFlow therefore tracks `SENT` separately from `DELIVERED` and labels unconfirmed submissions as **Submitted only**.
- **Single-SIM Lock Behavior:** If the SIM locked to a campaign is removed, disabled, or loses subscription status, MsgFlow **pauses** the campaign rather than switching to another SIM. On dual-SIM devices where the OS re-assigns `subscriptionId` after SIM tray changes, the user may need to review/create a new campaign for the updated SIM subscription ID.
- **Insufficient Balance / Generic Error Codes:** Android's `SmsManager` commonly reports insufficient balance, carrier blocks, and network rejections uniformly as `RESULT_ERROR_GENERIC_FAILURE` (`1`). MsgFlow displays the exact code and guidance to check balance/carrier.

---

## 2. Android OS & Foreground Service Restrictions

- **Android 15 `dataSync` Timeout:** Starting on Android 15 (API 35), `dataSync` foreground services have an OS-enforced runtime quota (e.g., 6 hours per 24-hour window). MsgFlow implements `onTimeout()` to safely pause active campaigns when notified so remaining records remain `PENDING` and no message is duplicated.
- **Manufacturer Battery Optimization:** OEM skins (MIUI/HyperOS, ColorOS, OneUI, OriginOS) may aggressively kill background services or suppress `BOOT_COMPLETED` receivers. Users running 500+ SMS campaigns should exclude MsgFlow from battery optimization and keep notifications enabled.
- **Broadcast Timeout Uncertainty:** If Android fails to deliver an `SMS_SENT` broadcast within `60s`, MsgFlow marks that SMS `UNKNOWN` rather than risking a duplicate resend. Recipients or the default Messages app should be checked before manually re-sending `UNKNOWN` records.

---

## 3. Distribution & Permissions

- **Google Play Store Eligibility:** Because MsgFlow requests `SEND_SMS` without acting as the device's default SMS handler, it typically does **not** qualify for standard public Play Store distribution. See [`GOOGLE_PLAY_POLICY.md`](GOOGLE_PLAY_POLICY.md) for internal APK sideloading guidance.
- **Release Signing:** No private signing keystore is committed to this repository. Automated GitHub Releases fall back to an ephemeral RSA-2048 key (v2+v3) when repository signing secrets are not configured; see [`BUILD_AND_RELEASE.md`](BUILD_AND_RELEASE.md) to configure a permanent keystore.

---

## 4. Testing Environment Scope

- Automated unit & integration tests execute on JVM + Robolectric SDK 34 using an abstracted `SmsTransport` and in-memory/file-backed Room database.
- **Live cellular tests** (real SMS transmission to physical phones, actual balance exhaustion, real carrier delivery receipts, physical SIM tray ejection, OEM reboot timing) could not be executed in the headless Linux build container and are documented as a physical-device test checklist in [`TESTING_REPORT.md`](TESTING_REPORT.md).

---

## 5. Offline-Only & Spreadsheet Scope

- **No Cloud Sync / No Backend:** MsgFlow has zero `INTERNET` permission; backups must be exported/imported locally via SAF.
- **Spreadsheet Row Limit:** Capped at **5,000 rows** and **50 MB** per file to avoid mobile OOM errors with Apache POI/XMLBeans.
- **No R8 Minification by Default:** `minifyEnabled false` is retained to avoid runtime reflection issues inside Apache POI/XMLBeans; Room/POI ProGuard rules are included in `app/proguard-rules.pro` for future hardening.
- **Language Support:** Complete English UI (`en-US` / `auto`). Additional language resource files can be added cleanly under `res/values-<lang>/`.
