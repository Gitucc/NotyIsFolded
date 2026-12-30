// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import io.github.gitucc.NotyIsFolded.R
import io.github.gitucc.NotyIsFolded.bridge.Wire
import java.text.Collator
import java.util.Locale
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SearchBar
import top.yukonga.miuix.kmp.basic.SearchBarDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.basic.rememberTopAppBarState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.menu.OverlayIconCascadingDropdownMenu
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun HomeScreen(
    model: SettingsModel,
    active: Boolean,
    onSettings: () -> Unit,
    onOpen: (ListedApp) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val appListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val context = LocalContext.current
    val iconPixels = with(LocalDensity.current) { LayoutTokens.AppIconSize.roundToPx() }
    val defaultIcon = remember(context, iconPixels) {
        context.packageManager.defaultActivityIcon.toBitmap(iconPixels, iconPixels).asImageBitmap()
    }
    val scrollBehavior = MiuixScrollBehavior(rememberTopAppBarState())
    val homeTitle = stringResource(R.string.notification_folding)
    val pageTitle = if (searchExpanded) stringResource(R.string.search_apps) else homeTitle
    LaunchedEffect(active, searchExpanded, iconPixels) {
        if (!active) {
            model.showIcons(emptyList(), iconPixels)
            return@LaunchedEffect
        }
        val list = if (searchExpanded) searchListState else appListState
        snapshotFlow { list.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String } }
            .collect { model.showIcons(it, iconPixels) }
    }
    val orderKey = "${model.appSort}:${model.ascending}:${model.appSource}:${model.filterSeen}"
    var appliedOrder by rememberSaveable { mutableStateOf(orderKey) }
    LaunchedEffect(orderKey) {
        if (orderKey == appliedOrder) return@LaunchedEffect
        appliedOrder = orderKey
        val list = if (searchExpanded) searchListState else appListState
        if (list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0) list.animateScrollToItem(0)
    }
    fun expandSearch(expanded: Boolean) {
        searchExpanded = expanded
        if (!expanded) {
            focus.clearFocus()
            keyboard?.hide()
            search = ""
        }
    }
    Scaffold(
        modifier = Modifier.semantics { paneTitle = pageTitle },
        topBar = {
            AnimatedVisibility(
                visible = !searchExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                TopAppBar(
                    title = homeTitle,
                    scrollBehavior = scrollBehavior,
                    actions = {
                        ChannelFilterAction(model.filterSeen, model::toggleFilter, R.string.filter_apps_hint)
                        HomeActions(model, onSettings)
                    },
                )
            }
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        val bottomPadding = padding.calculateBottomPadding()
        Column(
            Modifier.fillMaxSize()
                .padding(
                    start = padding.calculateStartPadding(direction),
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction),
                )
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).imePadding(),
        ) {
            val configured = remember(model.rules) { model.rules.keys.groupingBy(Wire::packageOf).eachCount() }
            val latest = if (model.appSort == AppSort.LAST_POST) model.lastPosts else emptyMap()
            val observed = if (model.filterSeen) model.seen else emptySet()
            val locale = LocalConfiguration.current.locales[0]
            val ordering = remember(model.appSort, model.ascending, latest, locale) {
                appComparator(model.appSort, model.ascending, latest, locale)
            }
            val apps = remember(model.apps, model.filterSeen, model.appSource, observed) {
                model.apps.filter { listed ->
                    (!model.filterSeen || listed.channelKeys.any(observed::contains)) && when (model.appSource) {
                        AppSource.ALL -> true
                        AppSource.SYSTEM -> listed.systemApp
                        AppSource.USER -> !listed.systemApp
                    }
                }
            }
            val showConnectionMessage = model.restarting ||
                (model.apps.isEmpty() && (!model.ready || model.message != null))
            HomeSearchBar(
                query = search,
                onQueryChange = { search = it },
                expanded = searchExpanded,
                onExpandedChange = ::expandSearch,
                onClearSearch = { search = "" },
                onHideKeyboard = { keyboard?.hide() },
                showConnectionMessage = showConnectionMessage,
                apps = apps,
                configured = configured,
                ordering = ordering,
                searchListState = searchListState,
                bottomPadding = bottomPadding,
                defaultIcon = defaultIcon,
                icon = model::icon,
                onOpen = {
                    focus.clearFocus()
                    keyboard?.hide()
                    onOpen(it)
                },
            )
            if (showConnectionMessage) {
                Box(Modifier.fillMaxSize().padding(bottom = bottomPadding), contentAlignment = Alignment.Center) {
                    ConnectionMessage(
                        message = model.message,
                        connected = model.connected,
                        busy = model.busy != null,
                        onReconnect = model::refresh,
                        modifier = Modifier.padding(listContentPadding()),
                    )
                }
            } else if (!searchExpanded) {
                AppList(
                    apps = apps,
                    configured = configured,
                    ordering = ordering,
                    state = appListState,
                    bottomPadding = bottomPadding,
                    defaultIcon = defaultIcon,
                    icon = model::icon,
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    onOpen = onOpen,
                )
            }
        }
    }
}

