package com.geophotolooker.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.geophotolooker.app.domain.model.AppSettings
import com.geophotolooker.app.domain.model.SearchProviderMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "geophoto_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DEFAULT_RADIUS_METERS = intPreferencesKey("default_radius_meters")
        val CLUSTER_DISTANCE_METERS = intPreferencesKey("cluster_distance_meters")
        val PROVIDER_MODE = stringPreferencesKey("provider_mode")
        val GOOGLE_PLACES_API_KEY = stringPreferencesKey("google_places_api_key")
        val INCLUDE_FOOD_AND_STAY = booleanPreferencesKey("include_food_and_stay")
        val INCLUDE_LEISURE = booleanPreferencesKey("include_leisure")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            defaultRadiusMeters = (prefs[Keys.DEFAULT_RADIUS_METERS] ?: 250).coerceIn(50, 10000),
            clusterDistanceMeters = (prefs[Keys.CLUSTER_DISTANCE_METERS] ?: 35).coerceIn(0, 500),
            providerMode = prefs[Keys.PROVIDER_MODE]
                ?.let { runCatching { SearchProviderMode.valueOf(it) }.getOrNull() }
                ?: SearchProviderMode.OSM_ONLY,
            googlePlacesApiKey = prefs[Keys.GOOGLE_PLACES_API_KEY] ?: "",
            includeFoodAndStay = prefs[Keys.INCLUDE_FOOD_AND_STAY] ?: true,
            includeLeisure = prefs[Keys.INCLUDE_LEISURE] ?: true
        )
    }

    suspend fun getSettingsSnapshot(): AppSettings = settingsFlow.first()

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val current = getSettingsSnapshot()
        val updated = transform(current)
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_RADIUS_METERS] = updated.defaultRadiusMeters.coerceIn(50, 10000)
            prefs[Keys.CLUSTER_DISTANCE_METERS] = updated.clusterDistanceMeters.coerceIn(0, 500)
            prefs[Keys.PROVIDER_MODE] = updated.providerMode.name
            prefs[Keys.GOOGLE_PLACES_API_KEY] = updated.googlePlacesApiKey.trim()
            prefs[Keys.INCLUDE_FOOD_AND_STAY] = updated.includeFoodAndStay
            prefs[Keys.INCLUDE_LEISURE] = updated.includeLeisure
        }
    }
}
