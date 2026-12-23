package dev.figueiredocn.trilha.player

import dev.figueiredocn.trilha.net.Net
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.net.URLEncoder

/**
 * Trechos sem música (introduções, falas, cenas extras) marcados pela comunidade no
 * SponsorBlock (https://sponsor.ajay.app), categoria "music_offtopic". Só o ID do vídeo é enviado.
 */
object SponsorBlock {
    @Serializable
    data class Segment(val segment: List<Double>, val category: String = "")

    private val json = Json { ignoreUnknownKeys = true }

    /** Bloqueante. Lista de (início, fim) em milissegundos; vazia se não houver. */
    fun segments(videoId: String): List<Pair<Long, Long>> {
        val cats = URLEncoder.encode("[\"music_offtopic\"]", "UTF-8")
        val req = Request.Builder()
            .url("https://sponsor.ajay.app/api/skipSegments?videoID=$videoId&categories=$cats")
            .header("User-Agent", "Trilha-Android")
            .build()
        Net.client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) return emptyList() // 404 = nenhum trecho marcado
            val body = r.body?.string() ?: return emptyList()
            return json.decodeFromString<List<Segment>>(body)
                .mapNotNull { s -> if (s.segment.size >= 2) (s.segment[0] * 1000).toLong() to (s.segment[1] * 1000).toLong() else null }
                .filter { it.second - it.first >= 1_000 }
                .sortedBy { it.first }
        }
    }
}
