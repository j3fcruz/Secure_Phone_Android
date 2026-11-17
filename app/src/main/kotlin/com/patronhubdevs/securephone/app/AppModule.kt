package com.patronhubdevs.securephone.app

import android.content.Context
import com.patronhubdevs.securephone.core.design.AppSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton fun appSettings(@ApplicationContext c: Context) = AppSettings(c)
}
