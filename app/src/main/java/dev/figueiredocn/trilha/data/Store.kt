package dev.figueiredocn.trilha.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.Executors

const val LIKED = "Curtidas"

@Serializable
data class Track(
    val id: String,
    val title: String,
    val channel: String = "",
    val duration: Long? = null,   // segundos (null = ao vivo / desconhecido)
    val src: String? = null,      // "radio" quando veio do modo rádio
)

@Serializable
data class Settings(
    val preloadUrl: Boolean = true,     // troca rápida: prepara o endereço da próxima
    val preloadAudio: Boolean = true,   // troca rápida: baixa a próxima (só Wi-Fi, até 15 min)
    val radio: Boolean = true,          // modo rádio
    val radioEarly: Boolean = true,     // rádio sem pausa
    val dataSaver: Boolean = false,     // qualidade menor nos dados móveis
    val skipNonMusic: Boolean = true,   // pular partes sem música (SponsorBlock)
    val offlineWifiOnly: Boolean = true,
    val offlineLowQuality: Boolean = false,
    val updateCheck: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val skipVersion: String? = null,
)

@Serializable
data class AppData(
    val version: Int = 1,
    val settings: Settings = Settings(),
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = 0,
    val playlists: Map<String, List<Track>> = mapOf(LIKED to emptyList()),
    val history: List<Track> = emptyList(),
    val queueSource: String = "",                 // "playlist:<nome>", "busca", ""…
    val offline: List<String> = emptyList(),      // playlists baixadas para ouvir offline
    val offlineSkip: List<String> = emptyList(),  // músicas que o usuário tirou do download (ids)
)

/** Formato do dados.json do Trilha para Windows (só o que importamos). */
@Serializable
data class PcData(val playlists: Map<String, List<Track>> = emptyMap())

val AppJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

/** Dados do app em %files%/dados.json, gravados de forma atômica com backup. */
class Store private constructor(context: Context) {
    private val file = File(context.filesDir, "dados.json")
    private val backup = File(context.filesDir, "dados.json.bak")
    private val writer = Executors.newSingleThreadExecutor()
    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data

    val settings: Settings get() = _data.value.settings

    private fun load(): AppData {
        for (f in listOf(file, backup)) {
            try {
                if (f.exists()) {
                    val d = AppJson.decodeFromString(AppData.serializer(), f.readText())
                    return if (LIKED in d.playlists) d else d.copy(playlists = d.playlists + (LIKED to emptyList()))
                }
            } catch (_: Exception) { }
        }
        return AppData()
    }

    fun update(fn: (AppData) -> AppData) {
        val new = _data.updateAndGet(fn)
        writer.execute { write(new) }
    }

    fun updateSettings(fn: (Settings) -> Settings) = update { it.copy(settings = fn(it.settings)) }

    private fun write(d: AppData) {
        try {
            val tmp = File(file.parentFile, "dados.json.tmp")
            tmp.writeText(AppJson.encodeToString(AppData.serializer(), d))
            if (file.exists()) file.copyTo(backup, overwrite = true)
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (_: Exception) { }
    }

    // ---------- atalhos ----------
    fun setQueue(tracks: List<Track>, index: Int) = update { it.copy(queue = tracks, queueIndex = index) }

    fun pushHistory(t: Track) = update { d ->
        d.copy(history = (listOf(t) + d.history.filter { it.id != t.id }).take(200))
    }

    fun addToPlaylist(name: String, t: Track): Boolean {
        var added = false
        update { d ->
            val pl = d.playlists[name].orEmpty()
            if (pl.any { it.id == t.id }) d
            else { added = true; d.copy(playlists = d.playlists + (name to pl + t)) }
        }
        return added
    }

    fun removeFromPlaylist(name: String, index: Int) = update { d ->
        val pl = d.playlists[name].orEmpty().toMutableList()
        if (index in pl.indices) pl.removeAt(index)
        d.copy(playlists = d.playlists + (name to pl))
    }

    fun movePlaylistItem(name: String, from: Int, to: Int) = update { d ->
        val pl = d.playlists[name].orEmpty().toMutableList()
        if (from in pl.indices && to in pl.indices) pl.add(to, pl.removeAt(from))
        d.copy(playlists = d.playlists + (name to pl))
    }

    fun setPlaylistOrder(name: String, tracks: List<Track>) = update { d ->
        if (name in d.playlists) d.copy(playlists = d.playlists + (name to tracks)) else d
    }

    fun setOffline(name: String, on: Boolean) = update { d ->
        val set = d.offline.toMutableList().apply { remove(name); if (on) add(name) }
        // ligar ou desligar a playlist inteira desfaz as remoções individuais dela
        val ids = d.playlists[name].orEmpty().map { it.id }.toSet()
        d.copy(offline = set, offlineSkip = d.offlineSkip.filterNot { it in ids })
    }

    /** Tira (ou devolve) uma música do download, sem mexer na playlist. */
    fun setTrackOffline(id: String, on: Boolean) = update { d ->
        d.copy(offlineSkip = if (on) d.offlineSkip - id else (d.offlineSkip - id) + id)
    }

    fun setQueueSource(src: String) = update { it.copy(queueSource = src) }

    fun createPlaylist(name: String, tracks: List<Track> = emptyList()) =
        update { it.copy(playlists = it.playlists + (name to tracks)) }

    fun deletePlaylist(name: String) = update {
        if (name == LIKED) it else it.copy(playlists = it.playlists - name, offline = it.offline - name)
    }

    /** Importa playlists do Trilha para PC. Junta com as que já existem, sem repetir músicas. */
    fun importPc(json: String): Pair<Int, Int> {
        val pc = AppJson.decodeFromString(PcData.serializer(), json)
        var lists = 0
        var songs = 0
        update { d ->
            val merged = d.playlists.toMutableMap()
            for ((name, tracks) in pc.playlists) {
                val cur = merged[name].orEmpty()
                val ids = cur.map { it.id }.toMutableSet()
                val add = tracks.filter { it.id.isNotBlank() && ids.add(it.id) }
                if (add.isNotEmpty() || name !in merged) lists++
                songs += add.size
                merged[name] = cur + add
            }
            d.copy(playlists = merged)
        }
        return lists to songs
    }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context): Store =
            instance ?: synchronized(this) {
                instance ?: Store(context.applicationContext).also { instance = it }
            }
    }
}
