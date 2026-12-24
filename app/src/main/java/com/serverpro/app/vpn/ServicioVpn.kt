package com.serverpro.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.serverpro.app.BuildConfig
import com.serverpro.app.MainActivity
import com.serverpro.app.R
import com.serverpro.app.Vencimientos
import hev.htproxy.TProxyService
import net.schmizz.sshj.userauth.UserAuthException
import java.io.File
import java.io.IOException

/**
 * VPN sobre SSH o UDP Custom: Android entrega el tráfico en una interfaz virtual, hev-socks5-tunnel lo convierte en
 * conexiones a un proxy local y el [Enlace] las lleva cifradas hasta el servidor.
 */
class ServicioVpn : VpnService() {
    private val puente by lazy { TProxyService() }
    @Volatile private var hilo: Thread? = null
    private var interfaz: ParcelFileDescriptor? = null
    @Volatile private var activo = false
    @Volatile private var enlace: Enlace? = null
    private var red: Network? = null
    @Volatile private var cambioDeRed = false

    private val alCambiarRed = object : ConnectivityManager.NetworkCallback() {
        // Al pasar de wifi a datos la sesión anterior queda muerta: se cierra para reconectar enseguida.
        override fun onCapabilitiesChanged(nueva: Network, c: NetworkCapabilities) {
            // Al encenderse, Android también anuncia nuestra propia VPN como red nueva: esa no es un cambio.
            if (c.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return
            if (red != null && red != nueva) {
                Registro.anotar("Cambió la red")
                cambioDeRed = true
                hilo("cambio-red") { enlace?.close() }
            }
            red = nueva
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (intent?.action == DESCONECTAR) {
            Vpn.desconectar(this)
            return START_NOT_STICKY
        }
        val servidor = Almacen.de(this).activo
        mostrarNotificacion(servidor?.titulo.orEmpty(), "Conectando…")
        if (servidor == null || prepare(this) != null) {
            stopSelf()
            return START_NOT_STICKY
        }
        detener()
        activo = true
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(alCambiarRed)
        hilo = Thread({ mantener(servidor) }, "vpn")
        hilo?.start()
        hilo("vencimientos") { Vencimientos.revisar(this) }
        return START_STICKY
    }

    /** Falso si ya se desconectó o si otra conexión tomó el lugar de esta. */
    private fun vigente() = activo && hilo === Thread.currentThread()

    private fun mantener(original: Servidor) {
        val almacen = Almacen.de(this)
        var intentos = 0
        var conectoAlgunaVez = false
        var rechazos = 0
        val automatico = original.protocolo == Protocolo.AUTO
        var protocolo = if (automatico) almacen.ultimoAutomatico else original.protocolo
        while (vigente()) {
            val s = original.copy(protocolo = protocolo)
            Vpn.mutable.value = EstadoVpn.Conectando(s, reintento = conectoAlgunaVez)
            mostrarNotificacion(s.titulo, if (conectoAlgunaVez) "Reconectando…" else "Conectando…")
            var declarada = 0
            var conectadoDesde = 0L
            cambioDeRed = false
            val e = when (s.protocolo) {
                Protocolo.UDP -> {
                    val (wifi, tasa) = tasaDeEstaRed(almacen)
                    if (wifi) declarada = tasa.bajada
                    EnlaceUdp(s, File(applicationInfo.nativeLibraryDir, "libudpcustom.so"), tasa, almacen.puertoBueno) { if (it != almacen.puertoBueno) almacen.puertoBueno = it }
                }
                else -> EnlaceSsh(s, almacen.huella(s.lugar)) { almacen.ponerHuella(s.lugar, it) }
            }
            enlace = e
            try {
                usar(e.conectar(), e, s) {
                    if (!vigente()) return@usar
                    conectoAlgunaVez = true
                    conectadoDesde = System.nanoTime()
                    intentos = 0
                    rechazos = 0
                    if (automatico && almacen.ultimoAutomatico != protocolo) almacen.ultimoAutomatico = protocolo
                    Registro.anotar("Conectado")
                    Vpn.mutable.value = EstadoVpn.Conectada(s)
                    Vpn.medir { puente.TProxyGetStats().let { it[3] to it[1] } }
                    mostrarNotificacion(s.titulo, "Conectado")
                }
                if (vigente()) Registro.anotar("Se perdió la conexión")
                // Conectar y caerse enseguida es otra forma de fallar: en automático toca probar el otro.
                if (!cambioDeRed && System.nanoTime() - conectadoDesde < 60_000_000_000) intentos = 1
            } catch (_: ServidorCambiado) {
                return fallar(original, "Este servidor ya no es el mismo de antes. Si no lo cambiaste tú, no te conectes.", true)
            } catch (x: Exception) {
                if (!vigente()) return
                val rechazado = x is CredencialesRechazadas || x is UserAuthException
                // En automático se da por malo el usuario solo si lo rechazan los dos.
                if (rechazado && ++rechazos >= (if (automatico) 2 else 1)) return fallar(original, "El servidor no aceptó el usuario o la contraseña.")
                Registro.anotar("Falló: ${x.message ?: x.javaClass.simpleName}")
                if (BuildConfig.DEBUG) Log.w("ServerProVpn", "conexión", x)
                intentos++
                if (!conectoAlgunaVez && intentos >= (if (automatico) 4 else 3)) return fallar(original, "No se pudo conectar. Mira el registro, revisa tu internet o prueba otro servidor.")
            } finally {
                e.close()
                if (declarada > 0) {
                    val nueva = Tasa.aprender(declarada, Vpn.trafico.value.pico * 8 / 1e6f)
                    if (nueva != almacen.bajadaAprendida) almacen.bajadaAprendida = nueva
                }
            }
            if (automatico && intentos % 2 == 1) {
                // El otro se prueba enseguida: la espera es para cuando ya fallaron los dos.
                protocolo = if (protocolo == Protocolo.UDP) Protocolo.SSH else Protocolo.UDP
                if (vigente()) Registro.anotar("Probando con ${protocolo.nombre}")
                continue
            }
            if (automatico && intentos > 0) protocolo = if (protocolo == Protocolo.UDP) Protocolo.SSH else Protocolo.UDP
            if (vigente()) {
                val espera = 1L shl intentos.coerceAtMost(4)
                Registro.anotar("Reintentando en $espera s")
                try { Thread.sleep(espera * 1000) } catch (_: InterruptedException) { return }
            }
        }
    }

    private fun tasaDeEstaRed(almacen: Almacen): Pair<Boolean, Tasa> {
        val redes = getSystemService(ConnectivityManager::class.java)
        // La app va por fuera de su propia VPN, así que la red activa es la real.
        val c = redes.getNetworkCapabilities(redes.activeNetwork)
        val wifi = c == null || !c.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        return wifi to Tasa.para(wifi, almacen.bajadaAprendida, c?.linkDownstreamBandwidthKbps ?: 0, c?.linkUpstreamBandwidthKbps ?: 0)
    }

    /** Lleva el tráfico hasta que se cae la conexión. */
    private fun usar(proxy: DatosProxy, enlace: Enlace, s: Servidor, alEstarLista: () -> Unit) {
        val tun = interfaz ?: crearInterfaz(s).also { interfaz = it }
        val config = File(noBackupFilesDir, "tunel.yml")
        config.writeText(
            """
            tunnel:
              mtu: $MTU
            socks5:
              port: ${proxy.puerto}
              address: 127.0.0.1
              udp: '${if (proxy.udpPorTcp) "tcp" else "udp"}'
              username: '${proxy.usuario}'
              password: '${proxy.contrasena}'
            """.trimIndent(),
        )
        try {
            if (!puente.TProxyStartService(config.path, tun.fd)) throw IOException("No inició el puente con Android")

            // --- OPTIMIZACIÓN CRÍTICA ---
            // Forzamos una pequeña ventana de tiempo mínima para que el sistema operativo
            // tenga garantizado que la interfaz está "up" y lista para enviar.
            // Esto evita que el primer paquete UDP salga cuando el kernel aún está
            // configurando las rutas internas de la VPN.
            Thread.sleep(50)

            alEstarLista()
            enlace.esperarCaida()
        } finally {
            puente.TProxyStopService()
            config.delete()
        }
    }

    private fun crearInterfaz(s: Servidor): ParcelFileDescriptor =
        Builder().setSession(s.titulo).setMtu(MTU)
            // Solo IPv4: al no declarar IPv6, Android lo bloquea en vez de dejarlo salir fuera del túnel.
            .addAddress("198.18.0.1", 32).addRoute("0.0.0.0", 0).addDnsServer(DNS)
            // La propia app va por fuera: por ahí viajan la sesión SSH y la verificación al crear cuentas.
            .addDisallowedApplication(packageName)
            .setConfigureIntent(abrirApp())
            .apply { if (Build.VERSION.SDK_INT >= 29) setMetered(false) }
            .establish() ?: throw IOException("Android no permitió la VPN")

    private fun fallar(s: Servidor, motivo: String, cambiado: Boolean = false) {
        if (!vigente()) return
        Registro.anotar(motivo)
        Almacen.de(this).activo = null
        Vpn.mutable.value = EstadoVpn.Fallo(s, motivo, cambiado)
        // En otro hilo: detener espera a que termine este.
        hilo("vpn-fin") { terminar() }
    }

    /**
     * Apaga la VPN. No basta con stopService: mientras la interfaz está abierta, Android mantiene enlazado el servicio
     * y no llama a onDestroy, así que hay que cerrarla antes.
     */
    fun terminar() {
        detener()
        stopForeground(STOP_FOREGROUND_REMOVE)
        Vencimientos.quitarGrupoVacio(this)
        stopSelf()
    }

    override fun onCreate() {
        super.onCreate()
        enMarcha = this
    }

    @Synchronized
    private fun detener() {
        if (!activo) return
        activo = false
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(alCambiarRed) }
        red = null
        val e = enlace
        hilo?.interrupt()
        // Cerrar la sesión usa la red y Android no lo permite en el hilo principal.
        Thread { e?.close() }.apply { start(); join(2000) }
        hilo?.takeIf { it != Thread.currentThread() }?.join(2000)
        hilo = null
        interfaz?.close()
        interfaz = null
    }

    override fun onRevoke() = Vpn.desconectar(this)

    override fun onDestroy() {
        if (enMarcha === this) enMarcha = null
        detener()
        super.onDestroy()
    }

    private fun abrirApp() =
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun mostrarNotificacion(titulo: String, texto: String) {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CANAL, "Conexión", NotificationManager.IMPORTANCE_LOW))
        val cortar = PendingIntent.getService(
            this, 1, Intent(this, ServicioVpn::class.java).setAction(DESCONECTAR), PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, CANAL).setSmallIcon(R.drawable.ic_monocromo)
            .setContentTitle(titulo).setContentText(texto).setContentIntent(abrirApp()).setOngoing(true).setGroup(Vencimientos.GRUPO)
            .addAction(Notification.Action.Builder(null, "Desconectar", cortar).build()).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
    }

    companion object {
        @Volatile var enMarcha: ServicioVpn? = null
            private set

        const val CONECTAR = "com.serverpro.app.CONECTAR"
        const val DESCONECTAR = "com.serverpro.app.DESCONECTAR"
        private const val CANAL = "conexion"
        private const val MTU = 8500
    }
}