@Composable
private fun HomeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onClearSearch: () -> Unit,
    onHideKeyboard: () -> Unit,
    showConnectionMessage: Boolean,
    apps: List<ListedApp>,
    configured: Map<String, Int>,
    ordering: Comparator<ListedApp>,
    searchListState: LazyListState,
    bottomPadding: Dp,
    defaultIcon: ImageBitmap,
    icon: (String) -> ImageBitmap?,
    onOpen: (ListedApp) -> Unit,
) {
    SearchBar(
        modifier = Modifier.padding(vertical = LayoutTokens.Spacing),
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        inputField = {
            val label = stringResource(R.string.search_apps)
            InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { onHideKeyboard() },
                expanded = expanded,
                onExpandedChange = onExpandedChange,
                label = label,
                modifier = if (expanded) Modifier.semantics { contentDescription = label } else Modifier,
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = onClearSearch, modifier = Modifier.minimumTouchTarget()) {
                            Icon(
                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Close1),
                                contentDescription = stringResource(R.string.clear_search),
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    } else {
                        Spacer(Modifier.height(LocalViewConfiguration.current.minimumTouchTargetSize.height))
                    }
                },
            )
        },
        outsideEndAction = {
            val colors = MiuixTheme.colorScheme
            Box(
                modifier = Modifier.padding(end = SearchBarDefaults.InsideMargin.width)
                    .minimumTouchTarget()
                    .clickable(role = Role.Button) { onExpandedChange(false) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.cancel),
                    style = MiuixTheme.textStyles.main,
                    fontWeight = FontWeight.Bold,
                    color = readableColor(colors.primary, colors.surface),
                )
            }
        },
    ) {
        if (!showConnectionMessage) {
            val trimmed = query.trim()
            val filtered = remember(apps, trimmed) {
                if (trimmed.isEmpty()) apps
                else apps.filter { it.name.contains(trimmed, true) || it.pkg.contains(trimmed, true) }
            }
            AppList(
                apps = filtered,
                configured = configured,
                ordering = ordering,
                state = searchListState,
                bottomPadding = bottomPadding,
                defaultIcon = defaultIcon,
                icon = icon,
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun HomeActions(model: SettingsModel, onSettings: () -> Unit) {
    val sort = model.appSort
    val source = model.appSource
    val ascendingLabel = stringResource(R.string.sort_ascending)
    val descendingLabel = stringResource(R.string.sort_descending)
    val target = LocalViewConfiguration.current.minimumTouchTargetSize
    OverlayIconCascadingDropdownMenu(
        entry = DropdownEntry(
            items = listOf(
                DropdownItem(
                    text = stringResource(R.string.sort_apps),
                    summary = stringResource(sort.label),
                    children = AppSort.entries.map { value ->
                        DropdownItem(text = stringResource(value.label), selected = sort == value,
                            onClick = { model.setSort(value) })
                    },
                ),
                DropdownItem(
                    text = stringResource(R.string.sort_direction),
                    summary = if (model.ascending) ascendingLabel else descendingLabel,
                    children = listOf(
                        DropdownItem(text = ascendingLabel, selected = model.ascending,
                            onClick = { model.setSortDirection(true) }),
                        DropdownItem(text = descendingLabel, selected = !model.ascending,
                            onClick = { model.setSortDirection(false) }),
                    ),
                ),
                DropdownItem(
                    text = stringResource(R.string.app_source),
                    summary = stringResource(source.label),
                    children = AppSource.entries.map { value ->
                        DropdownItem(text = stringResource(value.label), selected = source == value,
                            onClick = { model.setSource(value) })
                    },
                ),
                DropdownItem(text = stringResource(R.string.settings), onClick = onSettings),
                DropdownItem(
                    text = stringResource(R.string.restart_system_ui),
                    enabled = model.ready && model.busy == null,
                    onClick = model::restartSystemUi,
                ),
            ),
        ),
        minWidth = target.width,
        minHeight = target.height,
        dropdownColors = preferenceDropdownColors(),
    ) {
        Icon(painterResource(R.drawable.ic_more), contentDescription = stringResource(R.string.home_options))
    }
}

private fun appComparator(
    sort: AppSort,
    ascending: Boolean,
    latest: Map<String, Long>,
    locale: Locale,
): Comparator<ListedApp> {
    val collator = Collator.getInstance(locale)
    val names = Comparator<ListedApp> { first, second -> collator.compare(first.name, second.name) }.thenBy { it.pkg }
    val time: (ListedApp) -> Long = when (sort) {
        AppSort.NAME -> return if (ascending) names else names.reversed()
        AppSort.LAST_POST -> { app -> latest[app.pkg] ?: 0L }
        AppSort.INSTALL -> ListedApp::firstInstall
        AppSort.UPDATE -> ListedApp::lastUpdate
    }
    val ordered = compareBy(time)
    // Keep missing timestamps last in both directions; break ties by name and package.
    return compareBy<ListedApp> { time(it) <= 0L }
        .then(if (ascending) ordered else ordered.reversed()).then(names)
}

@Composable
private fun AppList(
    apps: List<ListedApp>,
    configured: Map<String, Int>,
    ordering: Comparator<ListedApp>,
    state: LazyListState,
    bottomPadding: Dp,
    defaultIcon: ImageBitmap,
    icon: (String) -> ImageBitmap?,
    modifier: Modifier = Modifier,
    onOpen: (ListedApp) -> Unit,
) {
    val (pinned, others) = remember(apps, configured, ordering) {
        val (configuredApps, unconfiguredApps) = apps.partition { it.pkg in configured }
        configuredApps.sortedWith(ordering) to unconfiguredApps.sortedWith(ordering)
    }
    if (pinned.isEmpty() && others.isEmpty()) {
        EmptyMessage(stringResource(R.string.no_matching_apps))
        return
    }
    val configuredTitle = stringResource(R.string.configured_apps)
    val appsTitle = stringResource(R.string.apps)
    LazyColumn(
        modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical().then(modifier),
        state = state,
        contentPadding = listContentPadding(PaddingValues(bottom = bottomPadding)),
        overscrollEffect = null,
    ) {
        if (pinned.isNotEmpty()) {
            appRows(R.string.configured_apps, configuredTitle, pinned, configured, defaultIcon, icon, onOpen)
        }
        if (others.isNotEmpty()) {
            appRows(R.string.apps, appsTitle, others, configured, defaultIcon, icon, onOpen)
        }
    }
}

private fun LazyListScope.appRows(
    headerKey: Int,
    headerTitle: String,
    apps: List<ListedApp>,
    configured: Map<String, Int>,
    defaultIcon: ImageBitmap,
    icon: (String) -> ImageBitmap?,
    onOpen: (ListedApp) -> Unit,
) {
    item(key = headerKey) { SectionTitle(headerTitle) }
    itemsIndexed(apps, key = { _, app -> app.pkg }) { index, app ->
        val count = configured[app.pkg]
        Column(Modifier.animateItem()) {
            ArrowPreference(
                title = app.name,
                summary = app.pkg,
                startAction = {
                    Image(
                        bitmap = icon(app.pkg) ?: defaultIcon,
                        contentDescription = null,
                        modifier = Modifier.size(LayoutTokens.AppIconSize),
                    )
                },
                endActions = {
                    if (count != null) {
                        Text(
                            pluralStringResource(R.plurals.configured_channel_count, count, count),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                },
                onClick = { onOpen(app) },
            )
            if (index < apps.lastIndex) PreferenceDivider()
        }
    }
}
