package com.geophotolooker.app.ui.util

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

data class AppLanguageOption(
    val tag: String, // "" = System default
    val nativeName: String
)

object LocaleHelper {
    private const val PREFS_NAME = "snapatlas_locale_prefs"
    private const val KEY_LANG_TAG = "selected_language_tag"

    val supportedLanguages: List<AppLanguageOption> = listOf(
        AppLanguageOption("", "Auto (System)"),
        AppLanguageOption("fr", "🇫🇷 Français"),
        AppLanguageOption("en", "🇬🇧 English"),
        AppLanguageOption("es", "🇪🇸 Español"),
        AppLanguageOption("de", "🇩🇪 Deutsch"),
        AppLanguageOption("it", "🇮🇹 Italiano"),
        AppLanguageOption("pt", "🇵🇹 Português"),
        AppLanguageOption("nl", "🇳🇱 Nederlands"),
        AppLanguageOption("ja", "🇯🇵 日本語"),
        AppLanguageOption("zh-CN", "🇨🇳 简体中文"),
        AppLanguageOption("ar", "🇸🇦 العربية")
    )

    fun getSavedLanguageTag(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_LANG_TAG, "").orEmpty()
    }

    @SuppressLint("ApplySharedPref")
    fun saveLanguageTag(context: Context, tag: String) {
        // commit() synchrone indispensable avant Activity.recreate() pour éviter toute race condition
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG_TAG, tag)
            .commit()
        val targetLocale = if (tag.isNotBlank()) {
            Locale.forLanguageTag(tag)
        } else {
            Resources.getSystem().configuration.locales.get(0) ?: Locale.getDefault()
        }
        Locale.setDefault(targetLocale)
    }

    fun wrapContext(base: Context): Context {
        val tag = getSavedLanguageTag(base)
        if (tag.isBlank()) {
            val sysLocale = Resources.getSystem().configuration.locales.get(0)
            if (sysLocale != null) {
                Locale.setDefault(sysLocale)
            }
            return base
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }

    fun currentApiLanguageCode(): String {
        val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
        return if (lang in setOf("en", "fr", "es", "de", "it", "pt", "nl", "ja", "zh", "ar")) {
            lang
        } else {
            "en"
        }
    }
}
