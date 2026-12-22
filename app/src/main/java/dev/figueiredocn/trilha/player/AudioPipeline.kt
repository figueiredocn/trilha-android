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
import androidx.media3.datasource.cache.SimpleCache
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.net.Net
import dev.figueiredocn.trilha.yt.UrlCache
import java.io.File

/**
 * Caminho do áudio:  trilha://yt/<id>  →  (cache local)  →  endereço real do YouTube.
 * O endereço só é descoberto quando o player precisa (ou antes, pelo pré-carregamento).
 */
@OptIn(UnstableApi::class)
object AudioPipeline {
    const val CACHE_MB = 400L
    @Volatile private var cache: SimpleCache? = null

    fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "audio"),
            LeastRecentlyUsedCacheEvictor(CACHE_MB * 1024 * 1024),
            StandaloneDatabaseProvider(context),
        ).also { cache = it }
    }

    fun isMetered(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        return cm?.isActiveNetworkMetered ?: true
    }

    fun lowQualityNow(context: Context): Boolean =
        Store.get(context).settings.dataSaver && isMetered(context)

    fun dataSourceFactory(context: Context): CacheDataSource.Factory {
        val app = context.applicationContext
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(Net.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)
        val resolving = ResolvingDataSource.Factory(http) { spec ->
            val uri = spec.uri
            if (uri.scheme == Tracks.SCHEME) {
                val id = uri.lastPathSegment ?: error("id ausente")
                spec.withUri(Uri.parse(UrlCache.resolve(id, lowQualityNow(app))))
            } else spec
        }
        return CacheDataSource.Factory()
            .setCache(cache(app))
            .setUpstreamDataSourceFactory(resolving)
            .setCacheKeyFactory { spec -> spec.key ?: spec.uri.toString() }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    /** Baixa o áudio inteiro para o cache (troca instantânea). Bloqueante. */
    fun precache(context: Context, id: String) {
        val ds = dataSourceFactory(context).createDataSource()
        val spec = DataSpec.Builder().setUri(Tracks.uriFor(id)).setKey(id).build()
        CacheWriter(ds, spec, null, null).cache()
    }

    fun cachedBytes(context: Context): Long = cache(context).cacheSpace

    fun clear(context: Context) {
        val c = cache(context)
        for (key in c.keys.toList()) c.removeResource(key)
    }
}
