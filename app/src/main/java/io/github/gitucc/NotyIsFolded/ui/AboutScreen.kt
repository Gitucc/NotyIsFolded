// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.core.graphics.drawable.toBitmap
import io.github.gitucc.NotyIsFolded.BuildConfig
import io.github.gitucc.NotyIsFolded.R
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private const val SOURCE_REPOSITORY = "Gitucc/NotyIsFolded"

private val openSourceLibraries = listOf(
    Triple("Miuix", "Apache-2.0", "https://github.com/compose-miuix-ui/miuix/blob/v0.9.5-rc07/LICENSE"),
    Triple("libxposed API", "Apache-2.0", "https://github.com/libxposed/api/blob/master/LICENSE"),
    Triple("libxposed Service", "Apache-2.0", "https://github.com/libxposed/service/blob/master/LICENSE"),
    Triple("AndroidX", "Apache-2.0", "https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt"),
    Triple("MaterialKolor", "MIT / Apache-2.0", "https://github.com/jordond/MaterialKolor/tree/6.1.0#license"),
)

@Composable
internal fun AboutScreen(onBack: () -> Unit) {
    Subpage(stringResource(R.string.about), onBack) { padding, scroll ->
        AboutPage(padding, scroll)
    }
}

@Composable
private fun AboutPage(padding: PaddingValues, scroll: ScrollBehavior) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val iconSize = LayoutTokens.AboutLogoSize
    val pixels = with(LocalDensity.current) { iconSize.roundToPx() }
    val icon = remember(context, pixels) {
        context.packageManager.getApplicationIcon(context.applicationInfo).toBitmap(pixels, pixels).asImageBitmap()
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical()
            .nestedScroll(scroll.nestedScrollConnection),
        contentPadding = listContentPadding(padding),
        overscrollEffect = null,
        verticalArrangement = Arrangement.spacedBy(LayoutTokens.Spacing),
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(LayoutTokens.ContentPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(LayoutTokens.Spacing),
            ) {
                Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(iconSize))
                Text(stringResource(R.string.app_name), style = MiuixTheme.textStyles.title2)
                Text(
                    stringResource(R.string.app_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Text(stringResource(R.string.module_description), textAlign = TextAlign.Center)
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column {
                    ArrowPreference(
                        title = stringResource(R.string.app_license),
                        summary = "GPL-3.0-or-later",
                        onClick = { uriHandler.openUri("https://www.gnu.org/licenses/gpl-3.0.html") },
                    )
                    PreferenceDivider()
                    ArrowPreference(
                        title = stringResource(R.string.source_code),
                        summary = SOURCE_REPOSITORY,
                        onClick = { uriHandler.openUri("https://github.com/$SOURCE_REPOSITORY") },
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.open_source_components))
            Card(Modifier.fillMaxWidth()) {
                Column {
                    openSourceLibraries.forEachIndexed { index, (name, license, url) ->
                        if (index > 0) PreferenceDivider()
                        ArrowPreference(
                            title = name,
                            summary = license,
                            onClick = { uriHandler.openUri(url) },
                        )
                    }
                }
            }
        }
    }
}
