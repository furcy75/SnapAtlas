package com.geophotolooker.app.data.local

import androidx.room.TypeConverter
import com.geophotolooker.app.domain.model.DayStatus
import com.geophotolooker.app.domain.model.PlaceCategory

class Converters {
    @TypeConverter
    fun fromDayStatus(status: DayStatus): String = status.name

    @TypeConverter
    fun toDayStatus(value: String): DayStatus =
        runCatching { DayStatus.valueOf(value) }.getOrDefault(DayStatus.UNPROCESSED)

    @TypeConverter
    fun fromPlaceCategory(category: PlaceCategory): String = category.name

    @TypeConverter
    fun toPlaceCategory(value: String): PlaceCategory =
        runCatching { PlaceCategory.valueOf(value) }.getOrDefault(PlaceCategory.LEISURE_OTHER)
}
