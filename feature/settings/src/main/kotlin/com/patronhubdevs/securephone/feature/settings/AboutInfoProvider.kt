package com.patronhubdevs.securephone.feature.settings

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.time.Year

/** Reads every value from the running system / installed package; nothing here is hardcoded runtime data. Works offline. */
object AboutInfoProvider {
    fun load(context: Context, buildType: String): AboutInfo {
        val pm = context.packageManager
        val pkg = context.packageName
        val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
        else @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
        val versionName = pi.versionName ?: "unknown"
        return AboutInfo(
            appName = context.applicationInfo.loadLabel(pm).toString(),
            versionName = versionName,
            buildNumber = PackageInfoCompat.getLongVersionCode(pi),
            buildType = buildType.replaceFirstChar { it.uppercase() },
            packageName = pkg,
            androidRelease = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            releaseNotes = Changelog.forVersion(versionName),
            copyrightYear = Year.now().value,
        )
    }
}
