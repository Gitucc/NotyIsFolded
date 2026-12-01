// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.gitucc.NotyIsFolded.R
import io.github.gitucc.NotyIsFolded.bridge.Wire
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

class MainActivity : ComponentActivity() {
    private val model by viewModels<SettingsModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val dark = when (model.themeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            val mode = model.themeMode.colorScheme(model.monetColors)
            val theme = remember(mode) { ThemeController(mode) }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            MiuixTheme(controller = theme) {
                val colors = MiuixTheme.colorScheme
                val readableSecondary = colors.onSurfaceVariantSummary
                MiuixTheme(
                    colors = colors.copy(
                        onBackgroundVariant = readableSecondary,
                        onSurfaceContainerHigh = readableSecondary,
                        onSurfaceVariantActions = readableSecondary,
                    ),
                    textStyles = MiuixTheme.textStyles,
                ) { NotyNavigation(model) }
            }
        }
    }
}

@Serializable
private sealed interface Route : NavKey {
    @Serializable data object Home : Route
    @Serializable data class Channels(val pkg: String, val name: String) : Route
    @Serializable data object Settings : Route
    @Serializable data object About : Route
}

@Composable
private fun NotyNavigation(model: SettingsModel) {
    val stack = rememberNavBackStack<Route>(Route.Home)
    val current = stack.last()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val snackbar = remember { SnackbarHostState() }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val notice = when (val message = model.notice) {
        null -> null
        is AppNotice.Message -> stringResource(message.text)
        is AppNotice.ChannelsFolded ->
            pluralStringResource(R.plurals.channels_folded, message.count, message.count)
    }
    fun back() {
        if (stack.size > 1) stack.removeLastOrNull()
    }
    LaunchedEffect(current, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            when (current) {
                is Route.Channels -> model.open(current.pkg)
                Route.Home -> {
                    model.closeApp()
                    if (model.busy != Wire.APPS) {
                        snapshotFlow { model.busy }.first { it == null }
                        model.refresh()
                    }
                }
                else -> model.closeApp()
            }
        }
    }
    fun push(route: Route) {
        if (stack.lastOrNull() != route) stack.add(route)
    }

    val currentFocused by rememberUpdatedState(windowFocused)
    LaunchedEffect(model.notice) {
        val shown = model.notice ?: return@LaunchedEffect
        val text = notice ?: return@LaunchedEffect
        // Keep the notice pending while another window, such as a file picker, has focus.
        snapshotFlow { currentFocused }.first { it }
        snackbar.showSnackbar(text)
        model.clearNotice(shown)
    }
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        NavDisplay(backStack = stack, onBack = ::back, transition = NavTransitions.MiuixDefault) {
            entry<Route.Home> {
                HomeScreen(
                    model = model,
                    active = current == Route.Home,
                    onSettings = { push(Route.Settings) },
                    onOpen = { push(Route.Channels(it.pkg, it.name)) },
                )
            }
            entry<Route.Channels> { route ->
                ChannelScreen(model, route.pkg, route.name, ::back)
            }
            entry<Route.Settings> {
                SettingsScreen(model, ::back) { push(Route.About) }
            }
            entry<Route.About> {
                AboutScreen(::back)
            }
        }
        SnackbarHost(
            state = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        )
    }
}
