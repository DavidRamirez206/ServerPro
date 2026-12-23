package com.serverpro.app.vpn

import net.schmizz.keepalive.KeepAliveProvider
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.SecurityUtils
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.PublicKey
import java.security.Security

/** Una conexión TCP que sale a internet desde el servidor. */
class Canal(val entrada: InputStream, val salida: OutputStream, private val alCerrar: () -> Unit) : Closeable {
    override fun close() = alCerrar()
}

/** Abre conexiones desde el otro lado del túnel. */
fun interface Tunel {
    @Throws(IOException::class)
    fun abrir(host: String, puerto: Int): Canal
}

/** [clavePrivada] en formato OpenSSH o PEM; si no hay, se entra con [contrasena], que también sirve de frase de la clave. */
data class DatosSsh(
    val host: String,
    val puerto: Int,
    val usuario: String,
    val contrasena: String,
    val clavePrivada: String? = null,
)

/** El servidor mostró una clave distinta a la de la primera vez: puede ser otro equipo haciéndose pasar por él. */
class ServidorCambiado(val huella: String) : IOException("La clave del servidor cambió")

/** Sesión SSH. [huellaConocida] es null la primera vez; [alConocer] recibe la huella para guardarla. */
class TunelSsh(
    private val datos: DatosSsh,
    private val huellaConocida: String?,
    private val alConocer: (String) -> Unit,
) : Tunel, Closeable {
    private var cliente: SSHClient? = null

    val conectado get() = cliente?.let { it.isConnected && it.isAuthenticated } == true

    @Throws(IOException::class)
    fun conectar() {
        prepararCifrado()
        val c = SSHClient(DefaultConfig().apply { keepAliveProvider = KeepAliveProvider.KEEP_ALIVE })
        cliente = c
        var cambiada: String? = null
        var nueva: String? = null
        c.addHostKeyVerifier(object : HostKeyVerifier {
            override fun verify(host: String, puerto: Int, clave: PublicKey): Boolean {
                val huella = SecurityUtils.getFingerprint(clave)
                if (huellaConocida != null && huella != huellaConocida) cambiada = huella else nueva = huella
                return cambiada == null
            }

            override fun findExistingAlgorithms(host: String, puerto: Int) = emptyList<String>()
        })
        c.connectTimeout = 10_000
        c.connection.windowSize = 4L * 1024 * 1024
        try {
            c.connect(datos.host, datos.puerto)
            c.connection.keepAlive.keepAliveInterval = 15
            if (datos.clavePrivada != null) {
                val frase = datos.contrasena.takeIf { it.isNotEmpty() }
                    ?.let { net.schmizz.sshj.userauth.password.PasswordUtils.createOneOff(it.toCharArray()) }
                c.authPublickey(datos.usuario, c.loadKeys(datos.clavePrivada, null, frase))
            } else {
                c.authPassword(datos.usuario, datos.contrasena)
            }
        } catch (e: IOException) {
            close()
            cambiada?.let { throw ServidorCambiado(it) }
            throw e
        }
        if (huellaConocida == null) nueva?.let(alConocer)
    }

    override fun abrir(host: String, puerto: Int): Canal {
        val c = cliente ?: throw IOException("Sin conexión")
        val directa = c.newDirectConnection(host, puerto)
        return Canal(directa.inputStream, directa.outputStream) { runCatching { directa.close() } }
    }

    /** Espera a que se caiga la sesión. */
    fun esperarCaida() {
        cliente?.transport?.join()
    }

    override fun close() {
        runCatching { cliente?.disconnect() }
        runCatching { cliente?.close() }
    }

    private companion object {
        private var listo = false

        /** El BouncyCastle que trae Android está recortado: se cambia por el completo. */
        @Synchronized
        fun prepararCifrado() {
            if (listo) return
            Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
            Security.insertProviderAt(BouncyCastleProvider(), 1)
            listo = true
        }
    }
}
