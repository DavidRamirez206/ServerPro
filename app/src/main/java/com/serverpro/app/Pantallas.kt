package com.serverpro.app

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private const val REPOSITORIO = "github.com/DavidRamirez206/ServerPro"

@Composable
fun Aplicacion(modelo: Modelo) {
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.sinToquesHeredados(modelo.pantalla).safeDrawingPadding()) {
            when (val p = modelo.pantalla) {
                Pantalla.Inicio -> Inicio(modelo.paises, modelo.dias, modelo.hayAutomatico, modelo.buscando, modelo::crearConexion)
                // key: al recargar se empieza de cero
                is Pantalla.Verificacion -> key(p.credenciales) { Verificacion(modelo, p) }
                is Pantalla.Resultado -> Resultado(p.conexion, modelo.sitio.dominio, modelo::volverAlInicio)
            }
        }
    }
}

/** Al cambiar de pantalla descarta los toques por un instante: iban dirigidos a la anterior. */
@Composable
private fun Modifier.sinToquesHeredados(pantalla: Pantalla): Modifier {
    // Se toma aquí y no dentro de pointerInput, que no arranca hasta el primer toque.
    val limite = remember(pantalla) { SystemClock.uptimeMillis() + 600 }
    return pointerInput(limite) {
        awaitPointerEventScope {
            while (true) {
                val cambios = awaitPointerEvent(PointerEventPass.Initial).changes
                cambios.forEach { if (it.uptimeMillis < limite) it.consume() }
            }
        }
    }
}

