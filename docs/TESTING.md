# Testing

Legend: **EXECUTED** = actually run and passing in the authoring sandbox. **NOT RUN** = written, never executed (no Android toolchain/device there).

## Automated tests
| Suite | Where | Count | Status |
|---|---|---|---|
| Crypto engine, nonce uniqueness, tamper, key rotation/invalidation, blind index | `:core:crypto` JVM | 21 | **EXECUTED, pass** (shim runner) |
| PIN policy/hasher/authenticator, throttling, clock rollback/reboot, KDF known-answer, key migration of PIN/throttle | `:core:crypto` JVM | 33 | **EXECUTED, pass** |
| Backup container: wrong password, tamper, truncation at every length, hostile parameters, unicode passwords | `:core:crypto` JVM | 19 | **EXECUTED, pass** |
| Lock state machine | `:core:crypto` JVM | 9 | **EXECUTED, pass** |
| Repository-wide policy (offline, logging, hardcoded crypto, migrations…) | `:core:crypto` JVM | 12 | **EXECUTED, pass**; mutation-checked |
| Call lifecycle/outcome classification (call state transitions) | `:core:common` JVM | 11 | **EXECUTED, pass** |
| Codecs, redaction, SafeLog | `:core:common` JVM | 10 | **EXECUTED, pass** |
| T9, number helpers | `:core:common` JVM | 8 | **EXECUTED, pass** |
| Keystore provider (real Keystore, non-exportable keys, rotation) | `:core:security` androidTest | 7 | NOT RUN |
| Encrypted DB: raw-bytes-contain-no-plaintext, row-swap, paging, rotation, backup/restore/merge, wrong password | `:core:database` androidTest | 13 | NOT RUN |
| Migration helper / schema | `:core:database` androidTest | 2 | NOT RUN (needs generated schema JSON) |
| Emergency numbers, state mapping, permission denial, manifest wiring of InCall/Screening services | `:core:telecom` androidTest | 5 | NOT RUN |
| Offline operation, no network permissions, backup disabled, permission allow-list | `:app` androidTest | 5 | NOT RUN |
| Dialer navigation, limited mode (role denied), privacy status UI | `:app` Compose UI | 6 | NOT RUN |
| PIN set → lock → wrong/right PIN through the UI | `:app` Compose UI | 1 | NOT RUN |

**Total: 123 executed (all pass), 39 written but not run.** The 123 ran through `tools/jvm-verify/run.sh` using a JUnit-API shim, not Gradle/JUnit.

## Known weaknesses of the tests that were not run
* `DialerNavigationTest.keypadBuildsAndEditsANumber` locates keys by substring content description and will probably hit multiple nodes; expect to tighten it.
* `LockFlowTest` is timing-sensitive and assumes a clean install.
* "Airplane mode" cannot be toggled by an instrumented test; use the manual procedure in BUILD.md.
* Not covered by any test: multi-call/conference flows, Bluetooth routing, dual-SIM selection, notification actions, TalkBack traversal, large-dataset performance. Cover them with the manual procedure, and add benchmarks before claiming any performance numbers.

## Gaps vs. the requested test list
Database migrations: only the generic framework exists (version 1 is the only version, so there is nothing real to migrate yet). Key-version migration (a different thing) is tested. Sensitive-logging checks are static (`SourcePolicyTest`, `Redactor`/`SafeLog` tests), not a runtime logcat capture.
