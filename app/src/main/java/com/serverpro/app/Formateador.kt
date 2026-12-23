package com.serverpro.app

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.regex.Pattern

/** [completa] es el string final; [servidor] es su parte "host:puerto", lo que va antes de la @. */
data class Conexion(
    val completa: String,
    val servidor: String,
    val usuario: String,
    val contrasena: String,
    val vence: Instant? = null,
)

/**
 * Saca los datos del texto con los grupos con nombre de [regex]
 * y los coloca en los {marcadores} de [plantilla]. Los grupos user y password son obligatorios;
 * expires (fecha "2026-12-31 01:29:56" en la hora de [zona]) es opcional.
 */
class Formateador(regex: String, private val plantilla: String, private val zona: ZoneId = ZoneId.of("UTC")) {
    private val tieneVencimiento = "(?<expires>" in regex
    private val patron = Pattern.compile(regex)
    private val marcador = Regex("""\{([a-zA-Z][a-zA-Z0-9]*)\}""")

    /** Devuelve null si falta algún dato. */
    fun formatear(texto: String): Conexion? {
        val m = patron.matcher(texto)
        if (!m.find()) return null
        val nombres = marcador.findAll(plantilla).map { it.groupValues[1] }.toSet() + setOf("user", "password")
        val datos = nombres.associateWith { m.group(it)?.trim().orEmpty() }
        if (datos.values.any { it.isEmpty() }) return null
        fun rellenar(texto: String) = marcador.replace(texto) { datos.getValue(it.groupValues[1]) }
        return Conexion(
            completa = rellenar(plantilla),
            servidor = rellenar(plantilla.substringBefore("@")),
            usuario = datos.getValue("user"),
            contrasena = datos.getValue("password"),
            vence = if (tieneVencimiento) m.group("expires")?.let(::leerFecha) else null,
        )
    }

    private fun leerFecha(texto: String): Instant? =
        runCatching { LocalDateTime.parse(texto.trim().replace(' ', 'T')).atZone(zona).toInstant() }.getOrNull()
}
