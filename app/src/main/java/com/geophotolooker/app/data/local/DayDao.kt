package com.geophotolooker.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.domain.model.PlaceCategory
import kotlinx.coroutines.flow.Flow

@Dao
interface DayDao {

    @Query("SELECT * FROM day_records ORDER BY dateIso DESC")
    fun observeAllDayRecords(): Flow<List<DayRecordEntity>>

    @Query("SELECT dateIso FROM day_records")
    suspend fun getAllTrackedDateIsos(): List<String>

    @Query("SELECT * FROM day_records WHERE status = :status ORDER BY dateIso DESC")
    fun observeDayRecordsByStatus(status: DayStatus): Flow<List<DayRecordEntity>>

    @Query("SELECT * FROM day_records WHERE dateIso = :dateIso LIMIT 1")
    fun observeDayRecord(dateIso: String): Flow<DayRecordEntity?>

    @Query("SELECT * FROM day_records WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getDayRecord(dateIso: String): DayRecordEntity?

    @Query("SELECT * FROM gps_points WHERE dateIso = :dateIso ORDER BY earliestTimestampMillis ASC")
    fun observeGpsPoints(dateIso: String): Flow<List<GpsPointEntity>>

    @Query("SELECT * FROM places WHERE dateIso = :dateIso ORDER BY category ASC, distanceMeters ASC, name ASC")
    fun observePlaces(dateIso: String): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE dateIso = :dateIso AND isSelectedForReport = 1 ORDER BY category ASC, distanceMeters ASC, name ASC")
    suspend fun getSelectedPlaces(dateIso: String): List<PlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDayRecord(record: DayRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGpsPoints(points: List<GpsPointEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaces(places: List<PlaceEntity>)

    @Query("DELETE FROM gps_points WHERE dateIso = :dateIso")
    suspend fun deleteGpsPointsForDay(dateIso: String)

    @Query("DELETE FROM places WHERE dateIso = :dateIso")
    suspend fun deletePlacesForDay(dateIso: String)

    @Query("DELETE FROM day_records WHERE dateIso = :dateIso")
    suspend fun deleteDayRecord(dateIso: String)

    @Query("UPDATE places SET isSelectedForReport = :selected WHERE id = :placeId")
    suspend fun updatePlaceSelection(placeId: Long, selected: Boolean)

    @Query("UPDATE places SET isAddedToMaps = :added WHERE id = :placeId")
    suspend fun updatePlaceAddedToMaps(placeId: Long, added: Boolean)

    @Query("UPDATE places SET isSelectedForReport = :selected WHERE dateIso = :dateIso AND category = :category")
    suspend fun updateCategorySelection(dateIso: String, category: PlaceCategory, selected: Boolean)

    @Query("UPDATE places SET isSelectedForReport = :selected WHERE dateIso = :dateIso")
    suspend fun updateAllPlacesSelection(dateIso: String, selected: Boolean)

    @Query("UPDATE day_records SET status = :status, validatedPlacesCount = :validatedCount, updatedAtMillis = :updatedAtMillis WHERE dateIso = :dateIso")
    suspend fun markDayStatus(
        dateIso: String,
        status: DayStatus,
        validatedCount: Int,
        updatedAtMillis: Long
    )

    /**
     * Sauvegarde une journée analysée en statut IN_PROGRESS (non validée).
     * Les points GPS et lieux sont conservés en base afin de pouvoir y revenir plus tard.
     */
    @Transaction
    suspend fun saveInProgressAnalysis(
        record: DayRecordEntity,
        gpsPoints: List<GpsPointEntity>,
        places: List<PlaceEntity>
    ) {
        upsertDayRecord(record.copy(status = DayStatus.IN_PROGRESS))
        deletePlacesForDay(record.dateIso)
        deleteGpsPointsForDay(record.dateIso)
        if (gpsPoints.isNotEmpty()) {
            insertGpsPoints(gpsPoints)
        }
        if (places.isNotEmpty()) {
            insertPlaces(places)
        }
    }

    /**
     * Valide la journée comme TRAITÉE :
     * - Supprime tous les points GPS et tous les lieux stockés en base pour cette journée.
     * - Conserve uniquement l'entrée DayRecordEntity(status = PROCESSED) pour le suivi calendrier.
     */
    @Transaction
    suspend fun validateAndPurgeDay(
        dateIso: String,
        validatedPlacesCount: Int,
        nowMillis: Long
    ) {
        deletePlacesForDay(dateIso)
        deleteGpsPointsForDay(dateIso)
        val existing = getDayRecord(dateIso)
        if (existing != null) {
            markDayStatus(
                dateIso = dateIso,
                status = DayStatus.PROCESSED,
                validatedCount = validatedPlacesCount,
                updatedAtMillis = nowMillis
            )
        } else {
            upsertDayRecord(
                DayRecordEntity(
                    dateIso = dateIso,
                    status = DayStatus.PROCESSED,
                    radiusMeters = 0,
                    photoCount = 0,
                    photosWithGpsCount = 0,
                    gpsClusterCount = 0,
                    validatedPlacesCount = validatedPlacesCount,
                    updatedAtMillis = nowMillis
                )
            )
        }
    }
}
