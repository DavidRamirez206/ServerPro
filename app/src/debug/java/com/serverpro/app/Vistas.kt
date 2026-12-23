package com.serverpro.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import java.time.Duration
import java.time.Instant

/** Vista previa del resultado con datos inventados. Solo existe en la versión de prueba. */
@Preview
@Composable
fun VistaResultado() = Tema {
    Surface {
        Box(Modifier.safeDrawingPadding()) {
            Resultado(
                Conexion(
                    "ca3.ejemplo.com:1-65535@abc12345-ejemplo.com:xyz98765", "ca3.ejemplo.com:1-65535",
                    "abc12345-ejemplo.com", "xyz98765", Instant.now() + Duration.ofDays(7),
                ),
                "ejemplo.com",
            ) {}
        }
    }
}

@Preview
@Composable
fun VistaCreando() = Tema { Creando() }
