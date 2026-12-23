package dev.figueiredocn.trilha.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.figueiredocn.trilha.data.Store
import dev.figueiredocn.trilha.terms.Terms
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private lateinit var conn: PlayerConnection
    private val sharedLink = mutableStateOf<String?>(null)
    private val openRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        conn = PlayerConnection(this)
        handleIntent(intent)
        setContent { TrilhaTheme { App(conn, sharedLink, openRequest) } }
    }

    override fun onStart() { super.onStart(); if (Terms.isAccepted(this)) conn.connect() }
    override fun onStop() { conn.release(); super.onStop() }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Link compartilhado pelo app do YouTube (Compartilhar › Trilha). */
    private fun handleIntent(intent: Intent?) {
        intent?.getStringExtra("open")?.let { openRequest.value = it }
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
        Regex("https?://\\S+").find(text)?.value?.let { sharedLink.value = it }
    }
}

@Composable
fun App(conn: PlayerConnection, sharedLink: MutableState<String?>, openRequest: MutableState<String?>) {
    val ctx = LocalContext.current
    val store = remember { Store.get(ctx) }
    val data by store.data.collectAsStateWithLifecycle()
    var accepted by remember { mutableStateOf(Terms.isAccepted(ctx)) }

    if (!accepted) {
        TermsScreen(
            onAccept = { Terms.accept(ctx); accepted = true; conn.connect() },
            onExit = { (ctx as? Activity)?.finish() },
        )
        return
    }

    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val a = remember { Actions(ctx, store, conn, scope, snackbar) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showPlayer by rememberSaveable { mutableStateOf(false) }
    var openPlaylist by rememberSaveable { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(a::onImportFile) }
    a.importLauncher = { picker.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) }

    // Android 13+: pedir permissão de notificação (controles na tela bloqueada)
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val s = store.settings
        if (s.updateCheck && System.currentTimeMillis() - s.lastUpdateCheck > 20 * 3600_000L) {
            delay(5_000)
            a.checkUpdate(manual = false)
        }
    }
    LaunchedEffect(Unit) { while (true) { conn.tick(); delay(500) } }
    LaunchedEffect(sharedLink.value) { sharedLink.value?.let { a.openLink(it); sharedLink.value = null } }
    LaunchedEffect(openRequest.value) {
        when (openRequest.value) {
            "player" -> showPlayer = true
            "queue" -> { showPlayer = false; tab = 1 }
            "home" -> { showPlayer = false; tab = 0 }
        }
        openRequest.value = null
    }
    // playlists offline: baixa o que falta e acompanha o andamento
    LaunchedEffect(data.offline, data.playlists) { dev.figueiredocn.trilha.offline.Downloads.sync(ctx, data) }
    val dataNow by rememberUpdatedState(data)
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            dev.figueiredocn.trilha.offline.Downloads.refresh()
            if (++n % 20 == 0) dev.figueiredocn.trilha.offline.Downloads.tick(ctx, dataNow) // a cada ~30 s
            delay(1_500)
        }
    }
    LaunchedEffect(conn.error) { conn.error?.let { a.toast(it); conn.error = null } }
    val notice by dev.figueiredocn.trilha.player.PlayerErrors.last.collectAsStateWithLifecycle()
    LaunchedEffect(notice) { notice?.let { a.toast(it); dev.figueiredocn.trilha.player.PlayerErrors.consume() } }

    BackHandler(showPlayer) { showPlayer = false }
    BackHandler(!showPlayer && openPlaylist != null && tab == 2) { openPlaylist = null }
    BackHandler(!showPlayer && tab != 0 && openPlaylist == null) { tab = 0 }

    Scaffold(
        containerColor = C.Noite,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column(Modifier.background(C.Noite).navigationBarsPadding()) {
                MiniPlayer(conn) { showPlayer = true }
                NavBar(tab) { tab = it; if (it != 2) openPlaylist = null }
            }
        },
    ) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).statusBarsPadding()) {
            when (tab) {
                0 -> HomeScreen(a, data, onOpenPlaylist = { openPlaylist = it; tab = 2 }, onSettings = { tab = 3 })
                1 -> QueueScreen(a, data)
                2 -> PlaylistsScreen(a, data, openPlaylist) { openPlaylist = it }
                else -> SettingsScreen(a, data)
            }
        }
    }

    if (showPlayer) {
        Box(Modifier.fillMaxSize().background(C.Noite).safeDrawingPadding()) {
            PlayerScreen(a, data, onClose = { showPlayer = false }, onQueue = { showPlayer = false; tab = 1 })
        }
    }

    Dialogs(a, data.playlists.keys.toList())
}

