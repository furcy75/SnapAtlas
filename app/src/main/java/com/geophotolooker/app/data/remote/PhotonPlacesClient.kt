package com.geophotolooker.app.data.remote

import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.GoogleMapsUrlBuilder
import com.geophotolooker.app.domain.model.DiscoveredPlace
import com.geophotolooker.app.domain.model.PlaceCategory
import com.geophotolooker.app.ui.util.LocaleHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Client Photon (Komoot) — reverse geocoding + recherche POI OpenStreetMap en 1 seul appel
 * ultra-rapide (~200-400 ms), 100 % gratuit, sans clé API et très stable pour les scans
 * jour après jour en arrière-plan.
 */
class PhotonPlacesClient(private val httpClient: OkHttpClient) {

    companion object {
        private const val USER_AGENT = "SnapAtlas-Android/1.3 (https://github.com/furcy75/SnapAtlas)"
        private const val PHOTON_REVERSE_URL = "https://photon.komoot.io/reverse"
        private val PHOTON_SUPPORTED_LANGS = setOf("en", "fr", "de")
    }

    data class PhotonReverseResult(
        val localityName: String?,
        val localityDisplay: String?,
        val localityPlace: DiscoveredPlace?,
        val places: List<DiscoveredPlace>
    )

    suspend fun reverseSearchNearby(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): PhotonReverseResult = withContext(Dispatchers.IO) {
        // Photon attend un rayon en km (ex: 0.05 pour 50 m, minimum sûr 0.08 km pour inclure les centroïdes)
        val radiusKm = max(0.08, radiusMeters.coerceIn(25, 10000) / 1000.0 * 1.25)
        val lang = LocaleHelper.currentApiLanguageCode()
        val langParam = if (lang in PHOTON_SUPPORTED_LANGS) "&lang=$lang" else ""

        val url = String.format(
            Locale.US,
            "%s?lat=%.6f&lon=%.6f&radius=%.3f&limit=40%s",
            PHOTON_REVERSE_URL,
            lat,
            lon,
            radiusKm,
            langParam
        )

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@runCatching PhotonReverseResult(null, null, null, emptyList())
                }
                val body = response.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) {
                    return@runCatching PhotonReverseResult(null, null, null, emptyList())
                }
                parsePhotonGeoJson(
                    json = body,
                    originLat = lat,
                    originLon = lon,
                    maxRadiusMeters = radiusMeters,
                    includeFoodAndStay = includeFoodAndStay,
                    includeLeisure = includeLeisure
                )
            }
        }.getOrDefault(PhotonReverseResult(null, null, null, emptyList()))
    }

    internal fun parsePhotonGeoJson(
        json: String,
        originLat: Double,
        originLon: Double,
        maxRadiusMeters: Int,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): PhotonReverseResult {
        if (json.isBlank()) return PhotonReverseResult(null, null, null, emptyList())
        val root = JSONObject(json)
        val features = root.optJSONArray("features")
            ?: return PhotonReverseResult(null, null, null, emptyList())

        var city: String? = null
        var region: String? = null
        var country: String? = null
        val discovered = mutableListOf<DiscoveredPlace>()

        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val props = feature.optJSONObject("properties") ?: continue
            val geom = feature.optJSONObject("geometry")
            val coords = geom?.optJSONArray("coordinates")

            if (city.isNullOrBlank()) {
                city = listOf("city", "town", "village", "municipality", "district")
                    .firstNotNullOfOrNull { k -> props.optString(k).trim().takeIf { it.isNotBlank() } }
            }
            if (region.isNullOrBlank()) {
                region = listOf("state", "county")
                    .firstNotNullOfOrNull { k -> props.optString(k).trim().takeIf { it.isNotBlank() } }
            }
            if (country.isNullOrBlank()) {
                country = props.optString("country").trim().takeIf { it.isNotBlank() }
            }

            val rawName = props.optString("name").trim().takeIf { it.isNotBlank() } ?: continue
            val pLon = coords?.optDouble(0, Double.NaN) ?: Double.NaN
            val pLat = coords?.optDouble(1, Double.NaN) ?: Double.NaN
            if (!GeoUtils.isValidCoordinate(pLat, pLon)) continue

            val osmType = props.optString("osm_type", "N").uppercase(Locale.ROOT)
            val osmId = props.optLong("osm_id", 0L)
            val osmKey = props.optString("osm_key").trim().takeIf { it.isNotBlank() }
            val osmValue = props.optString("osm_value").trim().takeIf { it.isNotBlank() }

            val distance = GeoUtils.distanceMeters(originLat, originLon, pLat, pLon).roundToInt()
            val tolerance = if (osmType == "N") 5 else (maxRadiusMeters / 4).coerceIn(15, 45)
            if (distance > maxRadiusMeters + tolerance) continue

            val classified = PlaceCategorizer.classifyPhotonFeature(
                name = rawName,
                osmKey = osmKey,
                osmValue = osmValue,
                includeFoodAndStay = includeFoodAndStay,
                includeLeisure = includeLeisure
            ) ?: continue

            val itemCity = props.optString("city").trim().takeIf { it.isNotBlank() }
                ?: props.optString("locality").trim().takeIf { it.isNotBlank() }
                ?: city

            val externalId = if (osmId > 0L) {
                val normalizedType = when (osmType) {
                    "W" -> "way"
                    "R" -> "relation"
                    else -> "node"
                }
                "osm:$normalizedType/$osmId"
            } else {
                "photon:${rawName.lowercase(Locale.ROOT)}:${pLat.roundToInt()}"
            }

            discovered += DiscoveredPlace(
                externalId = externalId,
                name = rawName,
                category = classified.category,
                subType = classified.subTypeFr,
                latitude = pLat,
                longitude = pLon,
                distanceMeters = distance,
                addressOrLocality = itemCity,
                googlePlaceId = null,
                googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl(
                    name = rawName,
                    latitude = pLat,
                    longitude = pLon,
                    locality = itemCity
                ),
                source = "PHOTON"
            )
        }

        val localityDisplay = listOfNotNull(city, region, country).distinct().joinToString(", ").ifBlank { null }
        val localityPlace = city?.let { cityName ->
            val regionOnly = listOfNotNull(region, country).distinct().joinToString(", ").ifBlank { null }
            DiscoveredPlace(
                externalId = "locality:${cityName.lowercase(Locale.ROOT)}",
                name = cityName,
                category = PlaceCategory.CITY_VILLAGE,
                subType = "Ville / Commune",
                latitude = originLat,
                longitude = originLon,
                distanceMeters = 0,
                addressOrLocality = regionOnly,
                googlePlaceId = null,
                googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl(
                    name = cityName,
                    latitude = originLat,
                    longitude = originLon,
                    locality = regionOnly
                ),
                source = "PHOTON"
            )
        }

        return PhotonReverseResult(
            localityName = city,
            localityDisplay = localityDisplay,
            localityPlace = localityPlace,
            places = discovered
        )
    }
}
