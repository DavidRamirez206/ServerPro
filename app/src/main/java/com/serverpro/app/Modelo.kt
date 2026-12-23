package com.serverpro.app

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.serverpro.app.vpn.Almacen
import com.serverpro.app.vpn.Servidor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface Pantalla {
    data object Inicio : Pantalla
    data class Verificacion(val opcion: Opcion, val credenciales: Credenciales) : Pantalla
    data class Resultado(val conexion: Conexion) : Pantalla
    data object Servidores : Pantalla
    data object CrearCuenta : Pantalla
    data object SinConexion : Pantalla
}

/**
 * Las credenciales no se envían a ningún servidor nuestro. Solo se guardan, cifradas, las de los servidores que la
 * persona agrega o con los que se conecta (ver [Almacen]). La última conexión queda además en el estado que conserva Android, para no perderla si cierra la app mientras la persona la pega en otra.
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
        if (buscando || pantalla != Pantalla.CrearCuenta || !freno.pasa()) return
        if (!hayInternet()) {
            pantalla = Pantalla.SinConexion
            return
        }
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

    private val almacen = Almacen.de(app)

    var servidores by mutableStateOf<List<Servidor>>(emptyList())
        private set

    /** La conexión elegida en el inicio; null si todavía no hay ninguna. */
    var actual by mutableStateOf(almacen.ultimo?.takeIf { it.problema() == null })
        private set

    /** La cuenta del inicio se quitó porque venció. */
    var vencio by mutableStateOf(false)
        private set

    /** Borra las cuentas que ya no sirven, también la del inicio. */
    fun quitarVencidas() {
        almacen.servidores.filter { it.vencido() }.forEach { almacen.borrar(it.id) }
        if (actual?.vencido() == true) {
            almacen.ultimo = null
            actual = null
            vencio = true
        }
        servidores = almacen.servidores
    }

    /** Guarda [s] y la deja elegida. Antes hay que comprobar que no tenga ningún [Servidor.problema]. */
    fun usarServidor(s: Servidor) {
        // El mismo servidor con el mismo usuario no se repite en la lista.
        val previo = almacen.servidores.find { it.protocolo == s.protocolo && it.host == s.host && it.usuario == s.usuario && it.wireguard == s.wireguard }
        val guardado = s.copy(id = previo?.id ?: UUID.randomUUID().toString())
        almacen.guardar(guardado)
        almacen.ultimo = guardado
        actual = guardado
        vencio = false
        revisarVencimientos()
        pantalla = Pantalla.Inicio
    }

    /** Pasa al inicio con la cuenta recién creada, que sirve tanto para UDP Custom como para SSH. */
    fun usarCuenta(c: Conexion) {
        usarServidor(c.aServidor(sitio))
        guardarConexion(null)
    }

    private val ajustes = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var tema by mutableStateOf(ModoDeTema.entries.find { it.name == ajustes.getString("tema", null) } ?: ModoDeTema.Automatico)
        private set

    fun cambiarTema(t: ModoDeTema) {
        tema = t
        ajustes.edit().putString("tema", t.name).apply()
        // Desde Android 12 también cambia la pantalla de arranque, que se dibuja antes que la app.
        if (Build.VERSION.SDK_INT >= 31) {
            getApplication<Application>().getSystemService(UiModeManager::class.java).setApplicationNightMode(
                when (t) {
                    ModoDeTema.Automatico -> UiModeManager.MODE_NIGHT_AUTO
                    ModoDeTema.Claro -> UiModeManager.MODE_NIGHT_NO
                    ModoDeTema.Oscuro -> UiModeManager.MODE_NIGHT_YES
                },
            )
        }
    }

    fun verCrearCuenta() {
        guardarConexion(null)
        pantalla = if (hayInternet()) Pantalla.CrearCuenta else Pantalla.SinConexion
        actualizar()
    }

    /**
     * Con [comprobado], exige que Android haya confirmado que la red sale a internet. No siempre lo consigue aunque
     * funcione, por eso solo se usa cuando ya falló algo.
     */
    fun hayInternet(comprobado: Boolean = false): Boolean {
        val redes = getApplication<Application>().getSystemService(ConnectivityManager::class.java)
        val red = redes.getNetworkCapabilities(redes.activeNetwork) ?: return false
        return red.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            (!comprobado || red.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
    }

    /** Prueba de verdad: intenta llegar a la página que crea las cuentas. */
    suspend fun probarInternet(): Boolean = hayInternet() && withContext(Dispatchers.IO) {
        runCatching { Socket().use { it.connect(InetSocketAddress(Uri.parse(sitio.url).host, 443), 4000) } }.isSuccess
    }

    /** La página no cargó. Devuelve true si fue por falta de internet, y entonces ya cambió de pantalla. */
    fun faltaInternet(): Boolean {
        if (hayInternet(comprobado = true)) return false
        pantalla = Pantalla.SinConexion
        return true
    }

    fun verServidores() {
        quitarVencidas()
        pantalla = Pantalla.Servidores
    }

    fun borrarServidor(s: Servidor) {
        almacen.borrar(s.id)
        if (actual?.id == s.id) {
            almacen.ultimo = null
            actual = null
        }
        servidores = almacen.servidores
        revisarVencimientos()
    }

    private fun revisarVencimientos() {
        viewModelScope.launch(Dispatchers.IO) { Vencimientos.revisar(getApplication()) }
    }

    private val lineasVistas = HashSet<String>()

    private var resultado: Job? = null

    /** Pasa al resultado si el texto de la página ya tiene los datos; [espera] es lo que falta de la animación. */
    fun usarResultado(texto: String, espera: Long = 0) {
        if (pantalla !is Pantalla.Verificacion || resultado?.isActive == true) return
        // Para ajustar la regex con el teléfono conectado: adb logcat -s ServerPro
        if (BuildConfig.DEBUG) {
            texto.lines().filter { it.isNotBlank() && lineasVistas.add(it) }.forEach { Log.d("ServerPro", it) }
        }
        val conexion = sitio.formateador.formatear(texto) ?: return
        guardarConexion(conexion) // antes de la espera, para no perderla
        resultado = viewModelScope.launch {
            delay(espera)
            pantalla = Pantalla.Resultado(conexion)
        }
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
    }

    /** Vuelve a consultar los días y la velocidad; se llama cada vez que se va a crear una cuenta. */
    fun actualizar() {
        quitarVencidas()
        revisarVencimientos()
        if (pantalla == Pantalla.CrearCuenta && medicion.isCompleted) medicion = medir()
    }
}
