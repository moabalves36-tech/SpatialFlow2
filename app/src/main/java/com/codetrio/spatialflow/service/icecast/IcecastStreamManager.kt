package com.codetrio.spatialflow.service.icecast

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.media3.common.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class IcecastConnectionState {
    IDLE,
    SENDING,
    CONNECTED,
    ERROR
}

data class IcecastStatus(
    val state: IcecastConnectionState = IcecastConnectionState.IDLE,
    val lastMessage: String = "Pronto para transmitir",
    val lastSong: String = "",
    val lastArtworkUrl: String = "",
    val lastUpdatedMs: Long = 0L
)

/**
 * Manages sending now-playing metadata and cover art from SpatialFlow
 * to an Icecast server or the tools.zeno.fm metadata API.
 */
object IcecastStreamManager {
    private const val TAG = "IcecastStreamManager"
    private const val CONNECT_TIMEOUT_MS = 8000
    private const val READ_TIMEOUT_MS = 8000

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _status = MutableStateFlow(IcecastStatus())
    val status: StateFlow<IcecastStatus> = _status.asStateFlow()

    @Volatile
    private var lastSentSignature: String = ""

    fun notifyTrackChanged(context: Context, mediaItem: MediaItem?) {
        if (mediaItem == null) return
        val appContext = context.applicationContext
        val config = IcecastStreamConfig.load(appContext)
        if (!config.enabled || !config.isConfigured()) return

        val metadata = mediaItem.mediaMetadata
        val title = metadata.title?.toString().orEmpty()
        val artist = metadata.artist?.toString().orEmpty()
        val album = metadata.albumTitle?.toString()
        val artworkUrl = metadata.artworkUri?.toString()
            ?.takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

        if (title.isBlank() && artist.isBlank()) return

        val signature = "${config.mode.id}|${config.serverUrl}|${config.mountPoint}|${config.zenoStationId}|$artist|$title|$artworkUrl"
        if (signature == lastSentSignature) return
        lastSentSignature = signature

        scope.launch {
            sendMetadataInternal(config, title, artist, album, artworkUrl)
        }
    }

    suspend fun testConnection(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val config = IcecastStreamConfig.load(context.applicationContext)
        if (!config.isConfigured()) {
            return@withContext Result.failure(
                IllegalStateException(
                    if (config.mode == IcecastMode.ICECAST) {
                        "Configure a URL do servidor Icecast e o mount point."
                    } else {
                        "Configure o Station ID do tools.zeno.fm."
                    }
                )
            )
        }
        sendMetadataInternal(
            config = config,
            title = "Teste de Conexao",
            artist = "SpatialFlow Radio",
            album = "Icecast Stream",
            artworkUrl = null
        )
    }

    private fun sendMetadataInternal(
        config: IcecastStreamConfig,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?
    ): Result<String> {
        val formattedSong = config.formatSongTitle(title, artist, album)
        _status.value = _status.value.copy(
            state = IcecastConnectionState.SENDING,
            lastMessage = "Enviando metadados: $formattedSong",
            lastSong = formattedSong,
            lastArtworkUrl = artworkUrl.orEmpty()
        )

        return try {
            val message = when (config.mode) {
                IcecastMode.ICECAST -> sendToIcecast(config, formattedSong, artworkUrl)
                IcecastMode.ZENO_FM -> sendToZenoFm(config, formattedSong, title, artist, album, artworkUrl)
            }
            _status.value = IcecastStatus(
                state = IcecastConnectionState.CONNECTED,
                lastMessage = message,
                lastSong = formattedSong,
                lastArtworkUrl = artworkUrl.orEmpty(),
                lastUpdatedMs = System.currentTimeMillis()
            )
            Result.success(message)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to update Icecast/Zeno metadata", e)
            val errMsg = e.message ?: e.javaClass.simpleName
            _status.value = _status.value.copy(
                state = IcecastConnectionState.ERROR,
                lastMessage = "Erro: $errMsg",
                lastUpdatedMs = System.currentTimeMillis()
            )
            Result.failure(e)
        }
    }

