package com.serverpro.app

import java.net.HttpURLConnection
import java.net.URL
import java.util.regex.Pattern

/** Días que dura una cuenta en cada servidor, según una página pública del sitio. Vacío si no se pudo leer. */
fun descargarDias(url: String, regex: String): Map<String, Int> = runCatching {
    val conexion = URL(url).openConnection() as HttpURLConnection
    conexion.connectTimeout = 3000
    conexion.readTimeout = 5000
    try {
        leerDias(conexion.inputStream.bufferedReader().use { it.readText() }, regex)
    } finally {
        conexion.disconnect()
    }
}.getOrDefault(emptyMap())

/** Cada número de días corresponde al último servidor que apareció antes en el texto. */
fun leerDias(html: String, regex: String): Map<String, Int> {
    val texto = html
        .replace(Regex("(?is)<(script|style)\\b.*?</\\1>"), " ")
        .replace(Regex("<[^>]*>"), " ")
    val dias = HashMap<String, Int>()
    var servidor: String? = null
    val m = Pattern.compile(regex).matcher(texto)
    while (m.find()) {
        m.group("server")?.let { servidor = it.lowercase() }
        val n = m.group("days")?.toIntOrNull()
        if (n != null) servidor?.let { dias[it] = n }
    }
    return dias
}

/** El servidor con más días y, si empatan, el más rápido. Los que no respondieron van de últimos. */
fun mejorOpcion(opciones: List<Opcion>, dias: Map<String, Int>, tiempos: Map<String, Long>): Opcion =
    opciones.minWith(
        compareBy<Opcion> { o -> if (o.servidor?.let { tiempos[it] } != null) 0 else 1 }
            .thenByDescending { o -> o.host?.let { dias[it.lowercase()] } ?: 0 }
            .thenBy { o -> o.servidor?.let { tiempos[it] } ?: Long.MAX_VALUE },
    )
