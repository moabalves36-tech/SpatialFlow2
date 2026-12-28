package com.codetrio.spatialflow.service.icecast

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

enum class IcecastMode(val id: String, val displayName: String) {
    ICECAST("icecast", "Icecast Direto"),
    ZENO_FM("zeno_fm", "tools.zeno.fm API");

    companion object {
        fun fromId(id: String?): IcecastMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: ICECAST
    }
}

data class IcecastStreamConfig(
    val enabled: Boolean = false,
    val mode: IcecastMode = IcecastMode.ICECAST,
    val serverUrl: String = "",
    val mountPoint: String = "/stream",
    val username: String = "admin",
    val password: String = "",
    val zenoApiKey: String = "",
    val zenoStationId: String = "",
    val zenoMetadataEndpoint: String = "https://tools.zeno.fm/api/metadata",
    val sendCoverArt: Boolean = true,
    val metadataTemplate: String = "{artist} - {title}"
) {
    fun formatSongTitle(title: String, artist: String, album: String? = null): String {
        val cleanTitle = title.trim().ifEmpty { "Unknown Title" }
        val cleanArtist = artist.trim().ifEmpty { "Unknown Artist" }
        val cleanAlbum = album?.trim().orEmpty()
        return metadataTemplate
            .replace("{title}", cleanTitle)
            .replace("{artist}", cleanArtist)
            .replace("{album}", cleanAlbum)
            .trim()
            .ifEmpty { "$cleanArtist - $cleanTitle" }
    }

    fun isConfigured(): Boolean {
        return when (mode) {
            IcecastMode.ICECAST -> serverUrl.isNotBlank() && mountPoint.isNotBlank()
            IcecastMode.ZENO_FM -> zenoStationId.isNotBlank()
        }
    }

    companion object {
        const val PREFS_NAME = "icecast_radio_prefs"
        private const val KEY_ENABLED = "icecast_enabled"
        private const val KEY_MODE = "icecast_mode"
        private const val KEY_SERVER_URL = "icecast_server_url"
        private const val KEY_MOUNT_POINT = "icecast_mount_point"
        private const val KEY_USERNAME = "icecast_username"
        private const val KEY_PASSWORD = "icecast_password"
        private const val KEY_ZENO_API_KEY = "zeno_api_key"
        private const val KEY_ZENO_STATION_ID = "zeno_station_id"
        private const val KEY_ZENO_METADATA_ENDPOINT = "zeno_metadata_endpoint"
        private const val KEY_SEND_COVER_ART = "icecast_send_cover_art"
        private const val KEY_METADATA_TEMPLATE = "icecast_metadata_template"

        private fun prefs(context: Context): SharedPreferences =
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun load(context: Context): IcecastStreamConfig {
            val p = prefs(context)
            return IcecastStreamConfig(
                enabled = p.getBoolean(KEY_ENABLED, false),
                mode = IcecastMode.fromId(p.getString(KEY_MODE, IcecastMode.ICECAST.id)),
                serverUrl = p.getString(KEY_SERVER_URL, "").orEmpty(),
                mountPoint = p.getString(KEY_MOUNT_POINT, "/stream").orEmpty().ifBlank { "/stream" },
                username = p.getString(KEY_USERNAME, "admin").orEmpty().ifBlank { "admin" },
                password = p.getString(KEY_PASSWORD, "").orEmpty(),
                zenoApiKey = p.getString(KEY_ZENO_API_KEY, "").orEmpty(),
                zenoStationId = p.getString(KEY_ZENO_STATION_ID, "").orEmpty(),
                zenoMetadataEndpoint = p.getString(KEY_ZENO_METADATA_ENDPOINT, "https://tools.zeno.fm/api/metadata")
                    .orEmpty()
                    .ifBlank { "https://tools.zeno.fm/api/metadata" },
                sendCoverArt = p.getBoolean(KEY_SEND_COVER_ART, true),
                metadataTemplate = p.getString(KEY_METADATA_TEMPLATE, "{artist} - {title}")
                    .orEmpty()
                    .ifBlank { "{artist} - {title}" }
            )
        }

        fun save(context: Context, config: IcecastStreamConfig) {
            prefs(context).edit {
                putBoolean(KEY_ENABLED, config.enabled)
                putString(KEY_MODE, config.mode.id)
                putString(KEY_SERVER_URL, config.serverUrl.trim().trimEnd('/'))
                putString(
                    KEY_MOUNT_POINT,
                    config.mountPoint.trim().let { if (it.startsWith("/")) it else "/$it" }
                )
                putString(KEY_USERNAME, config.username.trim().ifBlank { "admin" })
                putString(KEY_PASSWORD, config.password)
                putString(KEY_ZENO_API_KEY, config.zenoApiKey.trim())
                putString(KEY_ZENO_STATION_ID, config.zenoStationId.trim())
                putString(
                    KEY_ZENO_METADATA_ENDPOINT,
                    config.zenoMetadataEndpoint.trim().trimEnd('/').ifBlank { "https://tools.zeno.fm/api/metadata" }
                )
                putBoolean(KEY_SEND_COVER_ART, config.sendCoverArt)
                putString(KEY_METADATA_TEMPLATE, config.metadataTemplate.trim().ifBlank { "{artist} - {title}" })
            }
        }
    }
}
