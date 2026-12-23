package com.serverpro.app

import java.net.URI
import java.time.ZoneId

/** La página que crea las conexiones y la forma de leer su resultado. */
class Sitio(
    val url: String,
    val subUrls: String,
    regex: String,
    plantilla: String,
    val selectorUsuario: String,
    val selectorContrasena: String,
    permitidos: String = "",
    /** Botón "rechazar cookies no esenciales"; vacío si la página no tiene. */
    val selectorRechazarCookies: String = "",
    listas: String = "",
    val regexDias: String = "",
    zonaHoraria: String = "",
    /** Puertos para conectarse desde la app; con [puertoSsh] en 0 solo se pueden copiar los datos. */
    val puertoSsh: Int = 0,
    val puertoUdpgw: Int = 0,
) {
    /** Lo que se le muestra a la persona, por ejemplo "ejemplo.com". */
    val dominio: String = URI(url).host.lowercase().removePrefix("www.")
    val formateador = Formateador(regex, plantilla, ZoneId.of(zonaHoraria.ifEmpty { "UTC" }))
    /** Páginas públicas con los días que dura cada servidor. */
    val listas: List<String> = listas.split(";").filter { it.isNotBlank() }
        .map { url.trimEnd('/') + "/" + it.trim().trimStart('/') }
    /** Dominios que este sitio necesita aunque estén en la lista de bloqueo. */
    val permitidos: List<String> = separarDominios(permitidos)
}

/** Un formulario. [servidor] es "host:puerto" y sirve para medir la velocidad; puede faltar. */
class Opcion(val pais: String, val url: String, val servidor: String?) {
    val host get() = servidor?.substringBeforeLast(":")
}

private fun separarDominios(texto: String) =
    texto.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }

/** Un país y sus servidores. */
class Pais(val nombre: String, val opciones: List<Opcion>)

/** Datos del sitio. Los valores vienen del archivo .env (ver app/build.gradle.kts). */
class Config(val sitio: Sitio, bloqueadosExtra: String) {

    val paises: List<Pais> = sitio.subUrls.split(";").filter { it.isNotBlank() }
        .map {
            val partes = it.split("|").map(String::trim)
            val url = sitio.url.trimEnd('/') + "/" + partes[1].trimStart('/')
            Opcion(partes[0], url, partes.getOrNull(2))
        }
        .groupBy { it.pais.lowercase() }
        .values
        .map { grupo -> Pais(grupo.first().pais, grupo) }

    val bloqueadosExtra: List<String> = separarDominios(bloqueadosExtra)

    companion object {
        val actual by lazy {
            Config(
                Sitio(
                    BuildConfig.SITE1_URL, BuildConfig.SITE1_SUB_URLS, BuildConfig.SITE1_REGEX,
                    BuildConfig.RESULT_TEMPLATE, BuildConfig.SITE1_USER_SELECTOR, BuildConfig.SITE1_PASSWORD_SELECTOR,
                    BuildConfig.SITE1_ALLOWED_DOMAINS, BuildConfig.SITE1_REJECT_COOKIES_SELECTOR,
                    BuildConfig.SITE1_LIST_PATHS, BuildConfig.SITE1_DAYS_REGEX, BuildConfig.SITE1_TIMEZONE,
                    BuildConfig.SITE1_SSH_PORT.toIntOrNull() ?: 0, BuildConfig.SITE1_UDPGW_PORT.toIntOrNull() ?: 0,
                ),
                BuildConfig.EXTRA_BLOCKED_DOMAINS,
            )
        }
    }
}
