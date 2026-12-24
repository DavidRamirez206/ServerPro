package com.serverpro.app.vpn

import org.junit.Assert.assertFalse
import com.serverpro.app.vencido
import com.serverpro.app.proximoAviso
import com.serverpro.app.porVencer
import com.serverpro.app.cuenta
import com.serverpro.app.cuantoFalta
import com.serverpro.app.topeDeEscala
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServidorTest {
    @Test fun `un string con rango de puertos es UDP Custom`() {
        assertEquals(Protocolo.AUTO, Servidor().conCadena("a.com:1-65535@ana:x")!!.protocolo)
        val s = Servidor(protocolo = Protocolo.SSH).conCadena(" ca3.ejemplo.com:1-65535@ana-ejemplo.com:cla:ve@1\n")!!
        assertEquals(Protocolo.UDP, s.protocolo)
        assertEquals(listOf("ca3.ejemplo.com", "1-65535", "ana-ejemplo.com", "cla:ve@1"), listOf(s.host, s.puertosUdp, s.usuario, s.contrasena))
        assertNull(s.problema())
    }

    @Test fun `un string con un puerto es SSH y un host suelto no es un string`() {
        assertEquals(2222, Servidor().conCadena("1.2.3.4:2222@ana:x")!!.puerto)
        assertNull(Servidor().conCadena("ejemplo.com"))
    }

    @Test fun `cuenta por que se corto un puerto`() {
        assertEquals("El puerto 53912 no respondió", describirCorte(53912, 0, 0))
        assertEquals("El puerto 5269 se cortó tras 0,4 s y 23 paquetes", describirCorte(5269, 420, 23))
    }

    @Test fun `lee los puertos`() {
        assertEquals(1..65535, rangoDePuertos("1-65535"))
        assertEquals(53..53, rangoDePuertos("53"))
        for (malo in listOf("", "0", "9-2", "1-70000", "1-2-3", "-")) assertNull(malo, rangoDePuertos(malo))
    }

    @Test fun `avisa lo que falta`() {
        assertNotNull(Servidor().problema())
        assertNotNull(Servidor(protocolo = Protocolo.WIREGUARD, wireguard = "x").problema())
    }

    @Test fun `el trafico guarda un minuto y no resta al reconectar`() {
        var t = Trafico()
        repeat(70) { t = t.sumar(1000, 10, 1f) }
        assertEquals(60, t.muestras.size)
        assertEquals(70_000, t.sumar(-500, -5, 1f).bajada)
        assertEquals(2_000_000f, topeDeEscala(1_200_000f))
    }

    @Test fun `la velocidad declarada sube solo si se alcanza`() {
        assertEquals(Tasa(100, 30), Tasa.para(true, 0, 0, 0))
        assertEquals(Tasa(20, 8), Tasa.para(false, 400, 5_000, 1_000))
        assertEquals(200, Tasa.aprender(100, 80f))
        assertEquals(100, Tasa.aprender(100, 40f))
        assertEquals(500, Tasa.aprender(400, 390f))
    }

    @Test fun `la animacion termina cuando Estrellita aterriza`() {
        assertEquals(1900, com.serverpro.app.faltaParaAterrizar(0))
        assertEquals(1200, com.serverpro.app.faltaParaAterrizar(700))
        for (t in listOf(1900L, 2000L, 2849L, 5000L)) assertEquals(0, (t + com.serverpro.app.faltaParaAterrizar(t)) % 950)
    }

    @Test fun `avisa cuando faltan menos de 12 horas, una vez por cuenta`() {
        val ahora = java.time.Instant.parse("2026-12-23T12:00:00Z")
        fun con(horas: Double, usuario: String = "ana") = Servidor(host = "a.com", usuario = usuario, vence = ahora.plusSeconds((horas * 3600).toLong()))
        assertFalse(con(12.0).porVencer(ahora))
        assertTrue(con(11.99).porVencer(ahora))
        assertTrue(con(0.01).porVencer(ahora))
        assertFalse(con(0.0).porVencer(ahora))
        assertTrue(con(0.0).vencido(ahora))
        assertFalse(Servidor().vencido(ahora) || Servidor().porVencer(ahora))
        assertEquals(listOf("7 días", "1 día", "12 h 3 min", "12 h", "11 h 30 min", "1 h", "30 min", "1 min"), listOf(167.99, 24.0, 12.05, 12.0, 11.5, 1.0, 0.5, 0.001).map { cuantoFalta(con(it).vence!!, ahora) })

        val lista = listOf(con(50.0, "luis"), con(20.0), con(20.0).copy(protocolo = Protocolo.SSH), con(-1.0, "eva"), Servidor())
        assertEquals(ahora.plusSeconds(8 * 3600), proximoAviso(lista, emptySet(), ahora))
        assertEquals(ahora.plusSeconds(38 * 3600), proximoAviso(lista, setOf(con(20.0).cuenta), ahora))
        assertEquals(null, proximoAviso(listOf(con(-1.0), Servidor()), emptySet(), ahora))
    }
}
