@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.figueiredocn.trilha.data.AppData
import dev.figueiredocn.trilha.data.LIKED
import dev.figueiredocn.trilha.data.Track

// =============================================================== INÍCIO / BUSCA
@Composable
fun HomeScreen(a: Actions, data: AppData, onOpenPlaylist: (String) -> Unit, onSettings: () -> Unit) {
    var query by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(20.dp, 20.dp, 20.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                LogoMark(32)
                Spacer(Modifier.width(10.dp))
                Text("trilha", fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                RoundIconButton(Ic.MoreH, "Ajustes", onSettings, tint = C.Cinza)
            }
        }
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                placeholder = { Text("Buscar música ou colar link", color = C.Cinza) },
                leadingIcon = { Icon(Ic.Search, null, tint = C.Cinza, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) Icon(Ic.Close, "Limpar", tint = C.Cinza,
                        modifier = Modifier.size(18.dp).combinedClickable(onClick = { query = "" }))
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { a.submit(query) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = C.Laranja, unfocusedBorderColor = C.Linha,
                    focusedContainerColor = C.Grafite, unfocusedContainerColor = C.Grafite, cursorColor = C.Laranja,
                ),
            )
        }
        val lists = data.playlists.entries.toList()
        if (lists.isNotEmpty()) {
            item { SectionLabel("Suas playlists", Modifier.padding(20.dp, 20.dp, 20.dp, 8.dp)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(lists) { (name, tracks) ->
                        Column(Modifier.width(108.dp).combinedClickable(onClick = { onOpenPlaylist(name) })) {
                            Box(Modifier.size(108.dp).clip(RoundedCornerShape(14.dp)).background(C.capa(name)), contentAlignment = Alignment.BottomStart) {
                                tracks.firstOrNull()?.let { Thumb(it.id, 108.dp, 14.dp) }
                                Text("${tracks.size}", fontFamily = Mono, fontSize = 11.sp,
                                    modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(6.dp)).background(Color(0x990A0D12)).padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                            Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
        item {
            val label = when {
                a.searching -> "Buscando “${a.lastQuery}”…"
                a.results.isNotEmpty() -> "Resultados para “${a.lastQuery}”"
                else -> "Comece buscando uma música"
            }
            Row(Modifier.padding(20.dp, 22.dp, 20.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionLabel(label, Modifier.weight(1f))
                if (a.searching) CircularProgressIndicator(Modifier.size(16.dp), color = C.Laranja, strokeWidth = 2.dp)
            }
        }
        a.searchError?.let { err -> item { Text(err, color = C.LaranjaClaro, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 20.dp)) } }
        if (a.results.isEmpty() && !a.searching && a.searchError == null) {
            item {
                Text("Dica: no app do YouTube, toque em Compartilhar › Trilha para tocar um vídeo ou playlist aqui.",
                    color = C.Cinza, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 20.dp))
            }
        }
        items(a.results, key = { "r" + it.id }) { t ->
            Box(Modifier.padding(horizontal = 12.dp)) {
                TrackRow(t, onClick = { a.conn.playNow(t) }, actions = a.trackMenu(t))
            }
        }
    }
}

@Composable
fun LogoMark(size: Int) {
    val s = size / 256f
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((60 * s).dp)).background(C.Grafite)) {
        val heights = listOf(70, 118, 160, 104, 58)
        var x = (256 - (5 * 22 + 4 * 12)) / 2f
        for (h in heights) {
            Box(Modifier.padding(start = (x * s).dp, top = ((198 - h) * s).dp)
                .size((22 * s).dp, (h * s).dp).clip(RoundedCornerShape((11 * s).dp)).background(C.Laranja))
            x += 34
        }
    }
}

// =============================================================== MINI PLAYER
@Composable
fun MiniPlayer(conn: PlayerConnection, onOpen: () -> Unit) {
    val t = conn.current ?: return
    Column(
        Modifier.padding(horizontal = 10.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(C.Painel).border(1.dp, C.Borda, RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onOpen).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Thumb(t.id, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(t.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (conn.buffering) "Carregando…" else t.channel, fontSize = 12.sp, color = C.Cinza, maxLines = 1)
            }
            RoundIconButton(Ic.Next, "Próxima", conn::next, bg = Color.Transparent)
            RoundIconButton(if (conn.isPlaying) Ic.Pause else Ic.Play, if (conn.isPlaying) "Pausar" else "Tocar",
                conn::toggle, tint = C.Grafite, bg = C.Laranja, iconSize = 18.dp)
        }
        ProgressLine(if (conn.duration > 0) conn.position.toFloat() / conn.duration else 0f, Modifier.padding(horizontal = 4.dp))
    }
}

// =============================================================== TOCANDO AGORA
@Composable
fun PlayerScreen(a: Actions, data: AppData, onClose: () -> Unit, onQueue: () -> Unit) {
    val conn = a.conn
    val t = conn.current
    val next = conn.queue.getOrNull(conn.index + 1)
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val radioOn = data.settings.radio

    Column(
        Modifier.fillMaxSize().background(C.Noite).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Down, "Minimizar player", onClose)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("TOCANDO AGORA", fontSize = 11.sp, color = C.Cinza, letterSpacing = 0.8.sp)
                Text("${(conn.index + 1).coerceAtLeast(0)} de ${conn.queue.size} na fila", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            RoundIconButton(Ic.Queue, "Abrir fila", onQueue)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(C.capa(t?.id)), contentAlignment = Alignment.Center) {
            if (t != null) Thumb(t.id, 342.dp, 24.dp, "hqdefault") else LogoMark(120)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t?.title ?: "Nada tocando", fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (conn.buffering) "Carregando…" else t?.channel ?: "Busque uma música no Início", fontSize = 15.sp, color = C.Cinza)
            }
            if (t != null) RoundIconButton(Ic.Heart, "Salvar em Curtidas", { a.like(t) }, tint = C.Laranja, bg = Color.Transparent, iconSize = 24.dp)
        }
        Column {
            val frac = if (conn.duration > 0) conn.position.toFloat() / conn.duration else 0f
            Slider(
                value = if (dragging) dragValue else frac,
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = { conn.seek((dragValue * conn.duration).toLong()); dragging = false },
                colors = SliderDefaults.colors(thumbColor = C.Branco, activeTrackColor = C.Laranja, inactiveTrackColor = C.Borda),
            )
            Row {
                Text(fmtMs(if (dragging) (dragValue * conn.duration).toLong() else conn.position), fontFamily = Mono, fontSize = 12.sp, color = C.Cinza, modifier = Modifier.weight(1f))
                Text(fmtMs(conn.duration), fontFamily = Mono, fontSize = 12.sp, color = C.Cinza)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            RoundIconButton(Ic.Radio, if (radioOn) "Modo rádio ligado" else "Modo rádio desligado", { a.toggleRadio() },
                tint = if (radioOn) C.Laranja else C.Cinza, bg = Color.Transparent, iconSize = 22.dp)
            RoundIconButton(Ic.Prev, "Anterior", conn::prev, bg = Color.Transparent, size = 56.dp, iconSize = 30.dp)
            RoundIconButton(if (conn.isPlaying) Ic.Pause else Ic.Play, if (conn.isPlaying) "Pausar" else "Tocar",
                conn::toggle, tint = C.Grafite, bg = C.Laranja, size = 76.dp, iconSize = 30.dp)
            RoundIconButton(Ic.Next, "Próxima", conn::next, bg = Color.Transparent, size = 56.dp, iconSize = 30.dp)
            RoundIconButton(Ic.Queue, "Abrir fila", onQueue, tint = C.Cinza, bg = Color.Transparent, iconSize = 22.dp)
        }
        if (next != null) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Grafite)
                    .border(1.dp, C.Linha, RoundedCornerShape(14.dp)).padding(12.dp, 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Thumb(next.id, 36.dp, 8.dp)
                Column(Modifier.weight(1f)) {
                    Text("A SEGUIR", fontSize = 11.sp, color = C.Cinza, letterSpacing = 0.8.sp)
                    Text(next.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// =============================================================== FILA + HISTÓRICO
@Composable
fun QueueScreen(a: Actions, data: AppData) {
    val conn = a.conn
    var tab by remember { mutableStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(20.dp, 20.dp, 20.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Fila", fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Fila", "Histórico").forEachIndexed { i, label ->
                    FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = C.LaranjaFundo, selectedLabelColor = C.LaranjaClaro, labelColor = C.Cinza))
                }
            }
            if (tab == 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val rest = (conn.queue.size - conn.index - 1).coerceAtLeast(0)
                    Text(if (conn.queue.isEmpty()) "A fila está vazia" else "${conn.queue.size} músicas · $rest a seguir",
                        fontSize = 13.sp, color = C.Cinza, modifier = Modifier.weight(1f))
                    if (conn.queue.isNotEmpty()) {
                        TextButton(onClick = { a.saveQueueAsPlaylist() }) { Text("Salvar", color = C.LaranjaClaro) }
                        TextButton(onClick = { conn.clearExceptCurrent() }) { Text("Limpar", color = C.LaranjaClaro) }
                    }
                }
            }
        }
        if (tab == 0) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                itemsIndexed(conn.queue, key = { i, t -> "$i-${t.id}" }) { i, t ->
                    val isCur = i == conn.index
                    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
                        if (it != SwipeToDismissBoxValue.Settled && !isCur) { conn.remove(i); true } else false
                    })
                    SwipeToDismissBox(state, enableDismissFromStartToEnd = !isCur, enableDismissFromEndToStart = !isCur, backgroundContent = {
                        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(C.LaranjaFundo).padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                            Icon(Ic.Trash, "Remover", tint = C.LaranjaClaro)
                        }
                    }) {
                        Box(Modifier.background(C.Noite)) {
                            TrackRow(
                                t, onClick = { conn.playIndex(i) }, highlight = isCur,
                                tag = when { isCur -> "TOCANDO"; i == conn.index + 1 -> "A SEGUIR"; else -> null },
                                tagColor = if (isCur) C.Laranja else C.Verde,
                                actions = buildList {
                                    add(MenuAction("Tocar") { conn.playIndex(i) })
                                    if (i > 0) add(MenuAction("Mover para cima") { conn.move(i, i - 1) })
                                    if (i < conn.queue.lastIndex) add(MenuAction("Mover para baixo") { conn.move(i, i + 1) })
                                    if (!isCur) add(MenuAction("Remover da fila") { conn.remove(i) })
                                    addAll(a.playlistMenu(t))
                                },
                            )
                        }
                    }
                }
            }
            RadioCard(a, data)
        } else {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                if (data.history.isEmpty()) item { Text("Nada tocado ainda.", color = C.Cinza, modifier = Modifier.padding(12.dp)) }
                items(data.history, key = { "h" + it.id }) { t -> TrackRow(t, onClick = { conn.playNow(t) }, actions = a.trackMenu(t)) }
            }
        }
    }
}

