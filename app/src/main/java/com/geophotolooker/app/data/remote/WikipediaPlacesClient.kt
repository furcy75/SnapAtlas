package com.geophotolooker.app.data.remote

import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.GoogleMapsUrlBuilder
import com.geophotolooker.app.domain.model.DiscoveredPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Client Wikipédia FR Geosearch (100% gratuit, sans clé API, ultra-rapide).
 * Sert à la fois de complément culturel/patrimonial et de filet de sécurité fiable
 * si les serveurs publics Overpass sont temporairement saturés.
 */
class WikipediaPlacesClient(private val httpClient: OkHttpClient) {

    companion object {
        private const val USER_AGENT = "SnapAtlas-Android/1.1 (https://github.com/furcy75/SnapAtlas)"
        private const val WIKIPEDIA_API_URL = "https://fr.wikipedia.org/w/api.php"
    }

    suspend fun searchNearbyPlaces(
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        localityHint: String?,
        includeLeisure: Boolean
    ): List<DiscoveredPlace> = withContext(Dispatchers.IO) {
        val clampedRadius = radiusMeters.coerceIn(50, 10000)
        val lang = com.geophotolooker.app.ui.util.LocaleHelper.currentApiLanguageCode()
        val apiUrl = "https://$lang.wikipedia.org/w/api.php"
        val url = String.format(
            Locale.US,
            "%s?action=query&generator=geosearch&ggscoord=%.6f|%.6f&ggsradius=%d&ggslimit=25&prop=coordinates|description&format=json&formatversion=2",
            apiUrl,
            lat,
            lon,
            clampedRadius
        )
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@runCatching emptyList()
                val body = response.body?.string().orEmpty()
                if (!body.trimStart().startsWith("{")) return@runCatching emptyList()
                parseWikipediaGeosearchJson(
                    json = body,
                    originLat = lat,
                    originLon = lon,
                    maxRadiusMeters = clampedRadius,
                    localityHint = localityHint,
                    includeLeisure = includeLeisure
                )
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseWikipediaGeosearchJson(
        json: String,
        originLat: Double,
        originLon: Double,
        maxRadiusMeters: Int,
        localityHint: String?,
        includeLeisure: Boolean
    ): List<DiscoveredPlace> {
        if (json.isBlank()) return emptyList()
        val root = JSONObject(json)
        val query = root.optJSONObject("query") ?: return emptyList()
        val pages = query.optJSONArray("pages") ?: return emptyList()
        val results = mutableListOf<DiscoveredPlace>()

        for (i in 0 until pages.length()) {
            val page = pages.optJSONObject(i) ?: continue
            val pageId = page.optLong("pageid", 0L)
            val title = page.optString("title").trim().takeIf { it.isNotBlank() } ?: continue
            val description = page.optString("description").trim().takeIf { it.isNotBlank() }
            val coordsArr = page.optJSONArray("coordinates") ?: continue
            val coord = coordsArr.optJSONObject(0) ?: continue
            val pLat = coord.optDouble("lat", Double.NaN)
            val pLon = coord.optDouble("lon", Double.NaN)
            if (!GeoUtils.isValidCoordinate(pLat, pLon)) continue

            val classified = PlaceCategorizer.classifyWikipediaEntry(
                title = title,
                description = description,
                includeLeisure = includeLeisure
            ) ?: continue

            val distance = GeoUtils.distanceMeters(originLat, originLon, pLat, pLon).roundToInt()
            if (distance > maxRadiusMeters + 100) continue

            results += DiscoveredPlace(
                externalId = "wiki:$pageId",
                name = title,
                category = classified.category,
                subType = classified.subTypeFr,
                latitude = pLat,
                longitude = pLon,
                distanceMeters = distance,
                addressOrLocality = localityHint,
                googlePlaceId = null,
                googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl(
                    name = title,
                    latitude = pLat,
                    longitude = pLon,
                    locality = localityHint
                ),
                source = "WIKI"
            )
        }

        return results
    }
}
