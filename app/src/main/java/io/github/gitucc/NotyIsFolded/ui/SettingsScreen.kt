// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.app.NotificationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import io.github.gitucc.NotyIsFolded.R
import io.github.gitucc.NotyIsFolded.bridge.Wire
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun SettingsScreen(model: SettingsModel, onBack: () -> Unit, onAbout: () -> Unit) {
    Subpage(stringResource(R.string.settings), onBack) { padding, scroll ->
        SettingsPage(model, padding, scroll, onAbout)
    }
}

@Composable
private fun SettingsPage(
    model: SettingsModel,
    padding: PaddingValues,
    scroll: ScrollBehavior,
    onAbout: () -> Unit,
) {
    var showReset by rememberSaveable { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var includeChecksum by rememberSaveable { mutableStateOf(true) }
    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { model.exportBackup(it, includeChecksum) }
    }
    val openDocument = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::importBackup)
    }
    val canReset = model.canResetRules()
    LazyColumn(
        Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical().nestedScroll(scroll.nestedScrollConnection),
        contentPadding = listContentPadding(padding),
        overscrollEffect = null,
        verticalArrangement = Arrangement.spacedBy(LayoutTokens.Spacing),
    ) {
        item {
            SectionTitle(stringResource(R.string.appearance))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    AppearancePreferences(
                        themeMode = model.themeMode,
                        monetColors = model.monetColors,
                        onThemeChange = model::setTheme,
                        onMonetChange = model::setMonet,
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.channels))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    BasicComponent(
                        title = stringResource(R.string.minimum_channels),
                        summary = if (model.busy == Wire.MINIMUM) stringResource(R.string.loading_channels)
                            else stringResource(R.string.fold_minimum_channels_summary, NotificationManager.IMPORTANCE_MIN),
                        endActions = {
                            TextButton(
                                text = stringResource(R.string.fold_minimum_channels),
                                modifier = Modifier.minimumTouchTarget(),
                                enabled = model.ready && model.busy == null,
                                onClick = model::foldMinimum,
                            )
                        },
                    )
                    PreferenceDivider()
                    BasicComponent(
                        title = stringResource(R.string.reset_all_channels),
                        endActions = {
                            TextButton(
                                text = stringResource(R.string.reset_channels),
                                modifier = Modifier.minimumTouchTarget(),
                                enabled = canReset,
                                onClick = { showReset = true },
                            )
                        },
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.backup_and_restore))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    ArrowPreference(
                        title = stringResource(R.string.backup_export),
                        summary = if (model.connected) null else stringResource(R.string.error_connect_lsposed),
                        enabled = model.connected && !model.backupBusy,
                        onClick = { showExport = true },
                    )
                    PreferenceDivider()
                    ArrowPreference(
                        title = stringResource(R.string.backup_import),
                        enabled = !model.backupBusy,
                        onClick = { openDocument.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.apps))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    AppLanguagePreference()
                    PreferenceDivider()
                    SwitchPreference(
                        title = stringResource(R.string.hide_launcher_icon),
                        summary = stringResource(R.string.hide_launcher_icon_summary),
                        checked = model.hideLauncherIcon,
                        switchColors = preferenceSwitchColors(MiuixTheme.colorScheme.surfaceContainer),
                        onCheckedChange = model::setLauncherIconHidden,
                    )
                    PreferenceDivider()
                    ArrowPreference(title = stringResource(R.string.about), onClick = onAbout)
                }
            }
        }
        model.message?.let { message ->
            if (model.ready) item { EmptyMessage(stringResource(message)) }
        }
        if (!model.ready && model.busy == null) item {
            ConnectionMessage(model.message, model.connected, busy = false, model::refresh)
        }
    }
    ResetRulesDialog(
        show = showReset,
        title = stringResource(R.string.reset_all_channels_title),
        summary = stringResource(R.string.reset_all_channels_summary),
        enabled = canReset,
        onDismiss = { showReset = false },
        onConfirm = { model.resetRules() },
    )
    ExportBackupDialog(
        show = showExport,
        includeChecksum = includeChecksum,
        enabled = model.connected && !model.backupBusy,
        onChecksumChange = { includeChecksum = it },
        onDismiss = { showExport = false },
        onConfirm = {
            showExport = false
            createDocument.launch("NotyIsFolded-backup.json")
        },
    )
    RestoreBackupDialog(
        preview = model.restorePreview,
        connected = model.connected,
        canRestore = model.connected && model.busy == null && !model.backupBusy,
        onDismiss = model::cancelRestore,
        onConfirm = model::restoreBackup,
    )
}

@Composable
private fun ExportBackupDialog(
    show: Boolean,
    includeChecksum: Boolean,
    enabled: Boolean,
    onChecksumChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = stringResource(R.string.backup_export),
        summary = stringResource(R.string.backup_export_summary),
        onDismissRequest = onDismiss,
    ) {
        SwitchPreference(
            title = stringResource(R.string.backup_include_checksum),
            checked = includeChecksum,
            switchColors = preferenceSwitchColors(MiuixTheme.colorScheme.background),
            onCheckedChange = onChecksumChange,
        )
        DialogActions(
            confirmText = stringResource(R.string.backup_export),
            enabled = enabled,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
    }
}

@Composable
private fun RestoreBackupDialog(
    preview: RestorePreview?,
    connected: Boolean,
    canRestore: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    // Keep the preview available until the dialog has finished dismissing.
    var restoreDialog by remember { mutableStateOf<RestorePreview?>(null) }
    LaunchedEffect(preview) {
        preview?.let { restoreDialog = it }
    }
    val activePreview = preview ?: restoreDialog
    val status = when (activePreview?.checksum) {
        BackupChecksum.MATCH -> R.string.backup_checksum_matches
        BackupChecksum.ABSENT, null -> R.string.backup_checksum_absent
        BackupChecksum.MISMATCH -> R.string.backup_checksum_mismatch
    }
    val restoreSummary = listOfNotNull(
        stringResource(status),
        stringResource(R.string.backup_replace_summary),
        if (connected) null else stringResource(R.string.error_connect_lsposed),
    ).joinToString("\n")
    OverlayDialog(
        show = preview != null,
        title = stringResource(R.string.backup_restore_title),
        summary = restoreSummary,
        onDismissRequest = onDismiss,
        onDismissFinished = { if (preview == null) restoreDialog = null },
    ) {
        DialogActions(
            confirmText = stringResource(if (activePreview?.checksum == BackupChecksum.MISMATCH)
                R.string.backup_restore_anyway else R.string.backup_restore),
            enabled = canRestore,
            onDismiss = onDismiss,
            onConfirm = onConfirm,
        )
    }
}
