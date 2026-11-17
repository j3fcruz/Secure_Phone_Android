# Room, Hilt/Dagger and AndroidX ship consumer rules. Nothing app-specific needs keeping:
# Telecom/Screening services and activities are kept via their manifest entries.
# Logging: the app has no android.util.Log calls in release (SafeLog has no sink), nothing to strip.
