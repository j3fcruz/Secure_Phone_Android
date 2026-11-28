# PatronHubDevs Secure Phone
Offline-only, privacy-first Android dialer by PatronHubDevs IT Services (`com.patronhubdevs.securephone`). Kotlin, Jetpack Compose + Material 3, Clean Architecture + MVVM, Hilt, Room with per-field AES-256-GCM (Android Keystore), real calls through Android Telecom. No network permission, accounts, analytics or ads.

> **Status: source complete, not yet built.** The security core is verified on the JVM (123 tests passing); the Android layer has never been compiled or run. Read `docs/BUILD_STATUS.md` first.

* Docs: `docs/` (SECURITY, THREAT_MODEL, ENCRYPTION_DESIGN, ARCHITECTURE, PERMISSIONS, TESTING, BUILD, PRIVACY_POLICY, DECISION_LOG) and top-level `BUILD_STATUS.md`, `PROJECT_STATE.md`.
* Build: see `docs/BUILD.md`.
* Honest limits: the app encrypts **its own** history; Android's system call log is separate and is not encrypted by it. The PIN locks the UI, it is not the data key. Root/OS compromise is out of scope (`docs/SECURITY.md`).
