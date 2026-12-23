package dev.figueiredocn.trilha.player

import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.figueiredocn.trilha.R
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.offline.Downloads
import dev.figueiredocn.trilha.widget.WidgetState
import dev.figueiredocn.trilha.ui.MainActivity
import dev.figueiredocn.trilha.yt.UrlCache
import dev.figueiredocn.trilha.yt.YouTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Serviço de música: mantém o player vivo em segundo plano e com a tela bloqueada,
 * mostra a notificação com controles e atende os botões do fone Bluetooth.
 * Também cuida do modo rádio e da troca rápida (pré-carregamento).
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var prefetchJob: Job? = null
    private var radioJob: Job? = null
    private var playWhenRadioArrives = false
    private val precaching = mutableSetOf<String>()
    private val store by lazy { Store.get(this) }

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(AudioPipeline.dataSourceFactory(this)))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true, // pausa sozinho quando outro app toca ou chega ligação
            )
            .setHandleAudioBecomingNoisy(true) // pausa ao tirar o fone
            .setWakeMode(C.WAKE_MODE_NETWORK)   // segue tocando com a tela apagada
            .build()

        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player)
            .setSessionActivity(open)
            .setCallback(SessionCallback())
            .build()

        val notifications = DefaultMediaNotificationProvider.Builder(this).build()
        notifications.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(notifications)

        restoreQueue()
        player.addListener(listener)

        // timer de sono
        SleepTimer.onFire = { player.pause() }
        SleepTimer.onEndOfTrack = { on -> player.pauseAtEndOfMediaItems = on }

        // pular partes sem música (SponsorBlock) e manter o widget em dia
        scope.launch {
            while (isActive) {
                delay(700)
                checkSkip()
            }
        }
        scope.launch {
            while (isActive) {
                delay(60_000)
                if (player.isPlaying) scheduleWidget(coverChanged = false)
            }
        }
        scheduleWidget(coverChanged = true)

        // Bloqueio do YouTube: o carregamento (em outra linha de execução) consulta esta foto da fila
        BotGate.hasLocalAhead = { localAhead }
        BotGate.onTrip = { scope.launch { dev.figueiredocn.trilha.offline.Downloads.pauseForBot(this@PlaybackService) } }
        scope.launch {
            while (isActive) {
                val ids = snapshotIds() // o player só pode ser lido nesta linha principal
                localAhead = withContext(Dispatchers.IO) { ids.any { AudioPipeline.isDownloaded(this@PlaybackService, it) || AudioPipeline.isCached(this@PlaybackService, it) } }
                delay(3_000)
            }
        }

        // a cada 5 s: perto do fim da música? pré-baixa a próxima
        scope.launch {
            while (isActive) {
                delay(5_000)
                checkAudioPrefetch()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // app fechado na lista de recentes: se não estiver tocando, encerra
        if (!player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        BotGate.hasLocalAhead = { false }
        BotGate.onTrip = {}
        SleepTimer.onFire = null
        SleepTimer.onEndOfTrack = null
        networkCallback?.let { cb -> runCatching { getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(cb) } }
        saveQueue()
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    // ------------------------------------------------------------ fila salva
    private fun restoreQueue() {
        val d = store.data.value
        if (d.queue.isNotEmpty()) {
            player.setMediaItems(d.queue.map(Tracks::toItem), d.queueIndex.coerceIn(0, d.queue.lastIndex), 0)
        }
    }

    private fun saveQueue() {
        val items = (0 until player.mediaItemCount).map { Tracks.fromItem(player.getMediaItemAt(it)) }
        store.setQueue(items, player.currentMediaItemIndex.coerceAtLeast(0))
    }

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            loadSegments(mediaItem?.mediaId)
            scheduleWidget(coverChanged = true)
            saveQueue()
            mediaItem?.let { store.pushHistory(Tracks.fromItem(it)) }
            schedulePrefetch()
            if (isLast() && store.settings.radio && store.settings.radioEarly) fetchRadio(play = false)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            scheduleWidget(coverChanged = false)
            saveQueue()
            schedulePrefetch()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && store.settings.radio) fetchRadio(play = true)
        }

        override fun onPlayerError(error: PlaybackException) = handleError(error)

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) SleepTimer.firedAtEndOfTrack()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            scheduleWidget(coverChanged = false)
            if (isPlaying) {
                // tocou de verdade: zera as contagens de falha
                consecutiveFailures = 0
                noInternetNoticeShown = false
                player.currentMediaItem?.mediaId?.let { attempts.remove(it) }
                waitingNetwork = false
            }
        }
    }

    // ------------------------------------------------------------ pular partes sem música
    private var segments: List<Pair<Long, Long>> = emptyList()
    private var segmentsFor: String? = null
    private var segmentsJob: Job? = null

    private fun loadSegments(id: String?) {
        segmentsJob?.cancel()
        segments = emptyList()
        segmentsFor = id
        if (id == null || !store.settings.skipNonMusic) return
        segmentsJob = scope.launch {
            val list = withContext(Dispatchers.IO) { runCatching { SponsorBlock.segments(id) }.getOrDefault(emptyList()) }
            if (segmentsFor == id) segments = list
        }
    }

    private fun checkSkip() {
        if (!player.isPlaying || segments.isEmpty() || !store.settings.skipNonMusic) return
        val pos = player.currentPosition
        val seg = segments.firstOrNull { pos >= it.first && pos < it.second - 500 } ?: return
        val dur = player.duration
        if (dur != C.TIME_UNSET && seg.second >= dur - 1_000) {
            // o trecho vai até o fim: passa para a próxima
            if (player.hasNextMediaItem()) player.seekToNextMediaItem()
        } else {
            player.seekTo(seg.second)
        }
    }

    // ------------------------------------------------------------ widget
    private var widgetJob: Job? = null
    private var widgetCoverFor: String? = null

    private fun scheduleWidget(coverChanged: Boolean) {
        val needCover = coverChanged || widgetCoverFor != player.currentMediaItem?.mediaId
        widgetJob?.cancel()
        widgetJob = scope.launch {
            delay(300)
            val item = player.currentMediaItem
            val t = item?.let(Tracks::fromItem)
            val nextIdx = player.nextMediaItemIndex
            val next = if (nextIdx != C.INDEX_UNSET) Tracks.fromItem(player.getMediaItemAt(nextIdx)) else null
            val d = store.data.value
            val origin = when {
                t?.src == "radio" -> "MODO RÁDIO"
                d.queueSource.startsWith("playlist:") -> "PLAYLIST " + d.queueSource.removePrefix("playlist:").uppercase()
                else -> ""
            }
            val dur = player.duration
            val ctx = this@PlaybackService
            val cover = if (needCover && t != null) withContext(Dispatchers.IO) { CoverArt.bitmap(ctx, t.id, 320) } else null
            val color = if (t != null) withContext(Dispatchers.IO) { CoverArt.color(ctx, t.id, cover) } else CoverArt.FALLBACK
            val st = WidgetState(
                hasTrack = t != null,
                title = t?.title ?: "",
                artist = t?.channel ?: "",
                playing = player.isPlaying,
                origin = origin,
                nextTitle = next?.title ?: "",
                nextReady = next != null && (UrlCache.has(next.id) || Downloads.isDownloaded(next.id)),
                radio = store.settings.radio,
                progress = if (dur > 0 && dur != C.TIME_UNSET) player.currentPosition.toFloat() / dur else 0f,
                color = color,
                lastTitle = t?.title ?: WidgetState.read(ctx).lastTitle,
            )
            if (needCover) widgetCoverFor = t?.id
            withContext(Dispatchers.IO) { WidgetState.save(ctx, st, cover, coverChanged = needCover) }
        }
    }

    // ------------------------------------------------------------ tratamento de erros
    private val attempts = mutableMapOf<String, Int>()
    private var consecutiveFailures = 0
    private var waitingNetwork = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private var noInternetNoticeShown = false
    @Volatile private var localAhead = false

    private fun snapshotIds(): List<String> =
        (player.currentMediaItemIndex + 1 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }

    /**
     * Erros são resolvidos em silêncio sempre que possível (o usuário não vê nada):
     * endereço vencido → pede outro; sem internet ou YouTube desconfiado → segue pelas músicas
     * baixadas ou já guardadas; vídeo indisponível → pula. Só avisa quando não tem jeito.
     * Tudo fica no registro de erros (Ajustes › Enviar relatório de erros).
     */
    private fun handleError(error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        val id = item.mediaId
        val title = item.mediaMetadata.title?.toString() ?: id
        val kind = PlayerErrors.classify(error)
        val n = (attempts[id] ?: 0) + 1
        attempts[id] = n
        PlayerErrors.log(this, "Tocar \"$title\" ($id) [${error.errorCodeName}] tipo=$kind tentativa=$n", error)
        val position = player.currentPosition

        fun retry(delayMs: Long) {
            UrlCache.invalidate(id)
            scope.launch {
                delay(delayMs)
                if (player.currentMediaItem?.mediaId != id) return@launch
                player.seekTo(player.currentMediaItemIndex, position)
                player.prepare()
                player.play()
            }
        }

        fun jump(index: Int) {
            attempts.remove(id)
            player.seekTo(index, 0)
            player.prepare()
            player.play()
        }

        fun skip(reason: String) {
            consecutiveFailures++
            attempts.remove(id)
            if (consecutiveFailures >= 3) {
                // várias seguidas: para, em vez de "queimar" a fila inteira
                player.pause()
                consecutiveFailures = 0
                PlayerErrors.notify("Não foi possível tocar agora. $reason")
                return
            }
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.prepare()
                player.play()
            } else {
                PlayerErrors.notify("Não deu para tocar “$title”. $reason")
            }
        }

        when (kind) {
            FailKind.EXPIRED -> if (n <= 2) retry(0) else skip(PlayerErrors.friendly(error))
            FailKind.NETWORK -> {
                val local = nextLocal()
                if (local >= 0) { jump(local); return }
                // nada guardado à frente: espera a conexão voltar e continua sozinho
                waitingNetwork = true
                attempts.remove(id)
                if (!noInternetNoticeShown) {
                    noInternetNoticeShown = true
                    PlayerErrors.notify("Sem internet. A música continua quando a conexão voltar.")
                }
                watchNetwork()
            }
            FailKind.BOT -> {
                // o player já esperou em silêncio (parecendo carregar) antes de chegar aqui
                BotGate.trip(10)
                val local = nextLocal()
                when {
                    local >= 0 -> jump(local)
                    n == 1 -> retry(60_000)
                    else -> {
                        attempts.remove(id)
                        player.pause()
                        PlayerErrors.notify("O YouTube está limitando sua conexão agora. Toque em play daqui a alguns minutos ou troque entre Wi-Fi e dados móveis.")
                    }
                }
            }
            FailKind.CONTENT -> skip(PlayerErrors.friendly(error))
            FailKind.OTHER -> if (n == 1) retry(1_500) else skip(PlayerErrors.friendly(error))
        }
    }

    /** Próxima música da fila que toca sem pedir nada ao YouTube (baixada ou já guardada), ou -1. */
    private fun nextLocal(): Int {
        for (i in player.currentMediaItemIndex + 1 until player.mediaItemCount) {
            val mid = player.getMediaItemAt(i).mediaId
            if (AudioPipeline.isDownloaded(this, mid) || AudioPipeline.isCached(this, mid)) return i
        }
        return -1
    }

    private fun hasInternet(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Retoma a música quando a internet voltar. */
    private fun watchNetwork() {
        if (networkCallback != null) return
        val cm = getSystemService(ConnectivityManager::class.java) ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                scope.launch {
                    if (!waitingNetwork) return@launch
                    delay(1_500)
                    waitingNetwork = false
                    player.currentMediaItem?.mediaId?.let { UrlCache.invalidate(it) }
                    player.prepare()
                    player.play()
                }
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(cb); networkCallback = cb }
    }

    private fun isLast() = player.mediaItemCount > 0 && player.currentMediaItemIndex == player.mediaItemCount - 1

    // ------------------------------------------------------------ modo rádio
    private fun fetchRadio(play: Boolean) {
        val cur = player.currentMediaItem ?: return
        if (play) playWhenRadioArrives = true
        if (radioJob?.isActive == true) return
        radioJob = scope.launch {
            val tracks = withContext(Dispatchers.IO) {
                runCatching { YouTube.radio(cur.mediaId) }.getOrDefault(emptyList())
            }
            val seen = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.takeLast(60).toSet()
            val fresh = tracks.filter { it.id !in seen }.take(20)
            if (fresh.isEmpty()) return@launch
            val start = player.mediaItemCount
            player.addMediaItems(fresh.map { Tracks.toItem(it.copy(src = "radio")) })
            if (playWhenRadioArrives && player.playbackState == Player.STATE_ENDED) {
                player.seekTo(start, 0)
                player.prepare()
                player.play()
            }
            playWhenRadioArrives = false
        }
    }

    // ------------------------------------------------------------ troca rápida
    private fun schedulePrefetch() {
        prefetchJob?.cancel()
        if (!store.settings.preloadUrl) return
        val next = player.nextMediaItemIndex
        if (next == C.INDEX_UNSET) return
        val id = player.getMediaItemAt(next).mediaId
        if (AudioPipeline.isDownloaded(this, id)) return // já está no aparelho: nada a pedir ao YouTube
        val low = AudioPipeline.lowQualityNow(this)
        prefetchJob = scope.launch {
            delay(4_000) // não pesa no começo da música nem quando o usuário pula rápido
            withContext(Dispatchers.IO) { runCatching { UrlCache.resolve(id, low) } }
        }
    }

    private fun checkAudioPrefetch() {
        if (!player.isPlaying || !store.settings.preloadAudio) return
        val dur = player.duration
        if (dur == C.TIME_UNSET || dur - player.currentPosition > 45_000) return
        if (AudioPipeline.isMetered(this)) return // só no Wi-Fi
        val next = player.nextMediaItemIndex
        if (next == C.INDEX_UNSET) return
        val item = player.getMediaItemAt(next)
        val seconds = item.mediaMetadata.extras?.getLong("duration", -1L) ?: -1L
        if (seconds <= 0 || seconds > 15 * 60) return
        val id = item.mediaId
        if (AudioPipeline.isDownloaded(this, id)) return
        if (!precaching.add(id)) return
        scope.launch(Dispatchers.IO) { runCatching { AudioPipeline.precache(this@PlaybackService, id) } }
    }

    // ------------------------------------------------------------ itens vindos do app
    private inner class SessionCallback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFuture(mediaItems.map { Tracks.rebuild(it) }.toMutableList())

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val d = store.data.value
            val items = d.queue.map(Tracks::toItem)
            val idx = d.queueIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            return Futures.immediateFuture(MediaSession.MediaItemsWithStartPosition(items, idx, 0))
        }
    }
}
