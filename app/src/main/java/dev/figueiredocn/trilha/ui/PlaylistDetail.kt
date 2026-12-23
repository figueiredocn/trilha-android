@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.figueiredocn.trilha.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.figueiredocn.trilha.data.AppData
import dev.figueiredocn.trilha.data.LIKED
import dev.figueiredocn.trilha.data.Track
import dev.figueiredocn.trilha.offline.Downloads
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Uma playlist aberta: tocar, baixar para ouvir offline e reordenar arrastando. */
@Composable
fun PlaylistDetail(a: Actions, data: AppData, name: String, tracks: List<Track>, onBack: () -> Unit) {
    val conn = a.conn
    val offline = name in data.offline
    val states by Downloads.states.collectAsStateWithLifecycle()

    // ordem local durante o arrasto; grava quando solta
    var list by remember(tracks) { mutableStateOf(tracks.distinctBy { it.id }) }
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        list = list.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(12.dp, 16.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Back, "Voltar", onBack, bg = Color.Transparent)
            Column(Modifier.weight(1f)) {
                Text(name, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${list.size} músicas", fontSize = 13.sp, color = C.Cinza)
            }
            if (name != LIKED) RoundIconButton(Ic.Trash, "Excluir playlist", { a.confirmDeletePlaylist(name, onBack) }, tint = C.Cinza, bg = Color.Transparent)
            Spacer(Modifier.width(6.dp))
            RoundIconButton(Ic.Play, "Tocar playlist", { a.playPlaylist(name, list) }, tint = C.Grafite, bg = C.Laranja, size = 52.dp)
        }

        // ---- offline
        val inDl = list.filter { it.id !in data.offlineSkip }        // músicas que devem ficar no aparelho
        val total = inDl.size
        val done = inDl.count { states[it.id]?.done == true }
        // falha que ainda vai tentar sozinha aparece como "na fila"; só conta como falha quando desistiu
        val active = inDl.filter { states[it.id]?.active == true || Downloads.willRetry(it.id) }
        val failed = inDl.count { states[it.id]?.failed == true && Downloads.gaveUp(it.id) }
        Row(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Grafite)
                .border(1.dp, C.Linha, RoundedCornerShape(14.dp)).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Download, null, tint = if (offline) C.Verde else C.Cinza, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        !offline -> "Ouvir sem internet"
                        done == total -> "Disponível offline"
                        else -> "Baixando para ouvir offline"
                    }, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    when {
                        !offline -> "Baixa as músicas desta playlist no aparelho"
                        done == total && total < list.size -> "$total de ${list.size} músicas tocam sem internet"
                        done == total -> "Todas as $total músicas tocam sem internet"
                        failed > 0 && active.isEmpty() -> "$done de $total prontas · $failed não baixaram"
                        active.isNotEmpty() -> "$done de $total prontas · baixando"
                        a.store.settings.offlineWifiOnly -> "$done de $total prontas · o resto baixa no Wi-Fi"
                        else -> "$done de $total prontas"
                    }, fontSize = 12.sp, color = if (failed > 0) C.LaranjaClaro else C.Cinza,
                )
            }
            if (offline && failed > 0) TextButton(onClick = { Downloads.retryNow(a.ctx, data) }) {
                Text("Tentar de novo", color = C.LaranjaClaro, fontWeight = FontWeight.Bold)
            }
            if (offline) TextButton(onClick = { a.confirm("Remover downloads?", "As músicas de “$name” deixam de tocar sem internet. A playlist continua salva.") { a.setOffline(name, false) } }) {
                Text("Remover", color = C.LaranjaClaro)
            } else TextButton(onClick = { a.setOffline(name, true) }, enabled = list.isNotEmpty()) {
                Text("Baixar", color = C.LaranjaClaro, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))

        if (list.isEmpty()) {
            Text("Playlist vazia. Toque e segure numa música (ou no ⋮) para adicionar.", color = C.Cinza, fontSize = 13.sp, modifier = Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
            items(list, key = { it.id }) { t ->
                ReorderableItem(reorder, key = t.id) { isDragging ->
                    val i = list.indexOf(t)
                    var menu by remember { mutableStateOf(false) }
                    val st = states[t.id]
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (isDragging) C.Painel else C.Noite)
                            .combinedClickable(onClick = { a.playPlaylist(name, list, i) }, onLongClick = { menu = true })
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // alça: segure e arraste para mudar a ordem
                        IconButton(
                            onClick = {},
                            modifier = Modifier.draggableHandle(onDragStopped = { a.store.setPlaylistOrder(name, list) }),
                        ) { Icon(Ic.Drag, "Arrastar para reordenar", tint = C.Cinza, modifier = Modifier.size(18.dp)) }
                        Thumb(t.id, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(t.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(t.channel, fmtTime(t.duration)).filter { it.isNotBlank() }.joinToString(" · "),
                                fontSize = 12.sp, color = C.Cinza, maxLines = 1)
                        }
                        val skipped = t.id in data.offlineSkip
                        when {
                            offline && skipped -> Text("não baixada", fontSize = 11.sp, color = C.Cinza)
                            offline && st?.done == true -> Icon(Ic.Check, "Baixada", tint = C.Verde, modifier = Modifier.size(16.dp))
                            offline && (st?.active == true || Downloads.willRetry(t.id)) -> Text(
                                when {
                                    st == null || st.failed -> "na fila"
                                    st.percent >= 1f -> "${st.percent.toInt()}%"
                                    st.bytes > 0 -> "%.1f MB".format(st.bytes / 1_048_576f)
                                    st.queued -> "na fila"
                                    else -> "iniciando"
                                }, fontSize = 11.sp, color = C.LaranjaClaro, fontFamily = Mono,
                            )
                            offline && st?.failed == true -> Text("não baixou", fontSize = 11.sp, color = C.LaranjaClaro)
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Ic.MoreV, "Mais opções", tint = C.Cinza, modifier = Modifier.size(18.dp)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                listOf(
                                    "Tocar a partir daqui" to { a.playPlaylist(name, list, i) },
                                    "Tocar a seguir" to { conn.playNext(t) },
                                    "Adicionar à fila" to { conn.enqueue(listOf(t)) },
                                    "Remover da playlist" to { a.store.removeFromPlaylist(name, i) },
                                ).let { base ->
                                    when {
                                        !offline -> base
                                        t.id in data.offlineSkip -> base + ("Baixar esta música" to { a.setTrackOffline(t, true) })
                                        else -> base + ("Remover do download" to { a.setTrackOffline(t, false) })
                                    }
                                }.forEach { (label, act) ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; act() })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
