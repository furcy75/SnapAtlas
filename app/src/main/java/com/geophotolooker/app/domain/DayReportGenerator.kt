package com.geophotolooker.app.domain

import com.geophotolooker.app.data.local.PlaceEntity
import com.geophotolooker.app.domain.model.PlaceCategory
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

object DayReportGenerator {

    private val frenchDateFormatter =
        DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)

    fun formatDateFr(date: LocalDate): String {
        val locale = Locale.getDefault()
        val formatter = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", locale)
        val raw = date.format(formatter)
        return raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    /**
     * Génère un rapport texte classé par catégorie contenant les liens cliquables Google Maps.
     */
    fun buildTextReport(
        date: LocalDate,
        radiusMeters: Int,
        places: List<PlaceEntity>
    ): String {
        val selected = places.filter { it.isSelectedForReport }
        val grouped = selected
            .groupBy { it.category }
            .toSortedMap(compareBy { it.sortOrder })

        return buildString {
            appendLine("📍 Rapport SnapAtlas — ${formatDateFr(date)}")
            appendLine("Rayon de recherche : ${GeoUtils.formatDistanceFr(radiusMeters)} | ${selected.size} lieu(x) sélectionné(s)")
            appendLine("Astuce : cliquez sur un lien pour l'ouvrir dans Google Maps puis appuyez sur « Enregistrer ».")
            appendLine()

            if (grouped.isEmpty()) {
                appendLine("Aucun lieu sélectionné pour cette journée.")
                return@buildString
            }

            grouped.forEach { (category, catPlaces) ->
                appendLine("═══ ${category.emoji} ${category.labelFr} (${catPlaces.size}) ═══")
                catPlaces
                    .sortedWith(compareBy<PlaceEntity> { it.distanceMeters }.thenBy { it.name })
                    .forEach { place ->
                        val statusMark = if (place.isAddedToMaps) "✅ " else "• "
                        val localityPart = place.addressOrLocality?.let { " — $it" }.orEmpty()
                        appendLine("$statusMark${place.name} (${place.subType}, ${GeoUtils.formatDistanceFr(place.distanceMeters)})$localityPart")
                        appendLine("   Google Maps : ${place.googleMapsUrl}")
                    }
                appendLine()
            }
        }
    }

    /**
     * Génère un rapport HTML autonome avec boutons cliquables Google Maps classés par catégorie.
     */
    fun buildHtmlReport(
        date: LocalDate,
        radiusMeters: Int,
        places: List<PlaceEntity>
    ): String {
        val selected = places.filter { it.isSelectedForReport }
        val grouped = selected
            .groupBy { it.category }
            .toSortedMap(compareBy { it.sortOrder })
        val title = "Rapport SnapAtlas — ${formatDateFr(date)}"

        return buildString {
            appendLine("<!DOCTYPE html>")
            appendLine("<html lang=\"fr\"><head><meta charset=\"UTF-8\">")
            appendLine("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">")
            appendLine("<title>${escapeHtml(title)}</title>")
            appendLine(
                """
                <style>
                  body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; margin: 0; padding: 16px; background: #f6f8fa; color: #1f2937; }
                  .container { max-width: 780px; margin: 0 auto; }
                  h1 { font-size: 1.4rem; margin-bottom: 4px; color: #1b5e20; }
                  .meta { color: #4b5563; font-size: 0.92rem; margin-bottom: 16px; }
                  .tip { background: #e8f5e9; border-left: 4px solid #2e7d32; padding: 10px 12px; border-radius: 6px; margin-bottom: 20px; font-size: 0.9rem; }
                  .category { margin-bottom: 22px; }
                  .cat-title { font-size: 1.1rem; font-weight: 700; margin-bottom: 10px; padding-bottom: 6px; border-bottom: 2px solid #e5e7eb; }
                  .card { background: #ffffff; border-radius: 10px; padding: 12px 14px; margin-bottom: 10px; box-shadow: 0 1px 3px rgba(0,0,0,0.08); display: flex; justify-content: space-between; align-items: center; gap: 12px; flex-wrap: wrap; }
                  .place-name { font-weight: 600; font-size: 1rem; }
                  .place-sub { font-size: 0.85rem; color: #6b7280; margin-top: 2px; }
                  .btn { display: inline-block; background: #1a73e8; color: #ffffff; text-decoration: none; padding: 8px 14px; border-radius: 8px; font-weight: 600; font-size: 0.88rem; }
                  .btn-pin { display: inline-block; background: #eef2ff; color: #1e40af; text-decoration: none; padding: 8px 10px; border-radius: 8px; font-size: 0.82rem; margin-left: 6px; }
                </style>
                """.trimIndent()
            )
            appendLine("</head><body><div class=\"container\">")
            appendLine("<h1>📍 ${escapeHtml(title)}</h1>")
            appendLine("<div class=\"meta\">Rayon : ${escapeHtml(GeoUtils.formatDistanceFr(radiusMeters))} &bull; ${selected.size} lieu(x) classé(s) par catégorie</div>")
            appendLine("<div class=\"tip\">Cliquez sur <strong>Ouvrir dans Google Maps</strong> pour afficher directement la fiche du lieu et l'enregistrer sur votre compte Google Maps.</div>")

            grouped.forEach { (category, catPlaces) ->
                appendLine("<div class=\"category\">")
                appendLine("<div class=\"cat-title\">${category.emoji} ${escapeHtml(category.labelFr)} (${catPlaces.size})</div>")
                catPlaces
                    .sortedWith(compareBy<PlaceEntity> { it.distanceMeters }.thenBy { it.name })
                    .forEach { place ->
                        val exactUrl = GoogleMapsUrlBuilder.buildExactCoordinatesUrl(
                            place.latitude,
                            place.longitude
                        )
                        val localityPart = place.addressOrLocality?.let { " &bull; ${escapeHtml(it)}" }.orEmpty()
                        appendLine("<div class=\"card\">")
                        appendLine("<div>")
                        appendLine("<div class=\"place-name\">${escapeHtml(place.name)}</div>")
                        appendLine("<div class=\"place-sub\">${escapeHtml(place.subType)} &bull; ${escapeHtml(GeoUtils.formatDistanceFr(place.distanceMeters))}$localityPart</div>")
                        appendLine("</div>")
                        appendLine("<div>")
                        appendLine("<a class=\"btn\" href=\"${escapeHtml(place.googleMapsUrl)}\" target=\"_blank\" rel=\"noopener\">Ouvrir dans Google Maps</a>")
                        appendLine("<a class=\"btn-pin\" href=\"${escapeHtml(exactUrl)}\" target=\"_blank\" rel=\"noopener\">GPS</a>")
                        appendLine("</div>")
                        appendLine("</div>")
                    }
                appendLine("</div>")
            }

            appendLine("</div></body></html>")
        }
    }

    /**
     * Bonus : génère un fichier KML structuré par dossiers de catégories,
     * importable en 1 clic dans Google My Maps (mymaps.google.com).
     */
    fun buildKmlReport(
        date: LocalDate,
        places: List<PlaceEntity>
    ): String {
        val selected = places.filter { it.isSelectedForReport }
        val grouped = selected
            .groupBy { it.category }
            .toSortedMap(compareBy { it.sortOrder })

        return buildString {
            appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
            appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
            appendLine("  <Document>")
            appendLine("    <name>${escapeXml("SnapAtlas ${date}")}</name>")
            appendLine("    <description>${escapeXml("Lieux découverts le ${formatDateFr(date)}")}</description>")

            grouped.forEach { (category: PlaceCategory, catPlaces: List<PlaceEntity>) ->
                appendLine("    <Folder>")
                appendLine("      <name>${escapeXml(category.labelFr)}</name>")
                catPlaces.forEach { place ->
                    val desc = buildString {
                        append("${place.subType} (${GeoUtils.formatDistanceFr(place.distanceMeters)})")
                        if (!place.addressOrLocality.isNullOrBlank()) {
                            append(" — ${place.addressOrLocality}")
                        }
                        append("\n${place.googleMapsUrl}")
                    }
                    appendLine("      <Placemark>")
                    appendLine("        <name>${escapeXml(place.name)}</name>")
                    appendLine("        <description>${escapeXml(desc)}</description>")
                    appendLine("        <Point>")
                    appendLine(
                        "          <coordinates>${String.format(Locale.US, "%.6f,%.6f,0", place.longitude, place.latitude)}</coordinates>"
                    )
                    appendLine("        </Point>")
                    appendLine("      </Placemark>")
                }
                appendLine("    </Folder>")
            }

            appendLine("  </Document>")
            appendLine("</kml>")
        }
    }

    private fun escapeHtml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun escapeXml(input: String): String = escapeHtml(input)
}
