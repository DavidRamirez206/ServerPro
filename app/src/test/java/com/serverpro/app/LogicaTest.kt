package com.serverpro.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicaTest {
    // La misma regex de .env.example
    private val regex = """(?is)\A(?=.*?\bhost(?:name)?\b[^:\t\n]*[:\t][ \t]*(?<host>\S+))""" +
        """(?=.*?\busername\b[^:\t\n]*[:\t][ \t]*(?<user>\S+))""" +
        """(?=.*?\bpassword\b[^:\t\n]*[:\t][ \t]*(?<password>\S+))"""
    private val formateador = Formateador(regex, "{host}:443@{user}:{password}")

    @Test fun `formatea el resultado de la pagina`() {
        val texto = "Success!\nHost: mx1.ejemplo.com\nPorts: 22, 80, 443\nUsername: user8492\nPassword: abC12345\n"
        assertEquals("mx1.ejemplo.com:443@user8492:abC12345", formateador.formatear(texto)?.completa)
    }

    @Test fun `acepta tablas y campos en otro orden`() {
        val texto = "Username\tuser8492\nPassword\tabC12345\nHostname IP\t10.0.0.1"
        assertEquals("10.0.0.1:443@user8492:abC12345", formateador.formatear(texto)?.completa)
    }

    @Test fun `devuelve null si falta un dato`() {
        assertNull(formateador.formatear("Host: mx1.ejemplo.com\nUsername:\nPassword:\n"))
        assertNull(formateador.formatear(""))
    }

    @Test fun `los simbolos de la contrasena no se interpretan`() {
        assertEquals("h:443@u:a\$1\\{host}", formateador.formatear("Host: h\nUsername: u\nPassword: a\$1\\{host}")?.completa)
    }

    @Test fun `credenciales de 8 letras y numeros`() = repeat(2000) {
        val (usuario, contrasena) = generarCredenciales()
        assertTrue(usuario, Regex("[a-z][a-z0-9]{7}").matches(usuario) && usuario.any { it.isDigit() })
        assertTrue(contrasena, Regex("[a-zA-Z0-9]{8}").matches(contrasena))
        assertTrue(contrasena, contrasena.any { it.isDigit() } && contrasena.any { it.isLetter() })
    }

    @Test fun `bloquea anuncios y subdominios sin tocar el sitio ni los captchas`() {
        val b = Bloqueador("ejemplo.com", setOf("anuncios.net", "google.com", "cloudflare.com", "ejemplo.com"))
        assertTrue(b.bloquea("anuncios.net"))
        assertTrue(b.bloquea("CDN.anuncios.net"))
        assertFalse(b.bloquea("misanuncios.net"))
        assertFalse(b.bloquea("www.ejemplo.com"))
        assertFalse(b.bloquea("challenges.cloudflare.com"))
        assertFalse(b.bloquea("www.google.com"))
        assertTrue(Bloqueador("x.com", setOf("ads.net")).bloquea("ads.net"))
        assertFalse(Bloqueador("x.com", setOf("ads.net"), listOf("ads.net")).bloquea("cdn.ads.net"))
        assertFalse(b.esDelSitio("ejemplo.com.falso.net"))
        assertFalse(b.esDelSitio("otroejemplo.com"))
    }

    @Test fun `en los dominios de google solo protege la ruta del captcha`() {
        val b = Bloqueador("ejemplo.com", setOf("google.com", "gstatic.com", "hcaptcha.com", "cloudflare.com"))
        assertFalse(b.bloquea("www.google.com", "/recaptcha/api.js"))
        assertFalse(b.bloquea("www.gstatic.com", "/recaptcha/releases/x.js"))
        assertTrue(b.bloquea("www.google.com", "/pagead/conversion.js"))
        assertFalse(b.bloquea("newassets.hcaptcha.com", "/captcha/v1/x.js"))
        assertFalse(b.bloquea("challenges.cloudflare.com", "/turnstile/v0/api.js"))
        assertTrue(b.bloquea("ADS.google.com.", "/"))
        assertFalse(b.bloquea("", "/"))
    }

    private fun sitio(url: String, subUrls: String) = Sitio(url, subUrls, regex, "{host}:1-65535@{user}:{password}", "", "")

    @Test fun `separa los datos para copiarlos uno por uno`() {
        val c = Formateador(regex, "{host}:1-65535@{user}:{password}")
            .formatear("Host: ca3.x.com\nUsername: ana-x.com\nPassword: abC12345")!!
        assertEquals(Conexion("ca3.x.com:1-65535@ana-x.com:abC12345", "ca3.x.com:1-65535", "ana-x.com", "abC12345"), c)
    }

    @Test fun `agrupa los servidores por pais y elige por dias y luego por velocidad`() {
        val c = Config(sitio("https://www.uno.com/", "MX|/a|a:22; EE. UU.|us;mx|/b|b:22;MX|/c|c:22;"), " A.net, b.net ,")
        assertEquals("uno.com", c.sitio.dominio)
        assertEquals(listOf("MX", "EE. UU."), c.paises.map { it.nombre })
        assertEquals(listOf("https://www.uno.com/a", "https://www.uno.com/b", "https://www.uno.com/c"), c.paises[0].opciones.map { it.url })
        assertEquals(listOf("a.net", "b.net"), c.bloqueadosExtra)
        // El mismo tipo que usa la app: no admite buscar claves null
        val tiempos = java.util.concurrent.ConcurrentHashMap(mapOf("a:22" to 90L, "c:22" to 30L))
        assertEquals("https://www.uno.com/c", mejorOpcion(c.paises.flatMap { it.opciones }, emptyMap(), tiempos).url)
        assertEquals("https://www.uno.com/us", mejorOpcion(c.paises[1].opciones, emptyMap(), tiempos).url)
        val mx = c.paises[0].opciones
        assertEquals("https://www.uno.com/a", mejorOpcion(mx, mapOf("a" to 7, "c" to 2), tiempos).url)
        assertEquals("https://www.uno.com/c", mejorOpcion(mx, mapOf("a" to 7, "c" to 7), tiempos).url)
        // b dura más pero no responde
        assertEquals("https://www.uno.com/a", mejorOpcion(mx, mapOf("a" to 4, "b" to 7, "c" to 2), tiempos).url)
    }

    @Test fun `descarta los toques repetidos`() {
        var ahora = 10_000L
        val freno = Freno(700) { ahora }
        val pasan = listOf(0L, 80, 300, 400, 50).map { ahora += it; freno.pasa() }
        assertEquals(listOf(true, false, false, true, false), pasan)
    }

    @Test fun `reconoce el pais aunque cambien tildes y mayusculas`() {
        assertEquals(listOf("mexico", "canada", "estados unidos"), listOf("México", " CANADÁ ", "Estados Unidos").map(::sinTildes))
    }

    @Test fun `lee los dias de cada servidor`() {
        val html = "<p>mx2.x.com</p><script>mx9.x.com Active 9 Days</script>Port <b>Active 4 Days</b> <i>MX1.x.com</i> mx1.x.com Active 6 Days"
        val r = """(?i)(?<server>[\w-]+\.x\.com)|Active\s+(?<days>\d+)\s+Days"""
        assertEquals(mapOf("mx2.x.com" to 4, "mx1.x.com" to 6), leerDias(html, r))
        assertEquals(emptyMap<String, Int>(), leerDias("", r))
    }

    @Test fun `calcula el vencimiento con la hora del sitio`() {
        val texto = "Host: h\nUsername: u\nPassword: p\nExpiration Date:\n2026-12-31 01:29:56"
        val conFecha = regex + """(?=(?:.*?\bexpiration date:\s*(?<expires>\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}))?)"""
        val f = Formateador(conFecha, "{host}", java.time.ZoneId.of("GMT+07:00"))
        val vence = java.time.Instant.parse("2026-12-30T18:29:56Z")
        assertEquals(vence, f.formatear(texto)?.vence)
        assertEquals(7, diasHasta(vence, java.time.Instant.parse("2026-12-23T18:30:10Z")))
        assertNull(f.formatear("Host: h\nUsername: u\nPassword: p")!!.vence)
    }

    @Test fun `mide un servidor que responde y descarta el que no`() {
        java.net.ServerSocket(0).use { assertTrue(medirMs("localhost:${it.localPort}")!! < 1500) }
        assertNull(medirMs("localhost:1"))
        assertNull(medirMs("no-existe.invalid:22"))
    }

    @Test fun `la configuracion del env es utilizable`() {
        assertTrue(Config.actual.paises.isNotEmpty())
    }
}