@Composable
private fun Inicio(paises: List<Pais>, dias: Map<String, Int>, hayAutomatico: Boolean, buscando: Boolean, alCrear: (Pais?) -> Unit) {
    val opciones: List<Pais?> = if (hayAutomatico) listOf(null) + paises else paises
    var elegido by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Crea tu conexión", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text(
            "Elige un país", Modifier.padding(top = 4.dp, bottom = 20.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            opciones.forEachIndexed { i, pais ->
                val maximo = (pais?.let(::listOf) ?: paises).flatMap { it.opciones }
                    .mapNotNull { o -> o.host?.let { dias[it.lowercase()] } }.maxOrNull()
                TarjetaPais(pais?.nombre, maximo, i == elegido) { elegido = i }
            }
        }
        BotonGrande(if (buscando) "Buscando servidor…" else "Crear conexión", activo = !buscando) { alCrear(opciones[elegido]) }
        Creditos(Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun Creditos(modifier: Modifier) {
    val navegador = LocalUriHandler.current
    val freno = remember { Freno(1500, SystemClock::elapsedRealtime) }
    Column(modifier.padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            "Desarrollado por Ismael Barrionuevo",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
        )
        Text(
            REPOSITORIO,
            // Sin navegador instalado no hay nada que abrir: la dirección queda a la vista.
            Modifier.clickable { if (freno.pasa()) runCatching { navegador.openUri("https://$REPOSITORIO") } }.padding(vertical = 6.dp),
            color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall,
        )
    }
}

/** [nombre] null = automático. */
@Composable
private fun TarjetaPais(nombre: String?, dias: Int?, elegida: Boolean, alElegir: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(18.dp)
    val fondo by animateColorAsState(if (elegida) colores.primaryContainer else colores.surfaceContainer, label = "fondo")
    val borde by animateColorAsState(if (elegida) colores.primary else colores.outlineVariant, label = "borde")
    Row(
        Modifier.fillMaxWidth().clip(forma).background(fondo).border(if (elegida) 2.dp else 1.dp, borde, forma)
            .selectable(elegida, role = Role.RadioButton, onClick = alElegir)
            .heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Bandera(nombre)
        Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
            Text(nombre ?: "Automático", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            AnimatedVisibility(dias != null) {
                Text("Hasta ${enDias(dias ?: 0)}", color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
        RadioButton(selected = elegida, onClick = null)
    }
}

@Composable
private fun Verificacion(modelo: Modelo, datos: Pantalla.Verificacion) {
    var progreso by remember { mutableIntStateOf(0) }
    var fallo by remember { mutableStateOf(false) }
    var pagina by remember { mutableStateOf<PaginaWeb?>(null) }
    var noCreada by remember { mutableStateOf(false) }

    var creando by remember { mutableStateOf(false) }

    // Mientras se crea la cuenta no se puede salir por accidente: se perdería.
    BackHandler { if (!creando) modelo.volverAlInicio() }

    // En cuanto la página muestra la cuenta creada, la app pasa sola al resultado.
    LaunchedEffect(pagina, creando) {
        while (pagina != null) {
            delay(if (creando) 400 else 1000)
            pagina?.leerTexto(modelo::usarResultado)
        }
    }
    // Si el sitio no contesta o responde algo inesperado, se vuelve a mostrar la página.
    LaunchedEffect(creando) {
        if (creando) {
            delay(25_000)
            creando = false
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (noCreada) "No se creó la cuenta. Ya pusimos otro usuario: inténtalo de nuevo"
                else "Resuelve la verificación y toca el botón de crear",
                style = MaterialTheme.typography.titleMedium,
            )
            Text("${datos.opcion.pais} · Servicio de ${modelo.sitio.dominio}", style = MaterialTheme.typography.labelMedium)
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val bloqueados = modelo.bloqueados
            when {
                fallo -> Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Esta página no está funcionando ahora.", style = MaterialTheme.typography.titleMedium)
                    Text("Recárgala, o vuelve atrás y elige otro país.")
                }
                bloqueados == null -> CircularProgressIndicator()
                else -> AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { contexto ->
                        usarEspanol()
                        val sitio = modelo.sitio
                        PaginaWeb(
                            contexto, sitio, Bloqueador(sitio.dominio, bloqueados, sitio.permitidos), datos.credenciales,
                            alCargar = { progreso = it },
                            alFallar = { fallo = true; creando = false },
                            alEnviar = { creando = true; noCreada = false },
                            alNoCrear = { creando = false; noCreada = true },
                            alPedirVerificacion = { creando = false },
                        ).also { pagina = it; it.abrir(datos.opcion.url) }
                    },
                    onRelease = { pagina = null; it.destroy() },
                )
            }
            if (!fallo && progreso < 100) {
                LinearProgressIndicator(progress = { progreso / 100f }, Modifier.fillMaxWidth().align(Alignment.TopCenter))
            }
        }

        OutlinedButton(onClick = modelo::recargar, Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 48.dp)) {
            Text("Recargar página")
        }
    }
    AnimatedVisibility(creando, enter = fadeIn(tween(150)), exit = fadeOut()) { Creando() }
}

