package dev.figueiredocn.trilha.player

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import java.util.concurrent.ConcurrentHashMap

/** Capa da música (quadrada, sem as faixas pretas do YouTube) e a cor principal dela. */
object CoverArt {
    const val FALLBACK = 0xFF22324A.toInt()
    private val colors = ConcurrentHashMap<String, Int>()

    private suspend fun load(ctx: Context, url: String, size: Int): Bitmap? {
        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).size(size).build()
        val r = ctx.imageLoader.execute(req)
        return (r as? SuccessResult)?.drawable?.toBitmap()
    }

    /** Recorta o centro: tira as faixas pretas (miniaturas 4:3) e deixa quadrado. */
    private fun square(b: Bitmap): Bitmap {
        var src = b
        if (b.height * 16 > b.width * 10) { // 4:3 com faixas: pega a faixa 16:9 do meio
            val h = b.width * 9 / 16
            src = Bitmap.createBitmap(b, 0, (b.height - h) / 2, b.width, h)
        }
        val side = minOf(src.width, src.height)
        return Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    }

    suspend fun bitmap(ctx: Context, id: String, size: Int = 720): Bitmap? = runCatching {
        val b = load(ctx, Tracks.cover(id), size) ?: load(ctx, Tracks.thumb(id), size) ?: return null
        square(b)
    }.getOrNull()

    /** Cor da capa, escurecida para o texto branco ficar legível. */
    suspend fun color(ctx: Context, id: String, bitmap: Bitmap? = null): Int {
        colors[id]?.let { return it }
        val b = bitmap ?: bitmap(ctx, id, 160) ?: return FALLBACK
        val p = Palette.from(b).maximumColorCount(16).generate()
        val base = p.getVibrantColor(p.getDominantColor(FALLBACK))
        val hsl = FloatArray(3).also { ColorUtils.colorToHSL(base, it) }
        hsl[1] = hsl[1].coerceAtMost(0.65f)
        hsl[2] = hsl[2].coerceIn(0.16f, 0.26f)
        val c = ColorUtils.HSLToColor(hsl)
        colors[id] = c
        return c
    }
}
