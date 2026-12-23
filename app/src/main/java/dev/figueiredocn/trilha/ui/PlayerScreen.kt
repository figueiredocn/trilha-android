@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package dev.figueiredocn.trilha.ui

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.figueiredocn.trilha.data.AppData
import dev.figueiredocn.trilha.data.Track
import dev.figueiredocn.trilha.offline.Downloads
import dev.figueiredocn.trilha.player.AudioPipeline
import dev.figueiredocn.trilha.player.CoverArt
import dev.figueiredocn.trilha.player.SleepTimer
import dev.figueiredocn.trilha.yt.UrlCache
import kotlinx.coroutines.delay

/** De onde vem o que está tocando: aparece no topo do player. */
fun originOf(cur: Track?, data: AppData): Pair<String, String> = when {
    cur?.src == "radio" -> "MODO RÁDIO" to "Músicas parecidas"
    data.queueSource.startsWith("playlist:") -> "TOCANDO DA PLAYLIST" to data.queueSource.removePrefix("playlist:")
    data.queueSource == "busca" -> "TOCANDO DA BUSCA" to "Sua fila"
    else -> "TOCANDO AGORA" to "Sua fila"
}

@Composable
fun PlayerScreen(a: Actions, data: AppData, onClose: () -> Unit, onQueue: () -> Unit) {
    val ctx = LocalContext.current
    val conn = a.conn
    val t = conn.current

    val art by produceState<Bitmap?>(null, t?.id) { value = t?.let { CoverArt.bitmap(ctx, it.id) } }
    val tint by produceState(CoverArt.FALLBACK, t?.id, art) { value = t?.let { CoverArt.color(ctx, it.id, art) } ?: CoverArt.FALLBACK }
    val bg by animateColorAsState(Color(tint), tween(700), label = "fundo")

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(0f to bg, 0.55f to bg.copy(alpha = 0.35f).over(C.Noite), 1f to C.Noite))
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
            val boxW = maxWidth; val boxH = maxHeight
            val wide = boxW > boxH && boxW >= 560.dp
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                TopBar(originOf(t, data), onClose, onQueue)
                if (wide) {
                    // horizontal / tablet: capa à esquerda, controles à direita
                    val coverSize = min(boxH - 90.dp, boxW * 0.42f)
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Cover(t, art, coverSize)
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                            Controls(a, data, t, onQueue, upNext = 3)
                        }
                    }
                } else {
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Cover(t, art, min(boxW - 24.dp, boxH * 0.42f))
                        Controls(a, data, t, onQueue, upNext = 2)
                    }
                }
            }
        }
    }
}

private fun Color.over(base: Color): Color {
    val a = alpha
    return Color(red * a + base.red * (1 - a), green * a + base.green * (1 - a), blue * a + base.blue * (1 - a), 1f)
}

@Composable
private fun TopBar(origin: Pair<String, String>, onClose: () -> Unit, onQueue: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(Ic.Down, "Minimizar player", onClose, bg = Color(0x22FFFFFF))
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(origin.first, fontSize = 11.sp, color = C.Branco.copy(alpha = 0.72f), letterSpacing = 0.8.sp)
            Text(origin.second, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.Branco, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RoundIconButton(Ic.Queue, "Abrir fila", onQueue, bg = Color(0x22FFFFFF))
    }
}

@Composable
private fun Cover(t: Track?, art: Bitmap?, size: Dp) {
    Box(
        Modifier.size(size).shadow(24.dp, RoundedCornerShape(24.dp)).clip(RoundedCornerShape(24.dp)).background(C.capa(t?.id)),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) Image(art.asImageBitmap(), contentDescription = "Capa", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else LogoMark(96)
    }
}

