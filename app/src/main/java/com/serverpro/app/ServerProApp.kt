package com.serverpro.app

import android.app.Application
import android.os.LocaleList
import java.util.Locale

class ServerProApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Cierres.vigilar(this)
        usarEspanol()
    }
}

/** El WebView toma de aquí su idioma, y el captcha lo toma del WebView. */
fun usarEspanol() {
    LocaleList.setDefault(LocaleList(Locale.forLanguageTag("es-CO"), Locale.forLanguageTag("es")))
}
