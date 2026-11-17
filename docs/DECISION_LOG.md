# Decision log
| ID | Decision | Why / trade-off |
|---|---|---|
| D-001 | Pure-JVM `:core:common` and `:core:crypto` | Lets the security-critical logic be compiled and tested without Android/Gradle (essential in the restricted authoring sandbox). |
| D-002 | Never supply GCM IVs; read them from the provider | Android Keystore enforces randomized IVs; removes caller-side nonce mistakes. |
| D-003 | `compileSdk/targetSdk` pinned to 36 | "Latest installed" cannot be determined without an SDK; bump with AGP. |
| D-004 | Per-field encryption in Room instead of SQLCipher | No native third-party dependency (spec: avoid unnecessary deps; Keystore-held keys; no passphrase management). Cost: timestamps/types and blind indexes are plaintext; searching requires in-memory decrypt. SQLCipher would hide that metadata and is the likely upgrade path. |
| D-005 | Blind index = HMAC (Keystore key) over last 10 digits | O(1) blocklist lookup in the screening path without decryption. Cost: rare collisions between numbers sharing last 10 digits. |
| D-006 | PBKDF2-HMAC-SHA512 (310k PIN / 600k backup) | Only modern KDF in the Android platform. Argon2/scrypt need a native dependency; ids are stored so it can be added. |
| D-007 | Password pre-encoding NFKC→UTF-8→hex→ASCII | Provider-independent derivation so backups restore across devices/Android versions. |
| D-008 | PIN/biometric gate the UI, not the data keys | Calls must be recorded/screened while locked. Stated plainly in SECURITY.md. |
| D-009 | No software key fallback; StrongBox→TEE only | "Do not silently downgrade". Actual level is displayed. |
| D-010 | Throttle fails closed on tampered state; persists attempt before verifying | Prevents free guesses by killing the process or corrupting state. |
| D-011 | Backup = single AES-GCM over a bounded snapshot + header HMAC key-check | Simple, authenticated, distinguishes wrong password from corruption. Limit ~100 MiB. |
| D-012 | Restore is merge-only and transactional | Spec: never overwrite existing data. |
| D-013 | Key rotation must also migrate PIN record and throttle state | Found while designing rotation: they are Keystore-encrypted too; retiring v1 would otherwise lock users out. Tested. |
| D-014 | No Paging library; manual keyset pagination | Fewer dependencies; stable under inserts. |
| D-015 | No image-loading library | They bundle network stacks (violates policy); contact photos decoded directly. |
| D-016 | `IN_CALL_SERVICE_RINGING=false` | The platform rings; avoids audio-focus/ringtone code. |
| D-017 | Notification buttons via EntryPoint receiver | Kotlin cannot call the abstract `BroadcastReceiver.onReceive` super that Hilt's receiver pattern requires. |
| D-018 | Release APK unsigned unless `keystore.properties` exists | Never sign release with the debug key. |
| D-019 | Policy tests scan the repo (and are mutation-checked) | Offline/logging/crypto rules are enforced by CI, not by convention. A mutation run found one vacuous check (SafeLog interpolation); fixed. |
| D-020 | `LockAwareViewModel` skips the initial lock-state snapshot (`drop(1)`) | `Main.immediate` delivers it inside the base constructor; subclasses are not yet initialised. |
| D-021 | Screen-off receiver registered `RECEIVER_EXPORTED` | Protected system broadcast; NOT_EXPORTED prevents delivery on API < 33. |
| D-022 | PRAGMA statements are stepped (`use { moveToFirst() }`) | Unstepped cursors never execute the statement. |
| D-023 | Debug-only on-device crash reporter (`DebugLogging.installEarly` + `CrashReportActivity` in a `:crash` process); release variant is a no-op | Lets a tester read a startup crash without adb. Plain views (no Hilt/Compose/Room) so it works when those fail; the Application skips Hilt in the crash process. Not present in release builds. |
| D-024 | Manifest component names are fully qualified, and a JVM test verifies every one resolves to a real class | Relative names resolve against the namespace, not the source package; a mismatch builds cleanly and crashes at process start. |
