package com.serverpro.app.vpn

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeNotNull
import org.junit.Test
import java.io.DataInputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

/** Prueba el proxy con servidores locales que imitan una página, un DNS y badvpn-udpgw. */
class ProxyTest {
    private val directo = Tunel { host, puerto -> Socket(host, puerto).run { Canal(getInputStream(), getOutputStream(), ::close) } }

    private fun servidor(atender: (DataInputStream, java.io.OutputStream) -> Unit): Int {
        val s = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { while (true) s.accept().let { c -> thread(isDaemon = true) { runCatching { c.use { atender(DataInputStream(it.getInputStream()), it.getOutputStream()) } } } } }
        return s.localPort
    }

    private fun eco() = servidor { e, s -> val b = ByteArray(8192); while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n) } }

    private fun udpgwFalso() = servidor { e, s ->
        while (true) {
            val largo = e.readUnsignedByte() or (e.readUnsignedByte() shl 8)
            val p = ByteArray(largo).also(e::readFully)
            if (p[0].toInt() and 1 != 0) continue
            p[0] = (p[0].toInt() and 8).toByte()
            s.write(byteArrayOf(largo.toByte(), (largo shr 8).toByte()) + p)
        }
    }

    private fun entrar(proxy: ProxySocks, contrasena: String = proxy.contrasena): Pair<Socket, Int> {
        val s = Socket("127.0.0.1", proxy.puerto).apply { soTimeout = 5000 }
        val e = DataInputStream(s.getInputStream())
        s.getOutputStream().write(byteArrayOf(5, 1, 2))
        assertEquals(5, e.readUnsignedByte()); assertEquals(2, e.readUnsignedByte())
        s.getOutputStream().write(byteArrayOf(1, 32) + proxy.usuario.toByteArray() + byteArrayOf(contrasena.length.toByte()) + contrasena.toByteArray())
        e.readUnsignedByte()
        return s to e.readUnsignedByte()
    }

    private fun pedir(s: Socket, orden: Int, puerto: Int): Int {
        s.getOutputStream().write(byteArrayOf(5, orden.toByte(), 0, 1, 127, 0, 0, 1, (puerto shr 8).toByte(), puerto.toByte()))
        return ByteArray(10).also(DataInputStream(s.getInputStream())::readFully)[1].toInt()
    }

    private fun con(tunel: Tunel = directo, udpgw: Int? = null, prueba: (ProxySocks) -> Unit) {
        val proxy = ProxySocks(tunel, Dns(tunel, "127.0.0.1"), udpgw?.let { Udpgw(tunel, it) })
        proxy.iniciar()
        proxy.use(prueba)
    }

    @Test fun `lleva una conexion y rechaza otra contrasena`() = con { proxy ->
        assertEquals(1, entrar(proxy, "mala").second)
        val (s, vale) = entrar(proxy)
        assertEquals(0, vale)
        assertEquals(0, pedir(s, 1, eco()))
        val datos = ByteArray(300_000) { it.toByte() }
        thread { s.getOutputStream().write(datos) }
        assertArrayEquals(datos, ByteArray(datos.size).also(DataInputStream(s.getInputStream())::readFully))
        assertEquals(5, pedir(entrar(proxy).first, 1, 1)) // puerto cerrado
    }

    @Test fun `reenvia UDP por udpgw`() = con(udpgw = udpgwFalso()) { proxy ->
        val (s, _) = entrar(proxy)
        assertEquals(0, pedir(s, 5, 0))
        val mensaje = byteArrayOf(0, 4, 10, 1, 9, 8, 7, 6, 0x12, 0x34) + "hola".toByteArray()
        s.getOutputStream().write(mensaje)
        assertArrayEquals(mensaje, ByteArray(mensaje.size).also(DataInputStream(s.getInputStream())::readFully))
    }

    @Test fun `el DNS conserva el numero de cada consulta`() {
        val falso = servidor { e, s -> while (true) { val b = ByteArray(e.readUnsignedShort()).also(e::readFully); s.write(byteArrayOf(0, b.size.toByte()) + b) } }
        con({ _, _ -> directo.abrir("127.0.0.1", falso) }) { proxy ->
            val (s, _) = entrar(proxy)
            assertEquals(0, pedir(s, 5, 0))
            for (id in listOf(0x4142, 0x0102)) {
                val m = byteArrayOf(0, 14, 10, 1, 1, 1, 1, 1, 0, 53, (id shr 8).toByte(), id.toByte()) + ByteArray(12) { 7 }
                s.getOutputStream().write(m)
                assertArrayEquals(m, ByteArray(m.size).also(DataInputStream(s.getInputStream())::readFully))
            }
        }
    }

    /** Con un servidor SSH de verdad: SSH_PRUEBA=puerto,usuario,archivo-de-clave */
    @Test fun `atraviesa un servidor SSH real`() {
        val datos = System.getenv("SSH_PRUEBA")?.split(",")
        assumeNotNull(datos)
        val (puerto, usuario, clave) = datos!!
        var huella: String? = null
        val acceso = DatosSsh("127.0.0.1", puerto.toInt(), usuario, "", File(clave).readText())
        TunelSsh(acceso, null) { huella = it }.use { tunel ->
            tunel.conectar()
            assertNotNull(huella)
            con(tunel, udpgwFalso()) { proxy ->
                val total = 60 * 1024 * 1024
                val fuente = servidor { _, s -> val b = ByteArray(65536); repeat(total / b.size) { s.write(b) } }
                val (s, _) = entrar(proxy)
                assertEquals(0, pedir(s, 1, fuente))
                val inicio = System.nanoTime()
                var leido = 0
                val b = ByteArray(65536)
                while (true) { val n = s.getInputStream().read(b); if (n < 0) break; leido += n }
                assertEquals(total, leido)
                println("VELOCIDAD ${leido / 1048576 * 1_000_000_000L / (System.nanoTime() - inicio)} MB/s")
                val (u, _) = entrar(proxy)
                pedir(u, 5, 0)
                val m = byteArrayOf(0, 2, 10, 1, 9, 9, 9, 9, 0, 99, 1, 2)
                u.getOutputStream().write(m)
                assertArrayEquals(m, ByteArray(m.size).also(DataInputStream(u.getInputStream())::readFully))
            }
        }
        val error = runCatching { TunelSsh(acceso, "otra") {}.use { it.conectar() } }.exceptionOrNull()
        assertEquals(ServidorCambiado::class.java, error?.javaClass)
    }
}
