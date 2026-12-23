package dev.figueiredocn.trilha.offline

import android.app.Notification
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.PlatformScheduler
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import dev.figueiredocn.trilha.R
import dev.figueiredocn.trilha.data.AppData
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.data.Track
import dev.figueiredocn.trilha.player.AudioPipeline
import dev.figueiredocn.trilha.player.Tracks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/** Estado de uma música baixada (ou baixando) para ouvir offline. */
data class DlState(val state: Int, val percent: Float, val bytes: Long) {
    val done get() = state == 3          // Download.STATE_COMPLETED
    val active get() = state == 0 || state == 2 || state == 5 || state == 7 // na fila, baixando, reiniciando
    val failed get() = state == 4
}

/**
 * Playlists offline: baixa só o áudio para um cache permanente dentro do app
 * (files/offline). O player lê dali primeiro, então tocam sem internet.
 */
@OptIn(UnstableApi::class)
object Downloads {
    const val CHANNEL = "trilha_downloads"
    @Volatile private var manager: DownloadManager? = null
    private val _states = MutableStateFlow<Map<String, DlState>>(emptyMap())
    val states: StateFlow<Map<String, DlState>> = _states

    fun manager(context: Context): DownloadManager = manager ?: synchronized(this) {
        manager ?: run {
            val app = context.applicationContext
            val store = Store.get(app)
            val upstream = AudioPipeline.youtubeFactory(app, { store.settings.offlineLowQuality }, useUrlCache = false)
            DownloadManager(app, AudioPipeline.database(app), AudioPipeline.downloadCache(app), upstream, Executors.newFixedThreadPool(2)).apply {
                maxParallelDownloads = 2
                requirements = requirementsFor(store.settings.offlineWifiOnly)
                addListener(object : DownloadManager.Listener {
                    override fun onDownloadChanged(dm: DownloadManager, download: Download, finalException: Exception?) = refresh()
                    override fun onDownloadRemoved(dm: DownloadManager, download: Download) = refresh()
                    override fun onIdle(dm: DownloadManager) = refresh()
                })
            }.also { manager = it }
        }
    }

    fun requirementsFor(wifiOnly: Boolean) =
        Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)

    /** Relê o andamento de todos os downloads (chamar de tempos em tempos enquanto baixa). */
    fun refresh() {
        val dm = manager ?: return
        val map = HashMap<String, DlState>()
        runCatching {
            dm.downloadIndex.getDownloads().use { c ->
                while (c.moveToNext()) {
                    val d = c.download
                    map[d.request.id] = DlState(d.state, d.percentDownloaded.coerceAtLeast(0f), d.bytesDownloaded)
                }
            }
            for (d in dm.currentDownloads) map[d.request.id] = DlState(d.state, d.percentDownloaded.coerceAtLeast(0f), d.bytesDownloaded)
        }
        _states.value = map
    }

    fun isDownloaded(id: String) = _states.value[id]?.state == Download.STATE_COMPLETED

    fun usedBytes(): Long = _states.value.values.filter { it.state == Download.STATE_COMPLETED }.sumOf { it.bytes }

    /**
     * Deixa os downloads iguais às playlists marcadas como offline:
     * baixa o que falta e remove o que não está em nenhuma delas.
     */
    fun sync(context: Context, data: AppData) {
        val app = context.applicationContext
        manager(app)
        refresh()
        val wanted = LinkedHashMap<String, Track>()
        for (name in data.offline) data.playlists[name]?.forEach { wanted.putIfAbsent(it.id, it) }
        val have = _states.value
        for ((id, t) in wanted) {
            val st = have[id]?.state
            if (st == null || st == Download.STATE_FAILED || st == Download.STATE_REMOVING) {
                val req = DownloadRequest.Builder(id, Tracks.uriFor(id))
                    .setCustomCacheKey(id)
                    .setData(t.title.toByteArray())
                    .build()
                runCatching { DownloadService.sendAddDownload(app, OfflineService::class.java, req, false) }
            }
        }
        for (id in have.keys) if (id !in wanted) {
            runCatching { DownloadService.sendRemoveDownload(app, OfflineService::class.java, id, false) }
        }
    }

    fun setWifiOnly(context: Context, wifiOnly: Boolean) {
        runCatching {
            DownloadService.sendSetRequirements(context.applicationContext, OfflineService::class.java, requirementsFor(wifiOnly), false)
        }
    }

    fun removeAll(context: Context) {
        runCatching { DownloadService.sendRemoveAllDownloads(context.applicationContext, OfflineService::class.java, false) }
    }
}

/** Serviço que faz os downloads em segundo plano, com o progresso na notificação. */
@OptIn(UnstableApi::class)
class OfflineService : DownloadService(
    NOTIFICATION_ID, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
    Downloads.CHANNEL, R.string.downloads_channel, R.string.downloads_channel_desc,
) {
    override fun getDownloadManager(): DownloadManager = Downloads.manager(this)

    override fun getScheduler(): Scheduler = PlatformScheduler(this, JOB_ID)

    override fun getForegroundNotification(downloads: MutableList<Download>, notMetRequirements: Int): Notification =
        DownloadNotificationHelper(this, Downloads.CHANNEL).buildProgressNotification(
            this, R.drawable.ic_notification, null,
            if (notMetRequirements != 0) "Esperando Wi-Fi para baixar as músicas" else "Baixando músicas para ouvir offline",
            downloads, notMetRequirements,
        )

    companion object {
        private const val NOTIFICATION_ID = 7001
        private const val JOB_ID = 7002
    }
}
