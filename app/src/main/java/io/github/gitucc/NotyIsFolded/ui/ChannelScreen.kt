// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.gitucc.NotyIsFolded.R
import io.github.gitucc.NotyIsFolded.bridge.Wire
import io.github.gitucc.NotyIsFolded.bridge.Wire.Rule
import java.text.Collator
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun ChannelScreen(model: SettingsModel, pkg: String, name: String, onBack: () -> Unit) {
    var showReset by rememberSaveable { mutableStateOf(false) }
    val canReset = remember(model.connected, model.busy, model.rules, pkg) {
        model.canResetRules(pkg)
    }
    Subpage(name, onBack, actions = {
        ChannelFilterAction(model.filterSeen, model::toggleFilter)
        ToolbarIcon(
            R.drawable.ic_reset,
            stringResource(R.string.reset_app_channels),
            enabled = canReset,
            onClick = { showReset = true },
        )
    }) { padding, scroll ->
        ChannelPage(model, pkg, padding, scroll)
        ResetRulesDialog(
            show = showReset,
            title = stringResource(R.string.reset_app_channels_title, name),
            summary = stringResource(R.string.reset_app_channels_summary),
            enabled = canReset,
            onDismiss = { showReset = false },
            onConfirm = { model.resetRules(pkg) },
        )
    }
}

@Composable
private fun ChannelPage(model: SettingsModel, pkg: String, padding: PaddingValues, scroll: ScrollBehavior) {
    val locale = LocalConfiguration.current.locales[0]
    val colors = MiuixTheme.colorScheme
    val accentTitleColor = BasicComponentDefaults.titleColor(readableColor(colors.primary, colors.surface))
    val ruleLabels = Rule.entries.map { stringResource(it.label) }
    val duplicate = remember(model.channels) { model.channels.groupingBy { it.title }.eachCount() }
    val channels = remember(model.channels, model.filterSeen, model.seen, locale) {
        val collator = Collator.getInstance(locale)
        model.channels
            .filter { !model.filterSeen || it.key in model.seen }
            .sortedWith(Comparator<ListedChannel> { a, b -> collator.compare(a.title, b.title) }.thenBy { it.id })
    }
    val (changed, ordinary) = remember(channels, model.rules) {
        channels.partition { it.key in model.rules }
    }
    val section = stringResource(if (model.filterSeen) R.string.observed_channels else R.string.channels)
    val configuredHeader = stringResource(R.string.configured_channels)
    LazyColumn(
        modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical()
            .nestedScroll(scroll.nestedScrollConnection),
        contentPadding = listContentPadding(padding),
        overscrollEffect = null,
    ) {
        item {
            Text(
                text = pkg,
                modifier = Modifier.preferenceInset().padding(vertical = LayoutTokens.Spacing),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        when {
            model.busy == Wire.CHANNELS && model.channels.isEmpty() -> item {
                EmptyMessage(stringResource(R.string.loading_channels), loading = true)
            }
            (!model.ready || model.message != null) && channels.isEmpty() -> item {
                ConnectionMessage(model.message, model.connected, model.busy != null, model::refresh)
            }
            model.channels.isEmpty() -> item { EmptyMessage(stringResource(R.string.no_channels)) }
            channels.isEmpty() -> item { EmptyMessage(stringResource(R.string.no_observed_channels)) }
            else -> {
                if (changed.isNotEmpty()) {
                    channelRows(R.string.configured_channels, configuredHeader,
                        changed, duplicate, model, ruleLabels, accentTitleColor)
                }
                if (ordinary.isNotEmpty()) {
                    channelRows(R.string.channels, section, ordinary, duplicate, model, ruleLabels, accentTitleColor)
                }
            }
        }
        model.message?.let { message ->
            if (channels.isNotEmpty()) item { EmptyMessage(stringResource(message)) }
        }
    }
}

private fun LazyListScope.channelRows(
    headerKey: Int,
    headerTitle: String,
    channels: List<ListedChannel>,
    duplicate: Map<String, Int>,
    model: SettingsModel,
    labels: List<String>,
    accentTitleColor: BasicComponentColors,
) {
    item(key = headerKey) { SectionTitle(headerTitle) }
    itemsIndexed(channels, key = { _, channel -> channel.key }) { index, channel ->
        val rule = model.rules[channel.key] ?: Rule.SYSTEM
        Column(Modifier.animateItem()) {
            ChannelRule(
                channel = channel,
                rule = rule,
                duplicate = duplicate.getValue(channel.title) > 1,
                labels = labels,
                accentTitleColor = accentTitleColor,
                onSelect = { model.setRule(channel, it) },
            )
            if (index < channels.lastIndex) PreferenceDivider()
        }
    }
}

@Composable
private fun ChannelRule(
    channel: ListedChannel,
    rule: Rule,
    duplicate: Boolean,
    labels: List<String>,
    accentTitleColor: BasicComponentColors,
    onSelect: (Rule) -> Unit,
) {
    val importance = stringResource(R.string.channel_importance, channel.importance)
    val summary = if (duplicate) {
        stringResource(R.string.channel_id_and_importance, channel.id, importance)
    } else importance
    val titleColor = if (rule == Rule.SYSTEM) BasicComponentDefaults.titleColor()
        else accentTitleColor
    OverlayDropdownPreference(
        title = channel.title,
        titleColor = titleColor,
        summary = summary,
        modifier = Modifier.semantics { stateDescription = labels[rule.ordinal] },
        dropdownColors = preferenceDropdownColors(),
        items = labels,
        selectedIndex = rule.ordinal,
        onSelectedIndexChange = { onSelect(Rule.entries[it]) },
    )
}

private val Rule.label: Int
    get() = when (this) {
        Rule.SYSTEM -> R.string.follow_system
        Rule.FOLD -> R.string.fold
        Rule.UNFOLD -> R.string.unfold
    }
