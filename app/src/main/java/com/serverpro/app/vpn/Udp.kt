package com.serverpro.app.vpn

import java.io.Closeable
import java.io.DataInputStream
import java.io.IOException
import java.net.InetAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Destino u origen de un datagrama. */
data class Direccion(val ip: InetAddress, val puerto: Int)

/** Recibe las respuestas: de quién vienen y los datos. */
typealias Respuesta = (Direccion, ByteArray) -> Unit

/** Consultas DNS por TCP dentro del túnel: funcionan aunque el servidor no reenvíe UDP. */
class Dns(private val tunel: Tunel, private val servidor: String) : Closeable {
    private class Pendiente(val id: Int, val origen: Direccion, val respuesta: Respuesta)

    private val pendientes = ConcurrentHashMap<Int, Pendiente>()
    private val siguiente = AtomicInteger()
    private var canal: Canal? = null

    fun consultar(destino: Direccion, consulta: ByteArray, respuesta: Respuesta) {
        if (consulta.size < 12) return
        // Muchas apps comparten la conexión, así que cada consulta lleva un número propio.
        val id = siguiente.incrementAndGet() and 0xFFFF
        pendientes[id] = Pendiente(leer16(consulta, 0), destino, respuesta)
        val mensaje = ByteArray(consulta.size + 2)
        escribir16(mensaje, 0, consulta.size)
        consulta.copyInto(mensaje, 2)
        escribir16(mensaje, 2, id)
        // El servidor cierra la conexión cuando lleva un rato sin uso: se reintenta una vez con otra.
        if (!enviar(mensaje) && !enviar(mensaje)) pendientes.remove(id)
    }

    @Synchronized
    private fun enviar(mensaje: ByteArray): Boolean = try {
        val c = canal ?: tunel.abrir(servidor, 53).also { nuevo ->
            canal = nuevo
            Thread({ recibir(nuevo) }, "dns").apply { isDaemon = true }.start()
        }
        c.salida.write(mensaje)
        c.salida.flush()
        true
    } catch (_: IOException) {
        soltar(canal)
        false
    }

    private fun recibir(c: Canal) {
        try {
            val entrada = DataInputStream(c.entrada)
            while (true) {
                val datos = ByteArray(entrada.readUnsignedShort()).also(entrada::readFully)
                if (datos.size < 12) continue
                val p = pendientes.remove(leer16(datos, 0)) ?: continue
                escribir16(datos, 0, p.id)
                p.respuesta(p.origen, datos)
            }
        } catch (_: IOException) {
            soltar(c)
        }
    }

    @Synchronized
    private fun soltar(c: Canal?) {
        c?.close()
        if (canal === c) canal = null
    }

    override fun close() = soltar(canal)
}

/**
 * Reenvío de UDP con badvpn-udpgw, que debe estar en el servidor escuchando en 127.0.0.1:[puerto].
 * Si no está, el UDP se descarta y las apps usan TCP cuando pueden.
 */
class Udpgw(private val tunel: Tunel, private val puerto: Int, private val reloj: () -> Long = System::currentTimeMillis) : Closeable {
    private class Flujo(val id: Int, val respuesta: Respuesta) {
        @Volatile var uso = 0L
        var nuevo = true
    }

    private val porClave = HashMap<Pair<Any, Direccion>, Flujo>()
    private val porId = ConcurrentHashMap<Int, Flujo>()
    private var canal: Canal? = null
    private var reintentarEn = 0L

    /** [origen] distingue a cada app o socket que envía. */
    @Synchronized
    fun enviar(origen: Any, destino: Direccion, datos: ByteArray, respuesta: Respuesta) {
        val c = canal ?: conectar() ?: return
        val flujo = porClave.getOrPut(origen to destino) { crearFlujo(respuesta) }
        flujo.uso = reloj()
        val ip = destino.ip.address
        val v6 = if (ip.size == 16) IPV6 else 0
        val paquete = ByteArray(3 + ip.size + 2 + datos.size)
        paquete[0] = (v6 or if (flujo.nuevo) REINICIAR else 0).toByte()
        flujo.nuevo = false
        escribir16Invertido(paquete, 1, flujo.id)
        ip.copyInto(paquete, 3)
        escribir16(paquete, 3 + ip.size, destino.puerto)
        datos.copyInto(paquete, 5 + ip.size)
        escribir(c, paquete)
    }

