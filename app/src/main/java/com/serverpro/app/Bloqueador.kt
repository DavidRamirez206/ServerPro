package com.serverpro.app

import android.net.Uri

/**
 * Decide qué peticiones no se cargan: anuncios, rastreadores y contenido adulto.
 *
 * Prioridad: página principal, sitio, captchas y dominios permitidos pasan siempre;
 * después se rechaza lo que esté en la lista de bloqueo.
 */
class Bloqueador(
    sitio: String,
    private val bloqueados: Set<String>,
    permitidos: List<String> = emptyList(),
) {
    private val sitio = normalizar(sitio)
    private val permitidos = permitidos.map(::normalizar).filter { it.isNotEmpty() }

    /** Evalúa una petición con su URL completa. */
    fun bloquea(url: Uri, esPaginaPrincipal: Boolean): Boolean =
        !esPaginaPrincipal && bloquea(url.host.orEmpty(), url.encodedPath.orEmpty())

    /** [ruta] null = no se conoce; en ese caso los dominios de captcha compartidos se permiten enteros. */
    fun bloquea(host: String, ruta: String? = null): Boolean {
        val h = normalizar(host)
        if (h.isEmpty() || esDelSitio(h) || esCaptcha(h, ruta) || permitidos.any { coincide(h, it) }) return false
        return estaBloqueado(h)
    }

    fun esDelSitio(host: String) = coincide(normalizar(host), sitio)

    private fun esCaptcha(host: String, ruta: String?): Boolean =
        SIEMPRE_PERMITIDOS.any { coincide(host, it) } ||
            // Google comparte estos dominios con otros servicios: solo se protege la ruta del captcha.
            (host in CAPTCHA_POR_RUTA && (ruta == null || ruta.startsWith("/recaptcha/", ignoreCase = true)))

    // Busca a.b.ejemplo.com, b.ejemplo.com y ejemplo.com en el conjunto. Recorrer los más de
    // 168.000 dominios en cada petición haría lenta la página.
    private fun estaBloqueado(host: String): Boolean =
        generateSequence(host) { it.substringAfter('.', "").ifEmpty { null } }.any { it in bloqueados }

    private fun coincide(host: String, dominio: String) = host == dominio || host.endsWith(".$dominio")

    private fun normalizar(host: String) = host.trim().trimEnd('.').lowercase()

    private companion object {
        val SIEMPRE_PERMITIDOS = listOf(
            "challenges.cloudflare.com",
            "recaptcha.google.com",
            "recaptcha.net",
            "hcaptcha.com",
            // Aviso de Google con el que un sitio pide ver un anuncio o desactivar el bloqueador:
            // no se le oculta a la persona.
            "fundingchoicesmessages.google.com",
        )
        val CAPTCHA_POR_RUTA = setOf("www.google.com", "www.gstatic.com")
    }
}