/** Tapa la página mientras el sitio crea la cuenta. Surface no deja pasar los toques a lo que hay detrás. */
@Composable
internal fun Creando() {
    Surface(Modifier.fillMaxSize()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            EstrellitaSaltando()
            Text(
                "Espera un momento,", Modifier.padding(top = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
            )
            Text(
                "mientras Estrellita crea tu conexión", Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
internal fun Resultado(conexion: Conexion, sitio: String, alVolver: () -> Unit) {
    val contexto = LocalContext.current
    val colores = MaterialTheme.colorScheme
    var copiado by rememberSaveable { mutableStateOf<String?>(null) }
    val copiarDato = { texto: String -> copiar(contexto, texto); copiado = texto }
    var confirmar by remember { mutableStateOf(false) }
    val salir = { if (copiado == null) confirmar = true else alVolver() }
    BackHandler(onBack = salir)

    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("Aún no has copiado tu conexión") },
            text = { Text("Si sales ahora, la pierdes.") },
            confirmButton = { TextButton(onClick = { copiarDato(conexion.completa); confirmar = false }) { Text("Copiar todo") } },
            dismissButton = { TextButton(onClick = alVolver) { Text("Salir sin copiar") } },
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MarcaDeListo()
        Text(
            "Tu conexión está lista", Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
        )
        conexion.vence?.let { vence ->
            val fecha = remember(vence) {
                DateTimeFormatter.ofPattern("EEEE d 'de' MMMM, h:mm a", Locale.forLanguageTag("es-CO")).format(vence.atZone(ZoneId.systemDefault()))
            }
            Text(
                "Dura ${enDias(diasHasta(vence))}",
                Modifier.padding(top = 12.dp).background(colores.secondaryContainer, CircleShape).padding(horizontal = 16.dp, vertical = 6.dp),
                color = colores.onSecondaryContainer, style = MaterialTheme.typography.titleMedium,
            )
            Text("Vence el $fecha", Modifier.padding(top = 8.dp), color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }

        Tarjeta(Modifier.padding(top = 24.dp)) {
            SelectionContainer {
                Text(conexion.completa, Modifier.padding(bottom = 16.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
            }
            BotonGrande(if (copiado == conexion.completa) "¡Copiado!" else "Copiar todo") { copiarDato(conexion.completa) }
        }

        Tarjeta(Modifier.padding(top = 16.dp)) {
            listOf(
                "Host:puerto del servidor" to conexion.servidor,
                "Usuario" to conexion.usuario,
                "Contraseña" to conexion.contrasena,
            ).forEachIndexed { i, (nombre, valor) ->
                if (i > 0) HorizontalDivider(Modifier.padding(vertical = 12.dp), color = colores.outlineVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(nombre, color = colores.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                        SelectionContainer { Text(valor, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyLarge) }
                    }
                    FilledTonalButton(onClick = { copiarDato(valor) }) { Text(if (copiado == valor) "¡Copiado!" else "Copiar") }
                }
            }
        }

        TextButton(onClick = salir, Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 56.dp)) { Text("Crear otra conexión") }
        Text(
            "Este servidor lo administra $sitio. Quien lo administra puede ver a qué páginas entras, " +
                "así que evita usarlo para bancos o datos privados.",
            Modifier.padding(top = 8.dp),
            color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun Tarjeta(modifier: Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, forma)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma).padding(16.dp),
        content = contenido,
    )
}

/** Círculo verde con un visto que se dibuja al aparecer. */
@Composable
private fun MarcaDeListo() {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) { avance.animateTo(1f, tween(600)) }
    val fondo = MaterialTheme.colorScheme.tertiary
    val trazo = MaterialTheme.colorScheme.onTertiary
    Canvas(Modifier.size(64.dp)) {
        drawCircle(fondo, size.minDimension / 2 * (avance.value * 2).coerceAtMost(1f))
        val puntos = listOf(Offset(0.29f, 0.52f), Offset(0.44f, 0.66f), Offset(0.71f, 0.36f)).map { Offset(it.x * size.width, it.y * size.height) }
        val visto = (avance.value * 2 - 1).coerceIn(0f, 1f)
        val grosor = size.width * 0.08f
        if (visto > 0) drawLine(trazo, puntos[0], lerp(puntos[0], puntos[1], (visto * 3).coerceAtMost(1f)), grosor, StrokeCap.Round)
        if (visto > 1 / 3f) drawLine(trazo, puntos[1], lerp(puntos[1], puntos[2], (visto * 3 - 1) / 2), grosor, StrokeCap.Round)
    }
}

@Composable
private fun BotonGrande(texto: String, activo: Boolean = true, alTocar: () -> Unit) {
    Button(onClick = alTocar, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled = activo, shape = RoundedCornerShape(16.dp)) {
        Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private fun enDias(n: Int) = if (n == 1) "1 día" else "$n días"

/** Redondea al día más cercano: recién creada, a una cuenta de 7 días le quedan 6 días y 23 horas. */
fun diasHasta(vence: Instant, ahora: Instant = Instant.now()): Int =
    (Duration.between(ahora, vence).toMinutes() / (24.0 * 60)).roundToInt().coerceAtLeast(0)

private fun copiar(contexto: Context, texto: String) {
    val clip = ClipData.newPlainText("Conexión", texto)
    // Android 13+: no muestra la contraseña en la vista previa del portapapeles.
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    contexto.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
