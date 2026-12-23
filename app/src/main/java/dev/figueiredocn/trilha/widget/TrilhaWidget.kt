package dev.figueiredocn.trilha.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.session.MediaButtonReceiver
import dev.figueiredocn.trilha.R
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.ui.MainActivity

/** Widget da tela inicial: pequeno (2×1), médio (4×1) e grande (4×2). */
class TrilhaWidget : GlanceAppWidget() {
    companion object {
        val SMALL = DpSize(110.dp, 48.dp)
        val MEDIUM = DpSize(240.dp, 48.dp)
        val LARGE = DpSize(240.dp, 140.dp)
    }

    override val sizeMode = SizeMode.Responsive(setOf(SMALL, MEDIUM, LARGE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val st = WidgetState.read(context)
        val cover = WidgetState.cover(context)
        provideContent { Content(context, st, cover) }
    }
}

class TrilhaWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TrilhaWidget()
}

/** Liga/desliga o modo rádio direto pelo widget. */
class ToggleRadioAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val store = Store.get(context)
        store.updateSettings { it.copy(radio = !it.radio) }
        val st = WidgetState.read(context).copy(radio = store.settings.radio)
        WidgetState.save(context, st, null, coverChanged = false)
        TrilhaWidget().updateAll(context)
    }
}

// ---------------------------------------------------------------- ações
private fun mediaKey(ctx: Context, code: Int): Action = actionSendBroadcast(
    Intent(Intent.ACTION_MEDIA_BUTTON)
        .setComponent(ComponentName(ctx, MediaButtonReceiver::class.java))
        .setData(Uri.parse("trilha://tecla/$code")) // deixa cada botão com um PendingIntent próprio
        .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))
)

private fun openApp(ctx: Context, what: String): Action = actionStartActivity(
    Intent(ctx, MainActivity::class.java)
        .setData(Uri.parse("trilha://abrir/$what"))
        .putExtra("open", what)
        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
)

private val White = ColorProvider(Color(0xFFF2F4F7))
private val Dim = ColorProvider(Color(0xB8F2F4F7))
private val Faint = ColorProvider(Color(0x99F2F4F7))

@Composable
private fun Content(ctx: Context, st: WidgetState, cover: Bitmap?) {
    val size = LocalSize.current
    val bg = if (st.hasTrack) Color(st.color) else Color(0xFF14171D)
    Box(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !st.hasTrack -> Idle(ctx, st, size.width >= TrilhaWidget.MEDIUM.width)
            size.height >= TrilhaWidget.LARGE.height -> Large(ctx, st, cover)
            size.width >= TrilhaWidget.MEDIUM.width -> Medium(ctx, st, cover)
            else -> Small(ctx, st, cover)
        }
    }
}

@Composable
private fun CoverImg(ctx: Context, cover: Bitmap?, s: Int) {
    val m = GlanceModifier.size(s.dp).cornerRadius(14.dp).clickable(openApp(ctx, "player"))
    if (cover != null) Image(ImageProvider(cover), "Capa", m, contentScale = ContentScale.Crop)
    else Image(ImageProvider(R.drawable.w_logo_on), "Trilha", m)
}

@Composable
private fun Btn(ctx: Context, icon: Int, label: String, code: Int, s: Int, primary: Boolean = false) {
    Box(
        GlanceModifier.size(s.dp).cornerRadius((s / 2).dp)
            .background(if (primary) ImageProvider(R.drawable.w_circle) else ImageProvider(R.drawable.w_transparent))
            .clickable(mediaKey(ctx, code)),
        contentAlignment = Alignment.Center,
    ) { Image(ImageProvider(icon), label, GlanceModifier.size((s * 0.5f).dp)) }
}

@Composable
private fun PlayBtn(ctx: Context, st: WidgetState, s: Int) =
    Btn(ctx, if (st.playing) R.drawable.w_pause else R.drawable.w_play, if (st.playing) "Pausar" else "Tocar",
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, s, primary = true)

@Composable
private fun Logo(st: WidgetState, s: Int) =
    Image(ImageProvider(if (st.playing) R.drawable.w_logo_on else R.drawable.w_logo_off), "Trilha", GlanceModifier.size(s.dp))

@Composable
private fun Small(ctx: Context, st: WidgetState, cover: Bitmap?) {
    Row(GlanceModifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverImg(ctx, cover, 60)
        Spacer(GlanceModifier.defaultWeight())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Logo(st, 16)
            Spacer(GlanceModifier.height(4.dp))
            PlayBtn(ctx, st, 40)
        }
        Spacer(GlanceModifier.width(4.dp))
    }
}

