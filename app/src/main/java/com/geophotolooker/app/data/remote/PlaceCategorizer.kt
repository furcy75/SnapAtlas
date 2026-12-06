package com.geophotolooker.app.data.remote

import com.geophotolooker.app.domain.model.PlaceCategory

data class ClassifiedPlaceType(
    val category: PlaceCategory,
    val subTypeFr: String
)

object PlaceCategorizer {

    // Éléments purement utilitaires sans intérêt touristique/géographique
    private val IGNORED_OSM_AMENITIES = setOf(
        "parking", "parking_space", "parking_entrance", "bicycle_parking",
        "motorcycle_parking", "toilets", "waste_basket", "waste_disposal",
        "recycling", "bench", "atm", "post_box", "vending_machine",
        "charging_station", "fuel", "car_wash", "car_rental", "taxi",
        "drinking_water", "shelter", "telephone", "parcel_locker",
        "grit_bin", "letter_box", "loading_dock"
    )

    private val IGNORED_OSM_MAN_MADE = setOf(
        "surveillance", "street_cabinet", "manhole", "utility_pole",
        "mast", "antenna", "pipeline", "silo", "storage_tank", "flagpole"
    )

    fun classifyOsmTags(
        tags: Map<String, String>,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): ClassifiedPlaceType? {
        val tourism = tags["tourism"]?.lowercase()
        val historic = tags["historic"]?.lowercase()
        val natural = tags["natural"]?.lowercase()
        val route = tags["route"]?.lowercase()
        val leisure = tags["leisure"]?.lowercase()
        val amenity = tags["amenity"]?.lowercase()
        val place = tags["place"]?.lowercase()
        val manMade = tags["man_made"]?.lowercase()
        val sport = tags["sport"]?.lowercase()
        val shop = tags["shop"]?.lowercase()
        val railway = tags["railway"]?.lowercase()

        // 1. Musées & Culture
        when (tourism) {
            "museum" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Musée")
            "gallery" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Galerie d'art")
            "aquarium" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Aquarium")
        }
        when (amenity) {
            "arts_centre" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Centre culturel")
            "theatre" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Théâtre")
            "cinema" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Cinéma")
            "planetarium" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Planétarium")
            "library" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Bibliothèque")
            "music_venue", "concert_hall" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Salle de spectacle")
            "university" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Université")
        }

        // 2. Patrimoine & Monuments
        if (!historic.isNullOrBlank() && historic != "no") {
            val subType = when (historic) {
                "castle" -> "Château"
                "fort" -> "Fort / Citadelle"
                "monument" -> "Monument"
                "memorial" -> "Mémorial"
                "ruins" -> "Ruines historiques"
                "archaeological_site" -> "Site archéologique"
                "manor" -> "Manoir"
                "city_gate" -> "Porte historique"
                "tower" -> "Tour historique"
                "church", "chapel", "monastery", "abbey" -> "Édifice religieux historique"
                "battlefield" -> "Champ de bataille"
                "lighthouse" -> "Phare"
                "wayside_cross", "wayside_shrine" -> "Calvaire / Oratoire"
                else -> "Site historique (${formatTagLabel(historic)})"
            }
            return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, subType)
        }
        when (tourism) {
            "attraction" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Attraction touristique")
            "viewpoint" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Point de vue / Belvédère")
            "artwork" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Œuvre d'art")
        }
        when (manMade) {
            "lighthouse" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Phare")
            "tower" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Tour")
            "windmill" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Moulin à vent")
            "watermill" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Moulin à eau")
            "bridge" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Pont")
            "observatory" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Observatoire")
            "pier" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Jetée / Embarcadère")
            "cross", "obelisk" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Monument / Croix")
        }
        if (amenity == "place_of_worship") {
            val building = tags["building"]?.lowercase()
            val sub = when (building) {
                "cathedral" -> "Cathédrale"
                "basilica" -> "Basilique"
                "chapel" -> "Chapelle"
                "church" -> "Église"
                "mosque" -> "Mosquée"
                "synagogue" -> "Synagogue"
                "temple" -> "Temple"
                else -> "Lieu de culte / Édifice"
            }
            return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, sub)
        }
        if (amenity == "townhall") {
            return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Mairie / Hôtel de ville")
        }
        if (amenity == "fountain") {
            return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Fontaine")
        }

        // 3. Randonnée & Nature
        if (route in setOf("hiking", "foot", "mtb", "bicycle")) {
            val sub = when (route) {
                "hiking", "foot" -> "Sentier de randonnée"
                "mtb" -> "Itinéraire VTT"
                else -> "Itinéraire vélo"
            }
            return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, sub)
        }
        if (tourism in setOf("alpine_hut", "wilderness_hut", "picnic_site")) {
            val sub = if (tourism == "picnic_site") "Aire de pique-nique" else "Refuge de montagne"
            return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, sub)
        }
        if (!natural.isNullOrBlank() && natural != "tree_row") {
            val sub = when (natural) {
                "peak" -> "Sommet"
                "saddle" -> "Col de montagne"
                "waterfall" -> "Cascade"
                "cave_entrance" -> "Grotte"
                "beach" -> "Plage"
                "glacier" -> "Glacier"
                "volcano" -> "Volcan"
                "spring" -> "Source naturelle"
                "cliff", "arch", "rock" -> "Formation rocheuse"
                "water" -> "Lac / Plan d'eau"
                "wood" -> "Forêt"
                "bay", "cape", "peninsula" -> "Site côtier"
                else -> "Site naturel (${formatTagLabel(natural)})"
            }
            return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, sub)
        }
        when (leisure) {
            "nature_reserve" -> return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Réserve naturelle")
            "park" -> return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Parc")
            "garden" -> return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Jardin")
        }

        // 4. Villes & Villages
        when (place) {
            "city" -> return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Ville")
            "town" -> return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Commune / Bourg")
            "village" -> return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Village")
            "hamlet" -> return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Hameau")
            "suburb", "quarter", "neighbourhood" -> return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Quartier")
            "island", "islet" -> return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Île")
            "square" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Place")
        }

        // 5. Restauration & Hébergement
        if (amenity in setOf("restaurant", "cafe", "bar", "pub", "bakery", "fast_food", "ice_cream", "biergarten", "food_court") ||
            tourism in setOf("hotel", "motel", "guest_house", "hostel", "camp_site", "caravan_site", "chalet", "apartment")
        ) {
            if (!includeFoodAndStay) return null
            val sub = when (amenity ?: tourism) {
                "restaurant" -> "Restaurant"
                "cafe" -> "Café"
                "bar", "pub", "biergarten" -> "Bar / Pub"
                "bakery" -> "Boulangerie"
                "fast_food" -> "Restauration rapide"
                "ice_cream" -> "Glacier"
                "hotel", "motel" -> "Hôtel"
                "guest_house" -> "Maison d'hôtes"
                "hostel" -> "Auberge"
                "camp_site", "caravan_site" -> "Camping"
                "chalet", "apartment" -> "Chalet / Gîte"
                else -> "Restauration / Hébergement"
            }
            return ClassifiedPlaceType(PlaceCategory.FOOD_STAY, sub)
        }

        // 6. Loisirs & Tous les autres POI nommés
        if (!includeLeisure) return null

        when (tourism) {
            "theme_park" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Parc d'attractions")
            "zoo" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Zoo")
            "information" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Office de tourisme / Info")
            else -> if (!tourism.isNullOrBlank()) {
                return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Tourisme (${formatTagLabel(tourism)})")
            }
        }
        when (leisure) {
            "marina" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Port / Marina")
            "water_park" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Parc aquatique")
            "stadium" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Stade")
            "sports_centre" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Centre sportif")
            "swimming_pool" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Piscine")
            "golf_course" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Golf")
            "playground" -> return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Aire de jeux")
            else -> if (!leisure.isNullOrBlank()) {
                return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Loisirs (${formatTagLabel(leisure)})")
            }
        }
        if (railway == "station" || railway == "halt") {
            return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Gare")
        }
        if (!sport.isNullOrBlank()) {
            return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Sport (${formatTagLabel(sport)})")
        }
        if (!amenity.isNullOrBlank() && amenity !in IGNORED_OSM_AMENITIES) {
            val sub = when (amenity) {
                "marketplace" -> "Marché"
                "ferry_terminal" -> "Terminal ferry"
                "bus_station" -> "Gare routière"
                "community_centre" -> "Salle polyvalente / Centre"
                "casino" -> "Casino"
                "nightclub" -> "Club"
                "spa" -> "Spa / Thermes"
                else -> formatTagLabel(amenity)
            }
            return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, sub)
        }
        if (!manMade.isNullOrBlank() && manMade !in IGNORED_OSM_MAN_MADE) {
            return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, formatTagLabel(manMade))
        }
        if (!shop.isNullOrBlank()) {
            val sub = when (shop) {
                "bakery" -> "Boulangerie"
                "books" -> "Librairie"
                "gift", "souvenir" -> "Boutique souvenirs"
                "wine", "beverages" -> "Caviste / Vins"
                "cheese", "deli", "farm" -> "Produits locaux / Terroir"
                "supermarket", "convenience" -> "Supermarché / Épicerie"
                else -> "Commerce (${formatTagLabel(shop)})"
            }
            return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, sub)
        }

        return null
    }

    fun classifyGoogleTypes(
        types: List<String>,
        primaryType: String?,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): ClassifiedPlaceType? {
        val allTypes = buildList {
            if (!primaryType.isNullOrBlank()) add(primaryType.lowercase())
            types.forEach { add(it.lowercase()) }
        }

        for (t in allTypes) {
            when (t) {
                "museum" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Musée")
                "art_gallery" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Galerie d'art")
                "cultural_center", "performing_arts_theater" ->
                    return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Culture / Théâtre")
                "aquarium" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Aquarium")
                "library" -> return ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Bibliothèque")

                "historical_landmark", "monument", "cultural_landmark" ->
                    return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Monument / Patrimoine")
                "castle" -> return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Château")
                "tourist_attraction" ->
                    return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Attraction touristique")
                "church", "cathedral", "mosque", "synagogue", "hindu_temple", "place_of_worship" ->
                    return ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Édifice / Lieu de culte")

                "hiking_area" -> return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Zone de randonnée")
                "national_park", "state_park" ->
                    return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Parc naturel")
                "park", "botanical_garden", "garden" ->
                    return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Parc / Jardin")
                "beach" -> return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Plage")
                "natural_feature" -> return ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Site naturel")

                "locality", "sublocality", "administrative_area_level_3", "postal_town" ->
                    return ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, "Ville / Commune")

                "restaurant", "cafe", "bakery", "bar" ->
                    return if (includeFoodAndStay) {
                        ClassifiedPlaceType(PlaceCategory.FOOD_STAY, "Restauration")
                    } else null
                "hotel", "lodging", "campground", "bed_and_breakfast" ->
                    return if (includeFoodAndStay) {
                        ClassifiedPlaceType(PlaceCategory.FOOD_STAY, "Hébergement")
                    } else null

                "amusement_park", "zoo", "marina", "water_park", "ski_resort" ->
                    if (includeLeisure) {
                        return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, "Loisirs")
                    }
            }
        }

        // Afficher aussi les autres points d'intérêt Google Places si includeLeisure est activé
        if (includeLeisure && allTypes.isNotEmpty()) {
            val label = primaryType?.let { formatTagLabel(it) } ?: "Point d'intérêt"
            return ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, label)
        }
        return null
    }

    /**
     * Classifie un lieu issu de Wikipédia FR Geosearch grâce à son titre et sa description.
     */
    fun classifyWikipediaEntry(
        title: String,
        description: String?,
        includeLeisure: Boolean
    ): ClassifiedPlaceType? {
        val text = "${title.lowercase()} ${description.orEmpty().lowercase()}"

        // Ignore les articles non-lieux (ex: œuvres d'art isolées, tableaux, événements)
        val ignoredKeywords = listOf(
            "tableau de ", "peinture de ", "sculpture de ", "statue de ",
            "bataille de ", "accident ", "attentat ", "incendie ", "film ", "roman "
        )
        if (ignoredKeywords.any { text.contains(it) }) return null

        val cleanDesc = description?.replaceFirstChar { it.uppercase() }?.take(48)

        return when {
            listOf("musée", "museum", "galerie d'art", "écomusée", "mémorial-musée", "aquarium", "planétarium")
                .any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, cleanDesc ?: "Musée / Culture")

            listOf("théâtre", "opéra", "bibliothèque", "médiathèque", "centre culturel", "conservatoire")
                .any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, cleanDesc ?: "Culture")

            listOf(
                "château", "citadelle", "forteresse", "fort ", "donjon", "manoir", "palais",
                "abbaye", "cathédrale", "basilique", "église", "chapelle", "monastère", "prieuré",
                "monument", "mémorial", "ruines", "site archéologique", "dolmen", "menhir",
                "phare", "beffroi", "rempart", "porte de ville", "viaduc", "aqueduc", "pont ",
                "belvédère", "tour ", "hôtel de ville", "place "
            ).any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, cleanDesc ?: "Patrimoine")

            listOf(
                "randonnée", "sentier", "refuge", "sommet", "mont ", "pic ", "puy ", "col de ", "col du ",
                "montagne", "massif", "cascade", "chute d'eau", "gorge", "canyon", "falaise", "grotte",
                "gouffre", "glacier", "volcan", "plage", "calanque", "cap ", "pointe ", "lac ", "étang",
                "réserve naturelle", "parc naturel", "parc national", "forêt", "bois de ", "jardin", "parc "
            ).any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, cleanDesc ?: "Nature / Randonnée")

            listOf("commune française", "commune de", "commune du", "commune d'", "village", "hameau", "ville de", "quartier")
                .any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.CITY_VILLAGE, cleanDesc ?: "Ville / Village")

            includeLeisure ->
                ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, cleanDesc ?: "Point d'intérêt (Wikipédia)")

            else -> null
        }
    }

    private fun formatTagLabel(raw: String): String =
        raw.replace('_', ' ').replaceFirstChar { it.uppercase() }

    /**
     * Classifie une feature issue de Photon (Komoot), en combinant les tags OSM standards
     * et la détection de paysages/monuments inspirée de l'ancien script Curateur Photo.
     */
    fun classifyPhotonFeature(
        name: String,
        osmKey: String?,
        osmValue: String?,
        includeFoodAndStay: Boolean,
        includeLeisure: Boolean
    ): ClassifiedPlaceType? {
        val key = osmKey?.lowercase().orEmpty()
        val value = osmValue?.lowercase().orEmpty()

        // 1. Tenter d'abord la classification OSM standard (très précise)
        if (key.isNotBlank() && value.isNotBlank()) {
            val standard = classifyOsmTags(
                tags = mapOf(key to value, "name" to name),
                includeFoodAndStay = includeFoodAndStay,
                includeLeisure = includeLeisure
            )
            if (standard != null) return standard
        }

        // 2. Compléter par mots-clés multilingues (désert, dunes, cascade, musée, monastère…)
        val text = "${name.lowercase()} $key $value"
        return when {
            listOf("desert", "désert", "dune", "tatacoa").any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Désert / Dunes")
            listOf("national_park", "nature_reserve", "parc naturel", "parque nacional").any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Parc naturel")
            listOf("waterfall", "cascade", "cascada", "chute d'eau").any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Cascade")
            listOf("volcano", "volcan", "volcán", "glacier").any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HIKING_NATURE, "Relief / Volcan")
            listOf("musée", "museum", "museo").any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.MUSEUM_CULTURE, "Musée")
            listOf("monasterio", "monastère", "abbaye", "château", "castillo", "citadelle").any { text.contains(it) } ->
                ClassifiedPlaceType(PlaceCategory.HERITAGE_MONUMENT, "Monument / Patrimoine")
            includeLeisure && key !in setOf("highway", "boundary", "landuse", "railway") &&
                value !in IGNORED_OSM_AMENITIES -> {
                val label = when {
                    value.isNotBlank() && value != "yes" && value != "house" && value != "roof" ->
                        formatTagLabel(value)
                    key.isNotBlank() && key != "building" ->
                        formatTagLabel(key)
                    else -> null
                }
                label?.let { ClassifiedPlaceType(PlaceCategory.LEISURE_OTHER, it) }
            }
            else -> null
        }
    }
}
