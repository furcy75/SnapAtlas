package com.geophotolooker.app

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.geophotolooker.app.ui.GeoPhotoNavHost
import com.geophotolooker.app.ui.theme.GeoPhotoLookerTheme
import com.geophotolooker.app.ui.util.LocaleHelper

class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as GeoPhotoApp).container
        setContent {
            GeoPhotoLookerTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    GeoPhotoNavHost(container = container)
                }
            }
        }
    }
}
