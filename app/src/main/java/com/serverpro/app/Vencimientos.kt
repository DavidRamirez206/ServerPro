package com.serverpro.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.serverpro.app.vpn.Almacen
import com.serverpro.app.vpn.Servidor
import java.time.Duration
import java.time.Instant
import kotlin.concurrent.thread

/** Con cuánta anticipación se avisa que una cuenta se acaba. */
private val ANTICIPACION: Duration = Duration.ofHours(12)

fun Servidor.vencido(ahora: Instant = Instant.now()) = vence != null && !vence.isAfter(ahora)

/** Le quedan menos de 12 horas, pero todavía sirve. */
fun Servidor.porVencer(ahora: Instant = Instant.now()) = vence != null && !vencido(ahora) && vence.isBefore(ahora + ANTICIPACION)

/** "3 días", "11 horas" o "25 minutos". Las horas y los minutos se redondean hacia arriba. */
fun cuantoFalta(vence: Instant, ahora: Instant = Instant.now()): String {
    val minutos = ((Duration.between(ahora, vence).seconds + 59) / 60).coerceAtLeast(1)
    return when {
        minutos >= 24 * 60 -> enDias(diasHasta(vence, ahora))
        minutos >= 60 -> ((minutos + 59) / 60).let { if (it == 1L) "1 hora" else "$it horas" }
        else -> if (minutos == 1L) "1 minuto" else "$minutos minutos"
    }
}

/** Identifica la cuenta: la misma puede estar guardada con varios tipos de conexión y se avisa una sola vez. */
internal val Servidor.cuenta get() = "$usuario@$host $vence"

/** Cuándo toca el próximo aviso; null si no queda ninguno. */
internal fun proximoAviso(servidores: List<Servidor>, avisadas: Set<String>, ahora: Instant): Instant? =
    servidores.filter { it.vence != null && !it.vencido(ahora) && it.cuenta !in avisadas }.minOfOrNull { it.vence!! - ANTICIPACION }

/** Avisa con una notificación cuando a una cuenta le quedan menos de 12 horas. */
object Vencimientos {
    private const val CANAL = "vencimientos"

    /** Avisa de las cuentas que ya estén por vencer y programa el siguiente aviso. Hay que llamarla cuando cambian los servidores. */
    @Synchronized
    fun revisar(contexto: Context, ahora: Instant = Instant.now()) {
        val servidores = Almacen.de(contexto).servidores
        val ajustes = contexto.getSharedPreferences("vencimientos", Context.MODE_PRIVATE)
        // Solo se recuerdan las cuentas que siguen guardadas.
        val avisadas = ajustes.getStringSet("avisadas", null).orEmpty().intersect(servidores.map { it.cuenta }.toSet()).toMutableSet()
        val avisos = contexto.getSystemService(NotificationManager::class.java)
        if (avisos.areNotificationsEnabled()) {
            servidores.filter { it.porVencer(ahora) && it.cuenta !in avisadas }.distinctBy { it.cuenta }.forEach {
                avisar(contexto, avisos, it, ahora)
                avisadas += it.cuenta
            }
        }
        ajustes.edit().putStringSet("avisadas", avisadas).apply()
        programar(contexto, proximoAviso(servidores, avisadas, ahora)?.takeIf { it.isAfter(ahora) })
    }

    private fun programar(contexto: Context, cuando: Instant?) {
        val alarmas = contexto.getSystemService(AlarmManager::class.java)
        val alarma = PendingIntent.getBroadcast(
            contexto, 0, Intent(contexto, AvisoDeVencimiento::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // No es exacta para no pedir otro permiso: Android puede retrasarla unos minutos.
        if (cuando == null) alarmas.cancel(alarma) else alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), alarma)
    }

    private fun avisar(contexto: Context, avisos: NotificationManager, s: Servidor, ahora: Instant) {
        avisos.createNotificationChannel(NotificationChannel(CANAL, "Cuentas por vencer", NotificationManager.IMPORTANCE_DEFAULT))
        val abrir = PendingIntent.getActivity(
            contexto, 2, Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val texto = "Crea otra gratis para no quedarte sin conexión."
        avisos.notify(
            s.cuenta, 2,
            Notification.Builder(contexto, CANAL).setSmallIcon(R.drawable.ic_monocromo)
                .setContentTitle("Tu cuenta vence en ${cuantoFalta(s.vence!!, ahora)}").setContentText(texto).setSubText(s.titulo)
                .setContentIntent(abrir).setAutoCancel(true)
                // Si nadie la toca, desaparece cuando la cuenta ya venció.
                .setTimeoutAfter(Duration.between(ahora, s.vence).toMillis()).build(),
        )
    }
}

/** Llega a la hora del aviso, y también al encender el teléfono o actualizar la app, que borran las alarmas. */
class AvisoDeVencimiento : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        val pendiente = goAsync()
        thread {
            try { Vencimientos.revisar(contexto.applicationContext) } finally { pendiente.finish() }
        }
    }
}
