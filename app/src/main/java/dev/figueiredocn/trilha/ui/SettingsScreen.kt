@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.figueiredocn.trilha.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.figueiredocn.trilha.BuildConfig
import dev.figueiredocn.trilha.data.AppData
import dev.figueiredocn.trilha.data.Settings
import dev.figueiredocn.trilha.player.AudioPipeline
import dev.figueiredocn.trilha.update.Updater

/** Explicação mostrada ao ligar/desligar cada opção (igual ao Trilha do PC). */
data class Help(val title: String, val on: String, val off: String)

val HELP = mapOf(
    "preloadUrl" to Help("Pré-carregar a próxima",
        "Enquanto uma música toca, o Trilha já prepara a próxima. A troca entre músicas cai para menos de 1 segundo e quase não usa internet.",
        "Cada música só começa a carregar quando a anterior termina. Pode haver alguns segundos de silêncio entre elas. Use só se a sua internet for muito instável."),
    "preloadAudio" to Help("Baixar antes a próxima",
        "Nos últimos 45 segundos de cada música, a próxima é baixada (3 a 10 MB) e toca na hora, mesmo se a internet oscilar. Só no Wi-Fi e para músicas de até 15 minutos. O cache usa no máximo 400 MB.",
        "Economiza internet e espaço. Se “Pré-carregar a próxima” estiver ligado, a troca continua rápida."),
    "radioEarly" to Help("Rádio sem pausa",
        "No modo rádio, as músicas parecidas são buscadas enquanto a última da fila ainda toca. Não há espera quando a fila acaba.",
        "As músicas parecidas só são buscadas quando a fila acaba (alguns segundos de espera). Usa um pouco menos de internet."),
    "dataSaver" to Help("Economizar dados no 4G/5G",
        "Fora do Wi-Fi, o Trilha usa o áudio na menor qualidade disponível. Gasta bem menos do seu plano de dados.",
        "O áudio usa a melhor qualidade disponível, também nos dados móveis."),
    "skipNonMusic" to Help("Pular partes sem música",
        "Introduções, falas e cenas extras dos clipes são puladas sozinhas, usando as marcações colaborativas do SponsorBlock. Só o código do vídeo é consultado.",
        "Os clipes tocam inteiros, com introduções e falas."),
    "offlineWifiOnly" to Help("Baixar só no Wi-Fi",
        "As músicas das playlists offline só são baixadas no Wi-Fi. Fora dele, o download espera.",
        "As playlists offline também baixam pelos dados móveis (4G/5G). Pode gastar bastante do seu plano."),
    "offlineLowQuality" to Help("Downloads em qualidade econômica",
        "As próximas músicas baixadas ocupam cerca da metade do espaço, com qualidade de som um pouco menor.",
        "As músicas são baixadas na melhor qualidade disponível (cerca de 1 MB por minuto)."),
    "updateCheck" to Help("Avisar sobre versão nova",
        "Uma vez por dia o Trilha confere no GitHub se saiu versão nova e avisa você. Nada é instalado sem a sua confirmação.",
        "O Trilha não confere mais sozinho. Você ainda pode verificar em Ajustes › Verificar atualizações."),
)

fun ignoringBattery(ctx: Context): Boolean =
    ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

