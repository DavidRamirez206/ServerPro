package com.serverpro.app.vpn

import org.json.JSONObject
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket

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

/** UDP Custom, con el cliente de la carpeta udpcustom/, que corre como un proceso aparte. */
class EnlaceUdp(private val s: Servidor, private val programa: File, private val tasa: Tasa) : Enlace {
    @Volatile private var proceso: Process? = null
    private var salida: BufferedReader? = null

    override fun conectar(): DatosProxy {
        val ip = InetAddress.getAllByName(s.host).let { todas -> todas.firstOrNull { it is Inet4Address } ?: todas.first() }
        // El servidor escucha en todo el rango: si un puerto está ocupado o bloqueado, el siguiente intento usa otro.
        val puerto = elegirPuerto(s.puertosUdp) ?: throw IOException("Puerto no válido")
        Registro.anotar("Abriendo UDP Custom con ${s.host}, puerto $puerto")
        val datos = DatosProxy(ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }, claveAlAzar(), claveAlAzar(), udpPorTcp = false)
        val p = ProcessBuilder(programa.path).start().also { proceso = it }
        hilo("udpcustom-errores") {
            runCatching { p.errorStream.bufferedReader().forEachLine { Registro.anotar("UDP Custom: ${it.take(200)}") } }
        }
        val config = JSONObject()
            .put("servidor", if (ip is Inet4Address) "${ip.hostAddress}:$puerto" else "[${ip.hostAddress}]:$puerto")
            .put("usuario", s.usuario).put("contrasena", s.contrasena)
            .put("proxy", "127.0.0.1:${datos.puerto}").put("proxyUsuario", datos.usuario).put("proxyContrasena", datos.contrasena)
            .put("subidaMbps", tasa.subida).put("bajadaMbps", tasa.bajada)
        // Por la entrada y no como argumento, para que la contraseña no aparezca en la lista de procesos.
        p.outputStream.write("$config\n".toByteArray())
        p.outputStream.flush()
        val lector = p.inputStream.bufferedReader().also { salida = it }
        when (val respuesta = lector.readLine()) {
            "LISTO" -> Registro.anotar("Usuario aceptado")
            "FALLO credenciales" -> throw CredencialesRechazadas()
            else -> throw IOException("UDP Custom no conectó (${respuesta ?: "se cerró"})")
        }
        return datos
    }

    override fun esperarCaida() { runCatching { while (salida?.readLine() != null) Unit } }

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

/** De "1-65535" o "36712" saca un puerto; evita los reservados si el rango lo permite. */
fun elegirPuerto(puertos: String): Int? {
    val partes = puertos.split("-").map { it.trim().toIntOrNull() ?: return null }
    val (desde, hasta) = when (partes.size) { 1 -> partes[0] to partes[0]; 2 -> partes[0] to partes[1]; else -> return null }
    if (desde !in 1..65535 || hasta !in desde..65535) return null
    return ((if (hasta >= 2048) desde.coerceAtLeast(1024) else desde)..hasta).random()
}

internal const val DNS = "1.1.1.1"
