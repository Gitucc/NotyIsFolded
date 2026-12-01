// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.annotation.SuppressLint
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import io.github.gitucc.NotyIsFolded.R
import io.github.gitucc.NotyIsFolded.bridge.ResultProvider
import io.github.gitucc.NotyIsFolded.bridge.Wire
import io.github.gitucc.NotyIsFolded.bridge.Wire.Rule
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class SystemUiBridge(
    private val onRulesLoaded: (Map<String, Rule>) -> Unit,
    private val onResult: (String, Bundle, Boolean) -> Unit,
    private val onIcons: (Bundle) -> Unit,
    private val onDisconnected: () -> Unit,
    private val onError: (Int, Exception?) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private var remote: SharedPreferences? = null
    private var pendingId: String? = null
    private var session: String? = null
    private var restartingSession: String? = null
        set(value) {
            field = value
            restarting = value != null
        }
    private var requestTimeout: Runnable? = null
    var connected by mutableStateOf(false)
        private set
    var ready by mutableStateOf(false)
        private set
    var busy by mutableStateOf<String?>(null)
        private set
    var restarting by mutableStateOf(false)
        private set

    private val restartPoll = Runnable {
        if (busy == Wire.RESTART && restartingSession != null) sendRequest(Wire.APPS)
    }
    private val receiver: (String, Bundle) -> Unit = ::onReply
    private val connection: (XposedService?) -> Unit = ::onServiceChanged

    fun start() {
        ResultProvider.receiver = receiver
        ModuleConnection.observe(connection)
    }

    private fun onServiceChanged(service: XposedService?) {
        if (service == null) {
            main.removeCallbacks(restartPoll)
            clearRequestTimeout()
            restartingSession = null
            remote = null
            connected = false
            ready = false
            pendingId = null
            busy = null
            onDisconnected()
            return
        }
        try {
            val prefs = service.getRemotePreferences(Wire.SETTINGS)
            remote = prefs
            connected = true
            onRulesLoaded(Wire.readRules(prefs.getString(Wire.RULES, null)))
        } catch (error: Exception) {
            onError(R.string.error_connect_lsposed, error)
        }
    }

    // KTX edit(commit = true) discards the remote commit's failure result.
    @SuppressLint("UseKtx")
    private fun SharedPreferences.commitString(key: String, value: String): Boolean =
        edit().putString(key, value).commit()

    fun writeRules(changed: Map<String, Rule>): Boolean {
        val prefs = remote ?: return false
        return try {
            if (!prefs.commitString(Wire.RULES, Wire.writeRules(changed))) {
                error("LSPosed rejected the preference write")
            }
            true
        } catch (error: Exception) {
            onError(R.string.error_save_rule, error)
            false
        }
    }

    fun sendRequest(operation: String, pkg: String? = null): Boolean {
        val prefs = remote ?: return false
        val id = UUID.randomUUID().toString()
        clearRequestTimeout()
        return try {
            val data = JSONObject().put(Wire.ID, id).put(Wire.OP, operation)
                .put(Wire.PACKAGE, pkg).put(Wire.SESSION, session)
            pendingId = id
            busy = operation
            if (!prefs.commitString(Wire.REQUEST, data.toString())) {
                error("LSPosed rejected the request")
            }
            val timeout = Runnable {
                if (pendingId == id) {
                    pendingId = null
                    busy = null
                    restartingSession = null
                    ready = false
                    onError(R.string.error_system_ui_timeout, null)
                }
                requestTimeout = null
            }
            requestTimeout = timeout
            main.postDelayed(timeout, if (operation == Wire.MINIMUM) 45_000 else 12_000)
            true
        } catch (error: Exception) {
            pendingId = null
            busy = null
            restartingSession = null
            onError(R.string.error_send_request, error)
            false
        }
    }

    fun cancelChannelRequest() {
        if (busy != Wire.CHANNELS) return
        clearRequestTimeout()
        pendingId = null
        busy = null
    }

    fun sendIconRequest(id: String, packages: List<String>, size: Int): Boolean {
        val prefs = remote ?: return false
        val data = JSONObject().put(Wire.ID, id)
            .put(Wire.ENTRIES, JSONArray(packages)).put(Wire.ICON_SIZE, size)
        return try {
            prefs.edit { putString(Wire.ICON_REQUEST, data.toString()) }
            true
        } catch (error: Exception) {
            Log.w("NotyIsFolded", "Cannot request app icons", error)
            false
        }
    }

    fun restartSystemUi(): Boolean {
        val currentSession = session ?: return false
        if (!sendRequest(Wire.RESTART)) return false
        restartingSession = currentSession
        return true
    }

    private fun onReply(method: String, data: Bundle) {
        if (method == Wire.METHOD_ICONS) {
            onIcons(data)
            return
        }
        val incoming = data.getString(Wire.SESSION) ?: return
        if (method == Wire.METHOD_HEARTBEAT) {
            session = incoming
            if (restartingSession != null && incoming != restartingSession) {
                main.removeCallbacks(restartPoll)
                if (busy != Wire.APPS) sendRequest(Wire.APPS)
            }
            return
        }
        // Request IDs let late replies from replaced or canceled catalog requests be ignored.
        if (pendingId != data.getString(Wire.ID)) return
        clearRequestTimeout()
        pendingId = null
        busy = null
        session = incoming
        ready = true
        if (data.containsKey(Wire.ERROR)) {
            main.removeCallbacks(restartPoll)
            restartingSession = null
            onError(R.string.error_system_ui_request, null)
            return
        }
        val operation = data.getString(Wire.OP) ?: return
        // Confirm restart only after an app list arrives from a different SystemUI session.
        val restarted = operation == Wire.APPS && restartingSession != null && incoming != restartingSession
        when {
            restarted -> {
                main.removeCallbacks(restartPoll)
                restartingSession = null
            }
            operation == Wire.APPS && restartingSession != null -> waitForRestart()
            operation == Wire.RESTART -> waitForRestart()
        }
        onResult(operation, data, restarted)
    }

    private fun waitForRestart() {
        busy = Wire.RESTART
        ready = false
        main.removeCallbacks(restartPoll)
        main.postDelayed(restartPoll, 1800)
    }

    private fun clearRequestTimeout() {
        requestTimeout?.let(main::removeCallbacks)
        requestTimeout = null
    }

    fun close() {
        ModuleConnection.remove(connection)
        if (ResultProvider.receiver === receiver) ResultProvider.receiver = null
        main.removeCallbacksAndMessages(null)
    }
}

private object ModuleConnection : XposedServiceHelper.OnServiceListener {
    private val main = Handler(Looper.getMainLooper())
    private var service: XposedService? = null
    private var observer: ((XposedService?) -> Unit)? = null

    init {
        XposedServiceHelper.registerListener(this)
    }

    fun observe(observer: (XposedService?) -> Unit) {
        this.observer = observer
        observer(service)
    }

    fun remove(observer: (XposedService?) -> Unit) {
        if (this.observer === observer) this.observer = null
    }

    override fun onServiceBind(service: XposedService) {
        main.post {
            this.service = service
            observer?.invoke(service)
        }
    }

    override fun onServiceDied(service: XposedService) {
        main.post {
            if (this.service === service) {
                this.service = null
                observer?.invoke(null)
            }
        }
    }
}
