# Threat model

**Assets**: call history (who/when/how long), blocklist, favorites, PIN verifier, backup files, keys.
**Actors**: A) person with brief physical access to an unlocked phone; B) person with a copy of the app's files (e.g. via a removed backup, adb on a debuggable device, forensic image of storage without Keystore); C) person who obtains a backup file; D) shoulder-surfer/screenshot/screen-share; E) other apps; F) attacker with root or OS compromise; G) legal/forensic with a capable lab.

| Threat | Mitigation | Residual risk |
|---|---|---|
| A: open app, read history | PIN/biometric, auto-lock, lock on screen-off, UI state cleared on lock (`LockAwareViewModel`, nothing composed while locked) | Incoming-call screen shows caller (inherent); system call log and the stock dialer are separate surfaces |
| A: guess PIN | PBKDF2 310k, persisted escalating lockout up to 1 h, fail-closed state | A 6-digit PIN has 10^6 values; lockout makes online guessing impractical but root can reset the counter |
| B: extract the database | Fields AES-256-GCM under Keystore keys that are non-exportable | Metadata columns (timestamps, types) readable; Keystore keys usable by code running as the app |
| B: attack PIN hash offline | Verifier is also wrapped under a Keystore key | As above |
| B: swap/replay ciphertext between rows | Per-row AAD binds table + externalId | Whole-row rollback to an older valid copy is not detected |
| B: tamper with key version/header | Header in AAD; unknown version → typed error | — |
| C: brute-force a backup | PBKDF2-SHA512 600k iterations, 12+ char password, 32-byte salt, AES-GCM | A weak (12-char guessable) password is guessable offline; no pepper is possible offline |
| C: modify a backup to inject data | GCM + header HMAC + strict snapshot validation; restore is merge-only and transactional | — |
| D: screenshots/recents | `FLAG_SECURE` default on; `setRecentsScreenshotEnabled(false)` on API 33+; lock-screen notifications redacted | Photographing the screen |
| D: clipboard | Paste is read only on explicit tap; nothing is ever copied by the app | Other apps reading clipboard are out of our control |
| E: other apps read our data | App-private storage, no exported components except the dialer/telecom entry points required by Android, `allowBackup=false` | — |
| E: abuse exported services | `BIND_INCALL_SERVICE` / `BIND_SCREENING_SERVICE` permissions (system-only); activity for in-call UI is not exported; notification receiver is not exported | — |
| Data exfiltration by the app itself | No network permission; build-time and runtime checks | OS-level covert channels are out of scope |
| Accidental disclosure via logs | `SafeLog` redaction, no release sink, static-message lint test | — |
| Hostile restore file causes DoS | Size/iteration/count bounds checked before work | — |
| F: root / OS compromise | **Not defended.** Keys are usable by processes running as the app. | Documented |
| G: lab forensics on unlocked/compromised device | **Not defended.** `secure_delete` and WAL truncation help only against casual recovery | Documented |
| Keystore loss/invalidations | Typed `KeyInvalidated`/`UnknownKeyVersion`; migration never retires a key while data depends on it | Data unrecoverable if keys are lost; backups are the recovery path |
| Emergency-call interference | Emergency numbers bypass all app logic; screening fails open; no blocking of emergency numbers | Platform emergency list is assumed correct |

**Out of scope**: supply-chain compromise of dependencies (mitigated only by keeping them few and avoiding networking libraries), compromised build machine, user-installed accessibility malware, malicious default launcher overlays.
