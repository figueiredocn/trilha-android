package dev.figueiredocn.trilha.ui

import android.content.Context
import android.net.Uri
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.figueiredocn.trilha.BuildConfig
import dev.figueiredocn.trilha.data.LIKED
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.data.Track
import dev.figueiredocn.trilha.update.Updater
import dev.figueiredocn.trilha.yt.YouTube
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed class DialogSpec {
    data class Info(val title: String, val text: String) : DialogSpec()
    data class Confirm(val title: String, val text: String, val onYes: () -> Unit) : DialogSpec()
    data class Name(val title: String, val onDone: (String) -> Unit) : DialogSpec()
    data class Choose(val track: Track) : DialogSpec()
}

/** Ações das telas (busca, links, playlists, atualizações, avisos). */
class Actions(
    val ctx: Context,
    val store: Store,
    val conn: PlayerConnection,
    private val scope: CoroutineScope,
    val snackbar: SnackbarHostState,
) {
    var results by mutableStateOf<List<Track>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var lastQuery by mutableStateOf(""); private set
    var searchError by mutableStateOf<String?>(null); private set

    var dialog by mutableStateOf<DialogSpec?>(null)
    var showTerms by mutableStateOf(false)
    var showLicense by mutableStateOf(false)
    var showTimer by mutableStateOf(false)
    var update by mutableStateOf<Updater.Info?>(null)
    var updateProgress by mutableStateOf<Int?>(null)
    var importLauncher: (() -> Unit)? = null

    fun toast(msg: String) { scope.launch { snackbar.showSnackbar(msg) } }

    // ---------- busca e links ----------
    fun submit(text: String) {
        val q = text.trim()
        if (q.isEmpty()) return
        if (YouTube.isLink(q)) openLink(q) else search(q)
    }

    private fun search(q: String) {
        lastQuery = q; searching = true; searchError = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { YouTube.search(q) } }
            searching = false
            r.onSuccess { results = it; if (it.isEmpty()) searchError = "Nada encontrado." }
                .onFailure { searchError = "Não consegui buscar agora. Confira a internet e tente de novo. (${it.javaClass.simpleName})" }
        }
    }

    fun openLink(url: String) {
        toast("Lendo link…")
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { YouTube.resolveLink(url) } }
            r.onSuccess { list ->
                when {
                    list.isEmpty() -> toast("Nenhuma música nesse link")
                    list.size == 1 -> conn.playNow(list[0])
                    else -> { conn.enqueue(list); toast("${list.size} músicas adicionadas à fila") }
                }
            }.onFailure { toast("Não consegui abrir o link (${it.javaClass.simpleName})") }
        }
    }

    // ---------- músicas e playlists ----------
    fun like(t: Track) = toast(if (store.addToPlaylist(LIKED, t)) "Salva em Curtidas" else "Já está em Curtidas")

    fun toggleRadio() {
        val v = !store.settings.radio
        store.updateSettings { it.copy(radio = v) }
        toast(if (v) "Modo rádio ligado: quando a fila acabar, toca músicas parecidas" else "Modo rádio desligado")
    }

    fun trackMenu(t: Track): List<MenuAction> = listOf(
        MenuAction("Tocar agora") { conn.playNow(t) },
        MenuAction("Tocar a seguir") { conn.playNext(t); toast("Toca a seguir") },
        MenuAction("Adicionar à fila") { conn.enqueue(listOf(t)); toast("Adicionada à fila") },
    ) + playlistMenu(t)

    fun playlistMenu(t: Track) = listOf(
        MenuAction("Curtir") { like(t) },
        MenuAction("Adicionar à playlist…") { dialog = DialogSpec.Choose(t) },
    )

    fun playPlaylist(name: String, tracks: List<Track>, start: Int = 0) {
        store.setQueueSource("playlist:$name")
        conn.playList(tracks, start)
    }

    fun setOffline(name: String, on: Boolean) {
        if (on && store.settings.offlineWifiOnly && dev.figueiredocn.trilha.player.AudioPipeline.isMetered(ctx)) {
            toast("Os downloads começam quando você estiver no Wi-Fi")
        }
        store.setOffline(name, on)
        if (!on) toast("Downloads de “$name” removidos")
    }

    fun setTrackOffline(t: Track, on: Boolean) {
        store.setTrackOffline(t.id, on)
        toast(if (on) "“${t.title}” volta a ser baixada" else "“${t.title}” removida do download")
    }

    fun addTo(name: String, t: Track) =
        toast(if (store.addToPlaylist(name, t)) "Adicionada em $name" else "Já está em $name")

    fun newPlaylist(withTrack: Track?) {
        dialog = DialogSpec.Name("Nova playlist") { name ->
            store.createPlaylist(name, listOfNotNull(withTrack))
            toast("Playlist “$name” criada")
        }
    }

    fun saveQueueAsPlaylist() {
        val q = conn.queue
        dialog = DialogSpec.Name("Salvar fila como playlist") { name ->
            store.createPlaylist(name, q)
            toast("Fila salva em “$name”")
        }
    }

    fun confirmDeletePlaylist(name: String, after: () -> Unit) =
        confirm("Excluir playlist?", "A playlist “$name” será apagada. As músicas continuam no YouTube.") {
            store.deletePlaylist(name); after()
        }

    fun confirm(title: String, text: String, onYes: () -> Unit) { dialog = DialogSpec.Confirm(title, text, onYes) }

    fun explain(h: Help, on: Boolean) {
        dialog = DialogSpec.Info("${h.title}: ${if (on) "ATIVADO" else "DESATIVADO"}", if (on) h.on else h.off)
    }

    // ---------- importar do PC ----------
    fun importPc() { importLauncher?.invoke() }

    fun onImportFile(uri: Uri) {
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val txt = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                    store.importPc(txt)
                }
            }
            r.onSuccess { (lists, songs) ->
                dialog = DialogSpec.Info("Playlists importadas", "$lists playlists e $songs músicas novas foram adicionadas.")
            }.onFailure {
                dialog = DialogSpec.Info("Não consegui importar",
                    "Escolha o arquivo dados.json do Trilha para PC (fica em %APPDATA%\\Trilha).\n\nDetalhe: ${it.message}")
            }
        }
    }

    // ---------- relatório de erros ----------
    fun shareErrorLog() {
        val f = dev.figueiredocn.trilha.player.PlayerErrors.logFile(ctx)
        if (!f.exists() || f.length() == 0L) { toast("Nenhum erro registrado até agora"); return }
        runCatching {
            val dir = java.io.File(ctx.cacheDir, "updates").apply { mkdirs() }
            val copy = java.io.File(dir, "trilha-erros.txt"); f.copyTo(copy, overwrite = true)
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", copy)
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, "Trilha — relatório de erros")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(android.content.Intent.createChooser(send, "Enviar relatório de erros")
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { toast("Não consegui abrir o compartilhamento") }
    }

    // ---------- atualizações ----------
    fun checkUpdate(manual: Boolean) {
        if (manual) toast("Verificando atualizações…")
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Updater.check() } }
            store.updateSettings { it.copy(lastUpdateCheck = System.currentTimeMillis()) }
            r.onSuccess { info ->
                when {
                    info == null -> if (manual) toast("Você já está na versão mais nova (${BuildConfig.VERSION_NAME})")
                    manual || store.settings.skipVersion != info.version -> update = info
                }
            }.onFailure { if (manual) toast("Não consegui verificar agora. Tente mais tarde.") }
        }
    }

    fun installUpdate(info: Updater.Info) {
        updateProgress = 0
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching { Updater.download(ctx, info) { p -> updateProgress = p } }
            }
            updateProgress = null
            update = null
            r.onSuccess { runCatching { Updater.install(ctx, it) } }
                .onFailure { dialog = DialogSpec.Info("Falha ao baixar a atualização", it.message ?: "Tente de novo mais tarde.") }
        }
    }

    fun skipUpdate(info: Updater.Info) {
        store.updateSettings { it.copy(skipVersion = info.version) }
        update = null
    }
}
