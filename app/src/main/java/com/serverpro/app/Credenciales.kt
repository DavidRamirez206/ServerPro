package com.serverpro.app

import java.security.SecureRandom

data class Credenciales(val usuario: String, val contrasena: String)

private val rnd = SecureRandom()
private const val MINUSCULAS = "abcdefghijklmnopqrstuvwxyz"
private const val NUMEROS = "0123456789"
private const val TODO = MINUSCULAS + "ABCDEFGHIJKLMNOPQRSTUVWXYZ" + NUMEROS

private fun String.azar() = this[rnd.nextInt(length)]

fun generarCredenciales() = Credenciales(generarUsuario(), generarContrasena())

/** 8 caracteres. Empieza por letra porque muchos servidores Linux lo exigen; tiene al menos un número. */
fun generarUsuario(): String {
    val resto = MutableList(6) { (MINUSCULAS + NUMEROS).azar() }
    resto.add(NUMEROS.azar())
    resto.shuffle(rnd)
    return MINUSCULAS.azar() + resto.joinToString("")
}

/** 8 caracteres, con al menos una letra y un número. */
fun generarContrasena(): String {
    val c = MutableList(6) { TODO.azar() }
    c.add(MINUSCULAS.azar())
    c.add(NUMEROS.azar())
    c.shuffle(rnd)
    return c.joinToString("")
}