@Composable
private fun TitleBlock(ctx: Context, st: WidgetState, header: String, titleSize: Int, modifier: GlanceModifier) {
    Column(modifier.clickable(openApp(ctx, "player"))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Logo(st, 12)
            Spacer(GlanceModifier.width(5.dp))
            Text(header, maxLines = 1, style = TextStyle(color = Faint, fontSize = 10.sp, fontWeight = FontWeight.Bold))
        }
        Text(st.title, maxLines = 1, style = TextStyle(color = White, fontSize = titleSize.sp, fontWeight = FontWeight.Bold))
        Text(st.artist, maxLines = 1, style = TextStyle(color = Dim, fontSize = 12.sp))
    }
}

@Composable
private fun Medium(ctx: Context, st: WidgetState, cover: Bitmap?) {
    Row(GlanceModifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverImg(ctx, cover, 60)
        Spacer(GlanceModifier.width(10.dp))
        TitleBlock(ctx, st, if (st.playing) "TOCANDO" else "PAUSADO", 14, GlanceModifier.defaultWeight())
        Btn(ctx, R.drawable.w_prev, "Anterior", KeyEvent.KEYCODE_MEDIA_PREVIOUS, 34)
        PlayBtn(ctx, st, 42)
        Btn(ctx, R.drawable.w_next, "Próxima", KeyEvent.KEYCODE_MEDIA_NEXT, 34)
    }
}

@Composable
private fun Large(ctx: Context, st: WidgetState, cover: Bitmap?) {
    Column(GlanceModifier.fillMaxSize().padding(12.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            CoverImg(ctx, cover, 70)
            Spacer(GlanceModifier.width(12.dp))
            Column(GlanceModifier.defaultWeight()) {
                TitleBlock(ctx, st, st.origin.ifBlank { if (st.playing) "TOCANDO" else "PAUSADO" }, 15, GlanceModifier.fillMaxWidth())
                Spacer(GlanceModifier.height(6.dp))
                Progress(st.progress)
            }
        }
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Chip(ctx, if (st.radio) R.drawable.w_radio_on else R.drawable.w_radio, "Rádio", st.radio, actionRunCallback<ToggleRadioAction>())
            Spacer(GlanceModifier.defaultWeight())
            Btn(ctx, R.drawable.w_prev, "Anterior", KeyEvent.KEYCODE_MEDIA_PREVIOUS, 38)
            PlayBtn(ctx, st, 48)
            Btn(ctx, R.drawable.w_next, "Próxima", KeyEvent.KEYCODE_MEDIA_NEXT, 38)
            Spacer(GlanceModifier.defaultWeight())
            Chip(ctx, R.drawable.w_queue, "Fila", false, openApp(ctx, "queue"))
        }
        if (st.nextTitle.isNotBlank()) {
            Spacer(GlanceModifier.height(8.dp))
            Row(
                GlanceModifier.fillMaxWidth().background(ImageProvider(R.drawable.w_strip)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("A SEGUIR  ", style = TextStyle(color = Faint, fontSize = 10.sp, fontWeight = FontWeight.Bold))
                Text(st.nextTitle, maxLines = 1, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = White, fontSize = 12.sp, fontWeight = FontWeight.Medium))
                if (st.nextReady) Text("✓ PRONTA", style = TextStyle(color = ColorProvider(Color(0xFF3DDC97)), fontSize = 10.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun Progress(f: Float) {
    val total = 180
    val done = (total * f.coerceIn(0f, 1f)).toInt()
    Row(GlanceModifier.fillMaxWidth().height(3.dp).background(Color(0x33FFFFFF))) {
        if (done > 0) Spacer(GlanceModifier.width(done.dp).height(3.dp).background(Color(0xFFFF8A3D)))
    }
}

@Composable
private fun Chip(ctx: Context, icon: Int, label: String, on: Boolean, action: Action) {
    Row(
        GlanceModifier.height(30.dp).cornerRadius(15.dp)
            .background(ImageProvider(if (on) R.drawable.w_chip_on else R.drawable.w_chip))
            .padding(horizontal = 10.dp).clickable(action),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(ImageProvider(icon), null, GlanceModifier.size(14.dp))
        Spacer(GlanceModifier.width(4.dp))
        Text(label, style = TextStyle(color = if (on) ColorProvider(Color(0xFFFFB27F)) else White, fontSize = 12.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun Idle(ctx: Context, st: WidgetState, wide: Boolean) {
    Row(GlanceModifier.fillMaxSize().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(ImageProvider(R.drawable.w_logo_on), "Trilha", GlanceModifier.size(52.dp).clickable(openApp(ctx, "home")))
        Spacer(GlanceModifier.width(10.dp))
        if (wide) {
            Column(GlanceModifier.defaultWeight().clickable(openApp(ctx, "home"))) {
                Text("Nada tocando", style = TextStyle(color = White, fontSize = 14.sp, fontWeight = FontWeight.Bold))
                Text(if (st.lastTitle.isNotBlank()) "Última: ${st.lastTitle}" else "Toque para abrir o Trilha", maxLines = 1, style = TextStyle(color = Dim, fontSize = 12.sp))
            }
        } else Spacer(GlanceModifier.defaultWeight())
        PlayBtn(ctx, st, 42)
    }
}
