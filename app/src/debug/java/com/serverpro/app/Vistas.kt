package com.serverpro.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.tooling.preview.Preview
import com.serverpro.app.vpn.Muestra
import com.serverpro.app.vpn.Trafico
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
                Config.actual.sitio, {}, {},
            )
        }
    }
}

@Preview
@Composable
fun VistaCreando() = Tema { Creando() }

@Preview
@Composable
fun VistaGrafica() = Tema {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.safeDrawingPadding()) {
            GraficaDeTrafico(
                Trafico(List(60) { i -> Muestra(9e5f + 7e5f * kotlin.math.sin(i / 5f), 2e5f + 1e5f * kotlin.math.cos(i / 3f)) }, 48_200_000, 7_300_000),
            )
        }
    }
}

@Preview
@Composable
fun VistaEditar() = Tema { EditarConexion(com.serverpro.app.vpn.Servidor(), {}) {} }

@Preview
@Composable
fun VistaSinConexion() = Tema { Surface(Modifier.fillMaxSize()) { SinConexion({ false }, {}, {}) } }

/** La escena de la noche, para verla a cualquier hora. */
@Preview
@Composable
fun VistaNoche() = Tema { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Spacer(Modifier.fillMaxSize().drawBehind { escena(noche = true) }) } }