@Composable
fun SettingsScreen(a: Actions, data: AppData) {
    val ctx = LocalContext.current
    val s = data.settings
    var refresh by remember { mutableIntStateOf(0) }
    val battery = remember(refresh) { ignoringBattery(ctx) }
    val cacheMb = remember(refresh) { AudioPipeline.cachedBytes(ctx) / (1024 * 1024) }

    fun set(key: String, value: Boolean, fn: (Settings) -> Settings) {
        a.store.updateSettings(fn)
        a.explain(HELP.getValue(key), value)
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Ajustes", fontSize = 26.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp)) }

        item {
            SectionLabel("Troca rápida de música", Modifier.padding(start = 4.dp, bottom = 6.dp))
            Card {
                SettingRow("Pré-carregar a próxima", "A troca entre músicas fica com menos de 1 segundo", s.preloadUrl,
                    { v -> set("preloadUrl", v) { it.copy(preloadUrl = v) } }, false)
                SettingRow("Baixar antes a próxima", "Só no Wi-Fi · músicas de até 15 min · 3 a 10 MB cada", s.preloadAudio,
                    { v -> set("preloadAudio", v) { it.copy(preloadAudio = v) } }, true)
                SettingRow("Rádio sem pausa", "Busca as parecidas antes da fila acabar", s.radioEarly,
                    { v -> set("radioEarly", v) { it.copy(radioEarly = v) } }, true)
            }
        }
        item {
            SectionLabel("Reprodução", Modifier.padding(start = 4.dp, bottom = 6.dp))
            Card {
                SettingRow("Pular partes sem música", "Introduções e falas dos clipes (SponsorBlock)", s.skipNonMusic,
                    { v -> set("skipNonMusic", v) { it.copy(skipNonMusic = v) } }, false)
            }
        }
        item {
            val usedMb = dev.figueiredocn.trilha.offline.Downloads.usedBytes() / (1024 * 1024)
            SectionLabel("Playlists offline", Modifier.padding(start = 4.dp, bottom = 6.dp))
            Card {
                SettingRow("Baixar só no Wi-Fi", "Recomendado para não gastar o plano de dados", s.offlineWifiOnly,
                    { v -> set("offlineWifiOnly", v) { it.copy(offlineWifiOnly = v) }; dev.figueiredocn.trilha.offline.Downloads.setWifiOnly(ctx, v) }, false)
                SettingRow("Qualidade econômica", "Ocupa cerca da metade do espaço", s.offlineLowQuality,
                    { v -> set("offlineLowQuality", v) { it.copy(offlineLowQuality = v) } }, true)
                ActionRow("Espaço usado", "${data.offline.size} playlists offline", "$usedMb MB · Remover tudo", {
                    a.confirm("Remover todos os downloads?", "Nenhuma música vai tocar sem internet até baixar de novo. As playlists continuam salvas.") {
                        data.offline.forEach { a.store.setOffline(it, false) }
                        dev.figueiredocn.trilha.offline.Downloads.removeAll(ctx)
                    }
                }, true)
            }
        }
        item {
            SectionLabel("Dados móveis", Modifier.padding(start = 4.dp, bottom = 6.dp))
            Card {
                SettingRow("Economizar dados no 4G/5G", "Áudio em qualidade menor quando fora do Wi-Fi", s.dataSaver,
                    { v -> set("dataSaver", v) { it.copy(dataSaver = v) } }, false)
                ActionRow("Cache de músicas", "Músicas já ouvidas tocam sem internet · máx. 400 MB", "$cacheMb MB · Limpar",
                    { a.confirm("Limpar cache?", "As músicas baixadas serão apagadas do aparelho. Suas playlists não mudam.") {
                        AudioPipeline.clear(ctx); refresh++ } }, true)
            }
        }
        item {
            SectionLabel("App", Modifier.padding(start = 4.dp, bottom = 6.dp))
            Card {
                SettingRow("Avisar quando sair versão nova", "Confere o GitHub uma vez por dia", s.updateCheck,
                    { v -> set("updateCheck", v) { it.copy(updateCheck = v) } }, false)
                ActionRow("Verificar atualizações", "Versão instalada: ${BuildConfig.VERSION_NAME}", "Verificar", { a.checkUpdate(manual = true) }, true)
                ActionRow("Bateria", if (battery) "O Android não vai pausar o Trilha em segundo plano" else "Toque para o Android não pausar a música com a tela bloqueada",
                    if (battery) "Liberado" else "Liberar", {
                        if (!battery) runCatching {
                            ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                        }
                        refresh++
                    }, true)
                ActionRow("Importar playlists do PC", "Arquivo dados.json do Trilha para Windows", "Importar", { a.importPc() }, true)
                ActionRow("Enviar relatório de erros", "Arquivo erros.log, para mandar a quem está ajudando você", "Enviar", { a.shareErrorLog() }, true)
            }
        }
        item {
            SectionLabel("Termos e licença", Modifier.padding(start = 4.dp, bottom = 6.dp))
            Card {
                ActionRow("Termos de uso", "Texto aceito e comprovante do aceite", "Ver", { a.showTerms = true }, false)
                ActionRow("Exportar comprovante do aceite", "aceite.json, cópia dos termos e histórico", "Exportar", {
                    runCatching { ctx.startActivity(dev.figueiredocn.trilha.terms.Terms.exportIntent(ctx)) }
                }, true)
                ActionRow("Licença do software", "GNU GPL v3 · código aberto no GitHub", "Ver", { a.showLicense = true }, true)
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Trilha para Android · versão ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = C.Cinza)
                Text("github.com/${Updater.REPO}", fontSize = 12.sp, color = C.Cinza)
            }
        }
    }
}
