// Copyright (C) 2026 Gitucc
// SPDX-License-Identifier: GPL-3.0-or-later

package io.github.gitucc.NotyIsFolded.ui

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.Immutable
import io.github.gitucc.NotyIsFolded.bridge.Wire
import io.github.gitucc.NotyIsFolded.bridge.Wire.Rule
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

@Serializable
internal data class BackupPreferences(
    val theme: AppThemeMode,
    val monetColors: Boolean,
    val filterSeen: Boolean,
    val sort: AppSort,
    val ascending: Boolean,
    val source: AppSource,
    val languageTags: String,
    val hideLauncherIcon: Boolean = false,
)

internal enum class BackupChecksum { MATCH, ABSENT, MISMATCH }

@Immutable
internal data class RestorePreview(
    val rules: Map<String, Rule>,
    val preferences: BackupPreferences,
    val checksum: BackupChecksum,
)

@OptIn(ExperimentalSerializationApi::class)
internal object SettingsBackup {
    private const val VERSION = 1
    private val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)*")
    // Checksums use a stable rule order, independent of the order in the backup file.
    private val ruleOrder = compareBy<ChannelRule>({ it.packageName }, { it.channelId })

    fun export(
        resolver: ContentResolver,
        uri: Uri,
        rules: Map<String, Rule>,
        preferences: BackupPreferences,
        checksum: Boolean,
    ) {
        val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot open backup")
        stream.use { write(it, rules, preferences, checksum) }
    }

    /**
     * Returns null on an IllegalArgumentException during parsing or validation.
     * A checksum mismatch is reported in the preview for the caller to handle.
     */
    fun import(resolver: ContentResolver, uri: Uri): RestorePreview? {
        val stream = resolver.openInputStream(uri) ?: throw IOException("Cannot open backup")
        return stream.use {
            try {
                read(it)
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    private fun write(output: OutputStream, rules: Map<String, Rule>, preferences: BackupPreferences, checksum: Boolean) {
        val entries = rules.map { (key, rule) ->
            ChannelRule(Wire.packageOf(key), Wire.channelIdOf(key), rule.name)
        }.sortedWith(ruleOrder)
        val data = BackupData(VERSION, entries, preferences)
        Json.encodeToStream(BackupDocument(data, if (checksum) digest(data) else null), output)
    }

    private fun read(input: InputStream): RestorePreview {
        val (data, sha256) = Json.decodeFromStream<BackupDocument>(input)
        require(data.version == VERSION)
        val languageTags = data.preferences.languageTags
        require(languageTags.isEmpty() || languageTags.split(',').all { tag ->
            tag.isNotEmpty() && runCatching { Locale.Builder().setLanguageTag(tag) }.isSuccess
        })
        val rules = buildMap {
            for (entry in data.rules) {
                require(packageName.matches(entry.packageName) && entry.channelId.isNotEmpty())
                val rule = Rule.valueOf(entry.action)
                require(rule != Rule.SYSTEM)
                val key = Wire.channelKey(0, entry.packageName, entry.channelId)
                require(put(key, rule) == null)
            }
        }
        val checksum = when {
            sha256 == null -> BackupChecksum.ABSENT
            sha256.equals(digest(data.copy(rules = data.rules.sortedWith(ruleOrder))), ignoreCase = true) ->
                BackupChecksum.MATCH
            else -> BackupChecksum.MISMATCH
        }
        return RestorePreview(rules, data.preferences, checksum)
    }

    private fun digest(data: BackupData): String = MessageDigest.getInstance("SHA-256")
        .digest(Json.encodeToString(data).encodeToByteArray()).toHexString()

    @Serializable
    private data class ChannelRule(val packageName: String, val channelId: String, val action: String)

    @Serializable
    private data class BackupData(val version: Int, val rules: List<ChannelRule>, val preferences: BackupPreferences)

    @Serializable
    private data class BackupDocument(val data: BackupData, val sha256: String? = null)
}
