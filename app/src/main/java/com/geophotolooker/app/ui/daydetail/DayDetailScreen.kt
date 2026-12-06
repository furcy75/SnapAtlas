package com.geophotolooker.app.ui.daydetail

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geophotolooker.app.R
import com.geophotolooker.app.data.local.GpsPointEntity
import com.geophotolooker.app.data.local.PlaceEntity
import com.geophotolooker.app.domain.DayReportGenerator
import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.domain.model.PlaceCategory
import com.geophotolooker.app.ui.theme.StatusColors
import com.geophotolooker.app.ui.util.MapsAndShareHelper
import com.geophotolooker.app.ui.util.PermissionHelper
import com.geophotolooker.app.ui.util.PhotoThumbnail
import com.geophotolooker.app.ui.util.shortTitleRes
import com.geophotolooker.app.ui.util.titleRes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayDetailScreen(
    viewModel: DayDetailViewModel,
    onBack: () -> Unit,
    onOpenReport: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showValidateDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showGpsPointsDetail by remember { mutableStateOf(false) }
    var groupByGpsPoint by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    val collapsedCategories = remember { mutableStateMapOf<PlaceCategory, Boolean>() }
    val collapsedGpsPoints = remember { mutableStateMapOf<Int, Boolean>() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (PermissionHelper.hasGalleryReadPermission(context)) {
            viewModel.startBackgroundAnalysis(context)
        }
    }

    val filteredPlaces = remember(state.places, state.selectedCategoryFilter, searchQuery) {
        val cat = state.selectedCategoryFilter
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        state.places.filter { place ->
            val matchesCat = cat == null || place.category == cat
            val matchesQuery = q.isEmpty() ||
                place.name.lowercase(Locale.getDefault()).contains(q) ||
                place.subType.lowercase(Locale.getDefault()).contains(q) ||
                place.addressOrLocality.orEmpty().lowercase(Locale.getDefault()).contains(q)
            matchesCat && matchesQuery
        }
    }
    val groupedByCategory = remember(filteredPlaces) {
        filteredPlaces
            .groupBy { it.category }
            .toSortedMap(compareBy { it.sortOrder })
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = DayReportGenerator.formatDateFr(state.date),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        DayStatusBadge(status = state.status)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = {
                    if (state.status != DayStatus.UNPROCESSED) {
                        IconButton(onClick = { showResetDialog = true }) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = stringResource(R.string.reset))
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (state.places.isNotEmpty() && !state.isAnalyzing) {
                Surface(
                    shadowElevation = 8.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onOpenReport,
                            enabled = state.selectedPlacesCount > 0,
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.btn_report_count, state.selectedPlacesCount))
                        }
                        OutlinedButton(
                            onClick = { showValidateDialog = true },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = StatusColors.ProcessedFg
                            ),
                            border = BorderStroke(1.dp, StatusColors.ProcessedFg)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.validate))
                        }
                    }
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.status == DayStatus.PROCESSED) {
                item {
                    ProcessedDayBanner(
                        validatedPlacesCount = state.record?.validatedPlacesCount ?: 0,
                        onReanalyze = {
                            if (PermissionHelper.hasGalleryReadPermission(context)) {
                                viewModel.startBackgroundAnalysis(context)
                            } else {
                                permissionLauncher.launch(PermissionHelper.requiredGalleryPermissions())
                            }
                        }
                    )
                }
            }

            item {
                RadiusAndAnalyzeCard(
                    radiusMeters = state.radiusMeters,
                    isAnalyzing = state.isAnalyzing || state.isAnotherDayAnalyzing,
                    hasExistingAnalysis = state.status == DayStatus.IN_PROGRESS,
                    onRadiusChange = viewModel::setRadiusMeters,
                    onAnalyzeClick = {
                        if (PermissionHelper.hasGalleryReadPermission(context)) {
                            viewModel.startBackgroundAnalysis(context)
                        } else {
                            permissionLauncher.launch(PermissionHelper.requiredGalleryPermissions())
                        }
                    }
                )
            }

            if (state.isAnalyzing && state.progress != null) {
                item {
                    val prog = state.progress!!
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = prog.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = { viewModel.cancelBackgroundAnalysis(context) }) {
                                    Text(stringResource(R.string.cancel))
                                }
                            }
                            if (prog.total > 0) {
                                LinearProgressIndicator(
                                    progress = { (prog.current.toFloat() / prog.total.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            Text(
                                text = stringResource(R.string.bg_analysis_running_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }

            state.errorMessage?.let { err ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Text(
                            text = err,
                            modifier = Modifier.padding(12.dp),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }

            state.infoMessage?.let { msg ->
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        )
                    ) {
                        Text(
                            text = msg,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (state.warnings.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = StatusColors.InProgressBg)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = stringResource(R.string.warnings_title),
                                fontWeight = FontWeight.Bold,
                                color = StatusColors.InProgressFg,
                                style = MaterialTheme.typography.labelMedium
                            )
                            state.warnings.forEach { w ->
                                Text(
                                    text = "• $w",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StatusColors.InProgressFg
                                )
                            }
                        }
                    }
                }
            }

            if (state.record != null && state.status == DayStatus.IN_PROGRESS) {
                item {
                    val rec = state.record!!
                    DayMetricsRow(
                        photoCount = rec.photoCount,
                        photosWithGps = rec.photosWithGpsCount,
                        totalGpsPoints = state.totalGpsPointsCount,
                        matchedGpsPoints = state.matchedGpsPointsCount,
                        placesCount = state.places.size
                    )
                }

                if (state.gpsPoints.isNotEmpty()) {
                    item {
                        GpsPointsBreakdownCard(
                            gpsPoints = state.gpsPoints,
                            expanded = showGpsPointsDetail,
                            onToggleExpand = { showGpsPointsDetail = !showGpsPointsDetail },
                            onOpenPointInMaps = { pt, index ->
                                MapsAndShareHelper.openExactGpsCoordinates(
                                    context,
                                    pt.latitude,
                                    pt.longitude,
                                    "GPS #$index"
                                )
                            }
                        )
                    }
                }
            }

            if (state.places.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.selected_count, state.selectedPlacesCount, state.places.size),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { viewModel.toggleAllPlacesSelected(true) }) {
                                    Text(stringResource(R.string.select_all))
                                }
                                TextButton(onClick = { viewModel.toggleAllPlacesSelected(false) }) {
                                    Text(stringResource(R.string.unselect_all))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.filter_pois_hint, state.places.size)) },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        CategoryFilterRow(
                            places = state.places,
                            selectedCategory = state.selectedCategoryFilter,
                            onSelectCategory = viewModel::setCategoryFilter
                        )
                        if (state.gpsPoints.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = groupByGpsPoint,
                                    onClick = { groupByGpsPoint = true },
                                    label = { Text(stringResource(R.string.view_by_gps_point)) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = !groupByGpsPoint,
                                    onClick = { groupByGpsPoint = false },
                                    label = { Text(stringResource(R.string.view_by_category)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                val hasLinkedPoints = state.gpsPoints.isNotEmpty() &&
                    state.places.any { it.gpsPointIndex > 0 }

                if (groupByGpsPoint && hasLinkedPoints) {
                    val placesByPoint = filteredPlaces.groupBy { it.gpsPointIndex }
                    state.gpsPoints.forEachIndexed { idx, pt ->
                        val pointNum = idx + 1
                        val ptPlaces = placesByPoint[pointNum]
                            .orEmpty()
                            .sortedWith(compareBy<PlaceEntity> { it.distanceMeters }.thenBy { it.name })
                        val isCollapsed = collapsedGpsPoints[pointNum] == true

                        item(key = "gps_section_$pointNum") {
                            GpsPointClusterSectionHeader(
                                pointNum = pointNum,
                                point = pt,
                                places = ptPlaces,
                                isCollapsed = isCollapsed,
                                onToggleExpand = { collapsedGpsPoints[pointNum] = !isCollapsed },
                                onOpenPin = {
                                    MapsAndShareHelper.openExactGpsCoordinates(
                                        context,
                                        pt.latitude,
                                        pt.longitude,
                                        "GPS #$pointNum"
                                    )
                                }
                            )
                        }

                        if (!isCollapsed) {
                            if (ptPlaces.isEmpty() && searchQuery.isBlank() && state.selectedCategoryFilter == null) {
                                item(key = "gps_empty_$pointNum") {
                                    Text(
                                        text = stringResource(R.string.gps_point_unsolved),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StatusColors.InProgressFg,
                                        modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
                                    )
                                }
                            } else {
                                items(ptPlaces, key = { "pt_${pointNum}_${it.id}" }) { place ->
                                    PlaceItemCard(
                                        place = place,
                                        onToggleSelected = { selected ->
                                            viewModel.togglePlaceSelected(place.id, selected)
                                        },
                                        onOpenMaps = {
                                            MapsAndShareHelper.openInGoogleMaps(context, place.googleMapsUrl)
                                        },
                                        onOpenExactPin = {
                                            MapsAndShareHelper.openExactGpsCoordinates(
                                                context,
                                                place.latitude,
                                                place.longitude,
                                                place.name
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    val unlinked = placesByPoint[0].orEmpty()
                    if (unlinked.isNotEmpty()) {
                        items(unlinked, key = { "pt_0_${it.id}" }) { place ->
                            PlaceItemCard(
                                place = place,
                                onToggleSelected = { selected ->
                                    viewModel.togglePlaceSelected(place.id, selected)
                                },
                                onOpenMaps = {
                                    MapsAndShareHelper.openInGoogleMaps(context, place.googleMapsUrl)
                                },
                                onOpenExactPin = {
                                    MapsAndShareHelper.openExactGpsCoordinates(
                                        context,
                                        place.latitude,
                                        place.longitude,
                                        place.name
                                    )
                                }
                            )
                        }
                    }
                } else {
                    groupedByCategory.forEach { (category, categoryPlaces) ->
                        val isCollapsed = collapsedCategories[category] == true
                        item(key = "header_${category.name}") {
                            CategorySectionHeader(
                                category = category,
                                places = categoryPlaces,
                                isCollapsed = isCollapsed,
                                onToggleExpand = { collapsedCategories[category] = !isCollapsed },
                                onToggleSelectAll = { selectAll ->
                                    viewModel.toggleCategorySelected(category, selectAll)
                                }
                            )
                        }

                        if (!isCollapsed) {
                            items(categoryPlaces, key = { it.id }) { place ->
                                PlaceItemCard(
                                    place = place,
                                    onToggleSelected = { selected ->
                                        viewModel.togglePlaceSelected(place.id, selected)
                                    },
                                    onOpenMaps = {
                                        MapsAndShareHelper.openInGoogleMaps(context, place.googleMapsUrl)
                                    },
                                    onOpenExactPin = {
                                        MapsAndShareHelper.openExactGpsCoordinates(
                                            context,
                                            place.latitude,
                                            place.longitude,
                                            place.name
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showValidateDialog) {
        AlertDialog(
            onDismissRequest = { showValidateDialog = false },
            title = { Text(stringResource(R.string.dialog_validate_title)) },
            text = { Text(stringResource(R.string.dialog_validate_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showValidateDialog = false
                        viewModel.validateDayAndPurge()
                    }
                ) {
                    Text(stringResource(R.string.dialog_validate_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showValidateDialog = false }) {
                    Text(stringResource(R.string.dialog_validate_cancel))
                }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(R.string.dialog_reset_title)) },
            text = { Text(stringResource(R.string.dialog_reset_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetDayToUnprocessed()
                    }
                ) {
                    Text(stringResource(R.string.reset))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun DayStatusBadge(status: DayStatus) {
    val (bg, fg, labelRes) = when (status) {
        DayStatus.PROCESSED -> Triple(StatusColors.ProcessedBg, StatusColors.ProcessedFg, R.string.status_processed)
        DayStatus.IN_PROGRESS -> Triple(StatusColors.InProgressBg, StatusColors.InProgressFg, R.string.status_in_progress)
        DayStatus.UNPROCESSED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            R.string.status_unprocessed
        )
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = stringResource(labelRes),
            color = fg,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun ProcessedDayBanner(
    validatedPlacesCount: Int,
    onReanalyze: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = StatusColors.ProcessedBg),
        border = BorderStroke(1.dp, StatusColors.ProcessedFg.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = StatusColors.ProcessedFg)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.processed_banner_title),
                    fontWeight = FontWeight.Bold,
                    color = StatusColors.ProcessedFg
                )
            }
            Text(
                text = if (validatedPlacesCount > 0) {
                    stringResource(R.string.processed_banner_body_count, validatedPlacesCount)
                } else {
                    stringResource(R.string.processed_banner_body)
                },
                style = MaterialTheme.typography.bodySmall,
                color = StatusColors.ProcessedFg
            )
            OutlinedButton(onClick = onReanalyze) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.reanalyze_day))
            }
        }
    }
}

@Composable
private fun RadiusAndAnalyzeCard(
    radiusMeters: Int,
    isAnalyzing: Boolean,
    hasExistingAnalysis: Boolean,
    onRadiusChange: (Int) -> Unit,
    onAnalyzeClick: () -> Unit
) {
    val presets = listOf(25, 50, 100, 250, 500, 1000)

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.search_radius),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = GeoUtils.formatDistanceFr(radiusMeters),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Slider(
                value = radiusMeters.coerceIn(25, 5000).toFloat(),
                onValueChange = { onRadiusChange(((it / 25f).roundToInt() * 25).coerceAtLeast(25)) },
                valueRange = 25f..5000f,
                enabled = !isAnalyzing
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { preset ->
                    FilterChip(
                        selected = radiusMeters == preset,
                        onClick = { onRadiusChange(preset) },
                        enabled = !isAnalyzing,
                        label = { Text(GeoUtils.formatDistanceFr(preset)) }
                    )
                }
            }

            Button(
                onClick = onAnalyzeClick,
                enabled = !isAnalyzing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (hasExistingAnalysis) {
                        stringResource(R.string.reanalyze_radius_btn, GeoUtils.formatDistanceFr(radiusMeters))
                    } else {
                        stringResource(R.string.analyze_day_btn)
                    }
                )
            }
        }
    }
}

@Composable
private fun DayMetricsRow(
    photoCount: Int,
    photosWithGps: Int,
    totalGpsPoints: Int,
    matchedGpsPoints: Int,
    placesCount: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        MetricChip(
            label = stringResource(R.string.metric_photos),
            value = photoCount.toString(),
            subLabel = stringResource(R.string.metric_gps_sub, photosWithGps),
            modifier = Modifier.weight(1f)
        )
        MetricChip(
            label = stringResource(R.string.metric_gps_points),
            value = totalGpsPoints.toString(),
            subLabel = stringResource(R.string.metric_zones_sub),
            modifier = Modifier.weight(1f)
        )
        MetricChip(
            label = stringResource(R.string.metric_gps_solved),
            value = "$matchedGpsPoints/$totalGpsPoints",
            subLabel = if (matchedGpsPoints == totalGpsPoints && totalGpsPoints > 0) "100 %" else stringResource(R.string.metric_found_sub),
            highlightColor = if (matchedGpsPoints == totalGpsPoints && totalGpsPoints > 0) {
                StatusColors.ProcessedFg
            } else {
                StatusColors.InProgressFg
            },
            modifier = Modifier.weight(1.1f)
        )
        MetricChip(
            label = stringResource(R.string.metric_pois),
            value = placesCount.toString(),
            subLabel = stringResource(R.string.metric_places_sub),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MetricChip(
    label: String,
    value: String,
    subLabel: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = highlightColor ?: MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun GpsPointsBreakdownCard(
    gpsPoints: List<GpsPointEntity>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenPointInMaps: (GpsPointEntity, Int) -> Unit
) {
    val solved = gpsPoints.count { it.hasSolution }
    val unsolved = gpsPoints.size - solved

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.gps_detail_title, gpsPoints.size),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (unsolved == 0) {
                            stringResource(R.string.gps_detail_all_solved, solved)
                        } else {
                            stringResource(R.string.gps_detail_partial, solved, unsolved)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (unsolved == 0) StatusColors.ProcessedFg else StatusColors.InProgressFg
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null
                )
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    gpsPoints.forEachIndexed { idx, pt ->
                        val num = idx + 1
                        Surface(
                            color = if (pt.hasSolution) {
                                StatusColors.ProcessedBg.copy(alpha = 0.5f)
                            } else {
                                StatusColors.InProgressBg.copy(alpha = 0.6f)
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.gps_point_label, num, pt.photoCount),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val statusText = if (pt.hasSolution) {
                                        stringResource(R.string.gps_point_solved, pt.matchedPlacesCount)
                                    } else {
                                        stringResource(R.string.gps_point_unsolved)
                                    }
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "%.5f, %.5f • %s",
                                            pt.latitude,
                                            pt.longitude,
                                            statusText
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (pt.hasSolution) StatusColors.ProcessedFg else StatusColors.InProgressFg
                                    )
                                }
                                IconButton(onClick = { onOpenPointInMaps(pt, num) }) {
                                    Icon(
                                        Icons.Default.MyLocation,
                                        contentDescription = stringResource(R.string.btn_gps_pin),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryFilterRow(
    places: List<PlaceEntity>,
    selectedCategory: PlaceCategory?,
    onSelectCategory: (PlaceCategory?) -> Unit
) {
    val countsByCat = remember(places) { places.groupingBy { it.category }.eachCount() }
    val availableCats = PlaceCategory.entries
        .filter { (countsByCat[it] ?: 0) > 0 }
        .sortedBy { it.sortOrder }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = selectedCategory == null,
            onClick = { onSelectCategory(null) },
            label = { Text("${stringResource(R.string.all)} (${places.size})") }
        )
        availableCats.forEach { cat ->
            FilterChip(
                selected = selectedCategory == cat,
                onClick = { onSelectCategory(if (selectedCategory == cat) null else cat) },
                label = { Text("${cat.emoji} ${stringResource(cat.shortTitleRes())} (${countsByCat[cat] ?: 0})") }
            )
        }
    }
}

@Composable
private fun GpsPointClusterSectionHeader(
    pointNum: Int,
    point: GpsPointEntity,
    places: List<PlaceEntity>,
    isCollapsed: Boolean,
    onToggleExpand: () -> Unit,
    onOpenPin: () -> Unit
) {
    val timeStr = remember(point.earliestTimestampMillis) {
        runCatching {
            val fmt = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
            Instant.ofEpochMilli(point.earliestTimestampMillis)
                .atZone(ZoneId.systemDefault())
                .format(fmt)
        }.getOrNull()
    }
    val selectedInPoint = places.count { it.isSelectedForReport }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (selectedInPoint > 0) {
                StatusColors.ProcessedBg.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
            }
        ),
        border = BorderStroke(
            1.dp,
            if (selectedInPoint > 0) StatusColors.ProcessedFg.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PhotoThumbnail(uriString = point.samplePhotoUri, size = 60.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(stringResource(R.string.gps_point_label, pointNum, point.photoCount))
                        if (!timeStr.isNullOrBlank()) {
                            append(" • ")
                            append(timeStr)
                        }
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                if (!point.localityLabel.isNullOrBlank()) {
                    Text(
                        text = point.localityLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = stringResource(R.string.category_selected_sub, selectedInPoint, places.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedInPoint > 0) StatusColors.ProcessedFg else MaterialTheme.colorScheme.primary
                )
            }
            IconButton(onClick = onOpenPin) {
                Icon(
                    Icons.Default.MyLocation,
                    contentDescription = stringResource(R.string.btn_gps_pin),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Icon(
                imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                contentDescription = null
            )
        }
    }
}

@Composable
private fun CategorySectionHeader(
    category: PlaceCategory,
    places: List<PlaceEntity>,
    isCollapsed: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSelectAll: (Boolean) -> Unit
) {
    val allSelected = places.all { it.isSelectedForReport }
    val selectedCount = places.count { it.isSelectedForReport }
    val accent = Color(category.accentColorHex)

    Surface(
        color = accent.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = allSelected,
                onCheckedChange = { onToggleSelectAll(!allSelected) }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${category.emoji} ${stringResource(category.titleRes())}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
                Text(
                    text = stringResource(R.string.category_selected_sub, selectedCount, places.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                contentDescription = null,
                tint = accent
            )
        }
    }
}

@Composable
private fun PlaceItemCard(
    place: PlaceEntity,
    onToggleSelected: (Boolean) -> Unit,
    onOpenMaps: () -> Unit,
    onOpenExactPin: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (place.isSelectedForReport) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = place.isSelectedForReport,
                onCheckedChange = onToggleSelected
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            ) {
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = buildString {
                        append(place.subType)
                        append(" • ")
                        append(GeoUtils.formatDistanceFr(place.distanceMeters))
                        if (!place.addressOrLocality.isNullOrBlank()) {
                            append(" • ")
                            append(place.addressOrLocality)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = onOpenMaps,
                        label = { Text(stringResource(R.string.btn_google_maps), style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                    AssistChip(
                        onClick = onOpenExactPin,
                        label = { Text(stringResource(R.string.btn_gps_pin), style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }
    }
}
