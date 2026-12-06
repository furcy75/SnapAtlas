package com.geophotolooker.app.data.remote

import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.GoogleMapsUrlBuilder
import com.geophotolooker.app.domain.model.DiscoveredPlace
import com.geophotolooker.app.domain.model.PlaceCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

class OsmPlacesClient(private val httpClient: OkHttpClient) {

    companion object {
        private const val USER_AGENT = "SnapAtlas-Android/1.1 (https://github.com/furcy75/SnapAtlas)"

        // Miroirs Overpass publics fiables et rapides (testés en JSON)
        private val OVERPASS_ENDPOINTS = listOf(
            "https://overpass.openstreetmap.fr/api/interpreter",
            "https://maps.mail.ru/osm/tools/overpass/api/interpreter",
            "https://overpass-api.de/api/interpreter"
        )
        private const val NOMINATIM_REVERSE_URL = "https://nominatim.openstreetmap.org/reverse"
    }

    @Volatile
    private var preferredMirrorIndex: Int = 0

    data class NominatimLocalityResult(
        val localityName: String?,
        val place: DiscoveredPlace?
    )

    /**
     * Géocodage inverse via Nominatim pour identifier la commune / ville / village exacte
     * autour d'un point GPS.
     */
    suspend fun reverseGeocodeLocality(
        lat: Double,
        lon: Double
    ): NominatimLocalityResult = withContext(Dispatchers.IO) {
        val lang = com.geophotolooker.app.ui.util.LocaleHelper.currentApiLanguageCode()
        val url = String.format(
            Locale.US,
            "%s?format=jsonv2&lat=%.6f&lon=%.6f&zoom=14&addressdetails=1&accept-language=%s",
            NOMINATIM_REVERSE_URL,
            lat,
            lon,
            lang
        )
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching NominatimLocalityResult(null, null)
                val body = response.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) return@runCatching NominatimLocalityResult(null, null)
                parseNominatimReverseJson(body, lat, lon)
            }
        }.getOrDefault(NominatimLocalityResult(null, null))
    }

    /**
     * Recherche les sites proches dans un rayon donné via l'API Overpass OpenStreetMap.
     * Utilise des requêtes indexées par bounding box (beaucoup plus rapides que les regex/relations)
     * et un basculement intelligent entre miroirs.
     */
    suspend fun searchNearbyPlaces(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        localityHint: String?,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): List<DiscoveredPlace> = withContext(Dispatchers.IO) {
        val query = buildOverpassQuery(lat, lon, radiusMeters, includeFoodAndStay)
        var lastException: Exception? = null

        val orderedIndices = OVERPASS_ENDPOINTS.indices.toList().let { all ->
            val start = preferredMirrorIndex.coerceIn(0, all.lastIndex)
            all.drop(start) + all.take(start)
        }

        for (idx in orderedIndices) {
            val endpoint = OVERPASS_ENDPOINTS[idx]
            try {
                val formBody = FormBody.Builder()
                    .add("data", query)
                    .build()
                val request = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .post(formBody)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful && body.trimStart().startsWith("{")) {
                        preferredMirrorIndex = idx
                        return@withContext parseOverpassJson(
                            json = body,
                            originLat = lat,
                            originLon = lon,
                            maxRadiusMeters = radiusMeters,
                            localityHint = localityHint,
                            includeFoodAndStay = includeFoodAndStay,
                            includeLeisure = includeLeisure
                        )
                    } else {
                        lastException = IOException("Overpass HTTP ${response.code} (${endpoint.substringAfter("://").substringBefore("/")})")
                    }
                }
            } catch (e: Exception) {
                lastException = e
            }
        }

        throw lastException ?: IOException("Serveurs OpenStreetMap Overpass temporairement indisponibles")
    }

    /**
     * Construit une requête Overpass rapide sans regex ni scan global de relations,
     * basée sur une bounding box autour du point GPS ; le filtrage précis (rayon circulaire
     * et sous-catégories) est effectué localement en quelques microsecondes.
     */
    internal fun buildOverpassQuery(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        includeFoodAndStay: Boolean
    ): String {
        val r = radiusMeters.coerceIn(25, 10000).toDouble()
        val deltaLat = r / 111_320.0
        val cosLat = max(0.1, cos(Math.toRadians(lat)))
        val deltaLon = r / (111_320.0 * cosLat)

        val south = String.format(Locale.US, "%.6f", (lat - deltaLat).coerceIn(-90.0, 90.0))
        val north = String.format(Locale.US, "%.6f", (lat + deltaLat).coerceIn(-90.0, 90.0))
        val west = String.format(Locale.US, "%.6f", (lon - deltaLon).coerceIn(-180.0, 180.0))
        val east = String.format(Locale.US, "%.6f", (lon + deltaLon).coerceIn(-180.0, 180.0))
        val bbox = "$south,$west,$north,$east"

        val shopClause = if (includeFoodAndStay) {
            """nw["shop"]["name"]($bbox);"""
        } else {
            ""
        }

        return """
            [out:json][timeout:14];
            (
              nw["tourism"]["name"]($bbox);
              nw["historic"]["name"]($bbox);
              nw["natural"]["name"]($bbox);
              nw["leisure"]["name"]($bbox);
              nw["amenity"]["name"]($bbox);
              nw["man_made"]["name"]($bbox);
              nw["sport"]["name"]($bbox);
              nw["railway"="station"]["name"]($bbox);
              node["place"]["name"]($bbox);
              $shopClause
            );
            out center 250;
        """.trimIndent()
    }

    internal fun parseNominatimReverseJson(
        json: String,
        originLat: Double,
        originLon: Double
    ): NominatimLocalityResult {
        if (json.isBlank()) return NominatimLocalityResult(null, null)
        val root = JSONObject(json)
        val address = root.optJSONObject("address") ?: return NominatimLocalityResult(null, null)

        val (locality, subType) = when {
            address.has("city") -> address.optString("city") to "Ville"
            address.has("town") -> address.optString("town") to "Commune / Bourg"
            address.has("village") -> address.optString("village") to "Village"
            address.has("municipality") -> address.optString("municipality") to "Commune"
            address.has("hamlet") -> address.optString("hamlet") to "Hameau"
            else -> return NominatimLocalityResult(null, null)
        }

        if (locality.isBlank()) return NominatimLocalityResult(null, null)

        val region = listOfNotNull(
            address.optString("county").takeIf { it.isNotBlank() },
            address.optString("state").takeIf { it.isNotBlank() },
            address.optString("country").takeIf { it.isNotBlank() }
        ).distinct().joinToString(", ")

        val resultLat = root.optString("lat").toDoubleOrNull() ?: originLat
        val resultLon = root.optString("lon").toDoubleOrNull() ?: originLon
        val osmId = root.optLong("osm_id", 0L)
        val osmType = root.optString("osm_type", "locality")

        val place = DiscoveredPlace(
            externalId = if (osmId > 0) "nominatim:$osmType/$osmId" else "nominatim:locality:${locality.lowercase(Locale.ROOT)}",
            name = locality,
            category = PlaceCategory.CITY_VILLAGE,
            subType = subType,
            latitude = resultLat,
            longitude = resultLon,
            distanceMeters = 0,
            addressOrLocality = region.ifBlank { null },
            googlePlaceId = null,
            googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl(
                name = locality,
                latitude = resultLat,
                longitude = resultLon,
                locality = region.ifBlank { null }
            ),
            source = "OSM"
        )
        return NominatimLocalityResult(locality, place)
    }

    internal fun parseOverpassJson(
        json: String,
        originLat: Double,
        originLon: Double,
        maxRadiusMeters: Int,
        localityHint: String?,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): List<DiscoveredPlace> {
        if (json.isBlank()) return emptyList()
        val root = JSONObject(json)
        val elements = root.optJSONArray("elements") ?: return emptyList()
        val results = mutableListOf<DiscoveredPlace>()

        val lang = com.geophotolooker.app.ui.util.LocaleHelper.currentApiLanguageCode()
        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tagsObj = el.optJSONObject("tags") ?: continue
            val name = tagsObj.optString("name:$lang").takeIf { it.isNotBlank() }
                ?: tagsObj.optString("name").takeIf { it.isNotBlank() }
                ?: continue

            val tags = mutableMapOf<String, String>()
            val keys = tagsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                tags[key] = tagsObj.optString(key)
            }

            val classified = PlaceCategorizer.classifyOsmTags(
                tags = tags,
                includeFoodAndStay = includeFoodAndStay,
                includeLeisure = includeLeisure
            ) ?: continue

            val center = el.optJSONObject("center")
            val elLat = when {
                el.has("lat") -> el.optDouble("lat", Double.NaN)
                center != null -> center.optDouble("lat", Double.NaN)
                else -> originLat
            }
            val elLon = when {
                el.has("lon") -> el.optDouble("lon", Double.NaN)
                center != null -> center.optDouble("lon", Double.NaN)
                else -> originLon
            }
            if (!GeoUtils.isValidCoordinate(elLat, elLon)) continue

            val distance = GeoUtils.distanceMeters(originLat, originLon, elLat, elLon).roundToInt()
            val type = el.optString("type", "node")
            val tolerance = if (type == "node") 5 else (maxRadiusMeters / 4).coerceIn(10, 40)
            if (distance > maxRadiusMeters + tolerance) continue

            val city = tags["addr:city"]?.takeIf { it.isNotBlank() } ?: localityHint
            val id = el.optLong("id", i.toLong())

            results += DiscoveredPlace(
                externalId = "osm:$type/$id",
                name = name.trim(),
                category = classified.category,
                subType = classified.subTypeFr,
                latitude = elLat,
                longitude = elLon,
                distanceMeters = distance,
                addressOrLocality = city,
                googlePlaceId = null,
                googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl(
                    name = name.trim(),
                    latitude = elLat,
                    longitude = elLon,
                    locality = city
                ),
                source = "OSM"
            )
        }

        return results
    }
}
