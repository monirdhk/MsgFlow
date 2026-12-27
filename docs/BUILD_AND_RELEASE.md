# Build & Release Guide — MsgFlow

## 1. Prerequisites

- **JDK:** 17+ (verified with OpenJDK 21 in this workspace; `compileOptions` targets Java 17)
- **Android SDK:** `compileSdk 35`, `targetSdk 35`, `minSdk 26`
- **Gradle Wrapper:** `./gradlew` (Gradle `8.14.3`)

> **Note:** In network environments where `repo.maven.apache.org` rate-limits requests (HTTP 429), configure a Gradle init script mirror (e.g., Google's Maven Central GCS mirror `https://maven-central.storage-download.googleapis.com/maven2/`). Do not commit environment-specific init scripts to the repository.

---

## 2. Build Commands

Run from the repository root:

```bash
# Run unit tests (JUnit + Robolectric SDK 34)
./gradlew testDebugUnitTest --no-daemon

# Run Android Lint
./gradlew lintDebug --no-daemon

# Build Debug APK
./gradlew assembleDebug --no-daemon

# Build Release APK (unsigned unless keystore.properties is configured)
./gradlew assembleRelease --no-daemon

# Build Release Android App Bundle (.aab)
./gradlew bundleRelease --no-daemon
```

---

## 3. Signing Release Builds

Never commit keystores or passwords to Git (`.gitignore` excludes `*.jks`, `*.keystore`, and `keystore.properties`).

To produce a signed release APK/AAB locally:

1. Generate an upload/release keystore if you do not already have one:
   ```bash
   keytool -genkeypair -v -keystore msgflow-release.jks \
     -alias msgflow -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Create `keystore.properties` in the project root:
   ```properties
   storeFile=/absolute/path/to/msgflow-release.jks
   storePassword=YOUR_STORE_PASSWORD
   keyAlias=msgflow
   keyPassword=YOUR_KEY_PASSWORD
   ```
3. Re-run `./gradlew assembleRelease bundleRelease --no-daemon`.
   `app/build.gradle` detects `keystore.properties` automatically and attaches the `release` signing config.

---

## 4. Output Locations

- Debug APK: `app/build/outputs/apk/debug/MsgFlow-1.0.0-universal-debug.apk` (or ABI variant name)
- Release APK: `app/build/outputs/apk/release/`
- Release AAB: `app/build/outputs/bundle/release/`
- Room Exported Schema: `app/schemas/com.monir.msgflow.db.AppDatabase/1.json`
- Lint Report: `app/build/reports/lint-results-debug.html`

---

## 5. Pre-Distribution Verification

1. Verify **zero** `android.permission.INTERNET` exists in the merged release manifest (`app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`).
2. Verify all unit tests pass (`100%`).
3. Keep `LICENSE`, `NOTICE.md`, and the matching source code commit available for GPL-3.0 compliance.
4. For signing verification on a signed APK: `apksigner verify --print-certs <path-to-apk>`.
