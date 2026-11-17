# Permissions

No network permission is declared or allowed (INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE are removed from the merged manifest). Bluetooth permissions are also not used: audio routing is delegated to Telecom, which handles headsets.

| Permission | Declared in | When requested | Why | If denied |
|---|---|---|---|---|
| `CALL_PHONE` | `:core:telecom` | On first call attempt | `TelecomManager.placeCall` | Message shown; nothing else breaks |
| `READ_PHONE_STATE` | `:core:telecom` | Together with `CALL_PHONE` | List SIMs for dual-SIM choice | Calls use the default SIM |
| `READ_CONTACTS` | `:app` | When opening Contacts/Favorites/Blocking, via a card with explanation | Caller names/photos, search, T9 | Screens explain; numbers still shown; "unknown number" rule fails open |
| `POST_NOTIFICATIONS` (API 33+) | `:app` | Via system prompt when needed | Incoming/ongoing call notifications | In-call screen still opens; heads-up/full-screen path may not |
| `WRITE_CALL_LOG` | `:core:telecom` | Only used if granted (default-dialer role grants it) | Optional deletion of **Android's** call log when you clear history | Option hidden; private history still cleared |
| `USE_FULL_SCREEN_INTENT` | `:core:telecom` | Install-time (normal permission) | Show the incoming-call screen over the lock screen | Notification only |
| `USE_BIOMETRIC` | expected to be merged from AndroidX Biometric (verify in the merged manifest) | Install-time | Biometric unlock | PIN only |

**Not requested on purpose**: `READ_CALL_LOG` (the app never reads Android's call log), `WRITE_CONTACTS` (edits go through the system Contacts app), `READ_PHONE_NUMBERS`, `MANAGE_OWN_CALLS`, `RECORD_AUDIO`, location, storage (backups use the Storage Access Framework, which grants access only to the file you choose).

**Roles**: default dialer (`ROLE_DIALER`, requested through `RoleManager`, legacy intent below API 29) and call screening (`ROLE_CALL_SCREENING`, API 29+). Without the dialer role the app runs in *limited mode*: dial pad, contacts, favorites, blocklist management, backup and app lock work and calls can be placed (Android shows its own call screen); this app's call screens, private call recording, in-app hold/merge/mute and incoming-call blocking need the role.

**Private history vs. system call log**: with the dialer role the app records calls in its own encrypted database. Android independently keeps its system call log; this app does not control it (see SECURITY.md).
