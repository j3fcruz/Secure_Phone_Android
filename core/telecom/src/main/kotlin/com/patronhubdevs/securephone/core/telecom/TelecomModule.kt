package com.patronhubdevs.securephone.core.telecom

import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TelecomModule {
    @Provides @Singleton fun emergency(): EmergencyNumberChecker = AndroidEmergencyNumberChecker()
}
