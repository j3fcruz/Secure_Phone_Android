package com.patronhubdevs.securephone.app

import android.app.Application
import android.content.Context
import com.patronhubdevs.securephone.core.security.AppLockController
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class SecurePhoneApp : Application() {
    @Inject lateinit var lock: AppLockController

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        DebugLogging.installEarly(base)   // debug only: on-device crash capture, before providers and onCreate
    }

    override fun onCreate() {
        if (DebugLogging.isCrashProcess()) return   // the debug crash-report UI process needs no Hilt/lock setup
        super.onCreate()
        DebugLogging.install()      // no-op in release builds: nothing is ever logged there
        lock.start()
    }
}