@Composable
fun RadioCard(a: Actions, data: AppData) {
    Row(
        Modifier.padding(16.dp, 8.dp, 16.dp, 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(C.Grafite)
            .border(1.dp, C.Linha, RoundedCornerShape(16.dp)).combinedClickable(onClick = { a.toggleRadio() }).padding(14.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Modo rádio", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Quando a fila acabar, toca músicas parecidas", fontSize = 13.sp, color = C.Cinza)
        }
        androidx.compose.material3.Switch(
            checked = data.settings.radio, onCheckedChange = { a.toggleRadio() },
            colors = androidx.compose.material3.SwitchDefaults.colors(checkedThumbColor = C.Grafite, checkedTrackColor = C.Laranja, uncheckedTrackColor = C.Borda),
        )
    }
}

// =============================================================== PLAYLISTS
@Composable
fun PlaylistsScreen(a: Actions, data: AppData, open: String?, onOpen: (String?) -> Unit) {
    val conn = a.conn
    val tracks = open?.let { data.playlists[it] }
    if (open != null && tracks != null) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(12.dp, 16.dp, 16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                RoundIconButton(Ic.Back, "Voltar", { onOpen(null) }, bg = Color.Transparent)
                Column(Modifier.weight(1f)) {
                    Text(open, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${tracks.size} músicas", fontSize = 13.sp, color = C.Cinza)
                }
                if (open != LIKED) RoundIconButton(Ic.Trash, "Excluir playlist", { a.confirmDeletePlaylist(open) { onOpen(null) } }, tint = C.Cinza, bg = Color.Transparent)
                Spacer(Modifier.width(6.dp))
                RoundIconButton(Ic.Play, "Tocar playlist", { conn.playList(tracks) }, tint = C.Grafite, bg = C.Laranja, size = 52.dp)
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 12.dp)) {
                if (tracks.isEmpty()) item {
                    Text("Playlist vazia. Toque e segure numa música (ou no ⋮) para adicionar.", color = C.Cinza, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                }
                itemsIndexed(tracks, key = { i, t -> "$i-${t.id}" }) { i, t ->
                    TrackRow(t, onClick = { conn.playList(tracks, i) }, actions = listOf(
                        MenuAction("Tocar a partir daqui") { conn.playList(tracks, i) },
                        MenuAction("Tocar a seguir") { conn.playNext(t) },
                        MenuAction("Adicionar à fila") { conn.enqueue(listOf(t)) },
                        MenuAction("Remover da playlist") { a.store.removeFromPlaylist(open, i) },
                    ))
                }
            }
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Playlists", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                RoundIconButton(Ic.Plus, "Nova playlist", { a.newPlaylist(null) }, tint = C.LaranjaClaro, bg = C.LaranjaFundo)
            }
        }
        items(data.playlists.entries.toList(), key = { it.key }) { (name, list) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Grafite)
                    .border(1.dp, C.Linha, RoundedCornerShape(14.dp)).combinedClickable(onClick = { onOpen(name) }).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(C.capa(name))) { list.firstOrNull()?.let { Thumb(it.id, 56.dp, 12.dp) } }
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${list.size} músicas", fontSize = 13.sp, color = C.Cinza)
                }
                if (list.isNotEmpty()) RoundIconButton(Ic.Play, "Tocar $name", { conn.playList(list) }, tint = C.Grafite, bg = C.Laranja, iconSize = 18.dp)
            }
        }
        item {
            OutlinedButton(onClick = { a.importPc() }, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp)) {
                Text("Importar playlists do Trilha para PC", color = C.Branco)
            }
            Text("No PC: ícone da bandeja › Abrir pasta de dados › envie o arquivo dados.json para o celular.",
                fontSize = 12.sp, color = C.Cinza, modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp))
        }
    }
}

// =============================================================== NAVEGAÇÃO
@Composable
fun NavBar(tab: Int, onTab: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(C.Noite).padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceAround) {
        listOf(Triple("Início", Ic.Home, 0), Triple("Fila", Ic.Queue, 1), Triple("Playlists", Ic.Lists, 2), Triple("Ajustes", Ic.Gear, 3)).forEach { (label, icon, i) ->
            val on = tab == i
            Column(
                Modifier.clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = { onTab(i) }).padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(56.dp, 28.dp).clip(CircleShape).background(if (on) C.LaranjaFundo else Color.Transparent), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = if (on) C.LaranjaClaro else C.Cinza, modifier = Modifier.size(20.dp))
                }
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (on) C.LaranjaClaro else C.Cinza)
            }
        }
    }
}
