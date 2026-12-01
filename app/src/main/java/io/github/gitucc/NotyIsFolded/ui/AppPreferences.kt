// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.app.LocaleManager
import android.content.res.Resources
import android.icu.text.NumberingSystem
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.gitucc.NotyIsFolded.R
import java.util.Locale
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme

enum class AppThemeMode(val label: Int) {
    SYSTEM(R.string.follow_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark);

    fun colorScheme(monet: Boolean) = when (this) {
        SYSTEM -> if (monet) ColorSchemeMode.MonetSystem else ColorSchemeMode.System
        LIGHT -> if (monet) ColorSchemeMode.MonetLight else ColorSchemeMode.Light
        DARK -> if (monet) ColorSchemeMode.MonetDark else ColorSchemeMode.Dark
    }
}

@Composable
internal fun AppearancePreferences(
    themeMode: AppThemeMode,
    monetColors: Boolean,
    onThemeChange: (AppThemeMode) -> Unit,
    onMonetChange: (Boolean) -> Unit,
) {
    OverlayDropdownPreference(
        title = stringResource(R.string.theme),
        items = AppThemeMode.entries.map { stringResource(it.label) },
        selectedIndex = themeMode.ordinal,
        dropdownColors = preferenceDropdownColors(),
        onSelectedIndexChange = { onThemeChange(AppThemeMode.entries[it]) },
    )
    PreferenceDivider()
    SwitchPreference(
        title = stringResource(R.string.wallpaper_colors),
        summary = stringResource(R.string.wallpaper_colors_summary),
        checked = monetColors,
        switchColors = preferenceSwitchColors(MiuixTheme.colorScheme.surfaceContainer),
        onCheckedChange = onMonetChange,
    )
}

private val appLanguages = listOf(
    "zh-Hans-CN" to "简体中文",
    "zh-Hant-HK" to "繁體中文（香港）",
    "zh-Hant-MO" to "繁體中文（澳門）",
    "zh-Hant-TW" to "繁體中文（台灣）",
    "en-US" to "English (United States)",
    "bo" to "བོད་སྐད་",
    "ug" to "ئۇيغۇرچە",
    "ko" to "한국어",
    "ja" to "日本語",
    "fr" to "Français",
    "es-ES" to "Español (España)",
    "es-419" to "Español (América)",
    "de" to "Deutsch",
    "ar-u-nu-arab" to "العربية",
    "ar-u-nu-latn" to "العربية (الأرقام الغربية)",
    "th" to "ไทย",
    "pt-BR" to "Português (Brasil)",
    "pt-PT" to "Português (Portugal)",
    "pl" to "Polski",
).map { (tag, label) -> Locale.forLanguageTag(tag) to label }

private fun languageIndex(locale: Locale, configured: Locale, resources: Resources): Int {
    val exact = appLanguages.indexOfFirst { (candidate, _) -> candidate == locale }
    if (exact >= 0) return exact

    if (locale.language == "ar") {
        val numberingSystem = if (NumberingSystem.getInstance(locale).name == "latn") "latn" else "arab"
        return appLanguages.indexOfFirst { (candidate, _) ->
            candidate.language == "ar" && candidate.getUnicodeLocaleType("nu") == numberingSystem
        }
    }
    val regional = appLanguages.indexOfFirst { (candidate, _) ->
        candidate.language == locale.language && candidate.country == locale.country
    }
    if (regional >= 0) return regional

    val region = when (locale.language) {
        "es" -> if (resources.getBoolean(R.bool.uses_latin_american_spanish)) "419" else "ES"
        "pt" -> if (resources.getBoolean(R.bool.uses_european_portuguese)) "PT" else "BR"
        else -> null
    }
    if (region != null) return appLanguages.indexOfFirst { (candidate, _) ->
        candidate.language == locale.language && candidate.country == region
    }

    return appLanguages.indexOfFirst { (candidate, _) ->
        if (candidate.language != locale.language) return@indexOfFirst false
        if (locale.language != "zh") return@indexOfFirst true
        if (locale.country.isNotEmpty()) return@indexOfFirst false
        if (locale.script.isNotEmpty()) return@indexOfFirst candidate.script == locale.script
        candidate.country == configured.country
    }
}

@Composable
internal fun AppLanguagePreference() {
    val localeManager = LocalContext.current.getSystemService(LocaleManager::class.java)
    // Observe the configuration so an external change updates the selected label as well.
    val configured = LocalConfiguration.current.locales[0]
    val locale = localeManager.applicationLocales[0]
    val selected = if (locale == null) 0 else languageIndex(locale, configured, LocalResources.current) + 1
    OverlayDropdownPreference(
        title = stringResource(R.string.app_language),
        items = listOf(stringResource(R.string.follow_system)) + appLanguages.map { it.second },
        selectedIndex = selected,
        dropdownColors = preferenceDropdownColors(),
        onSelectedIndexChange = { index ->
            val tag = appLanguages.getOrNull(index - 1)?.first?.toLanguageTag().orEmpty()
            localeManager.applicationLocales = LocaleList.forLanguageTags(tag)
        },
    )
}