@Composable
private fun Controls(a: Actions, data: AppData, t: Track?, onQueue: () -> Unit, upNext: Int) {
    val conn = a.conn
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val timerLeft by SleepTimer.label.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // título
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t?.title ?: "Nada tocando", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = C.Branco, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (conn.buffering) "Carregando…" else t?.channel ?: "Busque uma música no Início", fontSize = 15.sp, color = C.Branco.copy(alpha = 0.72f), maxLines = 1)
            }
            if (t != null) RoundIconButton(Ic.Heart, "Salvar em Curtidas", { a.like(t) }, tint = C.Laranja, bg = Color.Transparent, iconSize = 24.dp)
        }
        // progresso fino
        Column {
            val frac = if (conn.duration > 0) conn.position.toFloat() / conn.duration else 0f
            Slider(
                value = if (dragging) dragValue else frac.coerceIn(0f, 1f),
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = { conn.seek((dragValue * conn.duration).toLong()); dragging = false },
                modifier = Modifier.height(28.dp),
                thumb = { Box(Modifier.size(if (dragging) 18.dp else 14.dp).shadow(3.dp, CircleShape).clip(CircleShape).background(C.Branco)) },
                track = { state ->
                    val f = ((state.value - state.valueRange.start) / (state.valueRange.endInclusive - state.valueRange.start)).coerceIn(0f, 1f)
                    Box(Modifier.fillMaxWidth().height(if (dragging) 6.dp else 4.dp).clip(RoundedCornerShape(3.dp)).background(Color(0x33FFFFFF))) {
                        Box(Modifier.fillMaxWidth(f).height(if (dragging) 6.dp else 4.dp).background(C.Laranja))
                    }
                },
                colors = SliderDefaults.colors(thumbColor = C.Branco),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(fmtMs(if (dragging) (dragValue * conn.duration).toLong() else conn.position), fontFamily = Mono, fontSize = 12.sp, color = C.Branco.copy(alpha = 0.72f))
                Spacer(Modifier.weight(1f))
                Text(fmtMs(conn.duration), fontFamily = Mono, fontSize = 12.sp, color = C.Branco.copy(alpha = 0.72f))
            }
        }
        // controles
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Prev, "Anterior", conn::prev, bg = Color.Transparent, size = 56.dp, iconSize = 30.dp)
            Box(Modifier.shadow(16.dp, CircleShape, spotColor = C.Laranja)) {
                RoundIconButton(if (conn.isPlaying) Ic.Pause else Ic.Play, if (conn.isPlaying) "Pausar" else "Tocar",
                    conn::toggle, tint = C.Grafite, bg = C.Laranja, size = 76.dp, iconSize = 30.dp)
            }
            RoundIconButton(Ic.Next, "Próxima", conn::next, bg = Color.Transparent, size = 56.dp, iconSize = 30.dp)
        }
        // Rádio · Timer · Fila
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)) {
            Pill(Ic.Radio, "Rádio", on = data.settings.radio) { a.toggleRadio() }
            Pill(Ic.Timer, timerLeft ?: "Timer", on = timerLeft != null) { a.showTimer = true }
            Pill(Ic.Queue, "Fila", on = false, onClick = onQueue)
        }
        UpNext(a, upNext, onQueue)
    }
}

@Composable
private fun Pill(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.height(38.dp).clip(RoundedCornerShape(19.dp))
            .background(if (on) C.Laranja.copy(alpha = 0.2f) else Color(0x1FFFFFFF))
            .clickable(onClickLabel = label, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, null, tint = if (on) C.LaranjaClaro else C.Branco, modifier = Modifier.size(18.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.LaranjaClaro else C.Branco)
    }
}

@Composable
private fun UpNext(a: Actions, count: Int, onQueue: () -> Unit) {
    val ctx = LocalContext.current
    val conn = a.conn
    val next = conn.queue.drop(conn.index + 1).take(count)
    if (next.isEmpty()) return
    // "PRONTA" = endereço já preparado, no cache ou baixada para offline
    var ready by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(next.map { it.id }) {
        while (true) {
            ready = next.filter { UrlCache.has(it.id) || Downloads.isDownloaded(it.id) || AudioPipeline.isCached(ctx, it.id) }.map { it.id }.toSet()
            delay(1500)
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0x8C0A0D12))
            .border(1.dp, Color(0x14FFFFFF), RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A SEGUIR", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = C.Branco.copy(alpha = 0.7f), letterSpacing = 0.8.sp, modifier = Modifier.weight(1f))
            Text("Ver fila", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = C.LaranjaClaro, modifier = Modifier.clickable(onClick = onQueue))
        }
        next.forEachIndexed { i, n ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { conn.playIndex(conn.index + 1 + i) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Thumb(n.id, 40.dp, 8.dp)
                Column(Modifier.weight(1f)) {
                    Text(n.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = C.Branco, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(n.channel, fmtTime(n.duration)).filter { it.isNotBlank() }.joinToString(" · "), fontSize = 12.sp, color = C.Branco.copy(alpha = 0.65f), maxLines = 1)
                }
                if (n.id in ready) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Ic.Check, null, tint = C.Verde, modifier = Modifier.size(14.dp))
                    Text("PRONTA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = C.Verde)
                }
            }
        }
    }
    Spacer(Modifier.width(1.dp))
}
