package com.geophotolooker.app

import android.app.Application
import com.geophotolooker.app.data.gallery.PhotoGalleryRepository
import com.geophotolooker.app.data.local.AppDatabase
import com.geophotolooker.app.data.local.SettingsRepository
import com.geophotolooker.app.data.remote.GooglePlacesClient
import com.geophotolooker.app.data.remote.OsmPlacesClient
import com.geophotolooker.app.data.remote.PhotonPlacesClient
import com.geophotolooker.app.data.remote.WikipediaPlacesClient
import com.geophotolooker.app.data.repository.DayAnalysisRepository
import com.geophotolooker.app.service.AnalysisSessionManager
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class GeoPhotoApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(application: Application) {
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    val database: AppDatabase = AppDatabase.getInstance(application)
    val settingsRepository: SettingsRepository = SettingsRepository(application)
    val galleryRepository: PhotoGalleryRepository = PhotoGalleryRepository(application)
    val photonPlacesClient: PhotonPlacesClient = PhotonPlacesClient(httpClient)
    val osmPlacesClient: OsmPlacesClient = OsmPlacesClient(httpClient)
    val wikipediaPlacesClient: WikipediaPlacesClient = WikipediaPlacesClient(httpClient)
    val googlePlacesClient: GooglePlacesClient = GooglePlacesClient(httpClient)
    val analysisSessionManager: AnalysisSessionManager = AnalysisSessionManager()

    val dayAnalysisRepository: DayAnalysisRepository = DayAnalysisRepository(
        dayDao = database.dayDao(),
        galleryRepository = galleryRepository,
        photonClient = photonPlacesClient,
        osmClient = osmPlacesClient,
        wikipediaClient = wikipediaPlacesClient,
        googleClient = googlePlacesClient,
        settingsRepository = settingsRepository
    )
}
