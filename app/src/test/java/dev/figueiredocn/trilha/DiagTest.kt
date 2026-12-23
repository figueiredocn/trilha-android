package dev.figueiredocn.trilha

import dev.figueiredocn.trilha.net.Net
import dev.figueiredocn.trilha.net.OkHttpDownloader
import dev.figueiredocn.trilha.yt.YouTube
import okhttp3.Request
import org.junit.Assume
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.io.File

/** Diagnóstico de reprodução (só roda com TRILHA_DIAG=1, no GitHub Actions). */
class DiagTest {
    private val out = StringBuilder()
    private fun log(s: String) { println(s); out.appendLine(s) }

    @Test
    fun diagnostico() {
        Assume.assumeTrue(System.getenv("TRILHA_DIAG") == "1")
        NewPipe.init(OkHttpDownloader(Net.client), Localization("pt", "BR"), ContentCountry("BR"))
        val queries = (System.getenv("TRILHA_DIAG_QUERIES") ?: "System Of A Down Aerials Official HD Video|lofi hip hop").split("|")
        for (q in queries) {
            log("\n===== BUSCA: $q")
            val t = runCatching { YouTube.search(q).firstOrNull() }.onFailure { log("busca falhou: $it") }.getOrNull() ?: continue
            log("1º resultado: ${t.id} | ${t.title} | ${t.duration}s")
            try {
                val info = StreamInfo.getInfo(ServiceList.YouTube, YouTube.watchUrl(t.id))
                log("audioStreams: ${info.audioStreams.size} | videoOnly: ${info.videoOnlyStreams.size} | hls: ${info.hlsUrl.isNotEmpty()} | dash: ${info.dashMpdUrl.isNotEmpty()}")
                for (a in info.audioStreams) {
                    val u = a.content
                    val c = Regex("[?&]c=([^&]+)").find(u)?.groupValues?.get(1)
                    log("  - ${a.format} ${a.averageBitrate}kbps itag=${a.itag} delivery=${a.deliveryMethod} isUrl=${a.isUrl} c=$c host=${u.substringAfter("://").substringBefore("/")}")
                }
            } catch (e: Throwable) { log("StreamInfo FALHOU: ${e.javaClass.name}: ${e.message}"); continue }
            val url = try { YouTube.audioUrl(t.id, false) } catch (e: Throwable) { log("audioUrl FALHOU: ${e.javaClass.name}: ${e.message}"); continue }
            for ((nome, ua) in listOf("UA do app" to Net.USER_AGENT, "sem UA" to null)) {
                for (range in listOf("bytes=0-65535", "bytes=0-")) {
                    try {
                        val b = Request.Builder().url(url).header("Range", range)
                        if (ua != null) b.header("User-Agent", ua)
                        Net.client.newCall(b.build()).execute().use { r ->
                            val n = r.body?.byteStream()?.let { s -> val buf = ByteArray(65536); var tot = 0; while (tot < 65536) { val k = s.read(buf, 0, 65536 - tot); if (k < 0) break; tot += k }; tot } ?: 0
                            log("  GET [$nome, $range] -> HTTP ${r.code} ${r.header("Content-Type")} len=${r.header("Content-Length")} lidos=$n")
                        }
                    } catch (e: Throwable) { log("  GET [$nome, $range] -> ERRO ${e.javaClass.simpleName}: ${e.message}") }
                }
            }
        }
        File(System.getProperty("user.dir"), "build/diag.txt").apply { parentFile?.mkdirs() }.writeText(out.toString())
    }
}
