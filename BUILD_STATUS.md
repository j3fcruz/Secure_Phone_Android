# Build status
*Last updated 2026-11-15, authoring sandbox (JDK 21, kotlinc 2.2.21, no Android SDK, no access to Google Maven / Maven Central / Gradle distributions).*

Legend: **PASS** = executed and passed. **BLOCKED** = could not be run here, cause given. **NOT RUN** = nothing prevented it except the toolchain being absent; same as BLOCKED for acceptance purposes.

## Verification results
| Check | Result | Evidence / reason |
|---|---|---|
| `:core:common` + `:core:crypto` compile (kotlinc 2.2.21, JDK 21) | **PASS** | `tools/jvm-verify/run.sh` |
| 123 JVM unit/policy tests | **PASS** 123/123 | Run through a JUnit-API shim (not real JUnit/Gradle). Two earlier failures were test bugs / a missing manifest, fixed; not hidden. |
| Policy tests catch violations (mutation check) | **PASS** | 8 violation classes injected, each made a test fail; one vacuous check found and fixed. |
| All 21 XML files well-formed | **PASS** | parsed with Python `minidom` |
| Syntax-only parse of the 62 Android/Compose sources | **PASS (limited)** | No parse errors. 3,800+ *semantic* errors are expected because Android/Compose/Hilt/Room are not on the classpath. This proves nothing about type correctness. |
| `./gradlew assembleDebug` / `assembleRelease` | **BLOCKED** | Network: dl.google.com, repo1.maven.org, services.gradle.org, plugins.gradle.org unreachable (probed, curl status 000). `./gradlew` itself was never executed. |
| Debug APK | **BLOCKED** | needs the build |
| Release configuration | **Written, BLOCKED** | R8 + resource shrinking on; unsigned unless `keystore.properties`; not exercised |
| Room schema export / `MigrationTest` | **BLOCKED** | needs Room compiler |
| Android lint | **BLOCKED** | |
| All instrumented + Compose UI tests (39) | **BLOCKED** | no device/SDK |
| Merged-manifest offline check (`verifyOfflineManifest*`) | **BLOCKED** | needs `processDebugMainManifest`. The *source* manifests and Gradle files pass the JVM policy test. |
| Classpath check (`verifyNoNetworkLibraries*`) | **BLOCKED** | needs dependency resolution. Note it includes transitive libs, which the source scan cannot see. |
| Default-dialer role, real in/out calls, dual-SIM, Bluetooth, biometrics, call screening, emergency dialing | **BLOCKED** | device-only; procedure in BUILD.md |

### Exact dependencies that could not be resolved
Gradle distribution 8.14.7 · `com.android.tools.build:gradle` 8.13.0 (AGP) · KSP plugin `2.2.21-2.0.5` and Hilt Gradle plugin 2.57.2 (versions exist upstream, artifacts not fetched) · `androidx.room:room-{runtime,ktx,compiler,testing}:2.7.2` · `androidx.compose:compose-bom:2025.09.01` (+ ui, material3, material-icons-extended, ui-tooling, ui-test-junit4/manifest) · `androidx.navigation:navigation-compose:2.9.0` · `androidx.hilt:hilt-navigation-compose:1.2.0` · `androidx.activity:activity-compose:1.10.1` · `androidx.core:core-ktx:1.16.0` · `androidx.lifecycle:*:2.9.0` (runtime-compose, viewmodel, viewmodel-compose, process) · `androidx.biometric:biometric:1.1.0` · `androidx.fragment:fragment:1.8.5` · `com.google.dagger:hilt-android(+compiler):2.57.2` · `org.jetbrains.kotlinx:kotlinx-coroutines-{android,test}:1.10.2` · `junit:junit:4.13.2` · `androidx.test:{runner:1.6.2,rules:1.6.1}` · `androidx.test.ext:junit:1.2.1`. Only Kotlin 2.2.21, KSP, Hilt and Gradle were checked against real upstream tags.

## Acceptance criteria
| # | Criterion | Status |
|---|---|---|
| 1 | App builds | **BLOCKED**, expect compile errors on first build |
| 2 | Dialer UI works | Written; **BLOCKED** |
| 3 | Default-dialer role works on a device | Written; **BLOCKED** |
| 4 | Real incoming/outgoing call handling | Written; **BLOCKED**; lifecycle classification logic **PASS** on JVM |
| 5 | Encrypted private storage | Crypto/envelope/blind index **PASS** on JVM; Room + Keystore integration **BLOCKED** |
| 6 | Authentication and biometric locking | PIN, throttle, lock logic **PASS** on JVM; biometric + UI **BLOCKED** |
| 7 | Encrypted backup/restore | Container + codec **PASS** on JVM; SAF/DB integration **BLOCKED** |
| 8 | Offline-only verified | Source-level **PASS**; merged-manifest/classpath/runtime **BLOCKED** |
| 9 | Automated tests pass | **123 pass; 39 not run.** Criterion not met until the 39 run. |
| 10 | Documentation accurate | Written; accuracy of everything marked BLOCKED rests on first real build/test |

