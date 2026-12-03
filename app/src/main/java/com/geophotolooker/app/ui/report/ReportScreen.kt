package com.geophotolooker.app.ui.report

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.geophotolooker.app.R
import com.geophotolooker.app.data.local.PlaceEntity
import com.geophotolooker.app.domain.DayReportGenerator
import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.ui.daydetail.DayDetailViewModel
import com.geophotolooker.app.ui.theme.StatusColors
import com.geophotolooker.app.ui.util.MapsAndShareHelper
import com.geophotolooker.app.ui.util.titleRes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    viewModel: DayDetailViewModel,
    onBack: () -> Unit,
    onKeepForLater: () -> Unit,
    onDayValidated: () -> Unit
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showValidateDialog by remember { mutableStateOf(false) }

    val selectedPlaces = remember(state.places) {
        state.places.filter { it.isSelectedForReport }
    }
    val grouped = remember(selectedPlaces) {
        selectedPlaces
            .groupBy { it.category }
            .toSortedMap(compareBy { it.sortOrder })
    }
    val addedCount = selectedPlaces.count { it.isAddedToMaps }
    val dateLabel = DayReportGenerator.formatDateFr(state.date)
    val reportTitle = stringResource(R.string.report_title)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = reportTitle,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        },
        bottomBar = {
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
                    OutlinedButton(
                        onClick = onKeepForLater,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.later))
                    }
                    Button(
                        onClick = { showValidateDialog = true },
                        modifier = Modifier.weight(1.25f)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.validate_day))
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
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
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
                                text = stringResource(R.string.report_progress_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$addedCount / ${selectedPlaces.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (selectedPlaces.isNotEmpty()) {
                            LinearProgressIndicator(
                                progress = { addedCount.toFloat() / selectedPlaces.size.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Text(
                            text = stringResource(R.string.report_progress_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.report_export_title),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    val text = DayReportGenerator.buildTextReport(
                                        date = state.date,
                                        radiusMeters = state.radiusMeters,
                                        places = selectedPlaces
                                    )
                                    MapsAndShareHelper.shareTextReport(
                                        context = context,
                                        subject = "$reportTitle — $dateLabel",
                                        text = text
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.report_share_links), maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val html = DayReportGenerator.buildHtmlReport(
                                        date = state.date,
                                        radiusMeters = state.radiusMeters,
                                        places = selectedPlaces
                                    )
                                    MapsAndShareHelper.shareFileReport(
                                        context = context,
                                        fileName = "rapport_snapatlas_${state.date}.html",
                                        content = html,
                                        mimeType = "text/html",
                                        chooserTitle = "HTML"
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("HTML", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val kml = DayReportGenerator.buildKmlReport(
                                        date = state.date,
                                        places = selectedPlaces
                                    )
                                    MapsAndShareHelper.shareFileReport(
                                        context = context,
                                        fileName = "snapatlas_${state.date}.kml",
                                        content = kml,
                                        mimeType = "application/vnd.google-earth.kml+xml",
                                        chooserTitle = "KML (Google My Maps)"
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("KML", maxLines = 1)
                            }
                        }
                    }
                }
            }

            if (grouped.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.report_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                grouped.forEach { (category, catPlaces) ->
                    val accent = Color(category.accentColorHex)
                    item(key = "rep_cat_${category.name}") {
                        Surface(
                            color = accent.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${category.emoji} ${stringResource(category.titleRes())} (${catPlaces.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    items(catPlaces, key = { it.id }) { place ->
                        ReportPlaceCard(
                            place = place,
                            onOpenGoogleMaps = {
                                viewModel.togglePlaceAddedToMaps(place.id, true)
                                MapsAndShareHelper.openInGoogleMaps(context, place.googleMapsUrl)
                            },
                            onOpenExactPin = {
                                MapsAndShareHelper.openExactGpsCoordinates(
                                    context,
                                    place.latitude,
                                    place.longitude,
                                    place.name
                                )
                            },
                            onToggleAdded = { added ->
                                viewModel.togglePlaceAddedToMaps(place.id, added)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showValidateDialog) {
        AlertDialog(
            onDismissRequest = { showValidateDialog = false },
            title = { Text(stringResource(R.string.dialog_close_day_title)) },
            text = {
                Text(stringResource(R.string.dialog_close_day_body, addedCount, selectedPlaces.size))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showValidateDialog = false
                        viewModel.validateDayAndPurge(onCompleted = onDayValidated)
                    }
                ) {
                    Text(stringResource(R.string.dialog_close_day_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { showValidateDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ReportPlaceCard(
    place: PlaceEntity,
    onOpenGoogleMaps: () -> Unit,
    onOpenExactPin: () -> Unit,
    onToggleAdded: (Boolean) -> Unit
) {
    val bgColor = if (place.isAddedToMaps) {
        StatusColors.ProcessedBg.copy(alpha = 0.5f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(
            1.dp,
            if (place.isAddedToMaps) StatusColors.ProcessedFg.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = place.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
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
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = place.isAddedToMaps,
                        onCheckedChange = onToggleAdded
                    )
                    if (place.isAddedToMaps) {
                        Icon(
                            Icons.Default.BookmarkAdded,
                            contentDescription = null,
                            tint = StatusColors.ProcessedFg,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onOpenGoogleMaps,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.open_in_google_maps))
                }
                OutlinedButton(
                    onClick = onOpenExactPin,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = stringResource(R.string.btn_gps_pin), modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}