    private fun crearFlujo(respuesta: Respuesta): Flujo {
        val id = if (porClave.size < MAXIMO) {
            (0 until MAXIMO).first { !porId.containsKey(it) }
        } else {
            val viejo = porClave.entries.minBy { it.value.uso }
            porClave.remove(viejo.key)
            viejo.value.id
        }
        return Flujo(id, respuesta).also { porId[id] = it }
    }

    private fun conectar(): Canal? {
        if (reloj() < reintentarEn) return null
        return try {
            tunel.abrir("127.0.0.1", puerto).also { c ->
                canal = c
                hilo("udpgw") { recibir(c) }
                hilo("udpgw-pulso") { mantener(c) }
            }
        } catch (_: IOException) {
            reintentarEn = reloj() + 60_000
            null
        }
    }

    private fun recibir(c: Canal) {
        try {
            val entrada = DataInputStream(c.entrada)
            while (true) {
                val largo = entrada.readUnsignedByte() or (entrada.readUnsignedByte() shl 8)
                val p = ByteArray(largo).also(entrada::readFully)
                if (largo < 3) continue
                val opciones = p[0].toInt()
                val tamanoIp = if (opciones and IPV6 != 0) 16 else 4
                if (opciones and PULSO != 0 || largo < 5 + tamanoIp) continue
                val flujo = porId[(p[1].toInt() and 0xFF) or ((p[2].toInt() and 0xFF) shl 8)] ?: continue
                val origen = Direccion(InetAddress.getByAddress(p.copyOfRange(3, 3 + tamanoIp)), leer16(p, 3 + tamanoIp))
                flujo.respuesta(origen, p.copyOfRange(5 + tamanoIp, largo))
            }
        } catch (_: IOException) {
            soltar(c)
        }
    }

    /** El servidor corta a los 20 segundos sin noticias. */
    private fun mantener(c: Canal) {
        while (true) {
            Thread.sleep(8000)
            synchronized(this) {
                if (canal !== c) return
                escribir(c, byteArrayOf(PULSO.toByte(), 0, 0))
            }
        }
    }

    private fun escribir(c: Canal, paquete: ByteArray) {
        val mensaje = ByteArray(paquete.size + 2)
        escribir16Invertido(mensaje, 0, paquete.size)
        paquete.copyInto(mensaje, 2)
        try {
            c.salida.write(mensaje)
            c.salida.flush()
        } catch (_: IOException) {
            soltar(c)
        }
    }

    @Synchronized
    private fun soltar(c: Canal?) {
        c?.close()
        if (canal !== c) return
        canal = null
        porClave.clear()
        porId.clear()
    }

    /** Olvida los flujos de un socket que ya se cerró. */
    @Synchronized
    fun olvidar(origen: Any) {
        porClave.entries.removeAll { (clave, flujo) -> (clave.first == origen).also { if (it) porId.remove(flujo.id) } }
    }

    override fun close() = soltar(canal)

    private companion object {
        const val PULSO = 1
        const val REINICIAR = 2
        const val IPV6 = 8
        const val MAXIMO = 200
    }
}

internal fun hilo(nombre: String, tarea: () -> Unit) = Thread(tarea, nombre).apply { isDaemon = true }.start()

internal fun leer16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

internal fun escribir16(b: ByteArray, i: Int, valor: Int) {
    b[i] = (valor shr 8).toByte()
    b[i + 1] = valor.toByte()
}

private fun escribir16Invertido(b: ByteArray, i: Int, valor: Int) {
    b[i] = valor.toByte()
    b[i + 1] = (valor shr 8).toByte()
}
