package com.cardash.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.cardash.domain.model.CarSettings
import com.cardash.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    // Un fichero de ajustes corrupto o ilegible no debe impedir arrancar: usamos valores por defecto
    private val preferences: Flow<Preferences> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }

    override val onboardingDismissed: Flow<Boolean> = preferences
        .map { it[KEY_ONBOARDING_DISMISSED] ?: false }
        .distinctUntilChanged()

    override suspend fun setOnboardingDismissed(dismissed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_DISMISSED] = dismissed }
    }

    override val settings: Flow<CarSettings> = preferences
        .map { SettingsCodec.decode(it[KEY_SETTINGS]) }
        .distinctUntilChanged()

    override suspend fun update(transform: (CarSettings) -> CarSettings) {
        dataStore.edit { prefs ->
            prefs[KEY_SETTINGS] = SettingsCodec.encode(transform(SettingsCodec.decode(prefs[KEY_SETTINGS])))
        }
    }

    private companion object {
        val KEY_ONBOARDING_DISMISSED = booleanPreferencesKey("onboarding_dismissed")
        val KEY_SETTINGS = stringPreferencesKey("car_settings_json")
    }
}
