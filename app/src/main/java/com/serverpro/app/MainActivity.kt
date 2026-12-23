package com.serverpro.app

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import android.os.LocaleList
import android.os.Looper
import android.webkit.WebView
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect

class MainActivity : ComponentActivity() {
    private val modelo: Modelo by viewModels()

    // Los textos del sistema dentro de la app y del WebView también salen en español.
    override fun attachBaseContext(base: Context) {
        usarEspanol()
        val c = Configuration(base.resources.configuration).apply { setLocales(LocaleList.getDefault()) }
        super.attachBaseContext(base.createConfigurationContext(c))
    }

    override fun onStart() {
        super.onStart()
        modelo.actualizar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val oscuro = esOscuro(modelo.tema)
            // Los iconos de la barra de estado también cambian con el tema elegido.
            LaunchedEffect(oscuro) {
                val estilo = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { oscuro }
                enableEdgeToEdge(estilo, estilo)
            }
            Tema(modelo.tema) { Aplicacion(modelo) }
        }
        // Arranca el motor web cuando la pantalla ya está dibujada, para que la página abra antes.
        Looper.myQueue().addIdleHandler {
            WebView(applicationContext).destroy()
            false
        }
    }
}
