package com.serverpro.app

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Milisegundos que tarda en abrirse una conexión a "host:puerto", o null si no responde.
 * Se usa en vez del ping clásico porque muchos servidores no lo contestan.
 */
fun medirMs(servidor: String): Long? = runCatching {
    // El DNS se resuelve antes para que no cuente en la medida.
    val destino = InetSocketAddress(
        InetAddress.getByName(servidor.substringBeforeLast(":")),
        servidor.substringAfterLast(":").toInt(),
    )
    // Dos intentos: el primero suele ser más lento mientras despierta la red móvil.
    (1..2).minOf {
        val inicio = System.nanoTime()
        Socket().use { it.connect(destino, 1000) }
        (System.nanoTime() - inicio) / 1_000_000
    }
}.getOrNull()
