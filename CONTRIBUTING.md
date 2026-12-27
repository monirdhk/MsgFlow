# Contributing to MsgFlow

Thank you for helping improve **MsgFlow**! Please read these guidelines before opening a pull request.

---

## Development Setup

- **JDK:** 17+
- **Android SDK:** `compileSdk 35`, `targetSdk 35`, `minSdk 26`
- **Gradle Wrapper:** `./gradlew` (no global Gradle installation needed)

```bash
git clone https://github.com/monirdhk/MsgFlow.git
cd MsgFlow
./gradlew testDebugUnitTest --no-daemon
```

---

## Non-Negotiable Architecture Rules

1. **Offline-First (Zero `INTERNET` Permission):** Do not add `android.permission.INTERNET`, analytics, telemetry, cloud sync, or ad SDKs.
2. **Phone Numbers as Strings:** Always store and export phone numbers as text (`@` cell format in XLSX) so Bangladeshi leading zeros (`013`–`019`) are preserved.
3. **Never Auto-Send:** Never trigger SMS sending automatically after spreadsheet import or draft creation. Always require explicit user confirmation.
4. **Single-SIM Lock:** Never silently switch to another SIM if the locked SIM becomes unavailable — pause the campaign instead.
5. **Duplicate Prevention:** Never auto-retry `SENT` or `UNKNOWN` queue items. Mark interrupted `SENDING` items as `UNKNOWN` for manual review.
6. **Privacy in Logs:** Never log raw phone numbers or full SMS message contents.
7. **GPL-3.0 Compliance:** Retain `LICENSE`, `NOTICE.md`, and add a GPL-3.0-or-later header to new source files (`Copyright (C) 2026 Monir Hossain / MsgFlow contributors`).
8. **Room Migrations:** Never use `fallbackToDestructiveMigration()`. Append explicit migrations in `DatabaseMigrations.java` and commit the updated schema JSON under `app/schemas/`.

---

## Before Opening a Pull Request

Run all checks locally:

```bash
./gradlew lintDebug testDebugUnitTest assembleDebug --no-daemon
```

- Keep PRs focused and well-scoped.
- Add or update unit/Robolectric tests (`@Config(sdk = 34)`) for bug fixes and new features.
- Do **not** commit keystores, `keystore.properties`, `local.properties`, or real recipient phone numbers/messages.
- Do **not** claim live carrier/SIM behavior was verified unless tested on physical hardware with authorization.
