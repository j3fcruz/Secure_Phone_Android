package com.patronhubdevs.securephone.core.security

import android.content.Context
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.AuthThrottle
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.FileBlobStore
import com.patronhubdevs.securephone.core.crypto.KeyMaterialProvider
import com.patronhubdevs.securephone.core.crypto.PinAuthenticator
import com.patronhubdevs.securephone.core.crypto.PinHasher
import com.patronhubdevs.securephone.core.crypto.SecureBlobStore
import com.patronhubdevs.securephone.core.crypto.TrustedClock
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object SecurityModule {
    /** Production key source is ALWAYS the Android Keystore. (No software fallback; see SECURITY.md.) */
    @Provides @Singleton fun keys(): KeyMaterialProvider = AndroidKeystoreKeyMaterialProvider()
    @Provides @Singleton fun engine(k: KeyMaterialProvider) = AeadCryptoEngine(k)
    @Provides @Singleton fun blind(k: KeyMaterialProvider) = BlindIndexer(k)
    /** noBackupFilesDir: never included in Auto Backup or device-to-device transfer. */
    @Provides @Singleton fun blobStore(@ApplicationContext c: Context): SecureBlobStore = FileBlobStore(File(c.noBackupFilesDir, "security"))
    @Provides @Singleton fun clock(@ApplicationContext c: Context): TrustedClock = AndroidClock(c)
    @Provides @Singleton fun throttle(e: AeadCryptoEngine, s: SecureBlobStore, c: TrustedClock) = AuthThrottle(e, s, c)
    @Provides @Singleton fun pin(e: AeadCryptoEngine, s: SecureBlobStore, t: AuthThrottle) = PinAuthenticator(e, s, PinHasher(), t)
    @Provides @Singleton fun biometric(@ApplicationContext c: Context, s: SecureBlobStore) = BiometricUnlockManager(c, s)
    @Provides @Singleton fun settings(@ApplicationContext c: Context) = SecuritySettings(c)
}
