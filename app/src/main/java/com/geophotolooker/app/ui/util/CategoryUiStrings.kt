package com.geophotolooker.app.ui.util

import androidx.annotation.StringRes
import com.geophotolooker.app.R
import com.geophotolooker.app.domain.model.PlaceCategory
import com.geophotolooker.app.domain.model.SearchProviderMode

@StringRes
fun PlaceCategory.titleRes(): Int = when (this) {
    PlaceCategory.MUSEUM_CULTURE -> R.string.cat_museum
    PlaceCategory.HERITAGE_MONUMENT -> R.string.cat_heritage
    PlaceCategory.HIKING_NATURE -> R.string.cat_hiking
    PlaceCategory.CITY_VILLAGE -> R.string.cat_city
    PlaceCategory.FOOD_STAY -> R.string.cat_food
    PlaceCategory.LEISURE_OTHER -> R.string.cat_leisure
}

@StringRes
fun PlaceCategory.shortTitleRes(): Int = when (this) {
    PlaceCategory.MUSEUM_CULTURE -> R.string.cat_museum_short
    PlaceCategory.HERITAGE_MONUMENT -> R.string.cat_heritage_short
    PlaceCategory.HIKING_NATURE -> R.string.cat_hiking_short
    PlaceCategory.CITY_VILLAGE -> R.string.cat_city_short
    PlaceCategory.FOOD_STAY -> R.string.cat_food_short
    PlaceCategory.LEISURE_OTHER -> R.string.cat_leisure_short
}

@StringRes
fun SearchProviderMode.titleRes(): Int = when (this) {
    SearchProviderMode.OSM_ONLY -> R.string.provider_osm_title
    SearchProviderMode.GOOGLE_ONLY -> R.string.provider_google_title
    SearchProviderMode.HYBRID -> R.string.provider_hybrid_title
}

@StringRes
fun SearchProviderMode.descRes(): Int = when (this) {
    SearchProviderMode.OSM_ONLY -> R.string.provider_osm_desc
    SearchProviderMode.GOOGLE_ONLY -> R.string.provider_google_desc
    SearchProviderMode.HYBRID -> R.string.provider_hybrid_desc
}
