package com.serverpro.app.vpn

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.wireguard.config.Config
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.time.Instant
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** [AUTO] prueba UDP Custom y SSH con la misma cuenta y se queda con el que funcione. */
enum class Protocolo(val nombre: String) { AUTO("Automático"), SSH("SSH"), UDP("UDP Custom"), WIREGUARD("WireGuard") }

/** Un servidor al que la app se puede conectar. SSH y UDP Custom comparten host, usuario y contraseña. */
data class Servidor(
    val id: String = UUID.randomUUID().toString(),
    val protocolo: Protocolo = Protocolo.AUTO,
    val nombre: String = "",
    val host: String = "",
    val puerto: Int = 22,
    /** Uno solo o un rango, como "1-65535". */
    val puertosUdp: String = "1-65535",
    val usuario: String = "",
    val contrasena: String = "",
    val clavePrivada: String = "",
    /** Puerto de badvpn-udpgw en el servidor, para llevar UDP por SSH; 0 si no tiene. */
    val puertoUdpgw: Int = 7300,
    val wireguard: String = "",
    /** Cuándo deja de funcionar; null si no vence. */
    val vence: Instant? = null,
) {
    val lugar get() = "$host:$puerto"
    val titulo get() = nombre.ifBlank { host.ifBlank { protocolo.nombre } }

    /** Lo que le falta para poder conectarse, o null si está bien. */
    fun problema(): String? = when {
        protocolo == Protocolo.WIREGUARD ->
            if (runCatching { Config.parse(wireguard.byteInputStream()) }.isSuccess) null else "Esa configuración de WireGuard no es válida."
        host.isBlank() || host.any(Char::isWhitespace) -> "Escribe el host o la IP."
        protocolo != Protocolo.UDP && puerto !in 1..65535 -> "El puerto de SSH va de 1 a 65535."
        protocolo != Protocolo.SSH && rangoDePuertos(puertosUdp) == null -> "Escribe un puerto o un rango, por ejemplo 1-65535."
        usuario.isBlank() -> "Escribe el usuario."
        contrasena.isEmpty() && (protocolo != Protocolo.SSH || clavePrivada.isBlank()) -> "Escribe la contraseña."
        protocolo != Protocolo.UDP && puertoUdpgw !in 0..65535 -> "El puerto de badvpn-udpgw va de 0 a 65535."
        else -> null
    }

    fun aJson(): JSONObject = JSONObject()
        .put("id", id).put("protocolo", protocolo.name).put("nombre", nombre).put("host", host).put("puerto", puerto)
        .put("puertosUdp", puertosUdp).put("usuario", usuario).put("contrasena", contrasena).put("clavePrivada", clavePrivada)
        .put("puertoUdpgw", puertoUdpgw).put("wireguard", wireguard).put("vence", vence?.toString().orEmpty())

    companion object {
        fun deJson(j: JSONObject): Servidor {
            val wireguard = j.optString("wireguard")
            return Servidor(
                j.getString("id"),
                Protocolo.entries.find { it.name == j.optString("protocolo") } ?: if (wireguard.isEmpty()) Protocolo.SSH else Protocolo.WIREGUARD,
                j.optString("nombre"), j.optString("host"), j.optInt("puerto", 22), j.optString("puertosUdp", "1-65535"),
                j.optString("usuario"), j.optString("contrasena"), j.optString("clavePrivada"), j.optInt("puertoUdpgw"), wireguard,
                j.optString("vence").ifEmpty { null }?.let(Instant::parse),
            )
        }
    }
}

private val cadena = Regex("""\s*([\w.-]+):(\d+(?:-\d+)?)@([^:\s]+):(\S+)\s*""")

/** Rellena los datos si [texto] es un string completo "host:puerto@usuario:contraseña"; si no, null. */
fun Servidor.conCadena(texto: String): Servidor? {
    val (host, puerto, usuario, contrasena) = cadena.matchEntire(texto)?.destructured ?: return null
    val base = copy(host = host, usuario = usuario, contrasena = contrasena, clavePrivada = "", vence = null)
    // Un rango de puertos solo existe en UDP Custom.
    return if ("-" in puerto || protocolo == Protocolo.UDP) {
        base.copy(protocolo = if (protocolo == Protocolo.AUTO) Protocolo.AUTO else Protocolo.UDP, puertosUdp = puerto)
    }
    else base.copy(protocolo = Protocolo.SSH, puerto = puerto.toInt())
}

