package com.serverpro.app.vpn

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Locale

/** Proxy SOCKS5 local por el que sale el tráfico. [udpPorTcp]: el UDP viaja dentro de la misma conexión TCP. */
class DatosProxy(val puerto: Int, val usuario: String, val contrasena: String, val udpPorTcp: Boolean)

class CredencialesRechazadas : IOException("El servidor no aceptó el usuario o la contraseña")

/** Una conexión con el servidor, sea cual sea el protocolo. */
interface Enlace : Closeable {
    @Throws(IOException::class)
    fun conectar(): DatosProxy

    /** Espera a que se caiga. */
    fun esperarCaida()
}

class EnlaceSsh(private val s: Servidor, huellaConocida: String?, alConocer: (String) -> Unit) : Enlace {
    private val tunel = TunelSsh(
        DatosSsh(s.host, s.puerto, s.usuario, s.contrasena, s.clavePrivada.ifEmpty { null }), huellaConocida,
    ) { Registro.anotar("Primera vez en este servidor. Huella: $it"); alConocer(it) }
    private val dns = Dns(tunel, DNS)
    private val udpgw = if (s.puertoUdpgw > 0) Udpgw(tunel, s.puertoUdpgw) else null
    private var proxy: ProxySocks? = null

    override fun conectar(): DatosProxy {
        Registro.anotar("Abriendo SSH con ${s.lugar}")
        tunel.conectar()
        Registro.anotar("Usuario aceptado")
        val p = ProxySocks(tunel, dns, udpgw).also { proxy = it }
        p.iniciar()
        return DatosProxy(p.puerto, p.usuario, p.contrasena, udpPorTcp = true)
    }

    override fun esperarCaida() { runCatching { tunel.esperarCaida() } }

    override fun close() {
        proxy?.close()
        dns.close()
        udpgw?.close()
        tunel.close()
    }
}

/**
 * UDP Custom, con el cliente de la carpeta udpcustom/, que corre como un proceso aparte. Si la red bloquea un puerto, el
 * cliente pasa a otro sin cortar la sesión, y si los corta todos al rato, los va rotando antes de que pase. [puertoBueno] es el primero que prueba, y [alServir] avisa cuál aguantó.
 */
