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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

private const val REPOSITORIO = "github.com/DavidRamirez206/ServerPro"

@Composable
fun Aplicacion(modelo: Modelo) {
    // Aquí y no en cada pantalla: la respuesta del permiso llega aunque la pantalla haya cambiado.
    val conectar = recordarConectar()
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.sinToquesHeredados(modelo.pantalla)) {
            AnimatedContent(
                modelo.pantalla,
                transitionSpec = {
                    // Al volver al inicio, el movimiento va al revés que al entrar.
                    val sentido = if (targetState == Pantalla.Inicio) -1 else 1
                    (fadeIn(tween(260, 60)) + slideInHorizontally(tween(320)) { sentido * it / 8 }) togetherWith
                        (fadeOut(tween(160)) + slideOutHorizontally(tween(320)) { -sentido * it / 8 }) using null
                },
                // Recargar la página cambia los datos, pero sigue siendo la misma pantalla.
                contentKey = { it::class },
                label = "pantalla",
            ) { p ->
                // El inicio llega hasta los bordes de la pantalla y pone sus propios márgenes.
                Box(if (p == Pantalla.Inicio) Modifier.fillMaxSize() else Modifier.fillMaxSize().safeDrawingPadding()) { when (p) {
                    Pantalla.Inicio -> Principal(
                        modelo.actual, conectar, modelo::usarServidor, modelo::borrarServidor, modelo::verCrearCuenta, modelo::verServidores,
                            modelo.tema, modelo::cambiarTema, modelo.vencio, modelo::quitarVencidas,
                    )
                    Pantalla.SinConexion -> SinConexion(modelo::probarInternet, modelo::verCrearCuenta, modelo::volverAlInicio)
                    Pantalla.CrearCuenta -> CrearCuenta(modelo.paises, modelo.dias, modelo.hayAutomatico, modelo.buscando, modelo::crearConexion, modelo::volverAlInicio)
                    // key: al recargar se empieza de cero
                    is Pantalla.Verificacion -> key(p.credenciales) { Verificacion(modelo, p) }
                    is Pantalla.Resultado -> Resultado(p.conexion, modelo.sitio, modelo::verCrearCuenta) {
                        modelo.usarCuenta(p.conexion)
                        modelo.actual?.let(conectar)
                    }
                    Pantalla.Servidores -> MisServidores(modelo.servidores, modelo::usarServidor, modelo::borrarServidor, modelo::volverAlInicio)
                } }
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
private fun CrearCuenta(paises: List<Pais>, dias: Map<String, Int>, hayAutomatico: Boolean, buscando: Boolean, alCrear: (Pais?) -> Unit, alVolver: () -> Unit) {
    BackHandler(onBack = alVolver)
    val opciones: List<Pais?> = if (hayAutomatico) listOf(null) + paises else paises
    var elegido by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Crear cuenta", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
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
        BotonGrande(if (buscando) "Buscando servidor…" else "Crear cuenta", activo = !buscando) { alCrear(opciones[elegido]) }
        TextButton(onClick = alVolver, Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) { Text("Volver") }
    }
}

@Composable
internal fun Creditos(modifier: Modifier) {
    val navegador = LocalUriHandler.current
    val freno = remember { Freno(1500, SystemClock::elapsedRealtime) }
    Column(modifier.padding(top = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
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
    var inicioSalto by remember { mutableLongStateOf(0L) }

    // Mientras se crea la cuenta no se puede salir por accidente: se perdería.
    BackHandler { if (!creando) modelo.volverAlInicio() }

    // En cuanto la página muestra la cuenta creada, la app pasa sola al resultado.
    LaunchedEffect(pagina, creando) {
        while (pagina != null) {
            delay(if (creando) 400 else 1000)
            pagina?.leerTexto { modelo.usarResultado(it, if (creando) faltaParaAterrizar(SystemClock.uptimeMillis() - inicioSalto) else 0) }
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
                            alFallar = { creando = false; if (!modelo.faltaInternet()) fallo = true },
                            alEnviar = { creando = true; inicioSalto = SystemClock.uptimeMillis(); noCreada = false },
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
/** Sigue sola cuando vuelve internet; el botón comprueba en el momento. */
@Composable
internal fun SinConexion(probar: suspend () -> Boolean, alSeguir: () -> Unit, alVolver: () -> Unit) {
    var intento by remember { mutableIntStateOf(0) }
    var probando by remember { mutableStateOf(false) }
    BackHandler(onBack = alVolver)
    LaunchedEffect(intento) {
        if (intento > 0) {
            probando = true
            // Un mínimo de tiempo, para que se note que sí lo está intentando.
            val minimo = launch { delay(1200) }
            val hay = probar()
            minimo.join()
            probando = false
            if (hay) return@LaunchedEffect alSeguir()
        }
        do delay(4000) while (!probar())
        alSeguir()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            EstrellitaDurmiendo()
            AnimatedContent(
                when { probando -> "Buscando internet…"; intento > 0 -> "Todavía no hay internet"; else -> "Sin conexión" },
                Modifier.padding(top = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, contentAlignment = Alignment.Center, label = "titulo",
            ) { Text(it, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
            Text(
                "Estrellita duerme hasta que vuelva internet. Revisa tu wifi o tus datos.", Modifier.padding(top = 8.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.fillMaxWidth().height(4.dp)) { if (probando) LinearProgressIndicator(Modifier.fillMaxWidth()) }
        BotonGrande(if (probando) "Buscando…" else "Reintentar", activo = !probando) { intento++ }
        TextButton(onClick = alVolver, Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)) { Text("Volver") }
    }
}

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
internal fun Resultado(conexion: Conexion, sitio: Sitio, alVolver: () -> Unit, alConectar: () -> Unit) {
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

        if (sitio.puertoSsh > 0) {
            Column(Modifier.padding(top = 24.dp)) { BotonGrande("Conectar", alTocar = alConectar) }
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

        TextButton(onClick = salir, Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 56.dp)) { Text("Crear otra cuenta") }
        Text(
            "Este servidor lo administra ${sitio.dominio}. Quien lo administra puede ver a qué páginas entras, " +
                "así que evita usarlo para bancos o datos privados.",
            Modifier.padding(top = 8.dp),
            color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun Tarjeta(modifier: Modifier, aviso: Boolean = false, contenido: @Composable ColumnScope.() -> Unit) {
    val colores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(18.dp)
    Column(
        modifier.fillMaxWidth().background(if (aviso) colores.fondoDeAviso else colores.surfaceContainer, forma)
            .border(1.dp, if (aviso) colores.aviso else colores.outlineVariant, forma).padding(16.dp),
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
internal fun BotonGrande(texto: String, activo: Boolean = true, alTocar: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val hundido by toque.collectIsPressedAsState()
    val escala by animateFloatAsState(if (hundido) 0.96f else 1f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "escala")
    Button(
        onClick = alTocar, Modifier.fillMaxWidth().heightIn(min = 56.dp).graphicsLayer { scaleX = escala; scaleY = escala },
        enabled = activo, shape = RoundedCornerShape(16.dp), interactionSource = toque,
    ) { Text(texto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
}

internal fun enDias(n: Int) = if (n == 1) "1 día" else "$n días"

/** Redondea al día más cercano: recién creada, a una cuenta de 7 días le quedan 6 días y 23 horas. */
fun diasHasta(vence: Instant, ahora: Instant = Instant.now()): Int =
    (Duration.between(ahora, vence).toMinutes() / (24.0 * 60)).roundToInt().coerceAtLeast(0)

internal fun copiar(contexto: Context, texto: String) {
    val clip = ClipData.newPlainText("Conexión", texto)
    // Android 13+: no muestra la contraseña en la vista previa del portapapeles.
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    contexto.getSystemService(ClipboardManager::class.java).setPrimaryClip(clip)
}
