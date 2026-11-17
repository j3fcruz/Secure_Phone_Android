# Architecture

Clean Architecture + MVVM, Hilt DI, Compose UI, coroutines/Flow. Dependencies point inward.

```
:app ──► :feature:{dialer,calls,contacts,favorites,blocking,privacy,settings}
            │  (calls/contacts/favorites also use :feature:dialer for CallLauncher)
            ▼
        :core:design  :core:telecom  :core:security  :core:database  :core:permissions
                              │              │              │
                              └──────────────┴──────┬───────┘
                                                    ▼
                                     :core:crypto (pure JVM)  ──►  :core:common (pure JVM)
```
* **`:core:common`** (JVM): models, phone-number helpers, T9, `CallTracker` (call lifecycle + outcome classification), binary payload/snapshot codecs, `SafeLog`.
* **`:core:crypto`** (JVM): AES-GCM engine, envelope, key-provider interface, blind index, KDF, PIN policy/hasher/authenticator, throttle, lock state machine, backup container. No Android dependency, so it is unit-tested on any JVM.
* **`:core:security`** (Android): Keystore provider, biometric manager, `AppLockController`, `FLAG_SECURE` helper, Hilt wiring (production always binds Keystore).
* **`:core:database`** (Android): Room entities/DAOs, repositories (encrypt/decrypt at the boundary), key migration, backup service.
* **`:core:telecom`** (Android): `InCallService`, `InCallController` (live call state), notifications, `CallScreeningService`, outgoing call placer, emergency checker, contact-facing interfaces.
* **`:core:permissions`**, **`:core:design`** (theme, avatar, shared composables, `AppSettings`).
* **Features**: each owns its ViewModels and screens. ViewModels that hold decrypted data extend `LockAwareViewModel` and drop state on lock.
* **Contacts access** exists only in `ContactsGateway` (`:feature:contacts`), bound to the interfaces `CallerIdentityResolver`, `ContactSearch`, `ContactDirectory` that live in `:core:telecom`, so the core never depends on a feature.
* `:core:telecom` reaches the in-call UI by a package-scoped implicit action (`SHOW_IN_CALL`) so it stays UI-agnostic.

## Two histories (important)
1. **Application-private history** (`call_records`, encrypted): written by `InCallController` when a call is removed (and by the screening service for blocked calls).
2. **Android system call log**: owned by the OS; never read or encrypted by this app; optional delete on user request.

## Call lifecycle
`onCallAdded` → `CallTracker` created (direction from `callDirection` on API 29+, else initial state) → state callbacks update the tracker and `StateFlow<List<CallUiModel>>` → notifications and `InCallActivity` render it → `onCallRemoved` writes exactly one history record from the tracker outcome (INCOMING / OUTGOING / MISSED / REJECTED; BLOCKED comes from screening). Conference parents are not recorded; children are.

## Performance choices
Keyset pagination (50/page) for history and contacts; blocklist lookups are indexed (no decryption); T9 uses an in-memory index built once per provider change; typing is debounced 60 ms; search decrypts in batches of 200. No background services beyond the system-bound Telecom services. These are design intentions; **no benchmarks have been run**.
