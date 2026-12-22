package dev.figueiredocn.trilha.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.figueiredocn.trilha.data.Track

/** Conversão entre Track (nossos dados) e MediaItem (player). */
object Tracks {
    const val SCHEME = "trilha"

    fun uriFor(id: String): Uri = Uri.parse("$SCHEME://yt/$id")

    fun thumb(id: String) = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    fun toItem(t: Track): MediaItem = MediaItem.Builder()
        .setMediaId(t.id)
        .setUri(uriFor(t.id))
        .setCustomCacheKey(t.id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.channel)
                .setArtworkUri(Uri.parse(thumb(t.id)))
                .setExtras(Bundle().apply { putLong("duration", t.duration ?: -1L) })
                .build()
        )
        .build()

    fun fromItem(m: MediaItem): Track = Track(
        id = m.mediaId,
        title = m.mediaMetadata.title?.toString() ?: m.mediaId,
        channel = m.mediaMetadata.artist?.toString() ?: "",
        duration = m.mediaMetadata.extras?.getLong("duration", -1L)?.takeIf { it > 0 },
    )

    /** Itens que chegam do app perdem o endereço interno; o serviço recria. */
    fun rebuild(m: MediaItem): MediaItem = toItem(fromItem(m))
}
