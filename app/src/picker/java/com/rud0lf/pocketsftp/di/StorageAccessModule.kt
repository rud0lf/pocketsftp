package com.rud0lf.pocketsftp.di

import android.content.Context
import com.rud0lf.pocketsftp.core.api.PhoneAccess
import com.rud0lf.pocketsftp.storage.media.MediaStorePhoneAccess
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object StorageAccessModule {
    @Provides
    @Singleton
    fun providePhoneAccess(@ApplicationContext context: Context): PhoneAccess =
        MediaStorePhoneAccess(context)
}
