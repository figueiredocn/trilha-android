@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package dev.figueiredocn.trilha.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.figueiredocn.trilha.terms.Terms

/** Mostra o texto em markdown simples (títulos, listas e negrito). */
@Composable
fun MarkdownText(md: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (raw in md.lines()) {
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Box(Modifier.height(2.dp))
                line.startsWith("# ") -> Text(line.drop(2), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                line.startsWith("## ") -> Text(line.drop(3), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = C.LaranjaClaro, modifier = Modifier.padding(top = 6.dp))
                line.startsWith("- ") -> Text("•  " + clean(line.drop(2)), fontSize = 14.sp, lineHeight = 20.sp)
                Regex("^\\d+\\. ").containsMatchIn(line) -> Text(clean(line), fontSize = 14.sp, lineHeight = 20.sp)
                else -> Text(clean(line), fontSize = 14.sp, lineHeight = 20.sp, color = C.Branco)
            }
        }
    }
}

private fun clean(s: String) = s.replace("**", "").replace("`", "")

@Composable
fun TermsScreen(onAccept: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val text = remember { Terms.text(ctx) }
    val scroll = rememberScrollState()
    val readToEnd by remember { derivedStateOf { scroll.value >= scroll.maxValue - 40 } }
    var agree by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(C.Noite).safeDrawingPadding().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Ic.Doc, null, tint = C.Laranja, modifier = Modifier.size(24.dp))
            Text(if (Terms.current(ctx) != null) "Termos atualizados" else "Antes de começar", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        val previous = remember { Terms.current(ctx) }
        if (previous != null) {
            Text("Os termos de uso foram atualizados (versão ${Terms.VERSION}): agora incluem as playlists offline, o pular partes sem música e o widget. Para continuar usando o Trilha, leia e aceite novamente. Seu aceite anterior (versão ${previous.termos_versao}) continua guardado no histórico.",
                color = C.LaranjaClaro, fontSize = 13.sp, lineHeight = 18.sp,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp).clip(RoundedCornerShape(10.dp)).background(C.LaranjaFundo).padding(10.dp))
        } else {
            Text("Leia os termos até o fim. O uso do Trilha é de sua responsabilidade e só é liberado após o aceite.",
                color = C.Cinza, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
        }
        Box(
            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(C.Grafite)
                .border(1.dp, C.Linha, RoundedCornerShape(14.dp))
        ) {
            Column(Modifier.verticalScroll(scroll).padding(16.dp)) { MarkdownText(text) }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(12.dp))
                .combinedClickable(enabled = readToEnd, onClick = { agree = !agree }).padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = agree, enabled = readToEnd, onCheckedChange = { agree = it },
                colors = CheckboxDefaults.colors(checkedColor = C.Laranja, checkmarkColor = C.Grafite),
            )
            Text(
                if (readToEnd) "Li e aceito os Termos de Uso e Licença, e assumo a responsabilidade pelo uso do app."
                else "Role o texto até o fim para poder aceitar.",
                fontSize = 13.sp, color = if (readToEnd) C.Branco else C.Cinza, lineHeight = 18.sp,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onExit, modifier = Modifier.weight(1f).height(50.dp)) { Text("Não aceito", color = C.Branco) }
            Button(
                onClick = onAccept, enabled = agree, modifier = Modifier.weight(1f).height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = C.Laranja, contentColor = C.Grafite),
            ) { Text("Aceito os termos", fontWeight = FontWeight.Bold) }
        }
    }
}
