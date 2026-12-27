## Summary
<!-- Briefly describe what changed and why. -->

## Related Issue
<!-- e.g., Fixes #12 -->

## Checklist
- [ ] `./gradlew lintDebug testDebugUnitTest assembleDebug --no-daemon` passes locally
- [ ] Zero `android.permission.INTERNET` or analytics/cloud SDKs added
- [ ] Phone numbers remain stored/exported as `String` (preserving leading zeros)
- [ ] No auto-sending after import and no auto-retry of `SENT` / `UNKNOWN` records
- [ ] No raw phone numbers, SMS bodies, keystores, or secrets logged/committed
- [ ] GPL-3.0-or-later license headers included on new/modified source files
- [ ] Unit/Robolectric tests added or updated where applicable