/**
 * Guarda los servidores, el último conectado y las huellas ya vistas, cifrados con una clave que no sale del
 * almacén seguro de Android. No entra en copias de seguridad.
 */
class Almacen private constructor(contexto: Context) {
    private val archivo = AtomicFile(File(contexto.noBackupFilesDir, "servidores"))
    private var datos: JSONObject = leer()

    @get:Synchronized
    val servidores: List<Servidor>
        get() = datos.optJSONArray("servidores")?.let { a -> List(a.length()) { Servidor.deJson(a.getJSONObject(it)) } }.orEmpty()

    @Synchronized
    fun guardar(s: Servidor) = ponerServidores(servidores.let { l -> if (l.any { it.id == s.id }) l.map { if (it.id == s.id) s else it } else l + s })

    @Synchronized
    fun borrar(id: String) = ponerServidores(servidores.filter { it.id != id })

    private fun ponerServidores(lista: List<Servidor>) {
        datos.put("servidores", JSONArray(lista.map { it.aJson() }))
        escribir()
    }

    /** Lo último que se escribió en la pantalla de inicio para conectarse. */
    @get:Synchronized @set:Synchronized
    var ultimo: Servidor?
        get() = datos.optJSONObject("ultimo")?.let(Servidor::deJson)
        set(valor) {
            datos.put("ultimo", valor?.aJson())
            escribir()
        }

    /** El que está conectado, para retomarlo si Android reinicia el servicio. Se borra al desconectar. */
    @get:Synchronized @set:Synchronized
    var activo: Servidor?
        get() = datos.optJSONObject("activo")?.let(Servidor::deJson)
        set(valor) {
            if (valor == null) datos.remove("activo") else datos.put("activo", valor.aJson())
            escribir()
        }

    /** Con cuál se conectó la última vez el modo automático: se prueba primero. */
    @get:Synchronized @set:Synchronized
    var ultimoAutomatico: Protocolo
        get() = if (datos.optString("ultimoAutomatico") == Protocolo.SSH.name) Protocolo.SSH else Protocolo.UDP
        set(valor) {
            datos.put("ultimoAutomatico", valor.name)
            escribir()
        }

    /** El último puerto de UDP Custom que aguantó: se prueba primero. */
    @get:Synchronized @set:Synchronized
    var puertoBueno: Int
        get() = datos.optInt("puertoBueno")
        set(valor) {
            datos.put("puertoBueno", valor)
            escribir()
        }

    /** Mbps de bajada que conviene declarar en UDP Custom con wifi; ver [Tasa]. */
    @get:Synchronized @set:Synchronized
    var bajadaAprendida: Int
        get() = datos.optInt("bajadaAprendida")
        set(valor) {
            datos.put("bajadaAprendida", valor)
            escribir()
        }

    @Synchronized
    fun huella(lugar: String): String? = datos.optJSONObject("huellas")?.optString(lugar)?.ifEmpty { null }

    @Synchronized
    fun ponerHuella(lugar: String, huella: String?) {
        val h = datos.optJSONObject("huellas") ?: JSONObject().also { datos.put("huellas", it) }
        if (huella == null) h.remove(lugar) else h.put(lugar, huella)
        escribir()
    }

    private fun leer(): JSONObject = runCatching {
        val b = archivo.readFully()
        val c = Cipher.getInstance(CIFRADO).apply { init(Cipher.DECRYPT_MODE, clave(), GCMParameterSpec(128, b, 0, 12)) }
        JSONObject(String(c.doFinal(b, 12, b.size - 12)))
    }.getOrElse { JSONObject() }

    private fun escribir() {
        val c = Cipher.getInstance(CIFRADO).apply { init(Cipher.ENCRYPT_MODE, clave()) }
        val b = c.iv + c.doFinal(datos.toString().toByteArray())
        val salida = archivo.startWrite()
        try {
            salida.write(b)
            archivo.finishWrite(salida)
        } catch (e: java.io.IOException) {
            archivo.failWrite(salida)
            throw e
        }
    }

    private fun clave(): SecretKey {
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build(),
            )
        }.generateKey()
    }

    companion object {
        private const val ALIAS = "servidores"
        private const val CIFRADO = "AES/GCM/NoPadding"
        @Volatile private var unico: Almacen? = null

        fun de(contexto: Context): Almacen =
            unico ?: synchronized(this) { unico ?: Almacen(contexto.applicationContext).also { unico = it } }
    }
}
