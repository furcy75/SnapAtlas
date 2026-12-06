package com.geophotolooker.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.domain.model.PlaceCategory

@Entity(tableName = "day_records")
data class DayRecordEntity(
    @PrimaryKey
    val dateIso: String, // Format YYYY-MM-DD
    val status: DayStatus,
    val radiusMeters: Int,
    val photoCount: Int,
    val photosWithGpsCount: Int,
    val gpsClusterCount: Int,
    val matchedGpsClusterCount: Int = 0,
    val validatedPlacesCount: Int,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "gps_points",
    foreignKeys = [
        ForeignKey(
            entity = DayRecordEntity::class,
            parentColumns = ["dateIso"],
            childColumns = ["dateIso"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["dateIso"])]
)
data class GpsPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateIso: String,
    val latitude: Double,
    val longitude: Double,
    val photoCount: Int,
    val samplePhotoUri: String?,
    val earliestTimestampMillis: Long,
    val matchedPlacesCount: Int = 0,
    val hasSolution: Boolean = false,
    val localityLabel: String? = null
)

@Entity(
    tableName = "places",
    foreignKeys = [
        ForeignKey(
            entity = DayRecordEntity::class,
            parentColumns = ["dateIso"],
            childColumns = ["dateIso"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["dateIso"]),
        Index(value = ["dateIso", "externalId"], unique = true)
    ]
)
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateIso: String,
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
    val gpsPointIndex: Int = 0,
    val isSelectedForReport: Boolean = false,
    val isAddedToMaps: Boolean = false
)
