# Encryption design

Everything below uses only platform primitives (`javax.crypto`, Android Keystore, `java.security`). There is no
custom cipher, mode, KDF or MAC construction beyond composing standard ones as described.

## 1. Keys (`:core:security` → `AndroidKeystoreKeyMaterialProvider`)
| Alias | Algorithm | Purpose | Notes |
|---|---|---|---|
| `pds.aead.vN` | AES-256, GCM | Row/blob encryption | `setRandomizedEncryptionRequired(true)`: the Keystore generates every IV. Not user-auth-bound (see SECURITY.md). |
| `pds.blind.vN` | HMAC-SHA256 | Blind indexes | Created together with the AEAD key of the same version. |
| `pds.biometric.v1` | AES-256, GCM | Proves a biometric unlock | `setUserAuthenticationRequired(true)`, per-use, `BIOMETRIC_STRONG`, invalidated on new enrollment. |

* StrongBox is requested first, falls back to the TEE. **There is no software fallback**: if the Keystore cannot create a key, the operation fails. The achieved level (`HARDWARE_STRONGBOX` / `HARDWARE_TEE` / `SOFTWARE`) is read back from `KeyInfo` and shown in *Privacy & security*; if it cannot be determined, the weakest level is reported.
* Versioning: the current version is the highest `pds.aead.vN`. `KeyMigrationService.rotate()` creates N+1, re-encrypts all rows, the PIN verifier and throttle state, and only then deletes older keys. If any item fails, old keys are kept.

## 2. Envelope (every encrypted field/blob)
```
0xA7 | fmt=1 | keyVersion(u16 BE) | ivLen=12 | IV(12) | AES-256-GCM ciphertext || 128-bit tag
AAD = header bytes || u32(len(context)) || context
```
* **Nonce**: never supplied by us; the provider generates a random 96-bit IV and we store it. NIST SP 800-38D bounds random-IV GCM to about 2^32 messages per key; rotation keeps this far away for this app's data volumes. Tested: 50,000 encryptions, zero IV collisions (JVM provider) and 2,000 on the real Keystore (device test, not yet run).
* **Context binding** (`Contexts` in `:core:database`): `pds:db:<table>:<externalId>:payload:v1`. Moving a ciphertext to another row, table or purpose fails authentication. Tested.
* **Header binding**: the key version is part of the AAD, so rewriting it is detected.
* Errors are typed (`Malformed`, `UnsupportedFormat`, `UnknownKeyVersion`, `KeyInvalidated`, `AuthenticationFailed`) with static messages; they never contain data. Tag failures are intentionally indistinguishable (wrong key vs. tampering).

## 3. Database (Room)
Per-field encryption, not whole-file encryption (see DECISION_LOG D-004 for why SQLCipher was not used).

| Plaintext columns | Why | What it reveals to someone holding the file |
|---|---|---|
| `id`, `external_id` (random UUID) | identity, dedupe on restore | row count |
| `timestamp_ms`, `type` (calls) | ordering, paging, filtering | **when** calls happened and their category (missed/incoming/…); not who or how long |
| `position` (favorites) | ordering | order |
| `key_version` | migration | which key generation |
| `number_index`, `lookup_index` | equality lookup | whether two rows share the same number/contact (not the value) |

Encrypted in `payload`: number, display name, contact lookup key, SIM label, duration, blocklist label and creation time, favorite lookup key.

*Blind index* = `HMAC-SHA256(blindKey, domain || 0x00 || matchKey)`, with `matchKey` = last 10 digits. The key lives in the Keystore, so low-entropy phone numbers cannot be brute-forced from the database file alone. Lookups probe every available key version so blocking keeps working mid-rotation. Trade-off: two different numbers with identical last 10 digits collide (rare; documented in the UI as "duplicate").

`PRAGMA secure_delete = ON` and `wal_checkpoint(TRUNCATE)` after *Clear history* reduce residue of deleted rows. This is best-effort against flash-level recovery.

