// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.app.Application
import android.app.LocaleManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.LocaleList
import android.util.Log
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.gitucc.NotyIsFolded.R
import io.github.gitucc.NotyIsFolded.bridge.Wire
import io.github.gitucc.NotyIsFolded.bridge.Wire.Rule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class ListedApp(
    val pkg: String,
    val name: String,
    val channelKeys: Set<String>,
    val systemApp: Boolean,
    val firstInstall: Long,
    val lastUpdate: Long,
)
@Immutable
data class ListedChannel(val id: String, val title: String, val key: String, val importance: Int)

enum class AppSort(val label: Int, val time: Boolean = false) {
    NAME(R.string.sort_name),
    LAST_POST(R.string.sort_last_post, time = true),
    INSTALL(R.string.sort_install, time = true),
    UPDATE(R.string.sort_update, time = true),
}

enum class AppSource(val label: Int) {
    ALL(R.string.source_all),
    SYSTEM(R.string.source_system),
    USER(R.string.source_user),
}

sealed interface AppNotice {
    data class ChannelsFolded(val count: Int) : AppNotice
    data class Message(@StringRes val text: Int) : AppNotice
}

class SettingsModel(app: Application) : AndroidViewModel(app) {
    private val local = LocalPreferences(app)
    var apps by mutableStateOf<List<ListedApp>>(emptyList())
        private set
    private var selectedPackage: String? = null
    var channels by mutableStateOf<List<ListedChannel>>(emptyList())
        private set
    var rules by mutableStateOf<Map<String, Rule>>(emptyMap())
        private set
    var seen by mutableStateOf<Set<String>>(emptySet())
        private set
    var filterSeen by mutableStateOf(false)
        private set
    var appSort by mutableStateOf(AppSort.NAME)
        private set
    var appSource by mutableStateOf(AppSource.ALL)
        private set
    var ascending by mutableStateOf(true)
        private set
    var lastPosts by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    val busy: String? get() = bridge.busy
    val connected: Boolean get() = bridge.connected
    val ready: Boolean get() = bridge.ready
    val restarting: Boolean get() = bridge.restarting
    @get:StringRes
    var message by mutableStateOf<Int?>(null)
        private set
    var notice by mutableStateOf<AppNotice?>(null)
        private set
    var backupBusy by mutableStateOf(false)
        private set
    internal var restorePreview by mutableStateOf<RestorePreview?>(null)
        private set

    private val resolver = app.contentResolver
    private val locales = app.getSystemService(LocaleManager::class.java)
    private val packageManager = app.packageManager
    private val launcherAlias = ComponentName(app, "${MainActivity::class.java.packageName}.LauncherAlias")
    var themeMode by mutableStateOf(AppThemeMode.SYSTEM)
        private set
    var monetColors by mutableStateOf(false)
        private set
    var hideLauncherIcon by mutableStateOf(isLauncherIconHidden())
        private set
    private val iconStore = AppIconStore()
    private val bridge: SystemUiBridge = SystemUiBridge(
        onRulesLoaded = { loaded ->
            rules = loaded
            refresh()
        },
        onResult = ::onResult,
        onIcons = { data -> iconStore.onReply(data, ready && busy == null, bridge::sendIconRequest) },
        onDisconnected = iconStore::clearInFlight,
        onError = { text, error ->
            if (error != null) showError(text, error) else message = text
            requestIcons()
        },
    )

    init {
        val initial = local.load()
        seen = initial.seen
        filterSeen = initial.filterSeen
        appSort = initial.appSort
        appSource = initial.appSource
        ascending = initial.ascending
        lastPosts = initial.lastPosts
        themeMode = initial.themeMode
        monetColors = initial.monetColors
        bridge.start()
    }

    override fun onCleared() {
        bridge.close()
        iconStore.close()
    }

    fun refresh() {
        val pkg = selectedPackage
        request(if (pkg == null) Wire.APPS else Wire.CHANNELS, pkg)
    }

    fun open(pkg: String) {
        if (selectedPackage == pkg) {
            if (busy == null) refresh()
            return
        }
        selectedPackage = pkg
        channels = emptyList()
        request(Wire.CHANNELS, pkg)
    }

