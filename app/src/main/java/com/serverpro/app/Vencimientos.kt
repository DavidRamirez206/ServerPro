package com.serverpro.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.serverpro.app.vpn.Almacen
import com.serverpro.app.vpn.Registro
import com.serverpro.app.vpn.Servidor
import java.time.Duration
import java.time.Instant
import kotlin.concurrent.thread

/** Con cuánta anticipación se avisa que una cuenta se acaba. */
private val ANTICIPACION: Duration = Duration.ofHours(12)

fun Servidor.vencido(ahora: Instant = Instant.now()) = vence != null && !vence.isAfter(ahora)

/** Le quedan menos de 12 horas, pero todavía sirve. */
fun Servidor.porVencer(ahora: Instant = Instant.now()) = vence != null && !vencido(ahora) && vence.isBefore(ahora + ANTICIPACION)

/** "3 días", "12 h 2 min" o "25 min". El último día va con minutos: redondear a horas engaña. */
fun cuantoFalta(vence: Instant, ahora: Instant = Instant.now()): String {
    val minutos = ((Duration.between(ahora, vence).seconds + 59) / 60).coerceAtLeast(1)
    return when {
        minutos >= 24 * 60 -> enDias(diasHasta(vence, ahora))
        minutos >= 60 -> "${minutos / 60} h" + if (minutos % 60 > 0) " ${minutos % 60} min" else ""
        else -> "$minutos min"
    }
}

/** Identifica la cuenta: la misma puede estar guardada con varios tipos de conexión y se avisa una sola vez. */
internal val Servidor.cuenta get() = "$usuario@$host $vence"

/** Cuándo toca el próximo aviso; null si no queda ninguno. */
internal fun proximoAviso(servidores: List<Servidor>, avisadas: Set<String>, ahora: Instant): Instant? =
    servidores.filter { it.vence != null && !it.vencido(ahora) && it.cuenta !in avisadas }.minOfOrNull { it.vence!! - ANTICIPACION }

/** Avisa con una notificación cuando a una cuenta le quedan menos de 12 horas. */
object Vencimientos {
    /** Todas las notificaciones de la app van juntas, en una sola que se despliega. */
    const val GRUPO = "serverpro"
    private const val CANAL = "vencimientos"
    private const val AVISO = 2
    private const val RESUMEN = 3
    private var alarmaExacta: AlarmManager.OnAlarmListener? = null

    /** Avisa de las cuentas que ya estén por vencer y programa el siguiente aviso. Hay que llamarla cuando cambian los servidores. */
    @Synchronized
    fun revisar(contexto: Context) {
        // Un aviso que no se pueda poner no debe cerrar la app ni cortar la VPN.
        try {
            revisar(contexto, Instant.now())
        } catch (x: RuntimeException) {
            Registro.anotar("No se pudo programar el aviso de vencimiento: ${x.message ?: x.javaClass.simpleName}")
        }
    }

    private fun revisar(contexto: Context, ahora: Instant) {
        val servidores = Almacen.de(contexto).servidores
        val ajustes = contexto.getSharedPreferences("vencimientos", Context.MODE_PRIVATE)
        // Solo se recuerdan las cuentas que siguen guardadas.
        val antes = ajustes.getStringSet("avisadas", null).orEmpty()
        val avisadas = antes.intersect(servidores.map { it.cuenta }.toSet()).toMutableSet()
        val avisos = contexto.getSystemService(NotificationManager::class.java)
        if (avisos.areNotificationsEnabled()) {
            servidores.filter { it.porVencer(ahora) && it.cuenta !in avisadas }.distinctBy { it.cuenta }.forEach {
                avisar(contexto, avisos, it, ahora)
                avisadas += it.cuenta
            }
        }
        // Las de cuentas que ya no están guardadas sobran. Las nuevas se suman aparte: Android tarda un instante en listarlas.
        val (siguen, sobran) = avisos.activeNotifications.filter { it.id == AVISO }.map { it.tag }.partition { t -> servidores.any { it.cuenta == t } }
        sobran.forEach { avisos.cancel(it, AVISO) }
        agrupar(contexto, avisos, servidores.filter { it.cuenta in siguen || it.cuenta in avisadas - antes }.distinctBy { it.cuenta }, ahora)
        if (avisadas != antes) ajustes.edit().putStringSet("avisadas", avisadas).apply()
        programar(contexto.applicationContext, proximoAviso(servidores, avisadas, ahora)?.takeIf { it.isAfter(ahora) })
    }

