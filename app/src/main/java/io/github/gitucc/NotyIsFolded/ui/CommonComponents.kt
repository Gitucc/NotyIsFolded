// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import io.github.gitucc.NotyIsFolded.R
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownColors
import top.yukonga.miuix.kmp.basic.DropdownDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTitleDefaults
import top.yukonga.miuix.kmp.basic.SwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal object LayoutTokens {
    val PageHorizontalPadding = 12.dp
    val PageBottomPadding = 16.dp
    val ContentPadding = 16.dp
    val Spacing = 8.dp
    val AppIconSize = 40.dp
    val AboutLogoSize = 48.dp
}

@Composable
internal fun listContentPadding(insets: PaddingValues = PaddingValues()): PaddingValues {
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = insets.calculateStartPadding(direction) + LayoutTokens.PageHorizontalPadding,
        top = insets.calculateTopPadding(),
        end = insets.calculateEndPadding(direction) + LayoutTokens.PageHorizontalPadding,
        bottom = insets.calculateBottomPadding() + LayoutTokens.PageBottomPadding,
    )
}

@Composable
internal fun Subpage(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable (PaddingValues, ScrollBehavior) -> Unit,
) {
    val scroll = MiuixScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = {
            TopAppBar(
                title = title,
                scrollBehavior = scroll,
                navigationIcon = {
                    ToolbarIcon(R.drawable.ic_back, stringResource(R.string.navigate_back), onBack)
                },
                actions = { actions() },
            )
        },
    ) { padding -> content(padding, scroll) }
}

@Composable
internal fun ChannelFilterAction(
    active: Boolean,
    onToggle: (Boolean) -> Unit,
    openHint: Int = R.string.filter_channels_hint,
) {
    val label = stringResource(if (active) R.string.turn_off_channel_filter else R.string.turn_on_channel_filter)
    val state = stringResource(if (active) R.string.filter_enabled else R.string.filter_disabled)
    val hint = stringResource(if (active) R.string.filter_close_hint else openHint)
    val colors = MiuixTheme.colorScheme
    val activeBackground = if (active) readableColor(colors.primaryContainer, colors.surface, 3.0)
        else Color.Unspecified
    val tint = if (active) readableColor(colors.onPrimaryContainer, activeBackground, 3.0)
        else colors.onSurface
    TooltipBox(text = hint) {
        IconButton(
            onClick = { onToggle(!active) },
            modifier = Modifier.minimumTouchTarget().semantics { stateDescription = state },
            backgroundColor = activeBackground,
        ) {
            Icon(
                painterResource(R.drawable.ic_filter),
                contentDescription = label,
                tint = tint,
            )
        }
    }
}

@Composable
internal fun ToolbarIcon(icon: Int, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, modifier = Modifier.minimumTouchTarget(), enabled = enabled) {
        Icon(
            painterResource(icon),
            contentDescription = label,
            tint = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.disabledOnSurface,
        )
    }
}

@Composable
internal fun SectionTitle(text: String) {
    val inset = BasicComponentDefaults.InsideMargin
    val direction = LocalLayoutDirection.current
    SmallTitle(
        text,
        modifier = Modifier.semantics { heading() },
        insideMargin = PaddingValues(
            start = inset.calculateStartPadding(direction),
            top = SmallTitleDefaults.InsideMargin.calculateTopPadding(),
            end = inset.calculateEndPadding(direction),
            bottom = SmallTitleDefaults.InsideMargin.calculateBottomPadding(),
        ),
    )
}

@Composable
internal fun PreferenceDivider() {
    HorizontalDivider(Modifier.preferenceInset())
}

@Composable
internal fun Modifier.preferenceInset(): Modifier {
    val padding = BasicComponentDefaults.InsideMargin
    val direction = LocalLayoutDirection.current
    return padding(start = padding.calculateStartPadding(direction), end = padding.calculateEndPadding(direction))
}

