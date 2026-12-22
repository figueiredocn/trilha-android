package dev.figueiredocn.trilha.yt

import dev.figueiredocn.trilha.data.Track
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.util.concurrent.ConcurrentHashMap

/** Tudo que fala com o YouTube. Funções bloqueantes: chame fora da thread principal. */
object YouTube {
    private val service get() = ServiceList.YouTube

    fun watchUrl(id: String) = "https://www.youtube.com/watch?v=$id"

    fun isLink(text: String): Boolean {
        val t = text.lowercase()
        return "youtube.com/" in t || "youtu.be/" in t
    }

    private fun idOf(url: String): String? =
        runCatching { service.streamLHFactory.getId(url) }.getOrNull()

    private fun StreamInfoItem.toTrack(): Track? {
        val id = idOf(url) ?: return null
        return Track(id, name ?: id, uploaderName ?: "", duration.takeIf { it > 0 })
    }

    fun search(query: String): List<Track> {
        val handler = service.searchQHFactory.fromQuery(
            query, listOf(YoutubeSearchQueryHandlerFactory.VIDEOS), "")
        return SearchInfo.getInfo(service, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .mapNotNull { it.toTrack() }
    }

    /** Link de vídeo → [música]; link de playlist → [músicas] (até [max]). */
    fun resolveLink(url: String, max: Int = 200): List<Track> {
        val clean = url.trim()
        if ("list=" in clean) {
            runCatching {
                val info = PlaylistInfo.getInfo(service, clean)
                val out = info.relatedItems.mapNotNull { it.toTrack() }.toMutableList()
                var page = info.nextPage
                while (page != null && out.size < max) {
                    val more = PlaylistInfo.getMoreItems(service, clean, page)
                    out += more.items.mapNotNull { it.toTrack() }
                    page = more.nextPage
                }
                if (out.isNotEmpty()) return out.take(max)
            }
        }
        val s = StreamInfo.getInfo(service, clean)
        return listOf(Track(s.id, s.name, s.uploaderName ?: "", s.duration.takeIf { it > 0 }))
    }

    /** "Mix" automático do YouTube (playlist RD<id>) = músicas parecidas. */
    fun radio(id: String): List<Track> {
        val info = PlaylistInfo.getInfo(service, "https://www.youtube.com/watch?v=$id&list=RD$id")
        return info.relatedItems.mapNotNull { it.toTrack() }.filter { it.id != id }
    }

    /** Endereço direto do áudio. [low] = menor qualidade (economia de dados). */
    fun audioUrl(id: String, low: Boolean): String {
        val info = StreamInfo.getInfo(service, watchUrl(id))
        val streams = info.audioStreams.filter {
            it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
        }
        require(streams.isNotEmpty()) { "Nenhum áudio disponível para este vídeo" }
        val m4a = streams.filter { it.format == MediaFormat.M4A }.ifEmpty { streams }
        val chosen = if (low) m4a.minBy { it.averageBitrate } else m4a.maxBy { it.averageBitrate }
        return chosen.content
    }
}

/** Endereços de áudio já resolvidos (o YouTube os aceita por ~6 h; usamos 3 h). */
object UrlCache {
    private const val TTL = 3 * 3600_000L
    private val map = ConcurrentHashMap<String, Pair<String, Long>>()
    private val locks = ConcurrentHashMap<String, Any>()

    private fun fresh(id: String): String? {
        val e = map[id] ?: return null
        return if (System.currentTimeMillis() - e.second < TTL) e.first else { map.remove(id); null }
    }

    fun resolve(id: String, low: Boolean): String {
        fresh(id)?.let { return it }
        synchronized(locks.getOrPut(id) { Any() }) {
            fresh(id)?.let { return it }
            val url = YouTube.audioUrl(id, low)
            map[id] = url to System.currentTimeMillis()
            if (map.size > 80) map.keys.firstOrNull()?.let { map.remove(it) }
            return url
        }
    }

    fun has(id: String) = fresh(id) != null
    fun invalidate(id: String) { map.remove(id) }
}
