package com.geophotolooker.app.domain

import com.geophotolooker.app.domain.model.GpsCluster
import com.geophotolooker.app.domain.model.PhotoGpsSample
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_METERS = 6_371_000.0

    /** Distance en mètres entre deux points GPS (formule de Haversine). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun isValidCoordinate(lat: Double, lon: Double): Boolean {
        if (lat.isNaN() || lon.isNaN()) return false
        if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return false
        // Ignore Null Island (0, 0) often written by buggy camera apps
        if (kotlin.math.abs(lat) < 0.0001 && kotlin.math.abs(lon) < 0.0001) return false
        return true
    }

    /**
     * Regroupe les photos prises dans un même périmètre (clusterDistanceMeters) afin
     * d'éviter des appels réseau redondants pour des dizaines de clichés au même endroit.
     */
    fun clusterGpsSamples(
        samples: List<PhotoGpsSample>,
        clusterDistanceMeters: Int
    ): List<GpsCluster> {
        if (samples.isEmpty()) return emptyList()
        val sorted = samples.sortedBy { it.takenAtMillis }
        if (clusterDistanceMeters <= 0) {
            return sorted.map {
                GpsCluster(
                    latitude = it.latitude,
                    longitude = it.longitude,
                    photoCount = 1,
                    samplePhotoUri = it.uriString,
                    earliestTimestampMillis = it.takenAtMillis
                )
            }
        }

        data class MutableCluster(
            var sumLat: Double,
            var sumLon: Double,
            var count: Int,
            val sampleUri: String,
            var earliestMillis: Long
        ) {
            val centerLat: Double get() = sumLat / count
            val centerLon: Double get() = sumLon / count
        }

        val clusters = mutableListOf<MutableCluster>()
        for (sample in sorted) {
            val nearest = clusters.firstOrNull { cluster ->
                distanceMeters(
                    cluster.centerLat,
                    cluster.centerLon,
                    sample.latitude,
                    sample.longitude
                ) <= clusterDistanceMeters
            }
            if (nearest != null) {
                nearest.sumLat += sample.latitude
                nearest.sumLon += sample.longitude
                nearest.count += 1
                if (sample.takenAtMillis < nearest.earliestMillis) {
                    nearest.earliestMillis = sample.takenAtMillis
                }
            } else {
                clusters += MutableCluster(
                    sumLat = sample.latitude,
                    sumLon = sample.longitude,
                    count = 1,
                    sampleUri = sample.uriString,
                    earliestMillis = sample.takenAtMillis
                )
            }
        }

        return clusters.map {
            GpsCluster(
                latitude = it.centerLat,
                longitude = it.centerLon,
                photoCount = it.count,
                samplePhotoUri = it.sampleUri,
                earliestTimestampMillis = it.earliestMillis
            )
        }
    }

    fun formatDistanceFr(meters: Int): String {
        return if (meters >= 1000) {
            val km = (meters / 100.0).roundToInt() / 10.0
            "$km km"
        } else {
            "$meters m"
        }
    }
}
