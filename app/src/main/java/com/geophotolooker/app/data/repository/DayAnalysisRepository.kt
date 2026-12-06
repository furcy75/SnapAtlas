package com.geophotolooker.app.data.repository

import com.geophotolooker.app.data.gallery.PhotoGalleryRepository
import com.geophotolooker.app.data.local.DayDao
import com.geophotolooker.app.data.local.DayRecordEntity
import com.geophotolooker.app.data.local.GpsPointEntity
import com.geophotolooker.app.data.local.PlaceEntity
import com.geophotolooker.app.data.local.SettingsRepository
import com.geophotolooker.app.data.remote.GooglePlacesClient
import com.geophotolooker.app.data.remote.OsmPlacesClient
import com.geophotolooker.app.data.remote.PhotonPlacesClient
import com.geophotolooker.app.data.remote.WikipediaPlacesClient
import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.model.AnalysisProgress
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.domain.model.DiscoveredPlace
import com.geophotolooker.app.domain.model.PlaceCategory
import com.geophotolooker.app.domain.model.SearchProviderMode
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

data class AnalysisOutcome(
    val totalPhotos: Int,
    val photosWithGps: Int,
    val clusterCount: Int,
    val matchedClusterCount: Int,
    val placesFound: Int,
    val warnings: List<String> = emptyList()
)

