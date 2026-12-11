package com.example.solariotmobile.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.example.solariotmobile.domain.auth.TinkTokenCipher
import com.example.solariotmobile.domain.auth.TokenStore
import com.example.solariotmobile.repository.SettingRepository
import com.google.gson.Gson
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "setting"
)

/** Encrypted tokens only. Excluded from backups and device transfers (res/xml/data_extraction_rules.xml). */
private val Context.authDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "auth"
)

@Module
@InstallIn(SingletonComponent::class)
class DataStoreModule {
    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.dataStore
    }

    @Provides
    @Singleton
    @AuthDataStore
    fun provideAuthDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return context.authDataStore
    }

    @Provides
    @Singleton
    fun provideTokenStore(
        @AuthDataStore dataStore: DataStore<Preferences>,
        @ApplicationContext context: Context,
        gson: Gson
    ): TokenStore = TokenStore(dataStore, TinkTokenCipher(context), gson)

    @Provides
    @Singleton
    fun provideSettingRepository(dataStore: DataStore<Preferences>): SettingRepository {
        return SettingRepository(dataStore)
    }
}