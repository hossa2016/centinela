package com.hossa.centinela

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.hossa.centinela.nucleo.Nivel

// Los mismos negro y dorado del icono. El dorado no se usa para estados: se confundiría con «revisar».
private val Claro = lightColorScheme(
    primary = Color(0xFF1A1C22), onPrimary = Color(0xFFF4C95D),
    secondary = Color(0xFF7A5A00), onSecondary = Color.White,
    background = Color(0xFFF6F5F1), onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFF6F5F1), onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color.White, onSurfaceVariant = Color(0xFF5A5B62),
    surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFE6E4DC),
    outline = Color(0xFF7B7C84), outlineVariant = Color(0xFFDCDAD2),
    error = Color(0xFFB3261E), onError = Color.White,
)
private val Oscuro = darkColorScheme(
    primary = Color(0xFFF4C95D), onPrimary = Color(0xFF1A1C22),
    secondary = Color(0xFFF4C95D), onSecondary = Color(0xFF1A1C22),
    background = Color(0xFF0F1014), onBackground = Color(0xFFEDEBE4),
    surface = Color(0xFF0F1014), onSurface = Color(0xFFEDEBE4),
    surfaceVariant = Color(0xFF1C1E25), onSurfaceVariant = Color(0xFFB2B1AA),
    surfaceContainerHigh = Color(0xFF23262E), surfaceContainerHighest = Color(0xFF33363F),
    outline = Color(0xFF8D8E95), outlineVariant = Color(0xFF33363F),
    error = Color(0xFFFF8A80), onError = Color(0xFF3A0905),
)

@Composable
fun Tema(contenido: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Oscuro else Claro, content = contenido)

@Composable
fun Nivel.color(): Color {
    val oscuro = isSystemInDarkTheme()
    return when (this) {
        Nivel.BAJO -> if (oscuro) Color(0xFF6FD3A8) else Color(0xFF14724C)
        Nivel.REVISAR -> if (oscuro) Color(0xFFFFA24D) else Color(0xFF9A4B00)
        Nivel.PELIGRO -> if (oscuro) Color(0xFFFF8A80) else Color(0xFFB3261E)
    }
}

val Nivel.texto: String
    get() = when (this) {
        Nivel.BAJO -> "Riesgo bajo"
        Nivel.REVISAR -> "Conviene revisar"
        Nivel.PELIGRO -> "Riesgo alto"
    }

/** Cada nivel tiene su propia forma, para no depender del color. */
val Nivel.icono: Int
    get() = when (this) {
        Nivel.BAJO -> R.drawable.ic_bajo
        Nivel.REVISAR -> R.drawable.ic_revisar
        Nivel.PELIGRO -> R.drawable.ic_alto
    }

/** Lo que se muestra al usuario: «no pude revisarlo» no es lo mismo que «riesgo bajo» ni que «sospechoso». */
val com.hossa.centinela.nucleo.Informe.etiqueta: String get() = if (sinRevisar) "No pude revisarlo" else nivel.texto

val com.hossa.centinela.nucleo.Informe.esPrueba: Boolean get() = hallazgos.size == 1 && hallazgos[0].titulo.contains("EICAR")
