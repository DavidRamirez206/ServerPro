package com.serverpro.app

import androidx.compose.material3.Icon
import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.repeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.serverpro.app.vpn.Almacen
import com.serverpro.app.vpn.EstadoVpn
import com.serverpro.app.vpn.Servidor
import com.serverpro.app.vpn.Vpn
import java.time.Instant


/** Conecta pidiendo antes los permisos que falten: notificaciones (Android 13+) y VPN. */
@Composable
fun recordarConectar(): (Servidor) -> Unit {
    val contexto = LocalContext.current
    val freno = remember { Freno(1000, SystemClock::elapsedRealtime) }
    var pendiente by remember { mutableStateOf<Servidor?>(null) }
    val pedirVpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        pendiente?.let { if (r.resultCode == Activity.RESULT_OK) Vpn.conectar(contexto, it) else Vpn.sinPermiso(it) }
        pendiente = null
    }
    val seguir = {
        pendiente?.let { s ->
            val permiso = VpnService.prepare(contexto)
            if (permiso != null) {
                // Hay teléfonos sin la ventana de Android para este permiso.
                runCatching { pedirVpn.launch(permiso) }.onFailure { Vpn.sinPermiso(s); pendiente = null }
            } else {
                Vpn.conectar(contexto, s)
                pendiente = null
            }
        }
    }
    // Sin permiso de notificaciones la VPN funciona igual, así que se sigue en los dos casos.
    val pedirAviso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { seguir() }
    return { s ->
        if (freno.pasa()) {
            pendiente = s
            if (Build.VERSION.SDK_INT >= 33) pedirAviso.launch(Manifest.permission.POST_NOTIFICATIONS) else seguir()
        }
    }
}

/** Tarjeta con el estado de la VPN; no ocupa espacio si no hay nada que contar. */
@Composable
internal fun EstadoConexion(
    e: EstadoVpn, ahora: Instant, modifier: Modifier = Modifier, alReintentar: () -> Unit, alVerRegistros: () -> Unit, alCrearCuenta: () -> Unit,
) {
    val contexto = LocalContext.current
    if (e == EstadoVpn.Desconectada) return
    val porVencer = e is EstadoVpn.Conectada && e.servidor.porVencer(ahora)
    Tarjeta(modifier.semantics { liveRegion = LiveRegionMode.Polite }, porVencer) {
        when (e) {
            is EstadoVpn.Conectando -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                Titulos(if (e.reintento) "Reconectando…" else "Conectando…", detalle(e.servidor), Modifier.weight(1f).padding(horizontal = 16.dp))
                TextButton(onClick = { Vpn.desconectar(contexto) }) { Text("Cancelar") }
            }
            is EstadoVpn.Conectada -> Row(verticalAlignment = Alignment.CenterVertically) {
                Latido()
                // Si le queda poco, el tiempo sale abajo, en ámbar.
                val vence = e.servidor.vence?.takeIf { !porVencer && it.isAfter(ahora) }?.let { "\nVence en ${cuantoFalta(it, ahora)}" }.orEmpty()
                Titulos("Conectado", detalle(e.servidor) + vence, Modifier.weight(1f).padding(horizontal = 12.dp), MaterialTheme.colorScheme.tertiary)
                FilledTonalButton(onClick = { Vpn.desconectar(contexto) }) { Text("Desconectar") }
            }.also { if (porVencer) AvisoPorVencer(e.servidor, ahora, alCrearCuenta) }
            is EstadoVpn.Fallo -> {
                Titulos("No se conectó", e.motivo, color = MaterialTheme.colorScheme.error)
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = alVerRegistros) { Text("Ver registros") }
                    if (e.servidorCambiado) {
                        TextButton(onClick = { Almacen.de(contexto).ponerHuella(e.servidor.lugar, null); alReintentar() }) { Text("Yo lo cambié, conectar") }
                    }
                }
            }
            EstadoVpn.Desconectada -> Unit
        }
    }
}

/** Punto verde con una onda, mientras hay conexión. */
@Composable
private fun Latido() {
    val color = MaterialTheme.colorScheme.tertiary
    // Late al conectar y descansa: una animación sin fin gasta batería mientras la pantalla está abierta.
    val onda = remember { Animatable(0f) }
    LaunchedEffect(Unit) { onda.animateTo(1f, repeatable(4, tween(1600))) }
    Canvas(Modifier.size(20.dp)) {
        drawCircle(color, size.minDimension / 2 * (0.4f + 0.6f * onda.value), alpha = 0.5f * (1 - onda.value))
        drawCircle(color, size.minDimension / 4)
    }
}

