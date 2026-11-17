# Security

## What this app protects
* **Its own data at rest**: call history, blocklist and favorites are stored AES-256-GCM-encrypted with Android Keystore keys (ENCRYPTION_DESIGN.md).
* **Against local app access**: optional PIN (throttled) and strong-biometric unlock gate the app's screens; auto-lock on background/screen-off/inactivity; `FLAG_SECURE` (default on) blocks screenshots, screen recording and recents thumbnails.
* **Against leakage**: `allowBackup=false` plus data-extraction rules excluding all domains; keys, PIN record and throttle state live in `noBackupFilesDir`/Keystore; no network permission exists, enforced at build time and checked at runtime.
* **Backups**: password-encrypted and authenticated; corrupted/wrong-password files are rejected without changing data.

## What it does NOT protect (read this)
1. **Android's system call log is not ours.** The platform (Telecom) keeps its own call log. This app does not read it, encrypt it, or claim to. Encrypting this app's database does **not** encrypt the system log. *Clear history* optionally deletes system-log entries (needs `WRITE_CALL_LOG`, which the default-dialer role grants).
2. **Contacts stay in Android's Contacts storage.** They are read on demand; the only cache is an in-memory T9 index dropped on lock/provider change/low memory.
3. **The PIN/biometric is a UI lock, not the encryption key.** Keys are not bound to your PIN because calls must be recorded and screened while the phone is locked. Consequence: someone with an *unlocked* phone and the ability to run code as this app (e.g. root, debugger) can use the keys. The PIN protects against someone picking up your phone and opening the app, not against an attacker who owns the OS.
4. **Rooted/compromised OS, malware with elevated privileges, bootloader/firmware attacks, or a physical attacker with a working exploit** are out of scope. We do not claim protection against forensic tools that run on an unlocked or compromised device.
5. **Metadata**: call timestamps and categories are stored unencrypted (needed for ordering/filtering). See ENCRYPTION_DESIGN.md §3.
6. **Recovery**: there is none by design. A forgotten backup password cannot be recovered. If the Keystore keys are lost (e.g. device-security reset) the encrypted data is unreadable; the PIN screen reports this and the only fix is clearing app storage, which deletes all private data.
7. **Throttle reset**: an attacker who can delete this app's files can reset the PIN attempt counter (and the PIN lock itself).
8. **Typed secrets in UI memory** (see ENCRYPTION_DESIGN.md §8).

## Emergency calling
Emergency numbers (platform list ∪ a small static set) are never blockable, never sent through the SIM picker, never screened, and never need the app to be unlocked. Calls are placed only through `TelecomManager.placeCall`; no telephony restriction is bypassed and no hidden API is used.

## Offline-only policy and how it is enforced
* No `INTERNET` (or any network-state) permission; the app manifest removes them from transitive manifests with `tools:node="remove"`.
* `:app` Gradle tasks `verifyOfflineManifest{Debug,Release}` fail the build if the **merged** manifest contains a banned permission, and `verifyNoNetworkLibraries{Debug,Release}` fail if the runtime classpath contains a networking/analytics/ads/crash library. They never pass vacuously. (**Not yet executed**: they need a Gradle build.)
* `SourcePolicyTest` (JVM, **executed**: passes) rejects network permissions in any manifest, banned dependencies in any Gradle/TOML file, network APIs in source, direct logging, interpolated `SafeLog` messages, hardcoded keys/weak algorithms, `fallbackToDestructiveMigration`, the software key provider in production code, and secrets written to `SharedPreferences`. It was mutation-checked: each violation class makes it fail.
* `OfflineOperationTest` (device) checks the installed package's permission list and that sockets are refused. Airplane-mode behaviour is a manual procedure (TESTING.md).
* No network-capable image loader is used; contact photos are decoded from the Contacts Provider.

## Logging
All logging goes through `SafeLog`: static messages only, additionally redacted (digit runs, hex, base64), exceptions reduced to their class name. Release builds install no sink, so nothing is logged.

## Reporting
Security issues: contact PatronHubDevs IT Services via the project repository's security contact (fill in before publishing).
