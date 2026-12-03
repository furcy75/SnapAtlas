package com.geophotolooker.app.ui.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.geophotolooker.app.data.local.DayRecordEntity
import com.geophotolooker.app.data.repository.DayAnalysisRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

data class CalendarUiState(
    val displayedMonth: YearMonth = YearMonth.now(),
    val recordsByDate: Map<LocalDate, DayRecordEntity> = emptyMap(),
    val inProgressDays: List<DayRecordEntity> = emptyList(),
    val photoCountsByDate: Map<LocalDate, Int> = emptyMap(),
    val isScanningGalleryMonth: Boolean = false
)

class CalendarViewModel(
    private val repository: DayAnalysisRepository
) : ViewModel() {

    private val displayedMonth = MutableStateFlow(YearMonth.now())
    private val photoCountsByDate = MutableStateFlow<Map<LocalDate, Int>>(emptyMap())
    private val isScanningMonth = MutableStateFlow(false)

    val uiState: StateFlow<CalendarUiState> = combine(
        displayedMonth,
        repository.observeAllDayRecords(),
        repository.observeInProgressDays(),
        photoCountsByDate,
        isScanningMonth
    ) { month, allRecords, inProgress, photoCounts, scanning ->
        val mapped = buildMap<LocalDate, DayRecordEntity> {
            allRecords.forEach { rec ->
                runCatching { LocalDate.parse(rec.dateIso) }.getOrNull()?.let { d ->
                    put(d, rec)
                }
            }
        }
        CalendarUiState(
            displayedMonth = month,
            recordsByDate = mapped,
            inProgressDays = inProgress,
            photoCountsByDate = photoCounts,
            isScanningGalleryMonth = scanning
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CalendarUiState()
    )

    fun previousMonth(hasGalleryPermission: Boolean) {
        displayedMonth.value = displayedMonth.value.minusMonths(1)
        if (hasGalleryPermission) refreshGalleryCountsForCurrentMonth()
    }

    fun nextMonth(hasGalleryPermission: Boolean) {
        displayedMonth.value = displayedMonth.value.plusMonths(1)
        if (hasGalleryPermission) refreshGalleryCountsForCurrentMonth()
    }

    fun goToToday(hasGalleryPermission: Boolean) {
        displayedMonth.value = YearMonth.now()
        if (hasGalleryPermission) refreshGalleryCountsForCurrentMonth()
    }

    fun refreshGalleryCountsForCurrentMonth() {
        val month = displayedMonth.value
        viewModelScope.launch {
            isScanningMonth.value = true
            runCatching {
                repository.getPhotoCountsForMonth(month)
            }.onSuccess { counts ->
                if (displayedMonth.value == month) {
                    photoCountsByDate.value = counts
                }
            }
            isScanningMonth.value = false
        }
    }

    companion object {
        fun factory(repository: DayAnalysisRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return CalendarViewModel(repository) as T
                }
            }
    }
}