    private fun programar(contexto: Context, cuando: Instant?) {
        val alarmas = contexto.getSystemService(AlarmManager::class.java)
        val alarma = PendingIntent.getBroadcast(
            contexto, 0, Intent(contexto, AvisoDeVencimiento::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val exacta = alarmaExacta ?: AlarmManager.OnAlarmListener { thread { revisar(contexto) } }.also { alarmaExacta = it }
        alarmas.cancel(exacta)
        if (cuando == null) return alarmas.cancel(alarma)
        // Dos alarmas, que no gastan nada hasta que suenan. La primera es puntual, pero solo vive mientras la app o la VPN están
        // en marcha; la otra funciona siempre, aunque Android puede retrasarla hasta una hora.
        if (Build.VERSION.SDK_INT in 31..33) {
            // Android 12 y 13 cierran la app si pide una alarma exacta sin permiso: aquí puede tardar hasta 10 minutos.
            alarmas.setWindow(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), 10 * 60_000L, "vencimiento", exacta, null)
        } else {
            alarmas.setExact(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), "vencimiento", exacta, null)
        }
        alarmas.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cuando.toEpochMilli(), alarma)
    }

    private fun avisar(contexto: Context, avisos: NotificationManager, s: Servidor, ahora: Instant) {
        avisos.createNotificationChannel(NotificationChannel(CANAL, "Cuentas por vencer", NotificationManager.IMPORTANCE_DEFAULT))
        avisos.notify(
            s.cuenta, AVISO,
            notificacion(contexto).setContentTitle("Tu cuenta vence en ${cuantoFalta(s.vence!!, ahora)}")
                .setContentText("Crea otra gratis para no quedarte sin conexión.").setSubText(s.titulo).setAutoCancel(true)
                // Si nadie la toca, desaparece cuando la cuenta ya venció.
                .setTimeoutAfter(Duration.between(ahora, s.vence).toMillis()).build(),
        )
    }

    /** Pone la notificación que reúne a las demás, o la quita si ya no hay avisos que reunir. */
    private fun agrupar(contexto: Context, avisos: NotificationManager, cuentas: List<Servidor>, ahora: Instant) {
        val ultima = cuentas.mapNotNull { it.vence }.filter { it.isAfter(ahora) }.maxOrNull() ?: return avisos.cancel(RESUMEN)
        val texto = if (cuentas.size == 1) "Una cuenta está por vencer" else "${cuentas.size} cuentas están por vencer"
        avisos.notify(
            RESUMEN,
            notificacion(contexto).setContentTitle("ServerPro").setContentText(texto).setStyle(Notification.InboxStyle().setSummaryText(texto))
                .setGroupSummary(true).setOnlyAlertOnce(true).setTimeoutAfter(Duration.between(ahora, ultima).toMillis()).build(),
        )
    }

    /** Al quitar la de conexión: si no queda ningún aviso, la que los reúne no debe quedarse sola. */
    fun quitarGrupoVacio(contexto: Context) {
        val avisos = contexto.getSystemService(NotificationManager::class.java)
        if (avisos.activeNotifications.none { it.id == AVISO }) avisos.cancel(RESUMEN)
    }

    private fun notificacion(contexto: Context): Notification.Builder {
        val abrir = PendingIntent.getActivity(
            contexto, 2, Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE,
        )
        // Suenan los avisos, no la que los reúne.
        return Notification.Builder(contexto, CANAL).setSmallIcon(R.drawable.ic_monocromo).setContentIntent(abrir)
            .setGroup(GRUPO).setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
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
