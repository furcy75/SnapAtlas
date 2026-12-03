package com.geophotolooker.app.ui.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.geophotolooker.app.domain.GoogleMapsUrlBuilder
import java.io.File

object MapsAndShareHelper {

    fun openInGoogleMaps(context: Context, googleMapsUrl: String) {
        val uri = Uri.parse(googleMapsUrl)
        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            val browserIntent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(browserIntent) }
                .onFailure {
                    Toast.makeText(
                        context,
                        "Aucune application disponible pour ouvrir ce lien.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
        }
    }

    fun openExactGpsCoordinates(context: Context, latitude: Double, longitude: Double, label: String) {
        val geoUri = Uri.parse(GoogleMapsUrlBuilder.buildGeoUri(latitude, longitude, label))
        val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            openInGoogleMaps(
                context,
                GoogleMapsUrlBuilder.buildExactCoordinatesUrl(latitude, longitude)
            )
        }
    }

    fun shareTextReport(context: Context, subject: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(intent, "Partager le rapport Google Maps")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun shareFileReport(
        context: Context,
        fileName: String,
        content: String,
        mimeType: String,
        chooserTitle: String
    ) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(reportsDir, fileName)
        file.writeText(content, Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
