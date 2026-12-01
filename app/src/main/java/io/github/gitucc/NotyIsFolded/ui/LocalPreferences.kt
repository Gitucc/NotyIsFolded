// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.content.Context
import androidx.core.content.edit

internal data class LocalUiState(
    val themeMode: AppThemeMode,
    val monetColors: Boolean,
    val filterSeen: Boolean,
    val appSort: AppSort,
    val appSource: AppSource,
    val ascending: Boolean,
    val seen: Set<String>,
    val lastPosts: Map<String, Long>,
)

internal class LocalPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): LocalUiState {
        val sort = AppSort.entries.firstOrNull { it.name == prefs.getString(KEY_APP_SORT, null) }
            ?: AppSort.NAME
        val lastPosts = prefs.all.mapNotNull { (key, value) ->
            if (key.startsWith(KEY_LAST_POST_PREFIX) && value is Long) {
                key.removePrefix(KEY_LAST_POST_PREFIX) to value
            } else null
        }.toMap()
        return LocalUiState(
            themeMode = AppThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY_THEME_MODE, null) }
                ?: AppThemeMode.SYSTEM,
            monetColors = prefs.getBoolean(KEY_MONET_COLORS, false),
            filterSeen = prefs.getBoolean(KEY_FILTER_SEEN, false),
            appSort = sort,
            appSource = AppSource.entries.firstOrNull { it.name == prefs.getString(KEY_APP_SOURCE, null) }
                ?: AppSource.ALL,
            ascending = prefs.getBoolean(KEY_APP_ASCENDING, !sort.time),
            seen = prefs.getStringSet(KEY_SEEN_CHANNELS, emptySet()).orEmpty().toSet(),
            lastPosts = lastPosts,
        )
    }

    fun saveTheme(mode: AppThemeMode) = prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    fun saveMonet(enabled: Boolean) = prefs.edit { putBoolean(KEY_MONET_COLORS, enabled) }
    fun saveFilterSeen(enabled: Boolean) = prefs.edit { putBoolean(KEY_FILTER_SEEN, enabled) }

    fun saveSort(sort: AppSort, ascending: Boolean) = prefs.edit {
        putString(KEY_APP_SORT, sort.name)
        putBoolean(KEY_APP_ASCENDING, ascending)
    }

    fun saveAscending(ascending: Boolean) = prefs.edit { putBoolean(KEY_APP_ASCENDING, ascending) }
    fun saveSource(source: AppSource) = prefs.edit { putString(KEY_APP_SOURCE, source.name) }

    fun applyBackup(backup: BackupPreferences) = prefs.edit {
        putString(KEY_THEME_MODE, backup.theme.name)
        putBoolean(KEY_MONET_COLORS, backup.monetColors)
        putBoolean(KEY_FILTER_SEEN, backup.filterSeen)
        putString(KEY_APP_SORT, backup.sort.name)
        putBoolean(KEY_APP_ASCENDING, backup.ascending)
        putString(KEY_APP_SOURCE, backup.source.name)
    }

    fun mergeHistory(seen: Set<String>?, newerPosts: Map<String, Long>) {
        if (seen == null && newerPosts.isEmpty()) return
        prefs.edit {
            if (seen != null) putStringSet(KEY_SEEN_CHANNELS, seen)
            for ((pkg, time) in newerPosts) putLong(KEY_LAST_POST_PREFIX + pkg, time)
        }
    }

    private companion object {
        const val PREFS_NAME = "local_ui"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_MONET_COLORS = "monet_colors"
        const val KEY_FILTER_SEEN = "filter_seen"
        const val KEY_APP_SORT = "app_sort"
        const val KEY_APP_SOURCE = "app_source"
        const val KEY_APP_ASCENDING = "app_ascending"
        const val KEY_SEEN_CHANNELS = "seen_channels"
        const val KEY_LAST_POST_PREFIX = "last_post:"
    }
}
