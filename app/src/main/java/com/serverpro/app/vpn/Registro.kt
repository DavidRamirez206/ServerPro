package com.serverpro.app.vpn

import android.util.Log
import com.serverpro.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** Lo que va pasando al conectar, para verlo en la app. Nunca lleva contraseñas ni los sitios que se visitan. */
object Registro {
    private val hora = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val mutable = MutableStateFlow<List<String>>(emptyList())
    val lineas: StateFlow<List<String>> = mutable

    fun anotar(texto: String) {
        // Con el teléfono conectado: adb logcat -s ServerProVpn
        if (BuildConfig.DEBUG) Log.d("ServerProVpn", texto)
        mutable.update { (it + "${LocalTime.now().format(hora)}  $texto").takeLast(200) }
    }

    fun limpiar() { mutable.value = emptyList() }
}

/** Velocidad en bytes por segundo. */
data class Muestra(val bajada: Float, val subida: Float)

/** Último minuto de velocidad y total de bytes desde que se conectó. */
data class Trafico(
    val muestras: List<Muestra> = emptyList(), val bajada: Long = 0, val subida: Long = 0,
    /** La bajada más alta de toda la conexión, en bytes por segundo. */
    val pico: Float = 0f,
) {
    val actual get() = muestras.lastOrNull() ?: Muestra(0f, 0f)

    /** Los contadores vuelven a cero al reconectar: una diferencia negativa no es tráfico. */
    fun sumar(bajada: Long, subida: Long, segundos: Float) = Trafico(
        (muestras + Muestra(bajada.coerceAtLeast(0) / segundos, subida.coerceAtLeast(0) / segundos)).takeLast(SEGUNDOS),
        this.bajada + bajada.coerceAtLeast(0), this.subida + subida.coerceAtLeast(0),
        maxOf(pico, bajada.coerceAtLeast(0) / segundos),
    )

    companion object { const val SEGUNDOS = 60 }
}
