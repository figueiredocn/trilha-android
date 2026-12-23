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
import dev.figueiredocn.trilha.player.BotGate
import dev.figueiredocn.trilha.player.FailKind
import dev.figueiredocn.trilha.player.PlayerErrors
import dev.figueiredocn.trilha.player.Tracks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors

/** Estado de uma música baixada (ou baixando) para ouvir offline. */
data class DlState(val state: Int, val percent: Float, val bytes: Long) {
    val done get() = state == 3          // Download.STATE_COMPLETED
    val active get() = state == 0 || state == 2 || state == 7 // na fila, baixando, reiniciando
    val queued get() = state == 0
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
            // Um download por vez e poucas tentativas: pedir vários endereços ao YouTube de uma vez
            // faz ele exigir "não sou um robô" (inclusive para a música que está tocando).
            // Na qualidade normal, reaproveita o endereço que o player já pediu.
            val upstream = AudioPipeline.youtubeFactory(app, { store.settings.offlineLowQuality }, useUrlCache = !store.settings.offlineLowQuality, beforeResolve = ::spaceOut)
            DownloadManager(app, AudioPipeline.database(app), AudioPipeline.downloadCache(app), upstream, Executors.newSingleThreadExecutor()).apply {
                maxParallelDownloads = 1
                minRetryCount = 1
                requirements = requirementsFor(store.settings.offlineWifiOnly)
                addListener(object : DownloadManager.Listener {
                    override fun onDownloadChanged(dm: DownloadManager, download: Download, finalException: Exception?) {
                        if (download.state == Download.STATE_FAILED && finalException != null) onFailed(app, download, finalException)
                        refresh()
                    }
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

    // ------------------------------------------------ falhas: registro e nova tentativa sozinha
    private val tries = HashMap<String, Int>()
    private val nextTry = HashMap<String, Long>()
    private const val MAX_TRIES = 4
    @Volatile private var lastResolve = 0L
    @Volatile private var pausedForBot = false

    /** Espaça os pedidos de endereço feitos pelos downloads (no mínimo 8 s entre um e outro). */
    private fun spaceOut() = synchronized(this) {
        val wait = lastResolve + 8_000L - System.currentTimeMillis()
        if (wait > 0) Thread.sleep(wait)
        lastResolve = System.currentTimeMillis()
    }

    /** Pausa os downloads enquanto o YouTube estiver desconfiado (o player tem prioridade). */
    fun pauseForBot(context: Context) {
        if (manager == null || pausedForBot) return
        pausedForBot = true
        runCatching { DownloadService.sendPauseDownloads(context.applicationContext, OfflineService::class.java, false) }
    }

    private fun onFailed(app: Context, d: Download, e: Exception) {
        val title = runCatching { String(d.request.data) }.getOrDefault(d.request.id)
        val kind = PlayerErrors.classify(e)
        val n = synchronized(this) { (tries[d.request.id] ?: 0) + 1 }.also { synchronized(this) { tries[d.request.id] = it } }
        PlayerErrors.log(app, "Baixar \"$title\" (${d.request.id}) tipo=$kind tentativa=$n", e)
        val now = System.currentTimeMillis()
        val wait = when (kind) {
            FailKind.BOT -> { BotGate.trip(15); pauseForBot(app); 15 * 60_000L } // YouTube desconfiou: dá um tempo geral
            FailKind.CONTENT -> Long.MAX_VALUE                               // vídeo restrito: não adianta insistir
            else -> if (n == 1) 60_000L else 5 * 60_000L
        }
        synchronized(this) { nextTry[d.request.id] = if (wait == Long.MAX_VALUE) Long.MAX_VALUE else now + wait }
    }

    /** Falhou, mas ainda vai tentar sozinha (para a tela, conta como "na fila"). */
    fun willRetry(id: String) = _states.value[id]?.failed == true && !gaveUp(id)

    /** Músicas que falharam e não vão mais tentar sozinhas. */
    fun gaveUp(id: String) = synchronized(this) { (tries[id] ?: 0) >= MAX_TRIES || nextTry[id] == Long.MAX_VALUE }

    /** "Tentar de novo" na tela: zera as tentativas das que falharam. */
    fun retryNow(context: Context, data: AppData) {
        synchronized(this) { tries.clear(); nextTry.clear() }
        BotGate.clear()
        resumeIfPaused(context)
        sync(context, data)
    }

    private fun resumeIfPaused(context: Context) {
        if (!pausedForBot) return
        pausedForBot = false
        runCatching { DownloadService.sendResumeDownloads(context.applicationContext, OfflineService::class.java, false) }
    }

    /** Chamado de tempos em tempos com o app aberto: tenta de novo as que falharam, com calma. */
    fun tick(context: Context, data: AppData) {
        val now = System.currentTimeMillis()
        if (data.offline.isEmpty()) return
        if (BotGate.active) { pauseForBot(context); return }
        resumeIfPaused(context)
        val due = _states.value.any { (id, st) ->
            st.failed && !gaveUp(id) && (synchronized(this) { nextTry[id] } ?: 0L) <= now
        }
        if (due) sync(context, data)
    }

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
        for (name in data.offline) data.playlists[name]?.forEach { if (it.id !in data.offlineSkip) wanted.putIfAbsent(it.id, it) }
        val have = _states.value
        for ((id, t) in wanted) {
            val st = have[id]?.state
            val failedDue = st == Download.STATE_FAILED && !gaveUp(id) &&
                (synchronized(this) { nextTry[id] } ?: 0L) <= System.currentTimeMillis() && !BotGate.active
            if (st == null || failedDue) {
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

    // No Android 12+ o sistema não deixa um agendamento em segundo plano abrir este serviço
    // (o app fecharia). Lá, os downloads continuam quando o Trilha é aberto.
    override fun getScheduler(): Scheduler? =
        if (android.os.Build.VERSION.SDK_INT >= 31) null else PlatformScheduler(this, JOB_ID)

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
