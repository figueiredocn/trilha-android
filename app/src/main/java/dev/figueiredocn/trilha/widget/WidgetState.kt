package dev.figueiredocn.trilha.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.glance.appwidget.updateAll
import dev.figueiredocn.trilha.data.AppJson
import kotlinx.serialization.Serializable
import java.io.File

/** O que o widget mostra. O serviço de música grava aqui e pede para o widget se redesenhar. */
@Serializable
data class WidgetState(
    val hasTrack: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val playing: Boolean = false,
    val origin: String = "",
    val nextTitle: String = "",
    val nextReady: Boolean = false,
    val radio: Boolean = true,
    val progress: Float = 0f,
    val color: Int = 0xFF22324A.toInt(),
    val lastTitle: String = "",
) {
    companion object {
        private fun file(ctx: Context) = File(ctx.filesDir, "widget.json")
        private fun coverFile(ctx: Context) = File(ctx.filesDir, "widget_cover.png")

        fun read(ctx: Context): WidgetState =
            runCatching { AppJson.decodeFromString(serializer(), file(ctx).readText()) }.getOrDefault(WidgetState())

        fun cover(ctx: Context): Bitmap? =
            runCatching { BitmapFactory.decodeFile(coverFile(ctx).absolutePath) }.getOrNull()

        suspend fun save(ctx: Context, st: WidgetState, cover: Bitmap?, coverChanged: Boolean) {
            runCatching {
                file(ctx).writeText(AppJson.encodeToString(serializer(), st))
                if (coverChanged) {
                    if (cover == null) coverFile(ctx).delete()
                    else coverFile(ctx).outputStream().use { Bitmap.createScaledBitmap(cover, 256, 256, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
            runCatching { TrilhaWidget().updateAll(ctx) }
        }
    }
}
