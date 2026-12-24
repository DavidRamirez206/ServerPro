package com.serverpro.app

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.serverpro.app.vpn.Registro
import java.io.File

/** Si la app se cierra por un error, guarda el motivo en el teléfono y lo muestra en Registros al volver a abrirla. */
object Cierres {
    private fun archivo(contexto: Context) = File(contexto.noBackupFilesDir, "cierre.txt")

    fun vigilar(contexto: Context) {
        val sistema = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            runCatching { archivo(contexto).writeText("En ${hilo.name}\n" + error.stackTraceToString().take(6000)) }
            sistema?.uncaughtException(hilo, error)
        }
        runCatching { contar(contexto) }
    }

    private fun contar(contexto: Context) {
        val guardado = archivo(contexto).takeIf { it.exists() }?.let { a -> a.readText().also { a.delete() } }
        val motivo = guardado ?: delSistema(contexto) ?: return
        Registro.anotar("La app se cerró sola. ServerPro ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}")
        Registro.anotar(motivo)
    }

    /** Los cierres que la app no alcanza a ver, como los del código nativo, los recuerda Android. */
    private fun delSistema(contexto: Context): String? {
        if (Build.VERSION.SDK_INT < 30) return null
        val ajustes = contexto.getSharedPreferences("cierres", Context.MODE_PRIVATE)
        val visto = ajustes.getLong("visto", 0)
        val ultimo = contexto.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(null, 0, 5)
            .filter { it.processName == contexto.packageName }.maxByOrNull { it.timestamp } ?: return null
        if (ultimo.timestamp <= visto) return null
        ajustes.edit().putLong("visto", ultimo.timestamp).apply()
        val tipo = when (ultimo.reason) {
            ApplicationExitInfo.REASON_CRASH -> "error"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "error en el código nativo"
            ApplicationExitInfo.REASON_ANR -> "no respondía"
            else -> return null
        }
        return "Android dice: $tipo, señal ${ultimo.status}. ${ultimo.description.orEmpty().take(1500)}"
    }
}