class EnlaceUdp(
    private val s: Servidor, private val programa: File, private val tasa: Tasa, private val puertoBueno: Int, private val alServir: (Int) -> Unit,
) : Enlace {
    private var puerto = 0
    private var desde = 0L
    @Volatile private var proceso: Process? = null
    private var salida: BufferedReader? = null

    override fun conectar(): DatosProxy {
        val ip = InetAddress.getAllByName(s.host).let { todas -> todas.firstOrNull { it is Inet4Address } ?: todas.first() }
        val puertos = rangoDePuertos(s.puertosUdp) ?: throw IOException("Puerto no válido")
        Registro.anotar("Abriendo UDP Custom con ${s.host}")
        val datos = DatosProxy(ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }, claveAlAzar(), claveAlAzar(), udpPorTcp = false)
        val p = ProcessBuilder(programa.path).start().also { proceso = it }
        hilo("udpcustom-errores") {
            runCatching { p.errorStream.bufferedReader().forEachLine { Registro.anotar("UDP Custom: ${it.take(200)}") } }
        }
        val config = JSONObject()
            .put("servidor", ip.hostAddress).put("desde", puertos.first).put("hasta", puertos.last).put("buenos", JSONArray(listOf(puertoBueno)))
            .put("usuario", s.usuario).put("contrasena", s.contrasena)
            .put("proxy", "127.0.0.1:${datos.puerto}").put("proxyUsuario", datos.usuario).put("proxyContrasena", datos.contrasena)
            .put("subidaMbps", tasa.subida).put("bajadaMbps", tasa.bajada)
        // Por la entrada y no como argumento, para que la contraseña no aparezca en la lista de procesos.
        p.outputStream.write("$config\n".toByteArray())
        p.outputStream.flush()
        val lector = p.inputStream.bufferedReader().also { salida = it }
        when (val respuesta = leer(lector)) {
            "LISTO" -> Registro.anotar("Usuario aceptado")
            "FALLO credenciales" -> throw CredencialesRechazadas()
            else -> throw IOException("UDP Custom no conectó (${respuesta ?: "se cerró"})")
        }
        return datos
    }

    override fun esperarCaida() {
        runCatching { salida?.let { while (leer(it) != null) Unit } }
        anotarSiSirvio()
    }

    /** La siguiente línea que no hable de puertos; el formato está en udpcustom/main.go. */
    private fun leer(lector: BufferedReader): String? {
        while (true) {
            val linea = lector.readLine() ?: return null
            val datos = linea.split(" ").drop(1).mapNotNull { it.toIntOrNull() }
            when {
                linea.startsWith("PUERTO ") && datos.size == 1 -> {
                    Registro.anotar(if (puerto == 0) "Puerto ${datos[0]}" else "Sigue por el puerto ${datos[0]}")
                    puerto = datos[0]
                    desde = System.nanoTime()
                }
                linea.startsWith("CORTE ") && datos.size == 3 -> {
                    Registro.anotar(describirCorte(datos[0], datos[1], datos[2]))
                    anotarSiSirvio()
                }
                linea.startsWith("ROTAR ") && datos.size == 2 -> {
                    Registro.anotar("Esta red corta los puertos: se rotan solos cada ${enSegundos(datos[0])} s o ${datos[1]} paquetes")
                    desde = Long.MAX_VALUE // ya no hay un puerto fijo que recordar
                }
                else -> return linea
            }
        }
    }

    private fun anotarSiSirvio() {
        if (puerto != 0 && desde != Long.MAX_VALUE && System.nanoTime() - desde > 60_000_000_000) alServir(puerto)
    }

    override fun close() { proceso?.destroy() }
}

/**
 * Velocidad en Mbps que se le declara al servidor de UDP Custom, que no acepta conexiones sin ella. Es un límite, y además
 * el servidor envía a ese ritmo: muy baja frena, y muy por encima de lo que da la red hace perder paquetes.
 */
data class Tasa(val bajada: Int, val subida: Int) {
    companion object {
        /** [aprendida] es la bajada que ya se alcanzó antes en wifi; las otras dos, lo que estima Android de la red móvil. */
        fun para(wifi: Boolean, aprendida: Int, bajadaKbps: Int, subidaKbps: Int) =
            if (wifi) aprendida.coerceIn(100, 500).let { Tasa(it, (it * 3 / 10)) }
            else Tasa((bajadaKbps / 1000).coerceIn(20, 100), (subidaKbps / 1000).coerceIn(8, 30))

        /** Si se llegó cerca del límite, la próxima vez se declara el doble. */
        fun aprender(declarada: Int, alcanzada: Float) = if (alcanzada >= declarada * 0.75f) (declarada * 2).coerceAtMost(500) else declarada
    }
}

internal fun describirCorte(puerto: Int, milisegundos: Int, paquetes: Int) =
    if (paquetes == 0) "El puerto $puerto no respondió" else "El puerto $puerto se cortó tras ${enSegundos(milisegundos)} s y $paquetes paquetes"

private fun enSegundos(milisegundos: Int) = String.format(Locale.forLanguageTag("es"), "%.1f", milisegundos / 1000.0)

/** Lee "1-65535" o "36712". */
fun rangoDePuertos(puertos: String): IntRange? {
    val partes = puertos.split("-").map { it.trim().toIntOrNull() ?: return null }
    val rango = when (partes.size) { 1 -> partes[0]..partes[0]; 2 -> partes[0]..partes[1]; else -> return null }
    return rango.takeIf { it.first >= 1 && it.last <= 65535 && !it.isEmpty() }
}

internal const val DNS = "1.1.1.1"
