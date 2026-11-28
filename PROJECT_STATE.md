# Project state
**Stage:** source complete for all modules; verified only where the toolchain allowed (see BUILD_STATUS.md).

**Done and verified (JVM):** crypto engine, key versioning/rotation logic, PIN policy/hasher/authenticator, throttling, lock state machine, encrypted backup container, binary codecs, call lifecycle classification, T9/phone helpers, SafeLog/redaction, repository policy tests.
**Done, unverified (Android):** Keystore provider, biometric unlock, app lock, Room schema + encrypted repositories, key migration service, backup service, Telecom (InCallService, controller, notifications, screening, placer), Compose UI for all required screens, lock screen, in-call UI, manifest, backup rules, release config, offline verification Gradle tasks, 39 device tests.
**Remaining, in order:**
1. Run `./gradlew assembleDebug` on a networked machine; fix compile errors (expect many in Compose/Hilt/Room wiring); commit generated Room schema JSON.
2. `./gradlew test` (real JUnit) → confirm 123 still pass; `verifyOfflineManifestDebug verifyNoNetworkLibrariesDebug`.
3. Run instrumented/UI tests; tighten brittle ones.
4. Execute the device procedure in BUILD.md (calls, SIMs, Bluetooth, emergency, airplane mode, biometrics).
5. Decide SQLCipher vs. current field-level encryption (D-004) based on whether timestamp/type exposure is acceptable.
6. Add: localization, "add call", benchmarks, release keystore, privacy-policy contact/legal review.

## Update 2026-11-15 (startup crash)
Build now succeeds on the owner's machine; the debug APK installs and the Xiaomi scan passes, but the app crashes on launch. Cause unknown until `crash.txt` (from `tools/capture-crash.ps1`) is provided. Do not add features until the app launches. Three latent defects were fixed meanwhile (BUILD_STATUS.md).

## Update (no-adb diagnosis)
Debug builds now include an on-device crash reporter: after a crash a "Secure Phone crash report" screen opens with Copy/Share, (the extra launcher icon was removed after the app started working; the report now opens only automatically after a crash). **Untested**: written without a compiler for the Android code; it compiles only on the owner's machine. Release builds contain none of it.

## Update (startup crash root cause)
Cause identified by audit: manifest component names pointed at non-existent classes (see BUILD_STATUS.md). Fixed and guarded by a test; device confirmation pending. If the app still fails after rebuilding, the debug crash screen should now be able to show the next error.

## Update
Startup confirmed working on the owner's Xiaomi device after the manifest class-name fix. The debug-only "crash log" launcher icon was removed; the crash screen still opens automatically after a crash in debug builds, and release builds contain none of it.

## Update (PatronHubDevs About standard v1.1)
Settings → About implemented (`feature/settings`: AboutModel, AboutInfoProvider, AboutScreen; wired from SettingsScreen, build type passed from `BuildConfig.BUILD_TYPE` in AppRoot).
Values come from PackageManager/Build at runtime; changelog is keyed by exact versionName (`AboutVersionMappingTest` fails the build if a version bump lacks an entry).
Omitted on purpose: LibVLC/Technology section (app uses neither), Official Product Website (none assigned/verified; set `ProductIdentity.WEBSITE_URL` when PatronHubDevs assigns one).
Not yet run: unit tests, instrumented tests, build. See BUILD_STATUS.md.

## Update (zip versioning)
Delivered zips are now versioned; see docs/VERSIONING.md. Current: 1.0.1 (build 2).