Search over history decrypts rows in bounded batches of 200 in memory; there is no plaintext search index on disk.

## 4. PIN
* Policy: 6–12 digits; rejects repeats, ascending/descending runs, and a common-PIN list.
* Verifier: PBKDF2-HMAC-SHA512, 310,000 iterations, 16-byte random salt, 32-byte output (OWASP guidance for this PRF is ≥ 210,000). Parameters are stored with the record; `needsRehash` upgrades it transparently on the next successful login.
* The record is then **wrapped in an AES-GCM envelope under a Keystore key**, so a copied app directory cannot be attacked offline without the device-bound key.
* Comparison is `MessageDigest.isEqual` (constant time). Malformed records never match; absurd iteration counts are rejected without computing.
* Password → bytes: NFKC-normalize → UTF-8 → hex → ASCII `char[]` → PBKDF2. This removes provider differences in char-to-byte conversion (UTF-8 vs 8-bit), so a backup made on one device opens on another. A known-answer test (RFC 7914 vector) validates the platform PBKDF2 itself.
* Argon2/scrypt are not in the Android platform; adding them requires a third-party native library. `KdfAlgorithm` ids are stored so this can be added later without breaking old data.

## 5. Throttling
Failures 1–4 free, then 30 s, 1 min, 5 min, 15 min, 30 min, 60 min (cap). The attempt is **persisted before** verification. State is AES-GCM protected; if it fails authentication the app **fails closed** (maximum lockout). Time: monotonic `elapsedRealtime` within a boot; after a reboot the wall clock; if the wall clock moved backwards the full delay re-applies. Limitation: someone who can delete app files (root) can reset the counter.

## 6. Biometric unlock
Enabling encrypts a random token under `pds.biometric.v1`, which Keystore only permits after a real `BIOMETRIC_STRONG` authentication through a `CryptoObject`. Unlocking must decrypt that token. Enrolling a new biometric invalidates the key; biometric unlock is then disabled and the PIN remains. Device credential (PIN/pattern of the phone) is deliberately not accepted as a fallback.

## 7. Backup container (`PSPB` v1)
```
"PSPB" | ver=1 | kdfId | iterations(u32) | saltLen | salt(32) | ivLen=12 | iv
       | keyCheck(32) | ciphertextLen(u32) | AES-256-GCM(ciphertext||tag)
```
* KDF: PBKDF2-HMAC-SHA512, **600,000** iterations (configurable via `BackupKdfParams`), 32-byte random salt, 64 bytes of output: first 32 = AES key, last 32 = check key.
* `keyCheck = HMAC-SHA256(checkKey, header)`: lets the app say **"wrong password"** separately from **"corrupted"**. Header damage and a wrong password are indistinguishable by design and reported together.
* GCM AAD = header ‖ keyCheck, so any header change is detected. A fresh salt per file gives a fresh AES key per file, so the random IV cannot collide.
* On open, parameters are bounded (iterations 10,000–5,000,000; salt 16–64 bytes; file ≤ ~100 MiB) before any derivation, so a crafted file cannot hang the app.
* Minimum password: 12 characters. **No recovery**: lose the password, lose the backup.
* Never written in plaintext: the snapshot exists only in memory and the byte array is wiped after sealing. Strings created while building it remain until GC (limitation).
* Restore = merge inside one transaction: nothing is overwritten or deleted, existing entries are counted as skipped, emergency numbers are never imported into the blocklist, and any failure rolls everything back.
* Backups contain call history, blocklist and favorites. They do **not** contain the PIN, biometric state, or keys.

## 8. Memory hygiene
PIN/password arrays are wiped by the callee; decrypted payload buffers are wiped via `decryptUse`. UI text fields hold the typed PIN/password as an immutable `String` until the dialog closes (Compose limitation), and decoded Kotlin strings (names/numbers) cannot be wiped. This reduces, not eliminates, plaintext lifetime.
