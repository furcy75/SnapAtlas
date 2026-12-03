package com.geophotolooker.app.data.remote

import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.GoogleMapsUrlBuilder
import com.geophotolooker.app.domain.model.DiscoveredPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.math.roundToInt

class GooglePlacesClient(private val httpClient: OkHttpClient) {

    companion object {
        private const val NEARBY_SEARCH_URL = "https://places.googleapis.com/v1/places:searchNearby"
        private const val FIELD_MASK =
            "places.id,places.displayName,places.types,places.primaryType,places.location,places.formattedAddress,places.googleMapsUri"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    suspend fun searchNearbyPlaces(
        apiKey: String,
        lat: Double,
        lon: Double,
        radiusMeters: Int,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): List<DiscoveredPlace> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException("Clé API Google Places manquante dans les paramètres.")
        }

        val payload = JSONObject().apply {
            // Si toutes les catégories sont activées, ne pas restreindre includedTypes afin
            // de recevoir TOUS les points d'intérêt Google Maps autour du point GPS.
            if (!includeFoodAndStay || !includeLeisure) {
                val includedTypes = buildList {
                    add("museum"); add("art_gallery"); add("cultural_center"); add("aquarium")
                    add("historical_landmark"); add("tourist_attraction"); add("church")
                    add("hiking_area"); add("national_park"); add("park")
                    if (includeFoodAndStay) {
                        add("restaurant"); add("cafe"); add("hotel"); add("campground")
                    }
                    if (includeLeisure) {
                        add("amusement_park"); add("zoo"); add("marina")
                    }
                }
                put("includedTypes", JSONArray(includedTypes))
            }
            put("maxResultCount", 20)
            put("languageCode", com.geophotolooker.app.ui.util.LocaleHelper.currentApiLanguageCode())
            put("rankPreference", "DISTANCE")
            put(
                "locationRestriction",
                JSONObject().apply {
                    put(
                        "circle",
                        JSONObject().apply {
                            put(
                                "center",
                                JSONObject().apply {
                                    put("latitude", lat)
                                    put("longitude", lon)
                                }
                            )
                            put("radius", radiusMeters.coerceIn(50, 50000).toDouble())
                        }
                    )
                }
            )
        }

        val request = Request.Builder()
            .url(NEARBY_SEARCH_URL)
            .header("X-Goog-Api-Key", cleanKey)
            .header("X-Goog-FieldMask", FIELD_MASK)
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Google Places API HTTP ${response.code}: ${body.take(180)}")
            }
            parseGooglePlacesJson(
                json = body,
                originLat = lat,
                originLon = lon,
                includeFoodAndStay = includeFoodAndStay,
                includeLeisure = includeLeisure
            )
        }
    }

    internal fun parseGooglePlacesJson(
        json: String,
        originLat: Double,
        originLon: Double,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): List<DiscoveredPlace> {
        if (json.isBlank()) return emptyList()
        val root = JSONObject(json)
        val places = root.optJSONArray("places") ?: return emptyList()
        val results = mutableListOf<DiscoveredPlace>()

        for (i in 0 until places.length()) {
            val item = places.optJSONObject(i) ?: continue
            val placeId = item.optString("id").takeIf { it.isNotBlank() } ?: continue
            val displayName = item.optJSONObject("displayName")?.optString("text")?.trim()
                ?.takeIf { it.isNotBlank() } ?: continue
            val location = item.optJSONObject("location") ?: continue
            val pLat = location.optDouble("latitude", Double.NaN)
            val pLon = location.optDouble("longitude", Double.NaN)
            if (!GeoUtils.isValidCoordinate(pLat, pLon)) continue

            val primaryType = item.optString("primaryType").takeIf { it.isNotBlank() }
            val typesArr = item.optJSONArray("types")
            val types = buildList {
                if (typesArr != null) {
                    for (t in 0 until typesArr.length()) {
                        add(typesArr.optString(t))
                    }
                }
            }

            val classified = PlaceCategorizer.classifyGoogleTypes(
                types = types,
                primaryType = primaryType,
                includeFoodAndStay = includeFoodAndStay,
                includeLeisure = includeLeisure
            ) ?: continue

            val address = item.optString("formattedAddress").takeIf { it.isNotBlank() }
            val googleMapsUri = item.optString("googleMapsUri").takeIf { it.isNotBlank() }
            val distance = GeoUtils.distanceMeters(originLat, originLon, pLat, pLon).roundToInt()

            results += DiscoveredPlace(
                externalId = "gplaces:$placeId",
                name = displayName,
                category = classified.category,
                subType = classified.subTypeFr,
                latitude = pLat,
                longitude = pLon,
                distanceMeters = distance,
                addressOrLocality = address,
                googlePlaceId = placeId,
                googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl(
                    name = displayName,
                    latitude = pLat,
                    longitude = pLon,
                    locality = address,
                    googlePlaceId = placeId,
                    directGoogleMapsUri = googleMapsUri
                ),
                source = "GOOGLE"
            )
        }

        return results
    }
}
