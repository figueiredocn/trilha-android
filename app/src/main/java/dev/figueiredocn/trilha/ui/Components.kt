@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.figueiredocn.trilha.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import dev.figueiredocn.trilha.data.Track

fun fmtTime(seconds: Long?): String {
    if (seconds == null || seconds <= 0) return "ao vivo"
    val h = seconds / 3600; val m = (seconds % 3600) / 60; val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun fmtMs(ms: Long) = fmtTime(ms / 1000).let { if (it == "ao vivo") "0:00" else it }

@Composable
fun Thumb(id: String?, size: Dp, radius: Dp = 10.dp, quality: String = "mqdefault") {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(C.capa(id)),
        contentAlignment = Alignment.Center,
    ) {
        if (id != null) {
            AsyncImage(
                model = "https://i.ytimg.com/vi/$id/$quality.jpg",
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        }
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(), modifier = modifier, color = C.Cinza, fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
    )
}

@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = C.Branco, bg: Color = C.Grafite, size: Dp = 44.dp, iconSize: Dp = 20.dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(bg)
            .combinedClickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(iconSize)) }
}

data class MenuAction(val label: String, val onClick: () -> Unit)

/** Linha de música: toque = ação principal, toque longo ou ⋮ = mais opções. */
@Composable
fun TrackRow(
    t: Track,
    onClick: () -> Unit,
    actions: List<MenuAction>,
    highlight: Boolean = false,
    tag: String? = null,
    tagColor: Color = C.Cinza,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (highlight) C.Painel else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = { menu = true })
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Thumb(t.id, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(t.title, color = if (highlight) C.LaranjaClaro else C.Branco, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(t.channel, fmtTime(t.duration)).filter { it.isNotBlank() }.joinToString(" · "),
                color = C.Cinza, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (tag != null) Text(tag, color = tagColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Box {
            IconButton(onClick = { menu = true }) { Icon(Ic.MoreV, "Mais opções", tint = C.Cinza, modifier = Modifier.size(18.dp)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                actions.forEach { a ->
                    DropdownMenuItem(text = { Text(a.label) }, onClick = { menu = false; a.onClick() })
                }
            }
        }
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Grafite)
            .border(1.dp, C.Linha, RoundedCornerShape(16.dp))
    ) { content() }
}

@Composable
fun SettingRow(label: String, help: String, checked: Boolean, onChange: (Boolean) -> Unit, divider: Boolean) {
    if (divider) HorizontalDivider(color = C.Linha)
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = { onChange(!checked) }).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(help, fontSize = 12.sp, color = C.Cinza, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = C.Grafite, checkedTrackColor = C.Laranja,
                uncheckedThumbColor = C.Cinza, uncheckedTrackColor = C.Borda, uncheckedBorderColor = C.Borda,
            ),
        )
    }
}

@Composable
fun ActionRow(label: String, help: String, value: String, onClick: () -> Unit, divider: Boolean) {
    if (divider) HorizontalDivider(color = C.Linha)
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(help, fontSize = 12.sp, color = C.Cinza, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        Text(value, color = C.LaranjaClaro, fontSize = 13.sp)
    }
}

@Composable
fun ProgressLine(fraction: Float, modifier: Modifier = Modifier, height: Dp = 3.dp) {
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(2.dp)).background(C.Borda)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).background(C.Laranja))
    }
}

val Mono = FontFamily.Monospace