    private fun sendToIcecast(
        config: IcecastStreamConfig,
        song: String,
        artworkUrl: String?
    ): String {
        val baseUrl = config.serverUrl.trim().trimEnd('/')
        val mount = config.mountPoint.trim().let { if (it.startsWith("/")) it else "/$it" }
        val encodedMount = URLEncoder.encode(mount, StandardCharsets.UTF_8.name())
        val encodedSong = URLEncoder.encode(song, StandardCharsets.UTF_8.name())

        val urlBuilder = StringBuilder("$baseUrl/admin/metadata?mount=$encodedMount&mode=updinfo&song=$encodedSong")
        if (config.sendCoverArt && !artworkUrl.isNullOrBlank()) {
            val encodedArt = URLEncoder.encode(artworkUrl, StandardCharsets.UTF_8.name())
            urlBuilder.append("&artwork=").append(encodedArt)
        }

        val conn = (URL(urlBuilder.toString()).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", "SpatialFlow-Icecast/1.0")
            if (config.password.isNotEmpty()) {
                val credentials = "${config.username}:${config.password}"
                val encodedAuth = Base64.encodeToString(
                    credentials.toByteArray(StandardCharsets.UTF_8),
                    Base64.NO_WRAP
                )
                setRequestProperty("Authorization", "Basic $encodedAuth")
            }
        }

        return try {
            val code = conn.responseCode
            if (code in 200..299) {
                val artNote = if (config.sendCoverArt && !artworkUrl.isNullOrBlank()) " (com capa)" else ""
                "Icecast atualizado (HTTP $code)$artNote"
            } else {
                val errBody = conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(160).orEmpty()
                throw IllegalStateException("Icecast respondeu HTTP $code ${errBody.trim()}")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun sendToZenoFm(
        config: IcecastStreamConfig,
        song: String,
        title: String,
        artist: String,
        album: String?,
        artworkUrl: String?
    ): String {
        val baseEndpoint = config.zenoMetadataEndpoint.trim().trimEnd('/')
            .ifBlank { "https://tools.zeno.fm/api/metadata" }
        val stationId = config.zenoStationId.trim()
        val endpoint = if (baseEndpoint.contains("{stationId}")) {
            baseEndpoint.replace("{stationId}", URLEncoder.encode(stationId, StandardCharsets.UTF_8.name()))
        } else {
            "$baseEndpoint/${URLEncoder.encode(stationId, StandardCharsets.UTF_8.name())}"
        }

        val payload = JSONObject().apply {
            put("stationId", stationId)
            put("song", song)
            put("streamTitle", song)
            put("title", title.ifBlank { song })
            put("artist", artist)
            if (!album.isNullOrBlank()) put("album", album)
            if (config.sendCoverArt && !artworkUrl.isNullOrBlank()) {
                put("artwork", artworkUrl)
                put("cover", artworkUrl)
                put("artworkUrl", artworkUrl)
            }
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SpatialFlow-ZenoFM/1.0")
            if (config.zenoApiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${config.zenoApiKey.trim()}")
                setRequestProperty("X-API-Key", config.zenoApiKey.trim())
            }
        }

        return try {
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(payload.toString())
                writer.flush()
            }
            val code = conn.responseCode
            if (code in 200..299) {
                val artNote = if (config.sendCoverArt && !artworkUrl.isNullOrBlank()) " (com capa)" else ""
                "tools.zeno.fm atualizado (HTTP $code)$artNote"
            } else {
                val errBody = conn.errorStream?.bufferedReader()?.use { it.readText() }?.take(160).orEmpty()
                throw IllegalStateException("tools.zeno.fm respondeu HTTP $code ${errBody.trim()}")
            }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Fetches the current now-playing metadata from tools.zeno.fm API for a station ID.
     */
    suspend fun fetchZenoNowPlaying(context: Context): Result<String> = withContext(Dispatchers.IO) {
        val config = IcecastStreamConfig.load(context.applicationContext)
        val stationId = config.zenoStationId.trim()
        if (stationId.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Informe o Station ID do tools.zeno.fm."))
        }
        val baseEndpoint = config.zenoMetadataEndpoint.trim().trimEnd('/')
            .ifBlank { "https://tools.zeno.fm/api/metadata" }
        val url = if (baseEndpoint.contains("{stationId}")) {
            baseEndpoint.replace("{stationId}", URLEncoder.encode(stationId, StandardCharsets.UTF_8.name()))
        } else {
            "$baseEndpoint/${URLEncoder.encode(stationId, StandardCharsets.UTF_8.name())}"
        }

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SpatialFlow-ZenoFM/1.0")
            if (config.zenoApiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${config.zenoApiKey.trim()}")
            }
        }

        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("HTTP $code: ${body.take(160)}"))
            }
            val parsed = runCatching {
                val json = JSONObject(body)
                json.optString("streamTitle")
                    .ifBlank { json.optString("song") }
                    .ifBlank {
                        val a = json.optString("artist")
                        val t = json.optString("title")
                        listOf(a, t).filter { it.isNotBlank() }.joinToString(" - ")
                    }
                    .ifBlank { body.take(160) }
            }.getOrDefault(body.take(160))
            Result.success(parsed)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn.disconnect()
        }
    }
}
