package com.serverpro.app

import android.app.Application
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap

sealed interface Pantalla {
    data object Inicio : Pantalla
    data class Verificacion(val opcion: Opcion, val credenciales: Credenciales) : Pantalla
    data class Resultado(val conexion: Conexion) : Pantalla
}

/**
 * Las credenciales no se guardan en archivos ni se envían a ningún servidor nuestro. La última conexión queda en el
 * estado que conserva Android, para no perderla si cierra la app mientras la persona la pega en otra.
 */
class Modelo(app: Application, private val estado: SavedStateHandle) : AndroidViewModel(app) {
    private val config = Config.actual
    val paises get() = config.paises
    val sitio get() = config.sitio

    var pantalla: Pantalla by mutableStateOf(leerConexion()?.let { Pantalla.Resultado(it) } ?: Pantalla.Inicio)
        private set

    /** null mientras se carga la lista; la página no se abre hasta que el filtro esté listo. */
    var bloqueados by mutableStateOf<Set<String>?>(null)
        private set

    /** Solo hay modo automático si el .env dice qué servidores medir. */
    val hayAutomatico = paises.size > 1 && paises.any { p -> p.opciones.any { it.servidor != null } }

    var buscando by mutableStateOf(false)
        private set

    /** Días que dura una cuenta en cada servidor. Cambian durante el día, por eso no están fijos en el .env. */
    var dias by mutableStateOf<Map<String, Int>>(emptyMap())
        private set

    private val freno = Freno(700, SystemClock::elapsedRealtime)
    private val frenoRecarga = Freno(2000, SystemClock::elapsedRealtime)

    private val tiempos = ConcurrentHashMap<String, Long>()
    private var medicion: Job

    init {
        medicion = medir()
        viewModelScope.launch {
            bloqueados = withContext(Dispatchers.IO) {
                val lista = HashSet<String>(config.bloqueadosExtra)
                app.assets.open("dominios_bloqueados.txt").bufferedReader().useLines { lista.addAll(it) }
                lista
            }
        }
    }

    private fun medir() = viewModelScope.launch(Dispatchers.IO) {
        paises.flatMap { it.opciones }.mapNotNull { it.servidor }.distinct().forEach { servidor ->
            launch { medirMs(servidor)?.let { tiempos[servidor] = it } ?: tiempos.remove(servidor) }
        }
        if (sitio.regexDias.isNotEmpty()) {
            val leidos = sitio.listas.map { async { descargarDias(it, sitio.regexDias) } }.awaitAll()
            withContext(Dispatchers.Main) {
                val nuevos = leidos.fold(emptyMap<String, Int>()) { a, b -> a + b }
                if (nuevos.isNotEmpty()) dias = nuevos
            }
        }
    }

    /** [pais] null = automático: el servidor con más días de todos los países. */
    fun crearConexion(pais: Pais?) {
        if (buscando || pantalla != Pantalla.Inicio || !freno.pasa()) return
        buscando = true
        viewModelScope.launch {
            // Empezó al abrir la app; si un servidor no contesta, no se hace esperar a la persona por él.
            withTimeoutOrNull(2500) { medicion.join() }
            val opciones = pais?.opciones ?: paises.flatMap { it.opciones }
            pantalla = Pantalla.Verificacion(mejorOpcion(opciones, dias, tiempos), generarCredenciales())
            frenoRecarga.pasa() // la página acaba de abrirse
            buscando = false
        }
    }

    /** Abre la página de cero, con otro usuario por si el anterior ya se había creado. */
    fun recargar() {
        val p = pantalla as? Pantalla.Verificacion ?: return
        if (!frenoRecarga.pasa()) return
        pantalla = p.copy(credenciales = generarCredenciales())
    }

    private val lineasVistas = HashSet<String>()

    /** Pasa al resultado si el texto de la página ya tiene los datos de la conexión. */
    fun usarResultado(texto: String) {
        if (pantalla !is Pantalla.Verificacion) return
        // Para ajustar la regex con el teléfono conectado: adb logcat -s ServerPro
        if (BuildConfig.DEBUG) {
            texto.lines().filter { it.isNotBlank() && lineasVistas.add(it) }.forEach { Log.d("ServerPro", it) }
        }
        val conexion = sitio.formateador.formatear(texto) ?: return
        guardarConexion(conexion)
        pantalla = Pantalla.Resultado(conexion)
    }

    private fun guardarConexion(c: Conexion?) {
        estado["conexion"] = c?.run { arrayOf(completa, servidor, usuario, contrasena, vence?.toString().orEmpty()) }
    }

    private fun leerConexion(): Conexion? = estado.get<Array<String>>("conexion")?.let {
        Conexion(it[0], it[1], it[2], it[3], it[4].ifEmpty { null }?.let(Instant::parse))
    }

    fun volverAlInicio() {
        if (pantalla == Pantalla.Inicio) return
        guardarConexion(null)
        pantalla = Pantalla.Inicio
        actualizar()
    }

    /** Vuelve a consultar los días y la velocidad; se llama cada vez que se ve la pantalla de inicio. */
    fun actualizar() {
        if (pantalla == Pantalla.Inicio && medicion.isCompleted) medicion = medir()
    }
}
