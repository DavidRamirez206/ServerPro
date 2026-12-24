package com.serverpro.app

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.serverpro.app.vpn.EstadoVpn
import com.serverpro.app.vpn.Muestra
import com.serverpro.app.vpn.Protocolo
import com.serverpro.app.vpn.Registro
import com.serverpro.app.vpn.Servidor
import com.serverpro.app.vpn.Trafico
import com.serverpro.app.vpn.Vpn
import com.serverpro.app.vpn.conCadena
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pantalla de inicio, con el menú lateral y dos secciones: la conexión y sus registros. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Principal(
    servidor: Servidor?, alConectar: (Servidor) -> Unit, alGuardar: (Servidor) -> Unit, alBorrar: (Servidor) -> Unit,
    alCrearCuenta: () -> Unit, alVerServidores: () -> Unit, tema: ModoDeTema, alCambiarTema: (ModoDeTema) -> Unit,
    vencio: Boolean, alPasarElTiempo: () -> Unit,
) {
    val menu = rememberDrawerState(DrawerValue.Closed)
    val alcance = rememberCoroutineScope()
    val paginas = rememberPagerState { 2 }
    val irA = { i: Int -> alcance.launch { paginas.animateScrollToPage(i) } }
    var editando by remember { mutableStateOf<Servidor?>(null) }
    var porBorrar by remember { mutableStateOf<Servidor?>(null) }
    val estado by Vpn.estado.collectAsState()
    var ahora by remember { mutableStateOf(Instant.now()) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ciclo) {
        // Solo con la app a la vista: en segundo plano no hay nada que refrescar.
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                ahora = Instant.now()
                alPasarElTiempo()
                delay(30_000)
            }
        }
    }
    BackHandler(menu.isOpen) { alcance.launch { menu.close() } }
    editando?.let { EditarConexion(it, { s -> editando = null; alGuardar(s) }) { editando = null } }
    porBorrar?.let { ConfirmarBorrado(it, alBorrar) { porBorrar = null } }

    // Espera a que el menú termine de cerrarse, para que no se mezclen las dos animaciones.
    val cerrarY = { seguir: () -> Unit -> alcance.launch { menu.close(); seguir() } }
    ModalNavigationDrawer(
        drawerState = menu,
        // El menú se abre solo con su botón: deslizar sirve para cambiar entre Inicio y Registros.
        gesturesEnabled = menu.isOpen,
        drawerContent = { Menu(tema, alCambiarTema, { cerrarY {} }, { cerrarY(alCrearCuenta) }, { cerrarY(alVerServidores) }) },
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Row(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ alcance.launch { menu.open() } }) { Icon(Iconos.Menu, "Abrir el menú") }
                Text("ServerPro", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            PrimaryTabRow(paginas.targetPage) {
                listOf("Inicio", "Registros").forEachIndexed { i, nombre ->
                    Tab(paginas.targetPage == i, { irA(i) }, text = { Text(nombre, style = MaterialTheme.typography.titleSmall) })
                }
            }
            HorizontalPager(paginas, Modifier.weight(1f), beyondViewportPageCount = 1) { pagina ->
                if (pagina == 1) Registros(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 16.dp)) else Box(Modifier.fillMaxSize()) {
                    val visible = trasElSalto(estado)
                    androidx.compose.animation.AnimatedVisibility(visible is EstadoVpn.Conectada, enter = fadeIn(tween(500)), exit = fadeOut(tween(200))) {
                        Escena(Modifier.fillMaxSize())
                    }
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val trafico by Vpn.trafico.collectAsState()
                        GraficaDeTrafico(if (estado is EstadoVpn.Conectada) trafico else null)
                        AnimatedContent(
                            visible, contentKey = { it::class }, label = "estado",
                            transitionSpec = {
                                (fadeIn(tween(280, 80)) + scaleIn(spring(dampingRatio = 0.7f, stiffness = 380f), 0.92f)) togetherWith fadeOut(tween(200)) using SizeTransform(clip = false)
                            },
                        ) { e ->
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                EstadoConexion(e, ahora, alReintentar = { servidor?.let(alConectar) }, alVerRegistros = { irA(1) }, alCrearCuenta = alCrearCuenta)
                                when (e) {
                                    is EstadoVpn.Conectando -> EstrellitaSaltando(Modifier.align(Alignment.CenterHorizontally))
                                    is EstadoVpn.Conectada -> Unit
                                    else -> Eleccion(servidor, vencio, ahora, alConectar, { editando = it }, { porBorrar = it }, alCrearCuenta)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** El estado que se muestra: al conectar muy rápido, espera a que Estrellita termine su salto. Cancelar no espera. */
@Composable
private fun trasElSalto(estado: EstadoVpn): EstadoVpn {
    var visible by remember { mutableStateOf(estado) }
    var inicio by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(estado) {
        if (estado is EstadoVpn.Conectando) {
            if (visible !is EstadoVpn.Conectando) inicio = SystemClock.uptimeMillis()
        } else if (visible is EstadoVpn.Conectando && estado != EstadoVpn.Desconectada) {
            delay(faltaParaAterrizar(SystemClock.uptimeMillis() - inicio))
        }
        visible = estado
    }
    return visible
}

/** La conexión elegida, lista para conectar, o la invitación a crear una. */
@Composable
private fun Eleccion(
    servidor: Servidor?, vencio: Boolean, ahora: Instant, alConectar: (Servidor) -> Unit, alEditar: (Servidor) -> Unit, alBorrar: (Servidor) -> Unit, alCrearCuenta: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    if (servidor == null) {
        Text(
            if (vencio) "Tu cuenta venció. Crea otra gratis en un momento." else "Para empezar necesitas una cuenta. Es gratis y se crea en un momento.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
        )
        BotonGrande("Crear cuenta gratis", alTocar = alCrearCuenta)
        TextButton({ alEditar(Servidor()) }, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Ya tengo una cuenta o un servidor") }
    } else {
        val porVencer = servidor.porVencer(ahora)
        Tarjeta(Modifier.clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = "Cambiar") { alEditar(servidor) }, porVencer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(servidor.protocolo.icono, null, tint = MaterialTheme.colorScheme.primary)
                val vence = servidor.vence?.takeIf { !porVencer }?.let { " · vence en ${cuantoFalta(it, ahora)}" }.orEmpty()
                Titulos(servidor.titulo, servidor.protocolo.nombre + vence, Modifier.weight(1f).padding(horizontal = 16.dp))
                IconButton({ alEditar(servidor) }) { Icon(Iconos.Editar, "Cambiar la conexión") }
                IconButton({ alBorrar(servidor) }) { Icon(Iconos.Borrar, "Borrar la conexión") }
            }
            if (porVencer) AvisoPorVencer(servidor, ahora, alCrearCuenta)
        }
        BotonGrande("Conectar") { alConectar(servidor) }
    }
}

private val Protocolo.icono get() = when (this) {
    Protocolo.AUTO -> Iconos.Automatico
    Protocolo.SSH -> Iconos.Clave
    Protocolo.UDP -> Iconos.Rayo
    Protocolo.WIREGUARD -> Iconos.Conexion
}

@Composable
private fun Menu(
    tema: ModoDeTema, alCambiarTema: (ModoDeTema) -> Unit, alCerrar: () -> Unit, alCrearCuenta: () -> Unit, alVerServidores: () -> Unit,
) = ModalDrawerSheet {
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 24.dp)) {
        Row(Modifier.padding(start = 12.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(60.dp).clip(CircleShape).background(colorResource(R.color.icono_fondo)), Alignment.Center) {
                // El dibujo del icono trae margen para que cada marca lo recorte: aquí se amplía hasta el círculo.
                Image(painterResource(R.drawable.ic_frente), null, Modifier.requiredSize(86.dp))
            }
            Text("ServerPro", Modifier.padding(start = 16.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Opcion("Conexión", Iconos.Conexion, true, alCerrar)
        Opcion("Crear cuenta de conexión", Iconos.CrearCuenta, false, alCrearCuenta)
        Opcion("Mis servidores", Iconos.Servidores, false, alVerServidores)
        PermisoDeBateria { activo, alCambiar ->
            Opcion("Seguir en segundo plano", Iconos.Bateria, false, alCambiar, Modifier.semantics { stateDescription = if (activo) "Activado" else "Desactivado" }) {
                Switch(activo, null)
            }
        }
        Spacer(Modifier.weight(1f))
        Text("Tema", Modifier.padding(start = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 20.dp)) {
            ModoDeTema.entries.forEachIndexed { i, modo ->
                SegmentedButton(tema == modo, { alCambiarTema(modo) }, SegmentedButtonDefaults.itemShape(i, ModoDeTema.entries.size)) { Text(modo.nombre) }
            }
        }
        HorizontalDivider()
        Creditos(Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun Opcion(
    texto: String, icono: ImageVector, elegida: Boolean, alTocar: () -> Unit, modifier: Modifier = Modifier, alFinal: @Composable (() -> Unit)? = null,
) = NavigationDrawerItem(
    { Text(texto, style = MaterialTheme.typography.titleSmall) }, elegida, alTocar, modifier.padding(vertical = 2.dp), icon = { Icon(icono, null) }, badge = alFinal,
)

/** Ventana para elegir el tipo de conexión y escribir sus datos. */
@Composable
internal fun EditarConexion(original: Servidor, alGuardar: (Servidor) -> Unit, alCerrar: () -> Unit) {
    val contexto = LocalContext.current
    // No va a rememberSaveable: Android guardaría la contraseña fuera del almacén cifrado.
    var s by remember { mutableStateOf(original) }
    var error by remember { mutableStateOf<String?>(null) }
    var avanzadas by remember { mutableStateOf(false) }
    val cambiar = { nuevo: Servidor -> s = nuevo; error = null }
    val abrirArchivo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) leerTexto(contexto, uri)?.let { cambiar(s.copy(wireguard = it)) } ?: run { error = "No se pudo leer ese archivo." }
    }
    Dialog(alCerrar, DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        // Ocupa todo el alto y se apoya arriba: así, al cambiar de tipo, la ventana no se mueve y las opciones se quedan quietas.
        Box(Modifier.fillMaxSize().imePadding().padding(16.dp), Alignment.TopCenter) { Surface(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Tu conexión", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Protocolo.entries.forEach { p -> TipoDeConexion(p, s.protocolo == p) { cambiar(s.copy(protocolo = p)) } }
                }
                AnimatedContent(
                    s.protocolo == Protocolo.WIREGUARD, label = "datos",
                    transitionSpec = { fadeIn(tween(220, 90)) togetherWith fadeOut(tween(90)) using SizeTransform { _, _ -> tween(260) } },
                ) { wireguard -> Column(Modifier.animateContentSize(tween(260)), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (wireguard) {
                    OutlinedButton({ runCatching { abrirArchivo.launch("*/*") } }, Modifier.fillMaxWidth()) { Text("Abrir archivo .conf") }
                    Campo("O pega aquí su contenido", s.wireguard, lineas = 4) { cambiar(s.copy(wireguard = it, vence = null)) }
                } else {
                    OutlinedButton({
                        val copiado = pegar(contexto)?.let { s.conCadena(it) }
                        if (copiado != null) cambiar(copiado) else error = "Lo que copiaste no son los datos de una conexión."
                    }, Modifier.fillMaxWidth()) {
                        Icon(Iconos.Pegar, null, Modifier.size(18.dp))
                        Text("Pegar los datos que copié", Modifier.padding(start = 8.dp))
                    }
                    Datos(s, cambiar)
                    if (!avanzadas) TextButton({ avanzadas = true }) { Text("Opciones avanzadas") } else {
                        Campo("Nombre para reconocerla", s.nombre) { cambiar(s.copy(nombre = it)) }
                        if (s.protocolo == Protocolo.AUTO) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                PuertoSsh(s, cambiar, "Puerto SSH", Modifier.weight(1f))
                                PuertosUdp(s, cambiar, "Puertos UDP", Modifier.weight(1f))
                            }
                        }
                        if (s.protocolo == Protocolo.SSH || s.protocolo == Protocolo.AUTO) {
                            Campo("Puerto de badvpn-udpgw (0 si no tiene)", s.puertoUdpgw.toString(), KeyboardType.Number) { cambiar(s.copy(puertoUdpgw = numero(it))) }
                            if (s.protocolo == Protocolo.SSH) Campo("Clave privada (en vez de contraseña)", s.clavePrivada, lineas = 3) { cambiar(s.copy(clavePrivada = it)) }
                        }
                    }
                }
                } }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                BotonGrande("Guardar") {
                    error = s.problema()
                    if (error == null) alGuardar(s)
                }
                TextButton(alCerrar, Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Cancelar") }
            }
        } }
    }
}

@Composable
private fun TipoDeConexion(p: Protocolo, elegido: Boolean, alElegir: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().clip(forma).background(if (elegido) colores.primaryContainer else colores.surfaceContainer)
            .border(if (elegido) 2.dp else 1.dp, if (elegido) colores.primary else colores.outlineVariant, forma)
            .selectable(elegido, role = Role.RadioButton, onClick = alElegir).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(p.icono, null, tint = if (elegido) colores.primary else colores.onSurfaceVariant)
        val para = when (p) {
            Protocolo.AUTO -> "Recomendado: usa la que funcione en tu red"
            Protocolo.SSH -> "Para navegar. Es la más compatible"
            Protocolo.UDP -> "Mejor para llamadas y juegos"
            Protocolo.WIREGUARD -> "Solo si tienes un servidor propio"
        }
        Titulos(p.nombre, para, Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Datos(s: Servidor, alCambiar: (Servidor) -> Unit) {
    var visible by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // Si se pegan aquí todos los datos juntos, se reparten en sus campos.
        Campo("Servidor", s.host, KeyboardType.Uri, modifier = Modifier.weight(1f)) { alCambiar(s.conCadena(it) ?: s.copy(host = it.trim(), vence = null)) }
        when (s.protocolo) {
            Protocolo.UDP -> PuertosUdp(s, alCambiar, "Puertos", Modifier.width(112.dp))
            Protocolo.SSH -> PuertoSsh(s, alCambiar, "Puerto", Modifier.width(92.dp))
            else -> Unit
        }
    }
    Campo("Usuario", s.usuario, KeyboardType.Email) { alCambiar(s.copy(usuario = it.trim(), vence = null)) }
    Campo(
        if (s.protocolo == Protocolo.SSH && s.clavePrivada.isNotBlank()) "Frase de la clave (si tiene)" else "Contraseña",
        s.contrasena, KeyboardType.Password, oculto = !visible,
        alFinal = { TextButton(onClick = { visible = !visible }) { Text(if (visible) "Ocultar" else "Ver") } },
    ) { alCambiar(s.copy(contrasena = it)) }
}

@Composable
private fun PuertoSsh(s: Servidor, alCambiar: (Servidor) -> Unit, nombre: String, modifier: Modifier) =
    Campo(nombre, if (s.puerto == 0) "" else s.puerto.toString(), KeyboardType.Number, modifier = modifier) { alCambiar(s.copy(puerto = numero(it))) }

@Composable
private fun PuertosUdp(s: Servidor, alCambiar: (Servidor) -> Unit, nombre: String, modifier: Modifier) =
    Campo(nombre, s.puertosUdp, modifier = modifier) { t -> alCambiar(s.copy(puertosUdp = t.filter { it.isDigit() || it == '-' }.take(11))) }

private fun pegar(contexto: Context): String? =
    contexto.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(contexto)?.toString()

private fun numero(texto: String) = texto.filter(Char::isDigit).take(5).toIntOrNull() ?: 0

@Composable
private fun Campo(
    nombre: String, valor: String, teclado: KeyboardType = KeyboardType.Text, lineas: Int = 1, oculto: Boolean = false,
    modifier: Modifier = Modifier, alFinal: (@Composable () -> Unit)? = null, alCambiar: (String) -> Unit,
) = OutlinedTextField(
    valor, alCambiar, modifier.fillMaxWidth(), label = { Text(nombre, maxLines = 1) },
    singleLine = lineas == 1, minLines = lineas, maxLines = if (lineas == 1) 1 else 10,
    visualTransformation = if (oculto) PasswordVisualTransformation() else VisualTransformation.None, trailingIcon = alFinal,
    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = teclado),
)

/** Velocidad del último minuto. Con [trafico] null, sin conexión, queda vacía. */
@Composable
internal fun GraficaDeTrafico(trafico: Trafico?) {
    val colores = MaterialTheme.colorScheme
    // Azul y naranja: se distinguen también con daltonismo, en los dos temas.
    val oscuro = colores.surface.luminance() < 0.5f
    val bajada = if (oscuro) Color(0xFF3987E5) else Color(0xFF2A78D6)
    val subida = if (oscuro) Color(0xFFD95926) else Color(0xFFEB6834)
    val muestras = trafico?.muestras.orEmpty()
    val tope = topeDeEscala((muestras.maxOfOrNull { maxOf(it.bajada, it.subida) } ?: 0f) * 8) / 8
    val escala by animateFloatAsState(tope, tween(500), label = "escala")
    // Cada segundo llega un punto: la línea se desliza durante ese segundo en vez de saltar.
    // Con remember(trafico) empieza en cero en el mismo cuadro en que llega el punto; si no, la línea parpadea.
    val quieta = muestras.all { it.bajada == 0f && it.subida == 0f }
    val avance = remember(trafico) { mutableFloatStateOf(if (quieta) 1f else 0f) }
    LaunchedEffect(avance) {
        // Avanza unos 15 píxeles por segundo: 20 pasos se ven igual que 90 y gastan mucha menos batería.
        val inicio = SystemClock.uptimeMillis()
        while (avance.floatValue < 1f) {
            delay(50)
            avance.floatValue = ((SystemClock.uptimeMillis() - inicio) / 1000f).coerceAtMost(1f)
        }
    }
    Tarjeta(Modifier) {
        Row {
            Dato("Bajada", bajada, trafico?.actual?.bajada, trafico?.bajada, Modifier.weight(1f))
            Dato("Subida", subida, trafico?.actual?.subida, trafico?.subida, Modifier.weight(1f))
        }
        Text(
            if (trafico == null) "" else velocidad(tope), Modifier.padding(top = 12.dp),
            color = colores.onSurfaceVariant, style = MaterialTheme.typography.labelSmall,
        )
        Spacer(
            Modifier.fillMaxWidth().padding(top = 2.dp).height(120.dp).drawWithContent {
                for (i in 0..2) drawLine(colores.outlineVariant, Offset(0f, size.height * i / 2), Offset(size.width, size.height * i / 2), 1.dp.toPx())
                clipRect(top = -4.dp.toPx(), bottom = size.height + 4.dp.toPx()) { this@drawWithContent.drawContent() }
            }.graphicsLayer {
                // Lo más reciente entra por la derecha. Mover la capa no vuelve a dibujar las curvas.
                translationX = size.width / (Trafico.SEGUNDOS - 2) * (1 - avance.floatValue)
            }.drawWithCache {
                val paso = size.width / (Trafico.SEGUNDOS - 2)
                fun x(i: Int) = size.width - paso * (muestras.lastIndex - i)
                fun curva(valor: (Muestra) -> Float) = Path().apply {
                    fun y(i: Int) = size.height * (1 - (valor(muestras[i]) / escala).coerceAtMost(1f))
                    if (muestras.size < 2) return@apply
                    moveTo(x(0), y(0))
                    for (i in 1..muestras.lastIndex) (x(i - 1) + x(i)).let { m -> cubicTo(m / 2, y(i - 1), m / 2, y(i), x(i), y(i)) }
                }
                val lineaBajada = curva(Muestra::bajada)
                val lineaSubida = curva(Muestra::subida)
                val relleno = Path().apply {
                    if (muestras.size < 2) return@apply
                    addPath(lineaBajada); lineTo(size.width, size.height); lineTo(x(0), size.height); close()
                }
                val trazo = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                onDrawBehind {
                    drawPath(relleno, bajada, alpha = 0.12f)
                    drawPath(lineaSubida, subida, style = trazo)
                    drawPath(lineaBajada, bajada, style = trazo)
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (t in listOf("Hace 1 min", "Ahora")) Text(t, color = colores.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Dato(nombre: String, color: Color, ahora: Float?, total: Long?, modifier: Modifier) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    val suave = MaterialTheme.colorScheme.onSurfaceVariant
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Text(nombre, Modifier.padding(start = 8.dp), color = suave, style = MaterialTheme.typography.labelLarge)
    }
    Text(ahora?.let(::velocidad) ?: "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    Text(total?.let { "Total ${tamano(it.toFloat())}" } ?: "Sin conexión", color = suave, style = MaterialTheme.typography.bodySmall)
}

private val espanol = Locale.forLanguageTag("es-CO")

internal fun tamano(bytes: Float): String = when {
    bytes < 1000 -> "${bytes.toInt()} B"
    bytes < 1e6f -> "${(bytes / 1e3f).toInt()} KB"
    bytes < 1e9f -> String.format(espanol, "%.1f MB", bytes / 1e6f)
    else -> String.format(espanol, "%.2f GB", bytes / 1e9f)
}

/** En bits, como la anuncian los operadores: 1 MB/s son 8 Mbps. */
internal fun velocidad(bytesPorSegundo: Float): String = (bytesPorSegundo * 8).let { bits ->
    when {
        bits < 1e6f -> "${(bits / 1e3f).toInt()} Kbps"
        bits < 1e7f -> String.format(espanol, "%.1f Mbps", bits / 1e6f)
        else -> "${(bits / 1e6f).toInt()} Mbps"
    }
}

/** El siguiente 1, 2 o 5 por potencia de diez; como mínimo 100 Kbps, para que el reposo no parezca tráfico. */
internal fun topeDeEscala(maximo: Float): Float {
    var base = 100_000f
    while (true) {
        for (m in listOf(1f, 2f, 5f)) if (maximo <= base * m) return base * m
        base *= 10
    }
}

@Composable
private fun Registros(modifier: Modifier) {
    val contexto = LocalContext.current
    val lineas by Registro.lineas.collectAsState()
    val lista = rememberLazyListState()
    LaunchedEffect(lineas.size) { if (lineas.isNotEmpty()) lista.animateScrollToItem(lineas.lastIndex) }
    Column(modifier.padding(bottom = 16.dp)) {
        Tarjeta(Modifier.weight(1f)) {
            if (lineas.isEmpty()) {
                Text("Aquí verás qué pasa cuando te conectas.", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                SelectionContainer(Modifier.weight(1f)) {
                    LazyColumn(Modifier.fillMaxSize(), lista) {
                        items(lineas) { Text(it, Modifier.animateItem().padding(vertical = 2.dp), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall) }
                    }
                }
                Row {
                    TextButton(onClick = { copiar(contexto, lineas.joinToString("\n")) }) { Text("Copiar") }
                    TextButton(onClick = Registro::limpiar) { Text("Borrar") }
                }
            }
        }
    }
}
