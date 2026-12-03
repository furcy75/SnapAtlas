package com.geophotolooker.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.geophotolooker.app.data.local.SettingsRepository
import com.geophotolooker.app.domain.model.AppSettings
import com.geophotolooker.app.domain.model.SearchProviderMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = AppSettings()
    )

    fun updateDefaultRadius(meters: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(defaultRadiusMeters = meters) }
        }
    }

    fun updateClusterDistance(meters: Int) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(clusterDistanceMeters = meters) }
        }
    }

    fun updateProviderMode(mode: SearchProviderMode) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(providerMode = mode) }
        }
    }

    fun updateGoogleApiKey(key: String) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(googlePlacesApiKey = key) }
        }
    }

    fun updateIncludeFoodAndStay(include: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(includeFoodAndStay = include) }
        }
    }

    fun updateIncludeLeisure(include: Boolean) {
        viewModelScope.launch {
            settingsRepository.updateSettings { it.copy(includeLeisure = include) }
        }
    }

    companion object {
        fun factory(settingsRepository: SettingsRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(settingsRepository) as T
                }
            }
    }
}
