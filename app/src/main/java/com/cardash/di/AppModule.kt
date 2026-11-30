package com.cardash.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.cardash.core.permissions.SystemNotificationAccessChecker
import com.cardash.core.system.SystemBatteryMonitor
import com.cardash.core.system.SystemClockSource
import com.cardash.core.system.SystemElapsedClock
import com.cardash.data.media.MediaSessionRepository
import com.cardash.data.notifications.NotificationNavigationRepository
import com.cardash.data.settings.DataStoreSettingsRepository
import com.cardash.data.spotify.SpotifyAppRemoteRepository
import com.cardash.domain.repository.SpotifyRepository
import com.cardash.domain.repository.BatteryMonitor
import com.cardash.domain.repository.ClockSource
import com.cardash.domain.repository.ElapsedClock
import com.cardash.domain.repository.MediaRepository
import com.cardash.domain.repository.NavigationRepository
import com.cardash.domain.repository.NotificationAccessChecker
import com.cardash.domain.repository.SettingsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds abstract fun mediaRepository(impl: MediaSessionRepository): MediaRepository
    @Binds abstract fun spotifyRepository(impl: SpotifyAppRemoteRepository): SpotifyRepository
    @Binds abstract fun navigationRepository(impl: NotificationNavigationRepository): NavigationRepository
    @Binds abstract fun settingsRepository(impl: DataStoreSettingsRepository): SettingsRepository
    @Binds abstract fun notificationAccessChecker(impl: SystemNotificationAccessChecker): NotificationAccessChecker
    @Binds abstract fun clockSource(impl: SystemClockSource): ClockSource
    @Binds abstract fun batteryMonitor(impl: SystemBatteryMonitor): BatteryMonitor
    @Binds abstract fun elapsedClock(impl: SystemElapsedClock): ElapsedClock
}

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun preferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}