@Composable
private fun Dialogs(a: Actions, playlists: List<String>) {
    val ctx = LocalContext.current
    when (val d = a.dialog) {
        is DialogSpec.Info -> AlertDialog(
            onDismissRequest = { a.dialog = null },
            title = { Text(d.title) }, text = { Text(d.text) },
            confirmButton = { TextButton(onClick = { a.dialog = null }) { Text("Entendi", color = C.LaranjaClaro) } },
            containerColor = C.Painel,
        )
        is DialogSpec.Confirm -> AlertDialog(
            onDismissRequest = { a.dialog = null },
            title = { Text(d.title) }, text = { Text(d.text) },
            confirmButton = { TextButton(onClick = { a.dialog = null; d.onYes() }) { Text("Confirmar", color = C.LaranjaClaro) } },
            dismissButton = { TextButton(onClick = { a.dialog = null }) { Text("Cancelar", color = C.Cinza) } },
            containerColor = C.Painel,
        )
        is DialogSpec.Name -> {
            var name by remember(d) { mutableStateOf("") }
            val exists = name.trim() in playlists
            AlertDialog(
                onDismissRequest = { a.dialog = null },
                title = { Text(d.title) },
                text = {
                    Column {
                        OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Nome da playlist") })
                        if (exists) Text("Já existe uma playlist com esse nome.", color = C.LaranjaClaro, fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    TextButton(enabled = name.isNotBlank() && !exists, onClick = { a.dialog = null; d.onDone(name.trim()) }) {
                        Text("Criar", color = C.LaranjaClaro)
                    }
                },
                dismissButton = { TextButton(onClick = { a.dialog = null }) { Text("Cancelar", color = C.Cinza) } },
                containerColor = C.Painel,
            )
        }
        is DialogSpec.Choose -> AlertDialog(
            onDismissRequest = { a.dialog = null },
            title = { Text("Adicionar à playlist") },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    playlists.forEach { name ->
                        TextButton(onClick = { a.dialog = null; a.addTo(name, d.track) }, modifier = Modifier.fillMaxWidth()) {
                            Text(name, color = C.Branco, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    TextButton(onClick = { a.newPlaylist(d.track) }, modifier = Modifier.fillMaxWidth()) {
                        Text("+ Nova playlist", color = C.LaranjaClaro, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = { TextButton(onClick = { a.dialog = null }) { Text("Fechar", color = C.Cinza) } },
            containerColor = C.Painel,
        )
        null -> {}
    }

    a.update?.let { info ->
        val progress = a.updateProgress
        AlertDialog(
            onDismissRequest = { if (progress == null) a.update = null },
            title = { Text("Nova versão do Trilha") },
            text = {
                Column {
                    Text("A versão ${info.version} está disponível. O Android vai pedir para confirmar a instalação; suas playlists continuam salvas.")
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), color = C.Laranja)
                        Text("Baixando… $progress%", fontSize = 12.sp, color = C.Cinza)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = progress == null, onClick = { a.installUpdate(info) }) { Text("Atualizar agora", color = C.LaranjaClaro) }
            },
            dismissButton = {
                if (progress == null) TextButton(onClick = { a.skipUpdate(info) }) { Text("Pular esta versão", color = C.Cinza) }
            },
            containerColor = C.Painel,
        )
    }

    if (a.showTimer) {
        val left = dev.figueiredocn.trilha.player.SleepTimer.label.collectAsStateWithLifecycle().value
        AlertDialog(
            onDismissRequest = { a.showTimer = false },
            title = { Text("Timer de sono") },
            text = {
                Column {
                    Text(if (left != null) "Ligado: $left" else "A música para sozinha depois do tempo escolhido.", color = C.Cinza, fontSize = 13.sp,
                        modifier = Modifier.padding(bottom = 8.dp))
                    listOf(15, 30, 45, 60, 90).forEach { m ->
                        TextButton(onClick = { dev.figueiredocn.trilha.player.SleepTimer.startMinutes(m); a.showTimer = false; a.toast("A música para em $m minutos") },
                            modifier = Modifier.fillMaxWidth()) { Text("$m minutos", color = C.Branco, modifier = Modifier.fillMaxWidth()) }
                    }
                    TextButton(onClick = { dev.figueiredocn.trilha.player.SleepTimer.endOfTrack(); a.showTimer = false; a.toast("Para no fim desta música") },
                        modifier = Modifier.fillMaxWidth()) { Text("No fim desta música", color = C.Branco, modifier = Modifier.fillMaxWidth()) }
                    if (left != null) TextButton(onClick = { dev.figueiredocn.trilha.player.SleepTimer.cancel(); a.showTimer = false; a.toast("Timer desligado") },
                        modifier = Modifier.fillMaxWidth()) { Text("Desligar timer", color = C.LaranjaClaro, modifier = Modifier.fillMaxWidth()) }
                }
            },
            confirmButton = { TextButton(onClick = { a.showTimer = false }) { Text("Fechar", color = C.Cinza) } },
            containerColor = C.Painel,
        )
    }

    if (a.showTerms) {
        val receipt = remember { Terms.current(ctx) }
        AlertDialog(
            onDismissRequest = { a.showTerms = false },
            title = { Text("Termos de uso") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    receipt?.let {
                        Text("Aceito em ${it.aceito_em}\nVersão dos termos: ${it.termos_versao}\nApp: ${it.app_versao} · ${it.aparelho}\nSHA-256: ${it.sha256_termos}",
                            fontSize = 12.sp, color = C.LaranjaClaro, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(bottom = 12.dp))
                    }
                    MarkdownText(remember { Terms.text(ctx) })
                }
            },
            confirmButton = { TextButton(onClick = { a.showTerms = false }) { Text("Fechar", color = C.LaranjaClaro) } },
            containerColor = C.Painel,
        )
    }
    if (a.showLicense) {
        AlertDialog(
            onDismissRequest = { a.showLicense = false },
            title = { Text("GNU GPL v3") },
            text = {
                Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                    Text(remember { Terms.license(ctx) }, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = { TextButton(onClick = { a.showLicense = false }) { Text("Fechar", color = C.LaranjaClaro) } },
            containerColor = C.Painel,
        )
    }
}
