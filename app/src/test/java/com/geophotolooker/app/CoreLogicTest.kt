package com.geophotolooker.app

import com.geophotolooker.app.data.local.PlaceEntity
import com.geophotolooker.app.data.remote.GooglePlacesClient
import com.geophotolooker.app.data.remote.OsmPlacesClient
import com.geophotolooker.app.data.remote.PhotonPlacesClient
import com.geophotolooker.app.data.remote.PlaceCategorizer
import com.geophotolooker.app.data.remote.WikipediaPlacesClient
import com.geophotolooker.app.data.repository.DayAnalysisRepository
import com.geophotolooker.app.domain.DayReportGenerator
import com.geophotolooker.app.domain.GeoUtils
import com.geophotolooker.app.domain.GoogleMapsUrlBuilder
import com.geophotolooker.app.domain.model.DiscoveredPlace
import com.geophotolooker.app.domain.model.PhotoGpsSample
import com.geophotolooker.app.domain.model.PlaceCategory
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CoreLogicTest {

    @Test
    fun haversineDistanceAndValidationWork() {
        // Louvre to Notre-Dame ~ 1.4 km
        val d = GeoUtils.distanceMeters(48.8606, 2.3376, 48.8530, 2.3499)
        assertTrue("Expected ~1200-1400m, got $d", d in 1150.0..1450.0)
        assertFalse(GeoUtils.isValidCoordinate(0.0, 0.0))
        assertTrue(GeoUtils.isValidCoordinate(48.8606, 2.3376))
    }

    @Test
    fun gpsClusteringMergesNearbyPhotos() {
        val samples = listOf(
            PhotoGpsSample("uri://1", 48.86060, 2.33760, 1000L),
            PhotoGpsSample("uri://2", 48.86065, 2.33765, 2000L), // ~6m away
            PhotoGpsSample("uri://3", 48.85300, 2.34990, 3000L)  // >1km away
        )
        val clusters = GeoUtils.clusterGpsSamples(samples, clusterDistanceMeters = 35)
        assertEquals(2, clusters.size)
        assertEquals(2, clusters[0].photoCount)
        assertEquals(1, clusters[1].photoCount)
    }

    @Test
    fun osmTagCategorizerRespectsCategoriesAndToggles() {
        val museum = PlaceCategorizer.classifyOsmTags(
            mapOf("tourism" to "museum", "name" to "Musée d'Orsay"),
            includeFoodAndStay = false,
            includeLeisure = true
        )
        assertEquals(PlaceCategory.MUSEUM_CULTURE, museum?.category)

        val hiking = PlaceCategorizer.classifyOsmTags(
            mapOf("route" to "hiking", "name" to "GR 20"),
            includeFoodAndStay = false,
            includeLeisure = true
        )
        assertEquals(PlaceCategory.HIKING_NATURE, hiking?.category)

        val restaurantExcluded = PlaceCategorizer.classifyOsmTags(
            mapOf("amenity" to "restaurant", "name" to "Bistrot"),
            includeFoodAndStay = false,
            includeLeisure = true
        )
        assertNull(restaurantExcluded)

        val restaurantIncluded = PlaceCategorizer.classifyOsmTags(
            mapOf("amenity" to "restaurant", "name" to "Bistrot"),
            includeFoodAndStay = true,
            includeLeisure = true
        )
        assertEquals(PlaceCategory.FOOD_STAY, restaurantIncluded?.category)

        // Les éléments purement utilitaires restent exclus, mais les autres POI nommés sont affichés
        val parkingIgnored = PlaceCategorizer.classifyOsmTags(
            mapOf("amenity" to "parking", "name" to "Parking Nord"),
            includeFoodAndStay = true,
            includeLeisure = true
        )
        assertNull(parkingIgnored)

        val marketIncluded = PlaceCategorizer.classifyOsmTags(
            mapOf("amenity" to "marketplace", "name" to "Marché Central"),
            includeFoodAndStay = true,
            includeLeisure = true
        )
        assertEquals(PlaceCategory.LEISURE_OTHER, marketIncluded?.category)
    }

    @Test
    fun overpassAndNominatimParsingExtractPlacesWithGoogleMapsLinks() {
        val client = OsmPlacesClient(OkHttpClient())
        val overpassJson = """
            {
              "elements": [
                {
                  "type": "way",
                  "id": 42,
                  "center": { "lat": 48.8606, "lon": 2.3376 },
                  "tags": { "name": "Musée du Louvre", "tourism": "museum" }
                },
                {
                  "type": "node",
                  "id": 99,
                  "lat": 48.8610,
                  "lon": 2.3380,
                  "tags": { "name": "Arc de Triomphe du Carrousel", "historic": "monument" }
                }
              ]
            }
        """.trimIndent()

        val places = client.parseOverpassJson(
            json = overpassJson,
            originLat = 48.8606,
            originLon = 2.3376,
            maxRadiusMeters = 500,
            localityHint = "Paris",
            includeFoodAndStay = false,
            includeLeisure = true
        )
        assertEquals(2, places.size)
        assertEquals(PlaceCategory.MUSEUM_CULTURE, places[0].category)
        assertTrue(places[0].googleMapsUrl.startsWith("https://www.google.com/maps/search/?api=1&query="))
        assertEquals(PlaceCategory.HERITAGE_MONUMENT, places[1].category)

        val nominatimJson = """
            {
              "osm_type": "relation",
              "osm_id": 7444,
              "lat": "48.8588897",
              "lon": "2.3200410",
              "address": { "city": "Paris", "state": "Île-de-France", "country": "France" }
            }
        """.trimIndent()
        val locality = client.parseNominatimReverseJson(nominatimJson, 48.8606, 2.3376)
        assertEquals("Paris", locality.localityName)
        assertNotNull(locality.place)
        assertEquals(PlaceCategory.CITY_VILLAGE, locality.place?.category)
    }

    @Test
    fun googlePlacesParsingUsesPlaceIdAndDirectUri() {
        val client = GooglePlacesClient(OkHttpClient())
        val json = """
            {
              "places": [
                {
                  "id": "ChIJD3uTd9hx5kcR1IQvGfr8dbk",
                  "displayName": { "text": "Musée du Louvre" },
                  "primaryType": "museum",
                  "types": ["museum", "tourist_attraction"],
                  "location": { "latitude": 48.8606, "longitude": 2.3376 },
                  "formattedAddress": "75001 Paris, France",
                  "googleMapsUri": "https://maps.google.com/?cid=12345"
                }
              ]
            }
        """.trimIndent()

        val places = client.parseGooglePlacesJson(
            json = json,
            originLat = 48.8606,
            originLon = 2.3376,
            includeFoodAndStay = false,
            includeLeisure = true
        )
        assertEquals(1, places.size)
        assertEquals("ChIJD3uTd9hx5kcR1IQvGfr8dbk", places[0].googlePlaceId)
        assertEquals("https://maps.google.com/?cid=12345", places[0].googleMapsUrl)
        assertEquals(PlaceCategory.MUSEUM_CULTURE, places[0].category)
    }

    @Test
    fun deduplicationPrefersGooglePlaceIdAndShortestDistance() {
        val osmLouvre = DiscoveredPlace(
            externalId = "osm:way/42",
            name = "Musée du Louvre",
            category = PlaceCategory.MUSEUM_CULTURE,
            subType = "Musée",
            latitude = 48.8606,
            longitude = 2.3376,
            distanceMeters = 20,
            addressOrLocality = "Paris",
            googlePlaceId = null,
            googleMapsUrl = GoogleMapsUrlBuilder.buildPlaceUrl("Musée du Louvre", 48.8606, 2.3376, "Paris"),
            source = "OSM"
        )
        val googleLouvre = osmLouvre.copy(
            externalId = "gplaces:ChIJ123",
            googlePlaceId = "ChIJ123",
            distanceMeters = 35,
            source = "GOOGLE"
        )
        val deduped = DayAnalysisRepository.deduplicatePlaces(listOf(osmLouvre, googleLouvre))
        assertEquals(1, deduped.size)
        assertEquals("ChIJ123", deduped[0].googlePlaceId)
        assertEquals(20, deduped[0].distanceMeters)
    }

    @Test
    fun reportGeneratorGroupsByCategoryAndIncludesMapsUrls() {
        val date = LocalDate.of(2026, 8, 15)
        val places = listOf(
            PlaceEntity(
                id = 1,
                dateIso = "2026-08-15",
                externalId = "osm:1",
                name = "Musée du Louvre",
                category = PlaceCategory.MUSEUM_CULTURE,
                subType = "Musée",
                latitude = 48.8606,
                longitude = 2.3376,
                distanceMeters = 40,
                addressOrLocality = "Paris",
                googlePlaceId = null,
                googleMapsUrl = "https://www.google.com/maps/search/?api=1&query=Louvre",
                source = "OSM",
                isSelectedForReport = true
            ),
            PlaceEntity(
                id = 2,
                dateIso = "2026-08-15",
                externalId = "osm:2",
                name = "GR 20",
                category = PlaceCategory.HIKING_NATURE,
                subType = "Sentier de randonnée",
                latitude = 42.1,
                longitude = 9.1,
                distanceMeters = 120,
                addressOrLocality = "Corse",
                googlePlaceId = null,
                googleMapsUrl = "https://www.google.com/maps/search/?api=1&query=GR+20",
                source = "OSM",
                isSelectedForReport = true
            )
        )

        val text = DayReportGenerator.buildTextReport(date, 500, places)
        assertTrue(text.contains("Musées & Culture"))
        assertTrue(text.contains("Randonnée & Nature"))
        assertTrue(text.contains("https://www.google.com/maps/search/?api=1&query=Louvre"))

        val html = DayReportGenerator.buildHtmlReport(date, 500, places)
        assertTrue(html.contains("Ouvrir dans Google Maps"))
        assertTrue(html.contains("Musée du Louvre"))

        val kml = DayReportGenerator.buildKmlReport(date, places)
        assertTrue(kml.contains("<Folder>"))
        assertTrue(kml.contains("<coordinates>2.337600,48.860600,0</coordinates>"))
    }

    @Test
    fun wikipediaGeosearchParsingClassifiesAndFiltersNonPlaces() {
        val client = WikipediaPlacesClient(OkHttpClient())
        val json = """
            {
              "query": {
                "pages": [
                  {
                    "pageid": 1001,
                    "title": "Château de Chambord",
                    "description": "château français situé en Loir-et-Cher",
                    "coordinates": [{"lat": 47.6161, "lon": 1.5172}]
                  },
                  {
                    "pageid": 1002,
                    "title": "Nymphe de Fontainebleau",
                    "description": "sculpture de Benvenuto Cellini",
                    "coordinates": [{"lat": 47.6162, "lon": 1.5173}]
                  },
                  {
                    "pageid": 1003,
                    "title": "Forêt de Chambord",
                    "description": "forêt domaniale française",
                    "coordinates": [{"lat": 47.6170, "lon": 1.5180}]
                  }
                ]
              }
            }
        """.trimIndent()

        val places = client.parseWikipediaGeosearchJson(
            json = json,
            originLat = 47.6161,
            originLon = 1.5172,
            maxRadiusMeters = 500,
            localityHint = "Chambord",
            includeLeisure = true
        )
        assertEquals(2, places.size)
        assertEquals(PlaceCategory.HERITAGE_MONUMENT, places[0].category)
        assertEquals(PlaceCategory.HIKING_NATURE, places[1].category)
        assertTrue(places[0].googleMapsUrl.contains("Chambord"))
    }

    @Test
    fun photonReverseParsingExtractsLocalityAndNearbyPois() {
        val client = PhotonPlacesClient(OkHttpClient())
        val geoJson = """
            {
              "type": "FeatureCollection",
              "features": [
                {
                  "type": "Feature",
                  "properties": {
                    "osm_type": "R",
                    "osm_id": 7515426,
                    "osm_key": "tourism",
                    "osm_value": "museum",
                    "name": "Musée du Louvre",
                    "city": "Paris",
                    "state": "Île-de-France",
                    "country": "France"
                  },
                  "geometry": { "type": "Point", "coordinates": [2.3377, 48.8607] }
                },
                {
                  "type": "Feature",
                  "properties": {
                    "osm_type": "N",
                    "osm_id": 4509145521,
                    "osm_key": "historic",
                    "osm_value": "memorial",
                    "name": "Hommage à Arago",
                    "city": "Paris",
                    "country": "France"
                  },
                  "geometry": { "type": "Point", "coordinates": [2.3375, 48.8605] }
                }
              ]
            }
        """.trimIndent()

        val result = client.parsePhotonGeoJson(
            json = geoJson,
            originLat = 48.8606,
            originLon = 2.3376,
            maxRadiusMeters = 50,
            includeFoodAndStay = true,
            includeLeisure = true
        )
        assertEquals("Paris", result.localityName)
        assertNotNull(result.localityPlace)
        assertEquals(2, result.places.size)
        assertEquals(PlaceCategory.MUSEUM_CULTURE, result.places[0].category)
        assertEquals(PlaceCategory.HERITAGE_MONUMENT, result.places[1].category)
        assertTrue(result.places[0].googleMapsUrl.contains("Paris"))
    }
}