@Composable
internal fun Modifier.minimumTouchTarget(): Modifier {
    val size = LocalViewConfiguration.current.minimumTouchTargetSize
    return sizeIn(minWidth = size.width, minHeight = size.height)
}

@Composable
internal fun readableColor(foreground: Color, background: Color, minimumContrast: Double = 4.5): Color =
    remember(foreground, background, minimumContrast) {
        val base = background.toArgb()
        val preferred = foreground.toArgb()
        if (ColorUtils.calculateContrast(preferred, base) >= minimumContrast) return@remember foreground

        val neutral = if (ColorUtils.calculateContrast(Color.Black.toArgb(), base) >= minimumContrast) {
            Color.Black.toArgb()
        } else {
            Color.White.toArgb()
        }
        var lower = 0f
        var upper = 1f
        // Keep the blend close to the preferred color while searching for the target contrast.
        repeat(8) {
            val middle = (lower + upper) / 2f
            val candidate = ColorUtils.blendARGB(preferred, neutral, middle)
            if (ColorUtils.calculateContrast(candidate, base) >= minimumContrast) upper = middle
            else lower = middle
        }
        Color(ColorUtils.blendARGB(preferred, neutral, upper))
    }

@Composable
internal fun preferenceSwitchColors(background: Color): SwitchColors {
    val colors = MiuixTheme.colorScheme
    val checkedTrack = readableColor(colors.primary, background, 3.0)
    val uncheckedTrack = readableColor(colors.secondary, background, 3.0)
    return SwitchDefaults.switchColors(
        checkedThumbColor = readableColor(colors.onPrimary, checkedTrack, 3.0),
        uncheckedThumbColor = readableColor(colors.onSecondary, uncheckedTrack, 3.0),
        checkedTrackColor = checkedTrack,
        uncheckedTrackColor = uncheckedTrack,
    )
}

@Composable
internal fun preferenceDropdownColors(): DropdownColors =
    DropdownDefaults.dropdownColors(selectedContentColor = MiuixTheme.colorScheme.onSurface)

@Composable
internal fun DialogActions(confirmText: String, enabled: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LayoutTokens.Spacing)) {
        TextButton(
            text = stringResource(R.string.cancel),
            modifier = Modifier.weight(1f).minimumTouchTarget(),
            onClick = onDismiss,
        )
        TextButton(
            text = confirmText,
            modifier = Modifier.weight(1f).minimumTouchTarget(),
            colors = ButtonDefaults.textButtonColorsPrimary(color = readableColor(colors.primary, colors.onPrimary)),
            enabled = enabled,
            onClick = onConfirm,
        )
    }
}

@Composable
internal fun ResetRulesDialog(
    show: Boolean,
    title: String,
    summary: String,
    enabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    OverlayDialog(show = show, title = title, summary = summary, onDismissRequest = onDismiss) {
        DialogActions(stringResource(R.string.reset_channels), enabled, onDismiss) {
            onDismiss()
            onConfirm()
        }
    }
}

@Composable
internal fun EmptyMessage(message: String, loading: Boolean = false, action: @Composable (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(LayoutTokens.ContentPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(LayoutTokens.Spacing),
    ) {
        if (loading) CircularProgressIndicator()
        Text(
            message,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
        )
        action?.invoke()
    }
}

@Composable
internal fun ConnectionMessage(
    message: Int?,
    connected: Boolean,
    busy: Boolean,
    onReconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val text = message?.let { stringResource(it) } ?: when {
        busy -> stringResource(R.string.connecting_system_ui)
        !connected -> stringResource(R.string.enable_module_scope)
        else -> stringResource(R.string.waiting_for_system_ui)
    }
    Card(modifier.fillMaxWidth()) {
        EmptyMessage(text, loading = busy) {
            if (connected && !busy) {
                TextButton(
                    text = stringResource(R.string.reconnect),
                    modifier = Modifier.minimumTouchTarget(),
                    onClick = onReconnect,
                )
            }
        }
    }
}
