# GPL-3.0 License Compliance Report — MsgFlow

This document records how **MsgFlow** (`com.monir.msgflow`) satisfies the GNU General Public License v3.0 (`GPL-3.0-or-later`).

| Requirement | Status | Evidence |
|---|---|---|
| Include complete GPL-3.0 license text | Compliant | `LICENSE` retained verbatim at repository root |
| Copyright notices on source files | Compliant | Source files carry `Copyright (C) 2026 Monir Hossain / MsgFlow contributors` (`GPL-3.0-or-later`) |
| Document third-party dependency licenses | Compliant | Listed in `NOTICE.md` and in-app `res/raw/licenses.md` (AndroidX, Material 3, Apache POI, Markwon, Material Icons, test deps) |
| Provide Corresponding Source Code upon distribution | Required on Distribution | Complete Android Studio project, Gradle scripts, resources, Room schemas, and build docs live in this repository (`https://github.com/monirdhk/MsgFlow`) |
| Avoid GPL-incompatible or proprietary tracking SDKs | Compliant | Zero analytics, ads, cloud SDKs, or `INTERNET` permission |

## Distribution Checklist (Before Sharing Binaries)

1. Link directly to the exact source tag/commit corresponding to the APK/AAB version (`v1.0.0`, `versionCode 10000`).
2. Keep `LICENSE`, `NOTICE.md`, and the in-app **Open Source Licenses** screen (`R.raw.licenses`) intact.
3. Verify zero `android.permission.INTERNET` in the merged release manifest.
