package com.hossa.centinela

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.hossa.centinela.nucleo.Nivel

private val Claro = lightColorScheme(
    primary = Color(0xFF1D2B53), onPrimary = Color.White,
    background = Color(0xFFF3F5FA), onBackground = Color(0xFF141A2E),
    surface = Color(0xFFF3F5FA), onSurface = Color(0xFF141A2E),
    surfaceVariant = Color.White, onSurfaceVariant = Color(0xFF55607D),
    outlineVariant = Color(0xFFD6DBE8), error = Color(0xFFB3261E),
)
private val Oscuro = darkColorScheme(
    primary = Color(0xFFB9C7FF), onPrimary = Color(0xFF101A3A),
    background = Color(0xFF0E1324), onBackground = Color(0xFFE6EAF7),
    surface = Color(0xFF0E1324), onSurface = Color(0xFFE6EAF7),
    surfaceVariant = Color(0xFF192038), onSurfaceVariant = Color(0xFFA5AFCB),
    outlineVariant = Color(0xFF2D3654), error = Color(0xFFFF9A90),
)

@Composable
fun Tema(contenido: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Oscuro else Claro, content = contenido)

@Composable
fun Nivel.color(): Color {
    val oscuro = isSystemInDarkTheme()
    return when (this) {
        Nivel.BAJO -> if (oscuro) Color(0xFF6FD3A8) else Color(0xFF14724C)
        Nivel.REVISAR -> if (oscuro) Color(0xFFFFB84D) else Color(0xFF8F5600)
        Nivel.PELIGRO -> if (oscuro) Color(0xFFFF8A80) else Color(0xFFB3261E)
    }
}

val Nivel.texto: String
    get() = when (this) {
        Nivel.BAJO -> "Riesgo bajo"
        Nivel.REVISAR -> "Conviene revisar"
        Nivel.PELIGRO -> "Riesgo alto"
    }
