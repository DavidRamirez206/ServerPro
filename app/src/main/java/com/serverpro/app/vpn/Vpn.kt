package com.serverpro.app.vpn

import android.content.Context
import android.content.Intent
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

sealed interface EstadoVpn {
    data object Desconectada : EstadoVpn
    data class Conectando(val servidor: Servidor, val reintento: Boolean = false) : EstadoVpn
    data class Conectada(val servidor: Servidor) : EstadoVpn
    data class Fallo(val servidor: Servidor, val motivo: String, val servidorCambiado: Boolean = false) : EstadoVpn
}

/** Punto único para conectar y desconectar, sea por SSH o por WireGuard. */
object Vpn {
    internal val mutable = MutableStateFlow<EstadoVpn>(EstadoVpn.Desconectada)
    val estado: StateFlow<EstadoVpn> = mutable

    val trafico = MutableStateFlow(Trafico())
    private val medicion = AtomicInteger()

    /** Lee cada segundo los bytes recibidos y enviados, mientras dure la conexión. */
    internal fun medir(leer: () -> Pair<Long, Long>) {
        val turno = medicion.incrementAndGet()
        hilo("trafico") {
            var (bajada, subida) = runCatching(leer).getOrDefault(0L to 0L)
            var antes = System.nanoTime()
            while (true) {
                Thread.sleep(1000)
                if (medicion.get() != turno || mutable.value !is EstadoVpn.Conectada) return@hilo
                val (b, s) = runCatching(leer).getOrNull() ?: continue
                val ahora = System.nanoTime()
                trafico.value = trafico.value.sumar(b - bajada, s - subida, (ahora - antes) / 1e9f)
                bajada = b; subida = s; antes = ahora
            }
        }
    }

    private val ejecutor = Executors.newSingleThreadExecutor()
    private var motor: GoBackend? = null

    private object TunelWg : Tunnel {
        override fun getName() = "serverpro"
        override fun onStateChange(nuevo: Tunnel.State) {
            val e = mutable.value
            if (nuevo == Tunnel.State.DOWN && e is EstadoVpn.Conectada && e.servidor.protocolo == Protocolo.WIREGUARD) mutable.value = EstadoVpn.Desconectada
        }
    }

    /** Antes hay que tener el permiso de VpnService.prepare. */
    fun conectar(contexto: Context, s: Servidor) {
        val app = contexto.applicationContext
        Registro.limpiar()
        Registro.anotar("Conectando con ${s.titulo} por ${s.protocolo.nombre}")
        trafico.value = Trafico()
        mutable.value = EstadoVpn.Conectando(s)
        ejecutor.execute {
            if (s.protocolo != Protocolo.WIREGUARD) {
                bajarWireguard()
                Almacen.de(app).activo = s
                app.startForegroundService(Intent(app, ServicioVpn::class.java).setAction(ServicioVpn.CONECTAR))
                return@execute
            }
            ServicioVpn.enMarcha?.terminar()
            Almacen.de(app).activo = null
            try {
                val config = Config.parse(s.wireguard.byteInputStream())
                val m = motor ?: GoBackend(app).also { motor = it }
                m.setState(TunelWg, Tunnel.State.UP, config)
                // WireGuard no avisa si el servidor responde: se nota en que llega tráfico.
                Registro.anotar("Túnel WireGuard abierto. Si no llega tráfico, revisa las claves y la dirección del servidor")
                mutable.value = EstadoVpn.Conectada(s)
                medir { m.getStatistics(TunelWg).let { it.totalRx() to it.totalTx() } }
            } catch (e: Exception) {
                Registro.anotar("Falló: ${e.message ?: e.javaClass.simpleName}")
                mutable.value = EstadoVpn.Fallo(s, "No se pudo iniciar WireGuard. Revisa la configuración.")
            }
        }
    }

    fun sinPermiso(s: Servidor) {
        mutable.value = EstadoVpn.Fallo(s, "Para conectarte, Android necesita tu permiso para usar la VPN.")
    }

    fun descartarFallo() {
        if (mutable.value is EstadoVpn.Fallo) mutable.value = EstadoVpn.Desconectada
    }

    fun desconectar(contexto: Context) {
        val app = contexto.applicationContext
        ejecutor.execute {
            Almacen.de(app).activo = null
            ServicioVpn.enMarcha?.terminar()
            bajarWireguard()
            Registro.anotar("Desconectado")
            mutable.value = EstadoVpn.Desconectada
        }
    }

    private fun bajarWireguard() {
        runCatching { motor?.setState(TunelWg, Tunnel.State.DOWN, null) }
    }
}