## Known risks and gaps (be skeptical of the Android layer)
* **Android code has never been type-checked.** Specific spots most likely to need fixes: Compose APIs/Icon names, `NotificationCompat.CallStyle`, ContactsContract column constants on `Phone`, Room KSP output, Hilt module wiring across feature modules, `Modifier.weight` scope usage, Navigation arguments.
* `DialerNavigationTest` and `LockFlowTest` are brittle (see TESTING.md).
* Not implemented: "Add call" in the in-call screen; Bluetooth device names; localization (all UI strings are literals); measured performance numbers; TalkBack verification beyond content descriptions; wide-screen layout testing.
* Migrations: only schema version 1 exists.
* Metadata (call timestamps/types) is stored unencrypted by design (D-004).
* Release signing needs your keystore.

## Startup crash report (2026-11-15, real device: Xiaomi/Redmi, "Secure Phone keeps stopping" at launch)
* **Exact exception: NOT YET KNOWN.** The authoring sandbox has no adb and no access to the device; only the generic crash dialog was provided. Nothing has been verified on a device.
* **Root cause: NOT YET DETERMINED.** Three defects were found by code inspection and fixed; none is confirmed to be the reported crash.
  1. `LockAwareViewModel` invoked `onLocked()` from the base-class constructor (viewModelScope uses `Main.immediate`), which would dereference uninitialised subclass fields when a ViewModel is created while locked.
  2. The screen-off receiver used `RECEIVER_NOT_EXPORTED`; on API < 33 AndroidX adds a permission the system sender does not hold, so the app would never lock on screen-off.
  3. `PRAGMA secure_delete = ON` and `wal_checkpoint(TRUNCATE)` were `query(...).close()` without stepping the cursor, so they never executed (docs claimed they did).
* **Tests executed after the change:** JVM suite (see below). The three fixes are in Android-only code and are **not covered by any executed test**.
* **To capture the real exception:** `powershell -ExecutionPolicy Bypass -File tools\capture-crash.ps1`, then send `crash.txt`.
* **Verified from the user's own build output (their machine):** `assembleDebug` succeeds; `verifyOfflineManifestDebug` (merged manifest has no network permissions) and `verifyNoNetworkLibrariesDebug` (155 modules, none forbidden) pass.

## Update (no-adb diagnosis)
Debug builds now include an on-device crash reporter: after a crash a "Secure Phone crash report" screen opens with Copy/Share, (the extra launcher icon was removed after the app started working; the report now opens only automatically after a crash). **Untested**: written without a compiler for the Android code; it compiles only on the owner's machine. Release builds contain none of it.

## Startup crash: ROOT CAUSE FOUND (code-verified; NOT yet confirmed on the device)
* **Exception (inferred, not captured):** `java.lang.ClassNotFoundException: com.patronhubdevs.securephone.SecurePhoneApp` ("Unable to instantiate application"), thrown by Android while starting the process, before any app code runs.
* **Root cause:** `app/src/main/AndroidManifest.xml` used relative names (`.SecurePhoneApp`, `.MainActivity`, `.incall.InCallActivity`). Relative names resolve against the module `namespace` (`com.patronhubdevs.securephone`), but the classes are in the `.app` sub-package, so the referenced classes do not exist. The compiler and AGP do not check this; the Gradle build succeeded and the APK installed normally.
* **Why the on-device crash screen never appeared:** it is installed from inside the Application class, which could not be instantiated.
* **Fix:** the three manifest entries now use fully-qualified names (`com.patronhubdevs.securephone.app.*`). The `:core:telecom` manifest was already correct.
* **Guard added:** `SourcePolicyTest.everyManifestComponentResolvesToARealClass` resolves every manifest component against its module namespace and fails if no such class exists. Mutation-checked: it fails with the old names.
* **Executed:** JVM suite 124/124 pass. **Not executed:** build, install and launch on a device. Whether this fully resolves the crash is unconfirmed until the owner installs the rebuilt APK; other startup defects could still exist behind this one.

## Update
Startup confirmed working on the owner's Xiaomi device after the manifest class-name fix. The debug-only "crash log" launcher icon was removed; the crash screen still opens automatically after a crash in debug builds, and release builds contain none of it.

## About screen (v1.1 standard) — status
Written, NOT yet compiled or tested. To verify: `./gradlew test lint assembleDebug`, then `./gradlew :feature:settings:connectedDebugAndroidTest` on a device/emulator (AboutScreenTest).
Manual checks still needed: link opens default browser, airplane-mode display, light/dark appearance, TalkBack reading of rows.
