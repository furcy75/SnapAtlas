package com.geophotolooker.app.ui.daydetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.geophotolooker.app.data.local.DayRecordEntity
import com.geophotolooker.app.data.local.GpsPointEntity
import com.geophotolooker.app.data.local.PlaceEntity
import com.geophotolooker.app.data.local.SettingsRepository
import com.geophotolooker.app.data.repository.DayAnalysisRepository
import com.geophotolooker.app.domain.model.AnalysisProgress
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.domain.model.PlaceCategory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class DayDetailUiState(
    val date: LocalDate,
    val record: DayRecordEntity? = null,
    val gpsPoints: List<GpsPointEntity> = emptyList(),
    val places: List<PlaceEntity> = emptyList(),
    val radiusMeters: Int = 250,
    val selectedCategoryFilter: PlaceCategory? = null,
    val isAnalyzing: Boolean = false,
    val progress: AnalysisProgress? = null,
    val infoMessage: String? = null,
    val warnings: List<String> = emptyList(),
    val errorMessage: String? = null
) {
    val status: DayStatus
        get() = record?.status ?: DayStatus.UNPROCESSED

    val selectedPlacesCount: Int
        get() = places.count { it.isSelectedForReport }

    val addedToMapsCount: Int
        get() = places.count { it.isSelectedForReport && it.isAddedToMaps }

    val totalGpsPointsCount: Int
        get() = gpsPoints.size.takeIf { it > 0 } ?: (record?.gpsClusterCount ?: 0)

    val matchedGpsPointsCount: Int
        get() = if (gpsPoints.isNotEmpty()) {
            gpsPoints.count { it.hasSolution }
        } else {
            record?.matchedGpsClusterCount ?: 0
        }
}

class DayDetailViewModel(
    private val dateIso: String,
    private val repository: DayAnalysisRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val date: LocalDate = LocalDate.parse(dateIso)

    private val radiusMeters = MutableStateFlow(250)
    private val selectedCategoryFilter = MutableStateFlow<PlaceCategory?>(null)
    private val isAnalyzing = MutableStateFlow(false)
    private val progress = MutableStateFlow<AnalysisProgress?>(null)
    private val infoMessage = MutableStateFlow<String?>(null)
    private val warnings = MutableStateFlow<List<String>>(emptyList())
    private val errorMessage = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            val defaultRadius = settingsRepository.getSettingsSnapshot().defaultRadiusMeters
            val existingRecord = repository.observeDayRecord(dateIso).first()
            radiusMeters.value = existingRecord?.radiusMeters?.takeIf { it >= 50 } ?: defaultRadius
        }
    }

    private data class TransientState(
        val radiusMeters: Int,
        val filter: PlaceCategory?,
        val analyzing: Boolean,
        val progress: AnalysisProgress?,
        val info: String?,
        val warnings: List<String>,
        val error: String?
    )

    private val transientFlow = combine(
        radiusMeters,
        selectedCategoryFilter,
        isAnalyzing,
        progress,
        combine(infoMessage, warnings, errorMessage) { info, warn, err -> Triple(info, warn, err) }
    ) { radius, filter, analyzing, prog, messages ->
        TransientState(
            radiusMeters = radius,
            filter = filter,
            analyzing = analyzing,
            progress = prog,
            info = messages.first,
            warnings = messages.second,
            error = messages.third
        )
    }

    val uiState: StateFlow<DayDetailUiState> = combine(
        repository.observeDayRecord(dateIso),
        repository.observeGpsPoints(dateIso),
        repository.observePlaces(dateIso),
        transientFlow
    ) { record, gpsPoints, places, tr ->
        DayDetailUiState(
            date = date,
            record = record,
            gpsPoints = gpsPoints,
            places = places,
            radiusMeters = tr.radiusMeters,
            selectedCategoryFilter = tr.filter,
            isAnalyzing = tr.analyzing,
            progress = tr.progress,
            infoMessage = tr.info,
            warnings = tr.warnings,
            errorMessage = tr.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DayDetailUiState(date = date)
    )

    fun setRadiusMeters(meters: Int) {
        radiusMeters.value = meters.coerceIn(50, 10000)
    }

    fun setCategoryFilter(category: PlaceCategory?) {
        selectedCategoryFilter.value = category
    }

    fun dismissMessages() {
        infoMessage.value = null
        errorMessage.value = null
    }

    fun analyzeDay() {
        if (isAnalyzing.value) return
        viewModelScope.launch {
            isAnalyzing.value = true
            errorMessage.value = null
            infoMessage.value = null
            warnings.value = emptyList()
            progress.value = AnalysisProgress("Démarrage de l'analyse…")

            runCatching {
                repository.analyzeDay(
                    date = date,
                    radiusMeters = radiusMeters.value,
                    onProgress = { p -> progress.value = p }
                )
            }.onSuccess { outcome ->
                warnings.value = outcome.warnings
                infoMessage.value = when {
                    outcome.totalPhotos == 0 ->
                        "Aucune photo trouvée dans la galerie pour cette journée."
                    outcome.photosWithGps == 0 ->
                        "${outcome.totalPhotos} photo(s) trouvée(s), mais aucune ne contient de coordonnées GPS EXIF."
                    outcome.placesFound == 0 ->
                        "${outcome.totalPhotos} photo(s) • ${outcome.clusterCount} point(s) GPS • 0 point résolu dans un rayon de ${radiusMeters.value} m. Essayez d'augmenter le rayon."
                    else ->
                        "${outcome.totalPhotos} photo(s) • ${outcome.clusterCount} point(s) GPS • ${outcome.matchedClusterCount}/${outcome.clusterCount} avec solution • ${outcome.placesFound} point(s) d'intérêt trouvé(s). Cochez ceux à inclure dans votre rapport."
                }
            }.onFailure { err ->
                errorMessage.value = err.message ?: "Erreur pendant l'analyse de la journée."
            }

            isAnalyzing.value = false
            progress.value = null
        }
    }

    fun togglePlaceSelected(placeId: Long, selected: Boolean) {
        viewModelScope.launch {
            repository.setPlaceSelected(placeId, selected)
        }
    }

    fun togglePlaceAddedToMaps(placeId: Long, added: Boolean) {
        viewModelScope.launch {
            repository.setPlaceAddedToMaps(placeId, added)
        }
    }

    fun toggleCategorySelected(category: PlaceCategory, selected: Boolean) {
        viewModelScope.launch {
            repository.setCategorySelected(dateIso, category, selected)
        }
    }

    fun toggleAllPlacesSelected(selected: Boolean) {
        viewModelScope.launch {
            repository.setAllPlacesSelected(dateIso, selected)
        }
    }

    fun validateDayAndPurge(onCompleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.validateDayAndPurgePoints(dateIso)
            infoMessage.value =
                "Journée validée ! Tous les points GPS et lieux détaillés ont été supprimés de la base."
            onCompleted()
        }
    }

    fun resetDayToUnprocessed() {
        viewModelScope.launch {
            repository.resetDayToUnprocessed(dateIso)
            infoMessage.value = "Journée remise à l'état non traitée."
        }
    }

    companion object {
        fun factory(
            dateIso: String,
            repository: DayAnalysisRepository,
            settingsRepository: SettingsRepository
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DayDetailViewModel(dateIso, repository, settingsRepository) as T
            }
        }
    }
}
