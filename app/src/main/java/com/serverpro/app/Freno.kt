package com.serverpro.app

/** Deja pasar una acción y descarta las que lleguen antes de [esperaMs], como el segundo toque de un doble toque. */
class Freno(private val esperaMs: Long, private val reloj: () -> Long) {
    private var ultima: Long? = null

    fun pasa(): Boolean {
        val ahora = reloj()
        if (ultima?.let { ahora - it < esperaMs } == true) return false
        ultima = ahora
        return true
    }
}
