package com.serverpro.app.vpn

import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Recibe en el propio teléfono el tráfico que entrega hev-socks5-tunnel y lo envía por el [tunel].
 * Pide una contraseña al azar para que otras apps no puedan usarlo.
 */
class ProxySocks(private val tunel: Tunel, private val dns: Dns, private val udpgw: Udpgw?) : Closeable {
    private val escucha = ServerSocket(0, 128, InetAddress.getByName("127.0.0.1"))
    private val hilos = Executors.newCachedThreadPool { Thread(it, "socks").apply { isDaemon = true } }
    private val abiertos = ConcurrentHashMap.newKeySet<Socket>()

    val puerto get() = escucha.localPort
    val usuario = claveAlAzar()
    val contrasena = claveAlAzar()

    fun iniciar() = hilos.execute {
        while (!escucha.isClosed) {
            val s = try { escucha.accept() } catch (_: IOException) { break }
            abiertos += s
            hilos.execute {
                try {
                    s.tcpNoDelay = true
                    s.use(::atender)
                } catch (_: IOException) {
                    // Una conexión que se corta es normal: la app que la abrió reintenta.
                } finally {
                    abiertos -= s
                }
            }
        }
    }

    private fun atender(s: Socket) {
        val entrada = DataInputStream(s.getInputStream().buffered())
        val salida = s.getOutputStream()
        if (!autenticar(entrada, salida)) return
        if (entrada.readUnsignedByte() != 5) return
        val orden = entrada.readUnsignedByte()
        entrada.readUnsignedByte()
        val (host, puerto) = leerDestino(entrada)
        when (orden) {
            CONECTAR -> {
                val canal = try {
                    tunel.abrir(host, puerto)
                } catch (_: IOException) {
                    return salida.write(respuesta(5))
                }
                canal.use {
                    salida.write(respuesta(0))
                    hilos.execute {
                        try { copiar(entrada, it.salida) } catch (_: IOException) {}
                        runCatching { it.salida.close() }
                    }
                    copiar(it.entrada, salida)
                    s.shutdownOutput()
                }
            }
            UDP_POR_TCP -> {
                salida.write(respuesta(0))
                try { reenviarUdp(entrada, salida, s) } finally { udpgw?.olvidar(s) }
            }
            else -> salida.write(respuesta(7))
        }
    }

    private fun autenticar(entrada: DataInputStream, salida: OutputStream): Boolean {
        if (entrada.readUnsignedByte() != 5) return false
        val metodos = ByteArray(entrada.readUnsignedByte()).also(entrada::readFully)
        if (2.toByte() !in metodos) {
            salida.write(byteArrayOf(5, -1))
            return false
        }
        salida.write(byteArrayOf(5, 2))
        entrada.readUnsignedByte()
        val u = String(ByteArray(entrada.readUnsignedByte()).also(entrada::readFully))
        val c = String(ByteArray(entrada.readUnsignedByte()).also(entrada::readFully))
        val vale = u == usuario && c == contrasena
        salida.write(byteArrayOf(1, if (vale) 0 else 1))
        return vale
    }

    private fun leerDestino(entrada: DataInputStream): Pair<String, Int> {
        val host = when (entrada.readUnsignedByte()) {
            1 -> InetAddress.getByAddress(ByteArray(4).also(entrada::readFully)).hostAddress
            4 -> InetAddress.getByAddress(ByteArray(16).also(entrada::readFully)).hostAddress
            3 -> String(ByteArray(entrada.readUnsignedByte()).also(entrada::readFully))
            else -> null
        } ?: throw IOException("Dirección no válida")
        return host to entrada.readUnsignedShort()
    }

    /** Cada datagrama llega como: largo de los datos (2), largo de la cabecera (1), dirección SOCKS y datos. */
    private fun reenviarUdp(entrada: DataInputStream, salida: OutputStream, origen: Any) {
        val responder: Respuesta = { de, datos ->
            val ip = de.ip.address
            val mensaje = ByteArray(6 + ip.size + datos.size)
            escribir16(mensaje, 0, datos.size)
            mensaje[2] = (6 + ip.size).toByte()
            mensaje[3] = if (ip.size == 16) 4 else 1
            ip.copyInto(mensaje, 4)
            escribir16(mensaje, 4 + ip.size, de.puerto)
            datos.copyInto(mensaje, 6 + ip.size)
            try { synchronized(salida) { salida.write(mensaje) } } catch (_: IOException) {}
        }
        while (true) {
            val largo = entrada.readUnsignedShort()
            entrada.readUnsignedByte()
            val (host, puerto) = leerDestino(entrada)
            val datos = ByteArray(largo).also(entrada::readFully)
            val destino = Direccion(InetAddress.getByName(host), puerto)
            if (puerto == 53) dns.consultar(destino, datos, responder) else udpgw?.enviar(origen, destino, datos, responder)
        }
    }

    private fun copiar(de: InputStream, a: OutputStream) {
        val memoria = ByteArray(32 * 1024)
        while (true) {
            val n = de.read(memoria)
            if (n < 0) return
            a.write(memoria, 0, n)
            a.flush()
        }
    }

    override fun close() {
        runCatching { escucha.close() }
        abiertos.forEach { runCatching { it.close() } }
        hilos.shutdownNow()
    }

    private companion object {
        const val CONECTAR = 1
        const val UDP_POR_TCP = 5

        fun respuesta(codigo: Int) = byteArrayOf(5, codigo.toByte(), 0, 1, 0, 0, 0, 0, 0, 0)
    }
}

internal fun claveAlAzar() = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
