// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.bridge

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper

class ResultProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (callingPackage != Wire.SYSTEM_UI) throw SecurityException("SystemUI only")
        val data = extras ?: return Bundle()
        when (method) {
            Wire.METHOD_RESULT, Wire.METHOD_HEARTBEAT, Wire.METHOD_ICONS -> {
                // Delivery is skipped if no receiver is registered when the main thread runs.
                mainHandler.post { receiver?.invoke(method, data) }
            }
            else -> throw IllegalArgumentException(method)
        }
        return Bundle()
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?,
                        selectionArgs: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    companion object {
        private val mainHandler = Handler(Looper.getMainLooper())
        var receiver: ((String, Bundle) -> Unit)? = null
    }
}
