package dev.figueiredocn.trilha.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object C {
    val Noite = Color(0xFF0A0D12)
    val Grafite = Color(0xFF14171D)
    val Painel = Color(0xFF1B1F27)
    val Linha = Color(0xFF262B34)
    val Borda = Color(0xFF2A303B)
    val Branco = Color(0xFFF2F4F7)
    val Cinza = Color(0xFF9AA3B2)
    val Laranja = Color(0xFFFF8A3D)
    val LaranjaClaro = Color(0xFFFFB27F)
    val LaranjaFundo = Color(0xFF2B1D12)
    val Verde = Color(0xFF3DDC97)

    private val capas = listOf(0xFF22324A, 0xFF2E2440, 0xFF1E3A33, 0xFF3A2A1E, 0xFF24303D, 0xFF33243A, 0xFF1F3340)
    fun capa(id: String?): Color = Color(capas[(id ?: "x").sumOf { it.code } % capas.size])
}

@Composable
fun TrilhaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = C.Laranja,
            onPrimary = C.Grafite,
            secondary = C.LaranjaClaro,
            background = C.Noite,
            onBackground = C.Branco,
            surface = C.Grafite,
            onSurface = C.Branco,
            surfaceVariant = C.Painel,
            onSurfaceVariant = C.Cinza,
            surfaceContainer = C.Painel,
            surfaceContainerHigh = C.Painel,
            outline = C.Borda,
            outlineVariant = C.Linha,
        ),
        content = {
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides C.Branco,
                content = content,
            )
        },
    )
}
