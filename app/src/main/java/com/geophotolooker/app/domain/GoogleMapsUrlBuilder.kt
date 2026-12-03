package com.geophotolooker.app.domain

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object GoogleMapsUrlBuilder {

    /**
     * Génère un lien Google Maps universel ouvrant directement la fiche du lieu dans
     * l'application Google Maps (ou le navigateur), prêt pour le bouton "Enregistrer".
     */
    fun buildPlaceUrl(
        name: String,
        latitude: Double,
        longitude: Double,
        locality: String? = null,
        googlePlaceId: String? = null,
        directGoogleMapsUri: String? = null
    ): String {
        if (!directGoogleMapsUri.isNullOrBlank()) {
            return directGoogleMapsUri
        }
        val cleanName = name.trim()
        val encodedName = encode(cleanName)
        if (!googlePlaceId.isNullOrBlank()) {
            val encodedId = encode(googlePlaceId.trim())
            return "https://www.google.com/maps/search/?api=1&query=$encodedName&query_place_id=$encodedId"
        }

        val cleanLocality = locality?.trim().orEmpty()
        val query = when {
            cleanName.isNotBlank() && cleanLocality.isNotBlank() &&
                !cleanName.contains(cleanLocality, ignoreCase = true) ->
                "$cleanName, $cleanLocality"
            cleanName.isNotBlank() ->
                "$cleanName ${formatCoords(latitude, longitude)}"
            else ->
                formatCoords(latitude, longitude)
        }
        return "https://www.google.com/maps/search/?api=1&query=${encode(query)}"
    }

    /** Lien direct sur les coordonnées GPS exactes (pin géographique). */
    fun buildExactCoordinatesUrl(latitude: Double, longitude: Double): String {
        return "https://www.google.com/maps/search/?api=1&query=${formatCoords(latitude, longitude)}"
    }

    /** URI geo: pour ouvrir directement les coordonnées exactes dans une app de cartographie. */
    fun buildGeoUri(latitude: Double, longitude: Double, label: String): String {
        val coords = formatCoords(latitude, longitude)
        return "geo:$coords?q=$coords(${encode(label.trim())})"
    }

    private fun formatCoords(lat: Double, lon: Double): String =
        String.format(Locale.US, "%.6f,%.6f", lat, lon)

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name())
}
