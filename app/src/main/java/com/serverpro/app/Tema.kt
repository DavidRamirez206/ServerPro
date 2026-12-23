package com.serverpro.app

import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Oscuro = darkColorScheme(
    primary = Color(0xFF8EC5FF), onPrimary = Color(0xFF00325A),
    primaryContainer = Color(0xFF12395F), onPrimaryContainer = Color(0xFFD5E7FF),
    secondaryContainer = Color(0xFF1E3348), onSecondaryContainer = Color(0xFFD3E4F7),
    tertiary = Color(0xFF6FDBA0), onTertiary = Color(0xFF00391F),
    background = Color(0xFF0B131D), onBackground = Color(0xFFE3EAF2),
    surface = Color(0xFF0B131D), onSurface = Color(0xFFE3EAF2), onSurfaceVariant = Color(0xFFA9B7C6),
    surfaceContainer = Color(0xFF141F2C), outline = Color(0xFF5F7387), outlineVariant = Color(0xFF2B3B4C),
)

private val Claro = lightColorScheme(
    primary = Color(0xFF1B5E9B), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9E9FB), onPrimaryContainer = Color(0xFF0B2D4D),
    secondaryContainer = Color(0xFFDFEAF5), onSecondaryContainer = Color(0xFF14304A),
    tertiary = Color(0xFF1E7F4F), onTertiary = Color.White,
    background = Color(0xFFF5F8FC), onBackground = Color(0xFF14202B),
    surface = Color(0xFFF5F8FC), onSurface = Color(0xFF14202B), onSurfaceVariant = Color(0xFF50606F),
    surfaceContainer = Color.White, outline = Color(0xFF75879A), outlineVariant = Color(0xFFD3DEE9),
)

/** Ámbar para lo que está por vencer: se lee sobre las tarjetas en los dos temas. */
val ColorScheme.aviso get() = if (surface.luminance() < 0.5f) Color(0xFFFFB95C) else Color(0xFF8A5000)
val ColorScheme.fondoDeAviso get() = if (surface.luminance() < 0.5f) Color(0xFF33240F) else Color(0xFFFFF0D9)

enum class ModoDeTema(val nombre: String) { Automatico("Auto"), Claro("Claro"), Oscuro("Oscuro") }

@Composable
fun esOscuro(modo: ModoDeTema) = when (modo) {
    ModoDeTema.Automatico -> isSystemInDarkTheme()
    ModoDeTema.Claro -> false
    ModoDeTema.Oscuro -> true
}

@Composable
fun Tema(modo: ModoDeTema = ModoDeTema.Automatico, contenido: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (esOscuro(modo)) Oscuro else Claro, content = contenido)