    fun closeApp() {
        if (selectedPackage == null) return
        selectedPackage = null
        bridge.cancelChannelRequest()
        message = null
        if (apps.isEmpty() && connected) request(Wire.APPS)
    }

    fun setTheme(mode: AppThemeMode) {
        themeMode = mode
        local.saveTheme(mode)
    }

    fun setMonet(enabled: Boolean) {
        monetColors = enabled
        local.saveMonet(enabled)
    }

    private fun isLauncherIconHidden(): Boolean =
        packageManager.getComponentEnabledSetting(launcherAlias) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED

    fun setLauncherIconHidden(hidden: Boolean) {
        if (hidden == isLauncherIconHidden()) {
            hideLauncherIcon = hidden
            return
        }
        val state = if (hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        packageManager.setComponentEnabledSetting(launcherAlias, state, PackageManager.DONT_KILL_APP)
        hideLauncherIcon = isLauncherIconHidden()
    }

    fun toggleFilter(value: Boolean) {
        filterSeen = value
        local.saveFilterSeen(value)
        if (value && ready && busy == null) refresh()
    }

    fun setSort(sort: AppSort) {
        if (sort != appSort) {
            appSort = sort
            ascending = !sort.time
            local.saveSort(sort, ascending)
        }
    }

    fun setSortDirection(value: Boolean) {
        ascending = value
        local.saveAscending(value)
    }

    fun setSource(source: AppSource) {
        appSource = source
        local.saveSource(source)
    }

    fun icon(pkg: String): ImageBitmap? = iconStore[pkg]

    fun showIcons(packages: List<String>, size: Int) {
        iconStore.show(packages, size)
        requestIcons()
    }

    fun clearNotice(shown: AppNotice) {
        if (notice === shown) notice = null
    }

    fun setRule(channel: ListedChannel, rule: Rule) {
        val changed = rules.toMutableMap()
        if (rule == Rule.SYSTEM) changed.remove(channel.key) else changed[channel.key] = rule
        save(changed)
    }

    fun foldMinimum() = request(Wire.MINIMUM)

    fun canResetRules(pkg: String? = null): Boolean =
        connected && busy == null && rules.keys.any { pkg == null || Wire.packageOf(it) == pkg }

    fun resetRules(pkg: String? = null) {
        if (!canResetRules(pkg)) return
        val remaining = if (pkg == null) emptyMap() else rules.filterKeys { Wire.packageOf(it) != pkg }
        if (save(remaining)) notice = AppNotice.Message(R.string.channel_rules_reset)
    }

    fun exportBackup(uri: Uri, checksum: Boolean) {
        if (!connected) {
            notice = AppNotice.Message(R.string.error_connect_lsposed)
            return
        }
        val snapshot = rules
        val preferences = BackupPreferences(
            themeMode,
            monetColors,
            filterSeen,
            appSort,
            ascending,
            appSource,
            locales.applicationLocales.toLanguageTags(),
            isLauncherIconHidden(),
        )
        runBackupIo(R.string.backup_export_failed) {
            withContext(Dispatchers.IO) {
                SettingsBackup.export(resolver, uri, snapshot, preferences, checksum)
            }
            notice = AppNotice.Message(R.string.backup_exported)
        }
    }

    fun importBackup(uri: Uri) = runBackupIo(R.string.backup_read_failed) {
        restorePreview = withContext(Dispatchers.IO) {
            SettingsBackup.import(resolver, uri)
        }
        if (restorePreview == null) notice = AppNotice.Message(R.string.backup_invalid)
    }

    fun cancelRestore() {
        restorePreview = null
    }

    fun restoreBackup() {
        val preview = restorePreview ?: return
        if (!connected || busy != null || backupBusy) return
        cancelRestore()
        // Persist rules first so a rejected remote write leaves local preferences untouched.
        if (!save(preview.rules)) {
            message = null
            notice = AppNotice.Message(R.string.backup_restore_failed)
            return
        }
        val preferences = preview.preferences
        local.applyBackup(preferences)
        themeMode = preferences.theme
        monetColors = preferences.monetColors
        filterSeen = preferences.filterSeen
        appSort = preferences.sort
        ascending = preferences.ascending
        appSource = preferences.source
        notice = AppNotice.Message(R.string.backup_restored)
        val language = LocaleList.forLanguageTags(preferences.languageTags)
        if (locales.applicationLocales != language) locales.applicationLocales = language
        setLauncherIconHidden(preferences.hideLauncherIcon)
    }

    private fun runBackupIo(@StringRes failure: Int, action: suspend () -> Unit) {
        if (backupBusy) return
        backupBusy = true
        viewModelScope.launch {
            try {
                action()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("NotyIsFolded", "Backup file operation failed", error)
                notice = AppNotice.Message(failure)
            } finally {
                backupBusy = false
            }
        }
    }

    fun restartSystemUi() {
        if (!bridge.restartSystemUi()) return
        message = null
        iconStore.clearInFlight()
    }

    private fun save(changed: Map<String, Rule>): Boolean {
        if (!bridge.writeRules(changed)) return false
        message = null
        rules = changed.toMap()
        return true
    }

    private fun request(operation: String, pkg: String? = null) {
        if (!bridge.sendRequest(operation, pkg)) return
        message = null
        iconStore.clearInFlight()
    }

    private fun onResult(operation: String, data: Bundle, restarted: Boolean) {
        mergeHistory(data)
        when (operation) {
            Wire.APPS -> {
                val previousUpdates = apps.associate { it.pkg to it.lastUpdate }
                apps = data.rows().map {
                    val pkg = it.getString(Wire.PACKAGE).orEmpty()
                    ListedApp(
                        pkg = pkg,
                        name = it.getString(Wire.NAME).orEmpty(),
                        channelKeys = it.getStringArrayList(Wire.REGISTERED_CHANNELS).orEmpty()
                            .mapTo(mutableSetOf()) { channel -> Wire.channelKey(0, pkg, channel) },
                        systemApp = it.getBoolean(Wire.SYSTEM_APP),
                        firstInstall = it.getLong(Wire.FIRST_INSTALL),
                        lastUpdate = it.getLong(Wire.LAST_UPDATE),
                    )
                }
                val currentUpdates = apps.associate { it.pkg to it.lastUpdate }
                iconStore.invalidateChanged(previousUpdates, currentUpdates)
                if (restarted) notice = AppNotice.Message(R.string.system_ui_restarted)
            }
            Wire.CHANNELS -> {
                channels = data.rows().map {
                    ListedChannel(it.getString(Wire.ID).orEmpty(), it.getString(Wire.NAME).orEmpty(),
                        it.getString(Wire.KEY).orEmpty(), it.getInt(Wire.IMPORTANCE))
                }
                val channelKeys = channels.mapTo(mutableSetOf()) { it.key }
                apps = apps.map { app ->
                    if (app.pkg == selectedPackage) app.copy(channelKeys = channelKeys) else app
                }
            }
            Wire.MINIMUM -> {
                val keys = data.getStringArrayList(Wire.ENTRIES).orEmpty()
                val changed = rules + keys.associateWith { Rule.FOLD }
                if (changed == rules || save(changed)) {
                    notice = AppNotice.ChannelsFolded(keys.size)
                }
            }
        }
        requestIcons()
    }

    private fun mergeHistory(data: Bundle) {
        val newChannels = data.getStringArrayList(Wire.OBSERVED_CHANNELS).orEmpty().filterNot(seen::contains)
        val newerPosts = data.getBundle(Wire.LAST_POSTS)?.let { posts ->
            posts.keySet().mapNotNull { pkg ->
                val time = posts.getLong(pkg)
                if (time > (lastPosts[pkg] ?: 0L)) pkg to time else null
            }.toMap()
        }.orEmpty()
        if (newChannels.isEmpty() && newerPosts.isEmpty()) return

        val updatedSeen = if (newChannels.isNotEmpty()) (seen + newChannels).also { seen = it } else null
        if (newerPosts.isNotEmpty()) lastPosts = lastPosts + newerPosts
        local.mergeHistory(updatedSeen, newerPosts)
    }

    private fun requestIcons() {
        iconStore.requestNext(ready && busy == null, bridge::sendIconRequest)
    }
    private fun showError(@StringRes text: Int, error: Exception) {
        Log.e("NotyIsFolded", getApplication<Application>().getString(text), error)
        message = text
    }

    private fun Bundle.rows() = getParcelableArrayList(Wire.ENTRIES, Bundle::class.java).orEmpty()

}
