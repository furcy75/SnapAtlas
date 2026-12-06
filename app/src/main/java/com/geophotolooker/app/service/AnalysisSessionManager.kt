package com.geophotolooker.app.service

import com.geophotolooker.app.data.repository.AnalysisOutcome
import com.geophotolooker.app.domain.model.AnalysisProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BackgroundAnalysisState(
    val activeDateIso: String? = null,
    val isRunning: Boolean = false,
    val isBatchMode: Boolean = false,
    val batchCurrentDayIndex: Int = 0,
    val batchTotalDays: Int = 0,
    val batchDaysSaved: Int = 0,
    val batchTotalPlacesFound: Int = 0,
    val batchCompleted: Boolean = false,
    val progress: AnalysisProgress? = null,
    val lastCompletedDateIso: String? = null,
    val lastOutcome: AnalysisOutcome? = null,
    val lastError: String? = null,
    val wasCancelled: Boolean = false
)

/**
 * Pont réactif partagé entre le Foreground Service d'arrière-plan (journée unique ou
 * analyse automatique jour après jour) et les ViewModels.
 */
class AnalysisSessionManager {

    private val _state = MutableStateFlow(BackgroundAnalysisState())
    val state: StateFlow<BackgroundAnalysisState> = _state.asStateFlow()

    fun markStarted(dateIso: String, initialMessage: String) {
        _state.value = BackgroundAnalysisState(
            activeDateIso = dateIso,
            isRunning = true,
            isBatchMode = false,
            progress = AnalysisProgress(initialMessage)
        )
    }

    fun markBatchStarted(initialMessage: String) {
        _state.value = BackgroundAnalysisState(
            activeDateIso = null,
            isRunning = true,
            isBatchMode = true,
            progress = AnalysisProgress(initialMessage)
        )
    }

    fun updateBatchDay(
        dateIso: String,
        dayIndex: Int,
        totalDays: Int,
        daysSaved: Int,
        totalPlacesFound: Int,
        message: String
    ) {
        _state.update { current ->
            if (!current.isRunning || !current.isBatchMode) current
            else current.copy(
                activeDateIso = dateIso,
                batchCurrentDayIndex = dayIndex,
                batchTotalDays = totalDays,
                batchDaysSaved = daysSaved,
                batchTotalPlacesFound = totalPlacesFound,
                progress = AnalysisProgress(message, current = dayIndex, total = totalDays)
            )
        }
    }

    fun updateProgress(dateIso: String, progress: AnalysisProgress) {
        _state.update { current ->
            if (current.activeDateIso == dateIso && current.isRunning) {
                current.copy(progress = progress)
            } else {
                current
            }
        }
    }

    fun markCompleted(dateIso: String, outcome: AnalysisOutcome) {
        _state.value = BackgroundAnalysisState(
            activeDateIso = null,
            isRunning = false,
            isBatchMode = false,
            lastCompletedDateIso = dateIso,
            lastOutcome = outcome
        )
    }

    fun markBatchCompleted(totalDaysScanned: Int, daysSaved: Int, totalPlacesFound: Int) {
        _state.value = BackgroundAnalysisState(
            activeDateIso = null,
            isRunning = false,
            isBatchMode = true,
            batchCurrentDayIndex = totalDaysScanned,
            batchTotalDays = totalDaysScanned,
            batchDaysSaved = daysSaved,
            batchTotalPlacesFound = totalPlacesFound,
            batchCompleted = true
        )
    }

    fun markFailed(dateIso: String?, errorMessage: String) {
        _state.value = BackgroundAnalysisState(
            activeDateIso = null,
            isRunning = false,
            isBatchMode = _state.value.isBatchMode,
            lastCompletedDateIso = dateIso,
            lastError = errorMessage
        )
    }

    fun markCancelled(dateIso: String?) {
        val prev = _state.value
        _state.value = BackgroundAnalysisState(
            activeDateIso = null,
            isRunning = false,
            isBatchMode = prev.isBatchMode,
            batchCurrentDayIndex = prev.batchCurrentDayIndex,
            batchTotalDays = prev.batchTotalDays,
            batchDaysSaved = prev.batchDaysSaved,
            batchTotalPlacesFound = prev.batchTotalPlacesFound,
            lastCompletedDateIso = dateIso,
            wasCancelled = true
        )
    }

    fun clearFinishedStatusFor(dateIso: String) {
        _state.update { current ->
            if (!current.isRunning && current.lastCompletedDateIso == dateIso) {
                BackgroundAnalysisState()
            } else {
                current
            }
        }
    }

    fun clearBatchStatus() {
        _state.update { current ->
            if (!current.isRunning && current.isBatchMode) {
                BackgroundAnalysisState()
            } else {
                current
            }
        }
    }
}
