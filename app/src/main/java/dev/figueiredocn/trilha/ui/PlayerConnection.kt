package dev.figueiredocn.trilha.ui

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dev.figueiredocn.trilha.data.Track
import dev.figueiredocn.trilha.player.PlaybackService
import dev.figueiredocn.trilha.player.Tracks

/** Liga as telas ao serviço de música (que continua vivo com o app fechado). */
class PlayerConnection(private val context: Context) {
    var controller by mutableStateOf<MediaController?>(null); private set
    var isPlaying by mutableStateOf(false); private set
    var buffering by mutableStateOf(false); private set
    var current by mutableStateOf<Track?>(null); private set
    var queue by mutableStateOf<List<Track>>(emptyList()); private set
    var index by mutableStateOf(-1); private set
    var position by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    var error by mutableStateOf<String?>(null)

    private var future: ListenableFuture<MediaController>? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync()
        override fun onPlayerError(e: androidx.media3.common.PlaybackException) {
            // o serviço já traduziu o motivo (mesmo processo); se não, usa o próprio erro
            error = dev.figueiredocn.trilha.player.PlayerErrors.last.value
                ?: dev.figueiredocn.trilha.player.PlayerErrors.friendly(e)
            dev.figueiredocn.trilha.player.PlayerErrors.consume()
        }
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val f = MediaController.Builder(context, token).buildAsync()
        future = f
        f.addListener({
            runCatching { f.get() }.getOrNull()?.let {
                controller = it
                it.addListener(listener)
                sync()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        controller?.removeListener(listener)
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
    }

    private fun sync() {
        val c = controller ?: return
        isPlaying = c.isPlaying
        buffering = c.playbackState == Player.STATE_BUFFERING
        index = c.currentMediaItemIndex
        queue = (0 until c.mediaItemCount).map { Tracks.fromItem(c.getMediaItemAt(it)) }
        current = c.currentMediaItem?.let(Tracks::fromItem)
        tick()
    }

    fun tick() {
        val c = controller ?: return
        position = c.currentPosition.coerceAtLeast(0)
        duration = c.duration.takeIf { it > 0 } ?: ((current?.duration ?: 0L) * 1000)
    }

    private fun MediaController.start() {
        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) prepare()
        play()
    }

    // ---------- comandos ----------
    fun toggle() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else if (c.mediaItemCount > 0) c.start()
    }
    fun next() { controller?.seekToNext() }
    fun prev() { controller?.seekToPrevious() }
    fun seek(ms: Long) { controller?.seekTo(ms) }

    fun playNow(t: Track) {
        val c = controller ?: return
        val at = if (c.mediaItemCount == 0) 0 else c.currentMediaItemIndex + 1
        c.addMediaItem(at, Tracks.toItem(t))
        c.seekTo(at, 0)
        c.start()
    }

    fun playNext(t: Track) {
        val c = controller ?: return
        if (c.mediaItemCount == 0) return playNow(t)
        c.addMediaItem(c.currentMediaItemIndex + 1, Tracks.toItem(t))
    }

    fun enqueue(tracks: List<Track>) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        val wasEmpty = c.mediaItemCount == 0
        c.addMediaItems(tracks.map(Tracks::toItem))
        if (wasEmpty) { c.seekTo(0, 0); c.start() }
    }

    fun playList(tracks: List<Track>, start: Int = 0) {
        val c = controller ?: return
        if (tracks.isEmpty()) return
        c.setMediaItems(tracks.map(Tracks::toItem), start.coerceIn(0, tracks.lastIndex), 0)
        c.start()
    }

    fun playIndex(i: Int) {
        val c = controller ?: return
        if (i !in 0 until c.mediaItemCount) return
        c.seekTo(i, 0)
        c.start()
    }

    fun remove(i: Int) { controller?.let { if (i in 0 until it.mediaItemCount && i != it.currentMediaItemIndex) it.removeMediaItem(i) } }
    fun move(from: Int, to: Int) { controller?.let { if (to in 0 until it.mediaItemCount) it.moveMediaItem(from, to) } }

    fun clearExceptCurrent() {
        val c = controller ?: return
        val cur = c.currentMediaItemIndex
        if (cur < 0) { c.clearMediaItems(); return }
        if (cur + 1 < c.mediaItemCount) c.removeMediaItems(cur + 1, c.mediaItemCount)
        if (cur > 0) c.removeMediaItems(0, cur)
    }
}
