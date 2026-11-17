# Building

Requirements: Android Studio (current stable), JDK 17+, Android SDK 36 platform, network access to Google Maven / Maven Central / Gradle for the **build** (the app itself is offline).

```bash
./gradlew assembleDebug                  # app/build/outputs/apk/debug/
./gradlew test                           # JVM unit tests incl. SourcePolicyTest (real JUnit 4.13.2)
./gradlew connectedDebugAndroidTest      # device/emulator tests (API 26+; see TESTING.md)
./gradlew verifyOfflineManifestDebug verifyNoNetworkLibrariesDebug
./gradlew assembleRelease                # also runs the offline verification tasks
```
* **First build**: Room generates `core/database/schemas/…/1.json`. **Commit it**; `MigrationTest` needs it.
* **Versions** are in `gradle/libs.versions.toml`. Kotlin, KSP and Hilt were checked against upstream tags; AGP, Room, Compose BOM, Navigation, Biometric, Fragment, Lifecycle were **not resolvable when this was written** and may need nudging to the nearest existing release.
* **compileSdk/targetSdk = 36** are pinned in the root and app build files (not "latest installed").
* **Release signing**: create an untracked `keystore.properties` at the repo root (`storeFile`, `storePassword`, `keyAlias`, `keyPassword`). Without it the release APK is deliberately **unsigned**; it is never signed with the debug key.
* **Restricted environments** (no Maven): `KOTLINC=/path/to/kotlinc tools/jvm-verify/run.sh` compiles and tests `:core:common` and `:core:crypto` with a JUnit-API shim. This is a fallback, not a replacement for `./gradlew test`.
* `gradlew` and the wrapper jar were fetched from the Gradle repository tag v8.14.7; verify the wrapper checksum against gradle.org if you care.

## Device test procedure for things no emulator build can prove
1. Install debug APK on a physical dual-SIM phone. *Settings → Make default phone app* → accept the system prompt.
2. Place an outgoing call (choose a SIM), end it; receive an incoming call, answer, hold, resume, mute, speaker, DTMF; verify entries in *Recents* with correct type/duration.
3. Decline, ignore (missed) and block a call; verify REJECTED / MISSED / BLOCKED entries.
4. Pair a Bluetooth headset; verify the *Bluetooth* route chip appears and audio moves.
5. Dial 112/911 (use a network-less test number/emulator console) and confirm no SIM picker and no blocking.
6. Enable airplane mode; confirm everything except carrier calls works (history, blocklist, backup to local storage, lock).
7. Set PIN, enable biometrics, add a fingerprint in Android settings, confirm biometric unlock is turned off and PIN works.
8. Create a backup, clear history, restore, confirm entries return and wrong password is rejected.
