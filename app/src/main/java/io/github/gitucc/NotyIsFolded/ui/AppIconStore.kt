// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.gitucc.NotyIsFolded.bridge.Wire
import java.util.UUID

internal class AppIconStore {
    private val main = Handler(Looper.getMainLooper())
    // A cached null records an unavailable icon until the cache is invalidated.
    private val icons = mutableStateMapOf<String, ImageBitmap?>()
    private var visiblePackages = emptyList<String>()
    private var iconSize = 0
    private var inFlight: IconRequest? = null
    private var iconTimeout: Runnable? = null

    operator fun get(pkg: String): ImageBitmap? = icons[pkg]

    fun show(packages: List<String>, size: Int) {
        if (size != iconSize) {
            iconSize = size
            clearInFlight()
            icons.clear()
        }
        visiblePackages = packages
    }

    fun invalidateChanged(previousUpdates: Map<String, Long>, currentUpdates: Map<String, Long>) {
        clearInFlight()
        icons.keys.removeAll { previousUpdates[it] != currentUpdates[it] }
    }

    fun clearInFlight() {
        iconTimeout?.let(main::removeCallbacks)
        iconTimeout = null
        inFlight = null
    }

    fun requestNext(canRequest: Boolean, send: (String, List<String>, Int) -> Boolean) {
        if (!canRequest || inFlight != null || iconSize <= 0) return
        val missing = visiblePackages.asSequence().filterNot(icons::containsKey)
            .take(Wire.ICON_BATCH_SIZE).toList()
        if (missing.isEmpty()) return
        val request = IconRequest(UUID.randomUUID().toString(), missing)
        inFlight = request
        if (!send(request.id, missing, iconSize)) {
            clearInFlight()
            return
        }
        val timeout = Runnable { if (inFlight == request) clearInFlight() }
        iconTimeout = timeout
        main.postDelayed(timeout, 12_000)
    }

    fun onReply(data: Bundle, canRequest: Boolean, send: (String, List<String>, Int) -> Boolean) {
        val request = inFlight ?: return
        if (data.getString(Wire.ID) != request.id) return
        clearInFlight()
        val result = data.getParcelableArrayList(Wire.ENTRIES, Bundle::class.java).orEmpty().associate {
            val shared = it.getParcelable(Wire.ICON, Bitmap::class.java)
            val local = shared?.let { bitmap ->
                // Release the shared bitmap only after a local copy succeeds.
                (bitmap.copy(Bitmap.Config.ARGB_8888, false)?.also { bitmap.recycle() } ?: bitmap).asImageBitmap()
            }
            it.getString(Wire.PACKAGE) to local
        }
        request.packages.forEach { pkg -> icons[pkg] = result[pkg] }
        requestNext(canRequest, send)
    }

    fun close() = clearInFlight()

    private data class IconRequest(val id: String, val packages: List<String>)
}
