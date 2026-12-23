package dev.figueiredocn.trilha.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.net.Net
import dev.figueiredocn.trilha.yt.UrlCache
import dev.figueiredocn.trilha.yt.YouTube
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/**
 * Caminho do áudio:  trilha://yt/<id>  →  (cache local)  →  endereço real do YouTube.
 * O endereço só é descoberto quando o player precisa (ou antes, pelo pré-carregamento).
 */
@OptIn(UnstableApi::class)
object AudioPipeline {
    const val CACHE_MB = 400L
    @Volatile private var cache: SimpleCache? = null

    @Volatile private var db: StandaloneDatabaseProvider? = null
    @Volatile private var downloads: SimpleCache? = null

    fun database(context: Context): StandaloneDatabaseProvider = db ?: synchronized(this) {
        db ?: StandaloneDatabaseProvider(context.applicationContext).also { db = it }
    }

    /** Cache temporário (músicas ouvidas), apagado sozinho quando passa de 400 MB. */
    fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "audio"),
            LeastRecentlyUsedCacheEvictor(CACHE_MB * 1024 * 1024),
            database(context),
        ).also { cache = it }
    }

    /** Músicas baixadas para ouvir offline: permanentes, só saem quando o usuário remove. */
    fun downloadCache(context: Context): SimpleCache = downloads ?: synchronized(this) {
        downloads ?: SimpleCache(
            File(context.filesDir, "offline"),
            NoOpCacheEvictor(),
            database(context),
        ).also { downloads = it }
    }

    fun isCached(context: Context, id: String): Boolean = runCatching {
        val c = cache(context)
        val len = androidx.media3.datasource.cache.ContentMetadata.getContentLength(c.getContentMetadata(id))
        len > 0 && c.isCached(id, 0, len)
    }.getOrDefault(false)

    /** A música está inteira nas baixadas (toca sem internet)? */
    fun isDownloaded(context: Context, id: String): Boolean = runCatching {
        val c = downloadCache(context)
        val len = androidx.media3.datasource.cache.ContentMetadata.getContentLength(c.getContentMetadata(id))
        len > 0 && c.isCached(id, 0, len)
    }.getOrDefault(false)

    fun isMetered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm?.isActiveNetworkMetered ?: true
    }

    fun lowQualityNow(context: Context): Boolean =
        Store.get(context).settings.dataSaver && isMetered(context)

    /** Pede o áudio ao YouTube (trilha://yt/<id> → endereço real). [low] decide a qualidade. */
    fun youtubeFactory(
        context: Context,
        low: () -> Boolean,
        useUrlCache: Boolean = true,
        beforeResolve: (() -> Unit)? = null,
        patientOnBot: Boolean = false,
    ): ResolvingDataSource.Factory {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Net.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        return ResolvingDataSource.Factory(http) { spec ->
            val uri = spec.uri
            if (uri.scheme == Tracks.SCHEME) {
                val id = uri.lastPathSegment ?: throw IOException("id ausente")
                val url = resolvePatiently(id, low, useUrlCache, beforeResolve, patientOnBot)
                youtubeSpec(spec, url)
            } else spec
        }
    }

    /** Esperas silenciosas quando o YouTube pede verificação (o player só parece carregando). */
    private val BOT_WAITS = longArrayOf(10_000, 30_000, 60_000)

    private fun resolvePatiently(
        id: String, low: () -> Boolean, useUrlCache: Boolean,
        beforeResolve: (() -> Unit)?, patient: Boolean,
    ): String {
        var attempt = 0
        while (true) {
            try {
                if (!(useUrlCache && UrlCache.has(id))) beforeResolve?.invoke()
                return if (useUrlCache) UrlCache.resolve(id, low()) else YouTube.audioUrl(id, low())
            } catch (e: Exception) {
                val bot = PlayerErrors.classify(e) == FailKind.BOT
                if (bot) BotGate.trip(10)
                // Espera e tenta de novo só se não houver música baixada à frente para tocar no lugar
                if (!bot || !patient || attempt >= BOT_WAITS.size || BotGate.hasLocalAhead()) {
                    throw TrilhaPlaybackException(PlayerErrors.friendly(e), e)
                }
                try {
                    Thread.sleep(BOT_WAITS[attempt++]) // se o usuário trocar de música, o carregamento é interrompido aqui
                } catch (ie: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw java.io.InterruptedIOException("troca de música")
                }
            }
        }
    }

    /**
     * Leitura do player: primeiro as músicas baixadas (offline), depois o cache temporário,
     * e só então a internet.
     */
    fun dataSourceFactory(context: Context): CacheDataSource.Factory {
        val app = context.applicationContext
        return CacheDataSource.Factory()
            .setCache(downloadCache(app))
            .setCacheWriteDataSinkFactory(null) // só lê; quem grava aqui é o gerenciador de downloads
            .setUpstreamDataSourceFactory(streamingFactory(app))
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun streamingFactory(context: Context, patient: Boolean = true): CacheDataSource.Factory {
        val app = context.applicationContext
        return CacheDataSource.Factory()
            .setCache(cache(app))
            .setUpstreamDataSourceFactory(youtubeFactory(app, { lowQualityNow(app) }, patientOnBot = patient))
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private val requestNumber = AtomicLong(0)
    private val POST_BODY = byteArrayOf(0x78, 0)

    /**
     * Pedido ao servidor de vídeo do YouTube do mesmo jeito que o NewPipe faz:
     * POST com corpo "x\0", parâmetro rn, User-Agent do cliente que gerou o endereço
     * e cabeçalhos de navegador para endereços do cliente WEB.
     */
    private fun youtubeSpec(spec: DataSpec, url: String): DataSpec {
        var finalUrl = url
        val headers = HashMap(spec.httpRequestHeaders)
        if (Uri.parse(url).path?.startsWith("/videoplayback") == true) {
            if (!url.contains("&rn=")) finalUrl += "&rn=" + requestNumber.getAndIncrement()
            if (YoutubeParsingHelper.isWebStreamingUrl(url)) {
                headers["Origin"] = "https://www.youtube.com"
                headers["Referer"] = "https://www.youtube.com"
                headers["Sec-Fetch-Dest"] = "empty"
                headers["Sec-Fetch-Mode"] = "cors"
                headers["Sec-Fetch-Site"] = "cross-site"
            }
            headers["User-Agent"] = if (YoutubeParsingHelper.isVisionOsStreamingUrl(url))
                YoutubeParsingHelper.getVisionOsUserAgent(null) else Net.USER_AGENT
            return spec.buildUpon()
                .setUri(Uri.parse(finalUrl))
                .setHttpMethod(DataSpec.HTTP_METHOD_POST)
                .setHttpBody(POST_BODY)
                .setHttpRequestHeaders(headers)
                .build()
        }
        return spec.withUri(Uri.parse(finalUrl))
    }

    /** Baixa o áudio inteiro para o cache (troca instantânea). Bloqueante. */
    fun precache(context: Context, id: String) {
        if (BotGate.active) return // durante o bloqueio, nada de pedidos extras
        val ds = streamingFactory(context, patient = false).createDataSource()
        val spec = DataSpec.Builder().setUri(Tracks.uriFor(id)).setKey(id).build()
        CacheWriter(ds, spec, null, null).cache()
    }

    fun cachedBytes(context: Context): Long = cache(context).cacheSpace

    fun clear(context: Context) {
        val c = cache(context)
        for (key in c.keys.toList()) c.removeResource(key)
    }
}