internal fun detalle(s: Servidor) = "${s.titulo} · ${s.protocolo.nombre}"

/** Huawei y otras marcas cierran la VPN con la pantalla apagada si la app no está exenta del ahorro de batería. */
@SuppressLint("BatteryLife") // La app se reparte fuera de Google Play y mantener la VPN es su función.
@Composable
internal fun PermisoDeBateria(interruptor: @Composable (Boolean, () -> Unit) -> Unit) {
    val contexto = LocalContext.current
    val energia = remember { contexto.getSystemService(PowerManager::class.java) }
    var activo by remember { mutableStateOf(energia.isIgnoringBatteryOptimizations(contexto.packageName)) }
    LifecycleResumeEffect(Unit) {
        activo = energia.isIgnoringBatteryOptimizations(contexto.packageName) // al volver de los ajustes
        onPauseOrDispose {}
    }
    interruptor(activo) {
        val app = Uri.parse("package:${contexto.packageName}")
        // Android deja que la app pida el permiso, pero no que se lo quite: eso se hace en su pantalla de batería.
        val pantallas = listOf(
            Intent(if (activo) "android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL" else Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, app),
            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        )
        if (pantallas.any { runCatching { contexto.startActivity(it) }.isSuccess } && activo) {
            Toast.makeText(contexto, "Para apagarlo, elige «Optimizado»", Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
internal fun Titulos(titulo: String, detalle: String, modifier: Modifier = Modifier, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(titulo, color = color, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(detalle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Dice cuánto le queda a la cuenta y ofrece crear otra. */
@Composable
internal fun AvisoPorVencer(s: Servidor, ahora: Instant, alCrearCuenta: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    val color = MaterialTheme.colorScheme.aviso
    Icon(Iconos.Reloj, null, tint = color)
    Text("Vence en ${s.vence?.let { cuantoFalta(it, ahora) }}", Modifier.weight(1f).padding(start = 12.dp), color, style = MaterialTheme.typography.titleSmall)
    TextButton(alCrearCuenta) { Text("Crear otra", color = color) }
}

@Composable
internal fun ConfirmarBorrado(s: Servidor, alBorrar: (Servidor) -> Unit, alCerrar: () -> Unit) = AlertDialog(
    onDismissRequest = alCerrar,
    title = { Text("¿Borrar esta conexión?") },
    text = { Text(detalle(s)) },
    confirmButton = { TextButton(onClick = { alCerrar(); alBorrar(s) }) { Text("Borrar") } },
    dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
)

@Composable
internal fun MisServidores(servidores: List<Servidor>, alElegir: (Servidor) -> Unit, alBorrar: (Servidor) -> Unit, alVolver: () -> Unit) {
    var porBorrar by remember { mutableStateOf<Servidor?>(null) }
    BackHandler(onBack = alVolver)
    porBorrar?.let { ConfirmarBorrado(it, alBorrar) { porBorrar = null } }
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp)) {
        Text("Mis servidores", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Column(
            Modifier.weight(1f).padding(vertical = 20.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (servidores.isEmpty()) {
                Text(
                    "Aquí quedan guardadas tus conexiones.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge,
                )
            }
            servidores.forEach { s ->
                Tarjeta(Modifier, s.porVencer()) {
                    val vence = s.vence?.let { " · vence en ${cuantoFalta(it)}" }.orEmpty()
                    Titulos(s.titulo, s.protocolo.nombre + vence)
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { porBorrar = s }) { Text("Borrar") }
                        FilledTonalButton(onClick = { alElegir(s) }) { Text("Usar") }
                    }
                }
            }
        }
        TextButton(onClick = alVolver, Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("Volver") }
    }
}

/** Un archivo de configuración es pequeño: más de 64 KB es otra cosa. */
internal fun leerTexto(contexto: Context, uri: Uri): String? = runCatching {
    contexto.contentResolver.openInputStream(uri)?.use { e ->
        val memoria = ByteArray(64 * 1024 + 1)
        var n = 0
        while (n < memoria.size) { val r = e.read(memoria, n, memoria.size - n); if (r < 0) break; n += r }
        if (n < memoria.size) String(memoria, 0, n) else null
    }
}.getOrNull()

/** La cuenta recién creada, como servidor al que la app se puede conectar. */
fun Conexion.aServidor(sitio: Sitio): Servidor {
    val host = servidor.substringBeforeLast(":")
    return Servidor(
        host = host, puerto = sitio.puertoSsh, puertosUdp = servidor.substringAfterLast(":"), usuario = usuario, contrasena = contrasena,
        puertoUdpgw = sitio.puertoUdpgw, vence = vence,
    )
}
