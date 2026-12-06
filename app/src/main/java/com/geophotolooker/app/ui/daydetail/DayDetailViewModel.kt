package com.geophotolooker.app.ui.daydetail

import android.content.Context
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
import com.geophotolooker.app.service.AnalysisSessionManager
import com.geophotolooker.app.service.DayAnalysisService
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
    val radiusMeters: Int = 50,
    val selectedCategoryFilter: PlaceCategory? = null,
    val isAnalyzing: Boolean = false,
    val isAnotherDayAnalyzing: Boolean = false,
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
    private val settingsRepository: SettingsRepository,
    private val sessionManager: AnalysisSessionManager
) : ViewModel() {

    private val date: LocalDate = LocalDate.parse(dateIso)

    private val radiusMeters = MutableStateFlow(50)
    private val selectedCategoryFilter = MutableStateFlow<PlaceCategory?>(null)
    private val localInfoMessage = MutableStateFlow<String?>(null)

    init {
        viewModelScope.launch {
            val defaultRadius = settingsRepository.getSettingsSnapshot().defaultRadiusMeters
            val existingRecord = repository.observeDayRecord(dateIso).first()
            radiusMeters.value = existingRecord?.radiusMeters?.takeIf { it >= 25 } ?: defaultRadius
        }
    }

    private val localControlsFlow = combine(
        radiusMeters,
        selectedCategoryFilter,
        localInfoMessage,
        sessionManager.state
    ) { radius, filter, localInfo, bgState ->
        Quad(radius, filter, localInfo, bgState)
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    val uiState: StateFlow<DayDetailUiState> = combine(
        repository.observeDayRecord(dateIso),
        repository.observeGpsPoints(dateIso),
        repository.observePlaces(dateIso),
        localControlsFlow
    ) { record, gpsPoints, places, controls ->
        val radius = controls.a
        val filter = controls.b
        val localInfo = controls.c
        val bg = controls.d

        val isThisDayRunning = bg.isRunning && bg.activeDateIso == dateIso
        val isOtherDayRunning = bg.isRunning && bg.activeDateIso != null && bg.activeDateIso != dateIso
        val isThisDayResult = !bg.isRunning && bg.lastCompletedDateIso == dateIso

        val bgInfoMessage = when {
            isThisDayResult && bg.wasCancelled -> "Analyse annulée."
            isThisDayResult && bg.lastOutcome != null -> {
                val o = bg.lastOutcome
                when {
                    o.totalPhotos == 0 ->
                        "Aucune photo trouvée dans la galerie pour cette journée."
                    o.photosWithGps == 0 ->
                        "${o.totalPhotos} photo(s) trouvée(s), mais aucune ne contient de coordonnées GPS EXIF."
                    o.placesFound == 0 ->
                        "${o.totalPhotos} photo(s) • ${o.clusterCount} point(s) GPS • 0 point résolu dans un rayon de ${radius} m. Essayez d'augmenter le rayon."
                    else ->
                        "${o.totalPhotos} photo(s) • ${o.clusterCount} point(s) GPS • ${o.matchedClusterCount}/${o.clusterCount} avec solution • ${o.placesFound} point(s) d'intérêt trouvé(s)."
                }
            }
            else -> null
        }

        DayDetailUiState(
            date = date,
            record = record,
            gpsPoints = gpsPoints,
            places = places,
            radiusMeters = radius,
            selectedCategoryFilter = filter,
            isAnalyzing = isThisDayRunning,
            isAnotherDayAnalyzing = isOtherDayRunning,
            progress = if (isThisDayRunning) bg.progress else null,
            infoMessage = localInfo ?: bgInfoMessage,
            warnings = if (isThisDayResult) bg.lastOutcome?.warnings.orEmpty() else emptyList(),
            errorMessage = if (isThisDayResult) bg.lastError else null
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DayDetailUiState(date = date)
    )

    fun setRadiusMeters(meters: Int) {
        radiusMeters.value = meters.coerceIn(25, 10000)
    }

    fun setCategoryFilter(category: PlaceCategory?) {
        selectedCategoryFilter.value = category
    }

    fun startBackgroundAnalysis(context: Context) {
        localInfoMessage.value = null
        sessionManager.clearFinishedStatusFor(dateIso)
        DayAnalysisService.start(
            context = context.applicationContext,
            dateIso = dateIso,
            radiusMeters = radiusMeters.value
        )
    }

    fun cancelBackgroundAnalysis(context: Context) {
        DayAnalysisService.cancel(context.applicationContext)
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
            sessionManager.clearFinishedStatusFor(dateIso)
            localInfoMessage.value =
                "Journée validée ! Tous les points GPS et lieux détaillés ont été supprimés de la base."
            onCompleted()
        }
    }

    fun resetDayToUnprocessed() {
        viewModelScope.launch {
            repository.resetDayToUnprocessed(dateIso)
            sessionManager.clearFinishedStatusFor(dateIso)
            localInfoMessage.value = "Journée remise à l'état non traitée."
        }
    }

    companion object {
        fun factory(
            dateIso: String,
            repository: DayAnalysisRepository,
            settingsRepository: SettingsRepository,
            sessionManager: AnalysisSessionManager
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DayDetailViewModel(
                    dateIso = dateIso,
                    repository = repository,
                    settingsRepository = settingsRepository,
                    sessionManager = sessionManager
                ) as T
            }
        }
    }
}
