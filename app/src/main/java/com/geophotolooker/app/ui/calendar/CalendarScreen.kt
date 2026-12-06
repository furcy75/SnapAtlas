package com.geophotolooker.app.ui.calendar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geophotolooker.app.R
import com.geophotolooker.app.data.local.DayRecordEntity
import com.geophotolooker.app.domain.DayReportGenerator
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.service.BackgroundAnalysisState
import com.geophotolooker.app.ui.theme.StatusColors
import com.geophotolooker.app.ui.util.PermissionHelper
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: CalendarViewModel,
    onSelectDate: (LocalDate) -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var hasGalleryPermission by remember {
        mutableStateOf(PermissionHelper.hasGalleryReadPermission(context))
    }
    var hasMediaLocation by remember {
        mutableStateOf(PermissionHelper.hasMediaLocationPermission(context))
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasGalleryPermission = PermissionHelper.hasGalleryReadPermission(context)
        hasMediaLocation = PermissionHelper.hasMediaLocationPermission(context)
        if (hasGalleryPermission) {
            viewModel.refreshGalleryCountsForCurrentMonth()
        }
    }

    LaunchedEffect(hasGalleryPermission, state.displayedMonth) {
        if (hasGalleryPermission) {
            viewModel.refreshGalleryCountsForCurrentMonth()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.goToToday(hasGalleryPermission) }) {
                        Icon(Icons.Default.Today, contentDescription = stringResource(R.string.today))
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (!hasGalleryPermission || !hasMediaLocation) {
                item {
                    PermissionRequestBanner(
                        missingLocationOnly = hasGalleryPermission && !hasMediaLocation,
                        onRequest = {
                            permissionLauncher.launch(PermissionHelper.requiredGalleryPermissions())
                        }
                    )
                }
            }

            item {
                MonthCalendarCard(
                    displayedMonth = state.displayedMonth,
                    recordsByDate = state.recordsByDate,
                    photoCountsByDate = state.photoCountsByDate,
                    onPreviousMonth = { viewModel.previousMonth(hasGalleryPermission) },
                    onNextMonth = { viewModel.nextMonth(hasGalleryPermission) },
                    onSelectDate = onSelectDate
                )
            }

            item {
                MonthLegendAndSummaryCard(
                    displayedMonth = state.displayedMonth,
                    recordsByDate = state.recordsByDate,
                    photoCountsByDate = state.photoCountsByDate
                )
            }

            item {
                BackgroundBatchCard(
                    bgState = state.backgroundState,
                    onAnalyzeMonth = {
                        if (PermissionHelper.hasGalleryReadPermission(context)) {
                            viewModel.startBatchForDisplayedMonth(context)
                        } else {
                            permissionLauncher.launch(PermissionHelper.requiredGalleryPermissions())
                        }
                    },
                    onAnalyzeAllGallery = {
                        if (PermissionHelper.hasGalleryReadPermission(context)) {
                            viewModel.startBatchForAllGallery(context)
                        } else {
                            permissionLauncher.launch(PermissionHelper.requiredGalleryPermissions())
                        }
                    },
                    onCancel = { viewModel.cancelBackgroundAnalysis(context) }
                )
            }

            if (state.inProgressDays.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.in_progress_section),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = StatusColors.InProgressFg,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                items(state.inProgressDays, key = { it.dateIso }) { record ->
                    InProgressDayCard(
                        record = record,
                        onClick = {
                            runCatching { LocalDate.parse(record.dateIso) }
                                .getOrNull()
                                ?.let(onSelectDate)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionRequestBanner(
    missingLocationOnly: Boolean,
    onRequest: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (missingLocationOnly) R.string.perm_location_title else R.string.perm_gallery_title
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = stringResource(R.string.perm_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Button(onClick = onRequest) {
                Text(stringResource(R.string.perm_allow))
            }
        }
    }
}

@Composable
private fun MonthCalendarCard(
    displayedMonth: YearMonth,
    recordsByDate: Map<LocalDate, DayRecordEntity>,
    photoCountsByDate: Map<LocalDate, Int>,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val locale = Locale.getDefault()
    val monthFormatter = remember(locale) {
        DateTimeFormatter.ofPattern("MMMM yyyy", locale)
    }
    val monthTitle = displayedMonth.atDay(1).format(monthFormatter)
        .replaceFirstChar { it.titlecase(locale) }
    val today = LocalDate.now()

    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPreviousMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
                }
                Text(
                    text = monthTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onNextMonth) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }

            Spacer(Modifier.height(6.dp))

            val weekdays = remember(locale) {
                DayOfWeek.entries.map {
                    it.getDisplayName(TextStyle.SHORT, locale)
                        .replace(".", "")
                        .take(3)
                        .replaceFirstChar { c -> c.titlecase(locale) }
                }
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { day ->
                    Text(
                        text = day,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            val firstDayOfMonth = displayedMonth.atDay(1)
            val startOffset = firstDayOfMonth.dayOfWeek.value - 1
            val daysInMonth = displayedMonth.lengthOfMonth()
            val totalCells = ((startOffset + daysInMonth + 6) / 7) * 7

            for (rowStart in 0 until totalCells step 7) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 7) {
                        val cellIndex = rowStart + col
                        val dayNum = cellIndex - startOffset + 1
                        if (dayNum in 1..daysInMonth) {
                            val date = displayedMonth.atDay(dayNum)
                            val record = recordsByDate[date]
                            val photoCount = photoCountsByDate[date] ?: 0
                            CalendarDayCell(
                                dayNumber = dayNum,
                                status = record?.status ?: DayStatus.UNPROCESSED,
                                hasPhotos = photoCount > 0,
                                isToday = date == today,
                                onClick = { onSelectDate(date) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    status: DayStatus,
    hasPhotos: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = when (status) {
        DayStatus.PROCESSED -> StatusColors.ProcessedBg
        DayStatus.IN_PROGRESS -> StatusColors.InProgressBg
        DayStatus.UNPROCESSED -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }
    val textColor = when (status) {
        DayStatus.PROCESSED -> StatusColors.ProcessedFg
        DayStatus.IN_PROGRESS -> StatusColors.InProgressFg
        DayStatus.UNPROCESSED -> MaterialTheme.colorScheme.onSurface
    }
    val borderMod = if (isToday) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(0.95f)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = dayNumber.toString(),
                fontSize = 13.sp,
                fontWeight = if (status != DayStatus.UNPROCESSED || isToday) FontWeight.Bold else FontWeight.Medium,
                color = textColor
            )
            Spacer(Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (status) {
                    DayStatus.PROCESSED -> Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = StatusColors.ProcessedFg,
                        modifier = Modifier.size(12.dp)
                    )
                    DayStatus.IN_PROGRESS -> Icon(
                        imageVector = Icons.Default.HourglassTop,
                        contentDescription = null,
                        tint = StatusColors.InProgressFg,
                        modifier = Modifier.size(12.dp)
                    )
                    DayStatus.UNPROCESSED -> Unit
                }
                if (hasPhotos) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(StatusColors.PhotoDot)
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthLegendAndSummaryCard(
    displayedMonth: YearMonth,
    recordsByDate: Map<LocalDate, DayRecordEntity>,
    photoCountsByDate: Map<LocalDate, Int>
) {
    val monthRecords = recordsByDate.filterKeys { YearMonth.from(it) == displayedMonth }
    val processedCount = monthRecords.values.count { it.status == DayStatus.PROCESSED }
    val inProgressCount = monthRecords.values.count { it.status == DayStatus.IN_PROGRESS }
    val photoDaysCount = photoCountsByDate.count { it.value > 0 }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.legend_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LegendChip(
                    color = StatusColors.ProcessedBg,
                    dotColor = StatusColors.ProcessedFg,
                    label = stringResource(R.string.legend_processed, processedCount)
                )
                LegendChip(
                    color = StatusColors.InProgressBg,
                    dotColor = StatusColors.InProgressFg,
                    label = stringResource(R.string.legend_in_progress, inProgressCount)
                )
                LegendChip(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    dotColor = StatusColors.PhotoDot,
                    label = stringResource(R.string.legend_photos, photoDaysCount)
                )
            }
            Text(
                text = stringResource(R.string.calendar_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LegendChip(
    color: Color,
    dotColor: Color,
    label: String
) {
    Surface(
        color = color,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = dotColor
            )
        }
    }
}

@Composable
private fun InProgressDayCard(
    record: DayRecordEntity,
    onClick: () -> Unit
) {
    val formattedDate = runCatching {
        DayReportGenerator.formatDateFr(LocalDate.parse(record.dateIso))
    }.getOrDefault(record.dateIso)

    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = StatusColors.InProgressBg.copy(alpha = 0.65f)),
        border = BorderStroke(1.dp, StatusColors.InProgressFg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = StatusColors.InProgressFg
                )
                Text(
                    text = stringResource(
                        R.string.in_progress_summary,
                        record.photoCount,
                        record.gpsClusterCount,
                        record.matchedGpsClusterCount,
                        record.radiusMeters
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = stringResource(R.string.resume_arrow),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = StatusColors.InProgressFg
            )
        }
    }
}

@Composable
private fun BackgroundBatchCard(
    bgState: BackgroundAnalysisState,
    onAnalyzeMonth: () -> Unit,
    onAnalyzeAllGallery: () -> Unit,
    onCancel: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (bgState.isRunning) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = stringResource(R.string.batch_card_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            if (bgState.isRunning) {
                val prog = bgState.progress
                Text(
                    text = prog?.message ?: stringResource(R.string.notif_batch_scanning),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                if (prog != null && prog.total > 0) {
                    LinearProgressIndicator(
                        progress = { (prog.current.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.bg_analysis_running_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onCancel) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.cancel))
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.batch_card_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (bgState.isBatchMode && bgState.batchCompleted) {
                    Surface(
                        color = StatusColors.ProcessedBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (bgState.batchTotalDays == 0) {
                                stringResource(R.string.notif_batch_none)
                            } else {
                                stringResource(
                                    R.string.notif_batch_done_body,
                                    bgState.batchDaysSaved,
                                    bgState.batchTotalPlacesFound
                                )
                            },
                            color = StatusColors.ProcessedFg,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                } else if (bgState.isBatchMode && bgState.wasCancelled) {
                    Surface(
                        color = StatusColors.InProgressBg,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(
                                R.string.batch_cancelled_summary,
                                bgState.batchDaysSaved,
                                bgState.batchTotalPlacesFound
                            ),
                            color = StatusColors.InProgressFg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onAnalyzeMonth,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.batch_btn_month), maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onAnalyzeAllGallery,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(R.string.batch_btn_all), maxLines = 1)
                    }
                }
            }
        }
    }
}