class DayAnalysisRepository(
    private val dayDao: DayDao,
    private val galleryRepository: PhotoGalleryRepository,
    private val photonClient: PhotonPlacesClient,
    private val osmClient: OsmPlacesClient,
    private val wikipediaClient: WikipediaPlacesClient,
    private val googleClient: GooglePlacesClient,
    private val settingsRepository: SettingsRepository
) {

    fun observeAllDayRecords(): Flow<List<DayRecordEntity>> = dayDao.observeAllDayRecords()

    fun observeInProgressDays(): Flow<List<DayRecordEntity>> =
        dayDao.observeDayRecordsByStatus(DayStatus.IN_PROGRESS)

    fun observeDayRecord(dateIso: String): Flow<DayRecordEntity?> = dayDao.observeDayRecord(dateIso)

    fun observeGpsPoints(dateIso: String): Flow<List<GpsPointEntity>> = dayDao.observeGpsPoints(dateIso)

    fun observePlaces(dateIso: String): Flow<List<PlaceEntity>> = dayDao.observePlaces(dateIso)

    suspend fun getPhotoCountsForMonth(yearMonth: YearMonth): Map<LocalDate, Int> =
        galleryRepository.getPhotoCountsForMonth(yearMonth)

    /**
     * Retourne toutes les journées contenant des photos qui ne sont PAS encore traitées
     * (ni PROCESSED, ni déjà IN_PROGRESS en base), triées de la plus récente à la plus ancienne.
     */
    suspend fun getUntreatedDatesWithPhotos(onlyMonth: YearMonth? = null): List<LocalDate> {
        val tracked = dayDao.getAllTrackedDateIsos().toHashSet()
        val allPhotoDates = if (onlyMonth != null) {
            galleryRepository.getPhotoCountsForMonth(onlyMonth)
                .filterValues { it > 0 }
                .keys
                .sortedDescending()
        } else {
            galleryRepository.getAllDatesWithPhotos()
        }
        return allPhotoDates.filter { date -> date.toString() !in tracked }
    }

    suspend fun setPlaceSelected(placeId: Long, selected: Boolean) {
        dayDao.updatePlaceSelection(placeId, selected)
    }

    suspend fun setPlaceAddedToMaps(placeId: Long, added: Boolean) {
        dayDao.updatePlaceAddedToMaps(placeId, added)
    }

    suspend fun setCategorySelected(dateIso: String, category: PlaceCategory, selected: Boolean) {
        dayDao.updateCategorySelection(dateIso, category, selected)
    }

    suspend fun setAllPlacesSelected(dateIso: String, selected: Boolean) {
        dayDao.updateAllPlacesSelection(dateIso, selected)
    }

    /**
     * Valide la journée : supprime tous les points GPS et lieux détaillés en base,
     * et marque la journée comme TRAITÉE sur le calendrier.
     */
    suspend fun validateDayAndPurgePoints(dateIso: String) {
        val selectedCount = dayDao.getSelectedPlaces(dateIso).size
        dayDao.validateAndPurgeDay(
            dateIso = dateIso,
            validatedPlacesCount = selectedCount,
            nowMillis = System.currentTimeMillis()
        )
    }

    /**
     * Remet une journée à l'état NON TRAITÉE (supprime son entrée en base).
     */
    suspend fun resetDayToUnprocessed(dateIso: String) {
        dayDao.deleteDayRecord(dateIso)
    }

    /**
     * Analyse complète d'une journée :
     * 1. Extraction des photos & coordonnées GPS EXIF du jour (lecture seule).
     * 2. Regroupement des points GPS proches (clusters).
     * 3. Recherche des lieux proches via Photon (Komoot) + Wikipédia (+ Overpass en complément / Google Places).
     * 4. Rattachement de chaque POI à son point GPS et sauvegarde en statut IN_PROGRESS.
     */
    suspend fun analyzeDay(
        date: LocalDate,
        radiusMeters: Int,
        onProgress: (AnalysisProgress) -> Unit
    ): AnalysisOutcome {
        val dateIso = date.toString()
        val settings = settingsRepository.getSettingsSnapshot()
        val warnings = mutableListOf<String>()

        onProgress(AnalysisProgress("Lecture des photos de la galerie…"))
        val scanResult = galleryRepository.scanPhotosForDate(
            date = date,
            clusterDistanceMeters = settings.clusterDistanceMeters
        ) { scanned, total ->
            onProgress(
                AnalysisProgress(
                    message = "Extraction GPS des photos ($scanned / $total)…",
                    current = scanned,
                    total = total
                )
            )
        }

        if (scanResult.clusters.isEmpty()) {
            return AnalysisOutcome(
                totalPhotos = scanResult.totalPhotosFound,
                photosWithGps = scanResult.photosWithGps,
                clusterCount = 0,
                matchedClusterCount = 0,
                placesFound = 0
            )
        }

        val allDiscovered = mutableListOf<DiscoveredPlace>()
        val pointEntities = mutableListOf<GpsPointEntity>()
        val useOsm = settings.providerMode == SearchProviderMode.OSM_ONLY ||
            settings.providerMode == SearchProviderMode.HYBRID ||
            (settings.providerMode == SearchProviderMode.GOOGLE_ONLY && settings.googlePlacesApiKey.isBlank())
        val useGoogle = (settings.providerMode == SearchProviderMode.GOOGLE_ONLY ||
            settings.providerMode == SearchProviderMode.HYBRID) &&
            settings.googlePlacesApiKey.isNotBlank()

        if (settings.providerMode == SearchProviderMode.GOOGLE_ONLY && settings.googlePlacesApiKey.isBlank()) {
            warnings += "Clé API Google Places non configurée : bascule automatique sur Photon / OpenStreetMap."
        }

        var overpassFailureCount = 0

        scanResult.clusters.forEachIndexed { index, cluster ->
            currentCoroutineContext().ensureActive()
            val stepNum = index + 1
            val totalClusters = scanResult.clusters.size
            onProgress(
                AnalysisProgress(
                    message = "Point GPS $stepNum / $totalClusters : recherche dans un rayon de $radiusMeters m…",
                    current = stepNum,
                    total = totalClusters
                )
            )

            val clusterDiscovered = mutableListOf<DiscoveredPlace>()
            var localityHint: String? = null
            var localityDisplay: String? = null

            if (useOsm) {
                // 1. Photon (Komoot) — 1 appel rapide (~300 ms) donnant localité + POI OSM
                val photonResult = photonClient.reverseSearchNearby(
                    lat = cluster.latitude,
                    lon = cluster.longitude,
                    radiusMeters = radiusMeters,
                    includeFoodAndStay = settings.includeFoodAndStay,
                    includeLeisure = settings.includeLeisure
                )
                localityHint = photonResult.localityName
                localityDisplay = photonResult.localityDisplay
                photonResult.localityPlace?.let {
                    clusterDiscovered += it.copy(gpsPointIndex = stepNum)
                }
                clusterDiscovered += photonResult.places.map { it.copy(gpsPointIndex = stepNum) }

                // Fallback Nominatim si Photon n'a pas renvoyé de commune
                if (localityHint.isNullOrBlank()) {
                    val nominatim = osmClient.reverseGeocodeLocality(
                        lat = cluster.latitude,
                        lon = cluster.longitude
                    )
                    localityHint = nominatim.localityName
                    if (localityDisplay.isNullOrBlank()) {
                        localityDisplay = listOfNotNull(
                            nominatim.localityName,
                            nominatim.place?.addressOrLocality
                        ).joinToString(", ").ifBlank { null }
                    }
                    nominatim.place?.let {
                        clusterDiscovered += it.copy(gpsPointIndex = stepNum)
                    }
                }

                // 2. Wikipédia Geosearch (rapide et riche en monuments/musées/nature)
                val wikiPlaces = wikipediaClient.searchNearbyPlaces(
                    lat = cluster.latitude,
                    lon = cluster.longitude,
                    radiusMeters = radiusMeters,
                    localityHint = localityHint,
                    includeLeisure = settings.includeLeisure
                )
                clusterDiscovered += wikiPlaces.map { it.copy(gpsPointIndex = stepNum) }

                // 3. Overpass en renfort si Photon + Wikipédia ont trouvé peu de POI (< 3 hors ville)
                val nonCityCount = clusterDiscovered.count { it.category != PlaceCategory.CITY_VILLAGE }
                if (nonCityCount < 3) {
                    runCatching {
                        osmClient.searchNearbyPlaces(
                            lat = cluster.latitude,
                            lon = cluster.longitude,
                            radiusMeters = radiusMeters,
                            localityHint = localityHint,
                            includeFoodAndStay = settings.includeFoodAndStay,
                            includeLeisure = settings.includeLeisure
                        )
                    }.onSuccess { osmPlaces ->
                        clusterDiscovered += osmPlaces.map { it.copy(gpsPointIndex = stepNum) }
                    }.onFailure {
                        overpassFailureCount++
                    }
                }
            }

            if (useGoogle) {
                runCatching {
                    googleClient.searchNearbyPlaces(
                        apiKey = settings.googlePlacesApiKey,
                        lat = cluster.latitude,
                        lon = cluster.longitude,
                        radiusMeters = radiusMeters,
                        includeFoodAndStay = settings.includeFoodAndStay,
                        includeLeisure = settings.includeLeisure
                    )
                }.onSuccess { places ->
                    clusterDiscovered += places.map { it.copy(gpsPointIndex = stepNum) }
                }.onFailure { err ->
                    warnings += "Point GPS $stepNum (Google) : ${err.message ?: "erreur API"}"
                }
            }

            val clusterDeduped = deduplicatePlaces(clusterDiscovered)
            allDiscovered += clusterDeduped
            pointEntities += GpsPointEntity(
                dateIso = dateIso,
                latitude = cluster.latitude,
                longitude = cluster.longitude,
                photoCount = cluster.photoCount,
                samplePhotoUri = cluster.samplePhotoUri,
                earliestTimestampMillis = cluster.earliestTimestampMillis,
                matchedPlacesCount = clusterDeduped.size,
                hasSolution = clusterDeduped.isNotEmpty(),
                localityLabel = localityDisplay ?: localityHint
            )

            if (useOsm && stepNum < totalClusters) {
                delay(250L)
            }
        }

        if (overpassFailureCount > 0) {
            warnings += "Overpass a expiré sur $overpassFailureCount/${scanResult.clusters.size} point(s) GPS (résultats fournis par Photon & Wikipédia)."
        }

        val deduplicated = deduplicatePlaces(allDiscovered)
        val matchedClusters = pointEntities.count { it.hasSolution }

        onProgress(AnalysisProgress("Enregistrement en base locale…"))
        val record = DayRecordEntity(
            dateIso = dateIso,
            status = DayStatus.IN_PROGRESS,
            radiusMeters = radiusMeters,
            photoCount = scanResult.totalPhotosFound,
            photosWithGpsCount = scanResult.photosWithGps,
            gpsClusterCount = scanResult.clusters.size,
            matchedGpsClusterCount = matchedClusters,
            validatedPlacesCount = 0,
            updatedAtMillis = System.currentTimeMillis()
        )
        val placeEntities = deduplicated.map { place ->
            PlaceEntity(
                dateIso = dateIso,
                externalId = place.externalId,
                name = place.name,
                category = place.category,
                subType = place.subType,
                latitude = place.latitude,
                longitude = place.longitude,
                distanceMeters = place.distanceMeters,
                addressOrLocality = place.addressOrLocality,
                googlePlaceId = place.googlePlaceId,
                googleMapsUrl = place.googleMapsUrl,
                source = place.source,
                gpsPointIndex = place.gpsPointIndex,
                isSelectedForReport = false,
                isAddedToMaps = false
            )
        }

        dayDao.saveInProgressAnalysis(
            record = record,
            gpsPoints = pointEntities,
            places = placeEntities
        )

        return AnalysisOutcome(
            totalPhotos = scanResult.totalPhotosFound,
            photosWithGps = scanResult.photosWithGps,
            clusterCount = scanResult.clusters.size,
            matchedClusterCount = matchedClusters,
            placesFound = placeEntities.size,
            warnings = warnings.distinct()
        )
    }

    companion object {
        /**
         * Déduplique les lieux trouvés sur plusieurs points GPS de la même journée ou
         * par plusieurs sources (Photon + OSM + Wikipédia + Google), en privilégiant les
         * entrées Google Places (place_id officiel) et la distance la plus courte.
         */
        internal fun deduplicatePlaces(places: List<DiscoveredPlace>): List<DiscoveredPlace> {
            val byExternalId = linkedMapOf<String, DiscoveredPlace>()
            for (p in places) {
                val existing = byExternalId[p.externalId]
                if (existing == null || p.distanceMeters < existing.distanceMeters) {
                    byExternalId[p.externalId] = p
                }
            }

            val merged = mutableListOf<DiscoveredPlace>()
            val sorted = byExternalId.values.sortedWith(
                compareByDescending<DiscoveredPlace> { it.googlePlaceId != null }
                    .thenBy { it.distanceMeters }
            )

            for (candidate in sorted) {
                val normName = normalizeName(candidate.name)
                val duplicateIndex = merged.indexOfFirst { existing ->
                    val sameName = normalizeName(existing.name) == normName
                    if (!sameName) {
                        false
                    } else if (existing.category == PlaceCategory.CITY_VILLAGE &&
                        candidate.category == PlaceCategory.CITY_VILLAGE
                    ) {
                        true
                    } else {
                        GeoUtils.distanceMeters(
                            existing.latitude,
                            existing.longitude,
                            candidate.latitude,
                            candidate.longitude
                        ) <= 150.0
                    }
                }
                if (duplicateIndex >= 0) {
                    val existing = merged[duplicateIndex]
                    if (candidate.distanceMeters < existing.distanceMeters) {
                        merged[duplicateIndex] = existing.copy(
                            distanceMeters = candidate.distanceMeters,
                            gpsPointIndex = if (candidate.gpsPointIndex > 0) candidate.gpsPointIndex else existing.gpsPointIndex
                        )
                    }
                } else {
                    merged += candidate
                }
            }

            return merged.sortedWith(
                compareBy<DiscoveredPlace> { it.category.sortOrder }
                    .thenBy { it.distanceMeters }
                    .thenBy { it.name.lowercase(Locale.FRENCH) }
            )
        }

        private fun normalizeName(name: String): String =
            name.trim().lowercase(Locale.FRENCH).replace(Regex("\\s+"), " ")
    }
}
