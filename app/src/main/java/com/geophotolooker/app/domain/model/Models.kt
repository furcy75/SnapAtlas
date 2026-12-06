package com.geophotolooker.app.domain.model

enum class DayStatus {
    /** Aucune entrée en base de données. */
    UNPROCESSED,
    /** Journée analysée mais non validée : points GPS et lieux conservés en base. */
    IN_PROGRESS,
    /** Journée validée : points GPS et lieux supprimés de la base, seul le statut est conservé. */
    PROCESSED
}

enum class PlaceCategory(
    val labelFr: String,
    val shortLabelFr: String,
    val sortOrder: Int,
    val accentColorHex: Long,
    val emoji: String
) {
    MUSEUM_CULTURE(
        labelFr = "Musées & Culture",
        shortLabelFr = "Musées",
        sortOrder = 0,
        accentColorHex = 0xFF6A1B9A,
        emoji = "🏛️"
    ),
    HERITAGE_MONUMENT(
        labelFr = "Patrimoine & Monuments",
        shortLabelFr = "Patrimoine",
        sortOrder = 1,
        accentColorHex = 0xFFAD1457,
        emoji = "🏰"
    ),
    HIKING_NATURE(
        labelFr = "Randonnée & Nature",
        shortLabelFr = "Randonnée",
        sortOrder = 2,
        accentColorHex = 0xFF2E7D32,
        emoji = "🥾"
    ),
    CITY_VILLAGE(
        labelFr = "Villes & Villages",
        shortLabelFr = "Villes",
        sortOrder = 3,
        accentColorHex = 0xFF1565C0,
        emoji = "🏘️"
    ),
    FOOD_STAY(
        labelFr = "Restauration & Hébergement",
        shortLabelFr = "Resto/Hôtel",
        sortOrder = 4,
        accentColorHex = 0xFFEF6C00,
        emoji = "🍽️"
    ),
    LEISURE_OTHER(
        labelFr = "Loisirs & Autres POI",
        shortLabelFr = "Autres POI",
        sortOrder = 5,
        accentColorHex = 0xFF00838F,
        emoji = "📍"
    )
}

enum class SearchProviderMode(val labelFr: String, val descriptionFr: String) {
    OSM_ONLY(
        labelFr = "OpenStreetMap (Gratuit)",
        descriptionFr = "Overpass + Nominatim + Wikipédia, aucune clé API requise"
    ),
    GOOGLE_ONLY(
        labelFr = "Google Places API",
        descriptionFr = "Nécessite votre clé API Google Cloud Places (New)"
    ),
    HYBRID(
        labelFr = "Hybride (OSM + Google Places)",
        descriptionFr = "Combine OpenStreetMap, Wikipédia et Google Places si une clé est renseignée"
    )
}

data class AppSettings(
    val defaultRadiusMeters: Int = 50,
    val clusterDistanceMeters: Int = 35,
    val providerMode: SearchProviderMode = SearchProviderMode.OSM_ONLY,
    val googlePlacesApiKey: String = "",
    val includeFoodAndStay: Boolean = true,
    val includeLeisure: Boolean = true
)

data class PhotoGpsSample(
    val uriString: String,
    val latitude: Double,
    val longitude: Double,
    val takenAtMillis: Long
)

data class GpsCluster(
    val latitude: Double,
    val longitude: Double,
    val photoCount: Int,
    val samplePhotoUri: String?,
    val earliestTimestampMillis: Long
)

data class GalleryDayScanResult(
    val totalPhotosFound: Int,
    val photosWithGps: Int,
    val clusters: List<GpsCluster>
)

data class DiscoveredPlace(
    val externalId: String,
    val name: String,
    val category: PlaceCategory,
    val subType: String,
    val latitude: Double,
    val longitude: Double,
    val distanceMeters: Int,
    val addressOrLocality: String?,
    val googlePlaceId: String?,
    val googleMapsUrl: String,
    val source: String,
    val gpsPointIndex: Int = 0
)

data class AnalysisProgress(
    val message: String,
    val current: Int = 0,
    val total: Int = 0
)
