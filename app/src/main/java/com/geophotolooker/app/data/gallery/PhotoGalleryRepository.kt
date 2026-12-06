package com.geophotolooker.app.data.gallery

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.model.GalleryDayScanResult
import com.geophotolooker.app.domain.model.PhotoGpsSample
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class PhotoGalleryRepository(private val context: Context) {

    /**
     * Scan rapide de toute la galerie (sans ouvrir les fichiers EXIF) pour obtenir
     * toutes les journées contenant au moins une photo, de la plus récente à la plus ancienne.
     */
    suspend fun getAllDatesWithPhotos(): List<LocalDate> = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val projection = arrayOf(
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        val dates = LinkedHashSet<LocalDate>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_TAKEN} DESC, ${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                while (cursor.moveToNext()) {
                    val dateTaken = if (!cursor.isNull(takenCol)) cursor.getLong(takenCol) else 0L
                    val effectiveMillis = if (dateTaken > 0L) {
                        dateTaken
                    } else {
                        cursor.getLong(modifiedCol) * 1000L
                    }
                    if (effectiveMillis > 0L) {
                        val localDate = Instant.ofEpochMilli(effectiveMillis)
                            .atZone(zone)
                            .toLocalDate()
                        dates += localDate
                    }
                }
            }
        }
        dates.sortedDescending()
    }

    /**
     * Retourne pour un mois donné le nombre de photos présentes dans la galerie par jour.
     * Permet d'afficher un repère visuel sur les jours du calendrier contenant des photos.
     */
    suspend fun getPhotoCountsForMonth(yearMonth: YearMonth): Map<LocalDate, Int> =
        withContext(Dispatchers.IO) {
            val zone = ZoneId.systemDefault()
            val startMillis = yearMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val endMillis = yearMonth.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            val startSec = startMillis / 1000L
            val endSec = endMillis / 1000L

            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DATE_TAKEN,
                MediaStore.Images.Media.DATE_MODIFIED
            )
            val selection =
                "(${MediaStore.Images.Media.DATE_TAKEN} >= ? AND ${MediaStore.Images.Media.DATE_TAKEN} <= ?) " +
                    "OR ((${MediaStore.Images.Media.DATE_TAKEN} IS NULL OR ${MediaStore.Images.Media.DATE_TAKEN} = 0) " +
                    "AND ${MediaStore.Images.Media.DATE_MODIFIED} >= ? AND ${MediaStore.Images.Media.DATE_MODIFIED} <= ?)"
            val selectionArgs = arrayOf(
                startMillis.toString(),
                endMillis.toString(),
                startSec.toString(),
                endSec.toString()
            )

            val counts = mutableMapOf<LocalDate, Int>()
            runCatching {
                context.contentResolver.query(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    null
                )?.use { cursor ->
                    val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
                    val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                    while (cursor.moveToNext()) {
                        val dateTaken = if (!cursor.isNull(takenCol)) cursor.getLong(takenCol) else 0L
                        val effectiveMillis = if (dateTaken > 0L) {
                            dateTaken
                        } else {
                            cursor.getLong(modifiedCol) * 1000L
                        }
                        if (effectiveMillis in startMillis..endMillis) {
                            val localDate = Instant.ofEpochMilli(effectiveMillis)
                                .atZone(zone)
                                .toLocalDate()
                            counts[localDate] = (counts[localDate] ?: 0) + 1
                        }
                    }
                }
            }
            counts
        }

    /**
     * Scanne toutes les photos prises à une date précise et extrait leurs coordonnées GPS EXIF.
     */
    suspend fun scanPhotosForDate(
        date: LocalDate,
        clusterDistanceMeters: Int,
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> }
    ): GalleryDayScanResult = withContext(Dispatchers.IO) {
        val zone = ZoneId.systemDefault()
        val startMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        val startSec = startMillis / 1000L
        val endSec = endMillis / 1000L

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_MODIFIED
        )
        val selection =
            "(${MediaStore.Images.Media.DATE_TAKEN} >= ? AND ${MediaStore.Images.Media.DATE_TAKEN} <= ?) " +
                "OR ((${MediaStore.Images.Media.DATE_TAKEN} IS NULL OR ${MediaStore.Images.Media.DATE_TAKEN} = 0) " +
                "AND ${MediaStore.Images.Media.DATE_MODIFIED} >= ? AND ${MediaStore.Images.Media.DATE_MODIFIED} <= ?)"
        val selectionArgs = arrayOf(
            startMillis.toString(),
            endMillis.toString(),
            startSec.toString(),
            endSec.toString()
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_TAKEN} ASC, ${MediaStore.Images.Media.DATE_MODIFIED} ASC"

        val candidates = mutableListOf<Pair<Uri, Long>>()
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val takenCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val modifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val dateTaken = if (!cursor.isNull(takenCol)) cursor.getLong(takenCol) else 0L
                val effectiveMillis = if (dateTaken > 0L) dateTaken else cursor.getLong(modifiedCol) * 1000L
                if (effectiveMillis in startMillis..endMillis) {
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    candidates += uri to effectiveMillis
                }
            }
        }

        val samples = mutableListOf<PhotoGpsSample>()
        candidates.forEachIndexed { index, (uri, takenMillis) ->
            onProgress(index + 1, candidates.size)
            val latLon = readExifLatLong(uri)
            if (latLon != null && GeoUtils.isValidCoordinate(latLon.first, latLon.second)) {
                samples += PhotoGpsSample(
                    uriString = uri.toString(),
                    latitude = latLon.first,
                    longitude = latLon.second,
                    takenAtMillis = takenMillis
                )
            }
        }

        val clusters = GeoUtils.clusterGpsSamples(samples, clusterDistanceMeters)
        GalleryDayScanResult(
            totalPhotosFound = candidates.size,
            photosWithGps = samples.size,
            clusters = clusters
        )
    }

    private fun readExifLatLong(uri: Uri): Pair<Double, Double>? {
        val targetUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
        } else {
            uri
        }

        val primary = extractFromUri(targetUri)
        if (primary != null) return primary
        return if (targetUri != uri) extractFromUri(uri) else null
    }

    private fun extractFromUri(uri: Uri): Pair<Double, Double>? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val latLong = exif.latLong
                if (latLong != null && latLong.size == 2) {
                    latLong[0] to latLong[1]
                } else {
                    null
                }
            }
        }.getOrNull()
    }
}
