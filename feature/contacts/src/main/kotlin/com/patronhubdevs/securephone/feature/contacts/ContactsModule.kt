package com.patronhubdevs.securephone.feature.contacts

import com.patronhubdevs.securephone.core.telecom.CallerIdentityResolver
import com.patronhubdevs.securephone.core.telecom.ContactDirectory
import com.patronhubdevs.securephone.core.telecom.ContactSearch
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ContactsModule {
    @Binds abstract fun resolver(g: ContactsGateway): CallerIdentityResolver
    @Binds abstract fun search(g: ContactsGateway): ContactSearch
    @Binds abstract fun directory(g: ContactsGateway): ContactDirectory
}
