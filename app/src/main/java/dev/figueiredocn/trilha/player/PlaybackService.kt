package dev.figueiredocn.trilha.player

import android.app.PendingIntent
import android.content.Intent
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
    private val retried = mutableSetOf<String>()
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
            saveQueue()
            mediaItem?.let { store.pushHistory(Tracks.fromItem(it)) }
            schedulePrefetch()
            if (isLast() && store.settings.radio && store.settings.radioEarly) fetchRadio(play = false)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            saveQueue()
            schedulePrefetch()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && store.settings.radio) fetchRadio(play = true)
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = player.currentMediaItem?.mediaId ?: return
            val title = player.currentMediaItem?.mediaMetadata?.title ?: id
            PlayerErrors.report(this@PlaybackService, "Tocar \"$title\" ($id) [${error.errorCodeName}]", error)
            if (retried.add(id)) {
                // endereço expirado ou recusado: descobre de novo e continua de onde parou
                UrlCache.invalidate(id)
                player.prepare()
                player.play()
            } else {
                retried.remove(id)
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                    player.play()
                }
            }
        }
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
            player.addMediaItems(fresh.map(Tracks::toItem))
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
    }
}
