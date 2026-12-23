package com.serverpro.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

/** WebView con la página del servicio: filtra anuncios y rellena el formulario. El captcha no se toca. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
class PaginaWeb(
    contexto: Context,
    private val sitio: Sitio,
    private val bloqueador: Bloqueador,
    private var credenciales: Credenciales,
    private val alCargar: (progreso: Int) -> Unit,
    private val alFallar: () -> Unit,
    private val alEnviar: () -> Unit,
    private val alNoCrear: () -> Unit,
    private val alPedirVerificacion: () -> Unit,
) : WebView(contexto) {

    private val script = contexto.assets.open("pagina.js").bufferedReader().use { it.readText() }
        .substringAfter("(function (cfg)").let { "(function (cfg)$it" }.trim()
    private val bloqueadorJs = contexto.assets.open("bloqueador.js").bufferedReader().use { it.readText() }
    private val traducciones = JSONObject(contexto.assets.open("traducciones.json").bufferedReader().use { it.readText() })

    /** Solo se baja hasta el formulario la primera vez: después taparía el resultado. */
    private var yaSeDesplazo = false
    private var visible = false

    /** El formulario se envió y falta ver qué responde el sitio. Se escribe desde el hilo de red. */
    @Volatile private var enviado = false
    private var rechazadas: Credenciales? = null

    /** La página a la vista tiene el formulario: un envío desde otra, como un reto de Cloudflare, no crea cuentas. */
    @Volatile private var hayFormulario = false
    private var inicio = 0L

    init {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.setSupportMultipleWindows(true) // junto con onCreateWindow = false: sin ventanas emergentes
        webViewClient = Cliente()
        webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(v: WebView, dialogo: Boolean, gesto: Boolean, msg: Message) = false
            override fun onProgressChanged(v: WebView, progreso: Int) {
                if (!visible) alCargar(progreso)
            }
        }
    }

    fun abrir(url: String) = loadUrl(url, mapOf("Accept-Language" to "es-CO,es;q=0.9"))

    private var ultimoToque = 0L

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        ultimoToque = SystemClock.elapsedRealtime()
        if (e.actionMasked == MotionEvent.ACTION_DOWN) evaluateJavascript("window.__serverPro && __serverPro.parar()", null)
        return super.onTouchEvent(e)
    }

    /** Lee el texto que la persona tiene en pantalla. */
    fun leerTexto(alLeer: (String) -> Unit) {
        if (SystemClock.elapsedRealtime() - ultimoToque < 1200) return // no estorbar mientras se desplaza
        val formulario = JSONObject.quote("${sitio.selectorUsuario}, ${sitio.selectorContrasena}")
        evaluateJavascript("window.__serverPro ? __serverPro.leer($formulario) : ''") { json ->
            alLeer(JSONArray("[$json]").optString(0))
        }
    }

    /** Rellena el formulario, rechaza las cookies opcionales y traduce los textos (assets/pagina.js). */
    private fun preparar(cargada: Boolean) {
        val datos = JSONObject()
            .put("selUsuario", sitio.selectorUsuario).put("usuario", credenciales.usuario)
            .put("selContrasena", sitio.selectorContrasena).put("contrasena", credenciales.contrasena)
            .put("rechazarCookies", sitio.selectorRechazarCookies)
            .put("desplazar", !yaSeDesplazo)
            .put("textos", traducciones)
        rechazadas?.let { datos.put("usuarioRechazado", it.usuario).put("contrasenaRechazada", it.contrasena) }
        evaluateJavascript("($script)($datos)") {
            if (it != "true") return@evaluateJavascript
            hayFormulario = true
            if (cargada) yaSeDesplazo = true
        }
    }

    /**
     * Si el sitio no crea la cuenta (por ejemplo, porque el usuario ya existe), vuelve a mostrar el formulario.
     * Se pone otro usuario para que el siguiente intento no falle por lo mismo.
     */
    private fun cambiarCredencialesSiSeEnvio() {
        if (!enviado) return
        enviado = false
        rechazadas = credenciales
        credenciales = generarCredenciales()
        if (BuildConfig.DEBUG) Log.d("ServerPro", "[app] formulario enviado; el siguiente intento usará otro usuario")
        esperarRespuesta(intentos = 20)
    }

    /** Si la cuenta sí se creó, la app pasa antes al resultado; si sigue el formulario, no se creó. */
    private fun esperarRespuesta(intentos: Int) {
        postDelayed({
            val formulario = JSONObject.quote(sitio.selectorUsuario)
            evaluateJavascript("document.readyState !== 'loading' && !!document.querySelector($formulario)") {
                if (it == "true") alNoCrear() else if (intentos > 1) esperarRespuesta(intentos - 1)
            }
        }, if (intentos == 20) 2500 else 1000)
    }

    private fun registrarTiempo(etapa: String) {
        if (BuildConfig.DEBUG) Log.d("ServerProTiempo", "${sitio.dominio} $etapa: ${SystemClock.elapsedRealtime() - inicio} ms")
    }

    private inner class Cliente : WebViewClient() {

        override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? {
            if (hayFormulario && r.isForMainFrame && r.method.equals("POST", ignoreCase = true)) {
                enviado = true
                post(alEnviar)
            }
            if (!bloqueador.bloquea(r.url, r.isForMainFrame)) return null
            if (BuildConfig.DEBUG) Log.d("AdBlock", "Bloqueado: ${r.url.host}${r.url.path}")
            return WebResourceResponse(
                "text/plain", "utf-8", 204, "No Content",
                mapOf("Cache-Control" to "no-store"), "".byteInputStream(),
            )
        }

        // true = no navegar. Evita que un anuncio saque a la persona del sitio o abra otra app.
        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
            if (!r.isForMainFrame) return r.url.scheme !in setOf("http", "https", "about", "data", "blob")
            return r.url.scheme !in setOf("http", "https") || !bloqueador.esDelSitio(r.url.host.orEmpty())
        }

        // Primero en cuanto se ve algo, para no esperar a que carguen los anuncios; luego, al terminar.
        override fun onPageCommitVisible(v: WebView, url: String) {
            visible = true
            hayFormulario = false
            alCargar(100) // ya se puede usar aunque falten anuncios por cargar
            v.evaluateJavascript(bloqueadorJs, null)
            cambiarCredencialesSiSeEnvio()
            preparar(cargada = false)
            registrarTiempo("visible")
        }

        override fun onPageFinished(v: WebView, url: String) {
            v.evaluateJavascript(bloqueadorJs, null)
            preparar(cargada = true)
            registrarTiempo("completa")
        }

        override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) {
            visible = false
            inicio = SystemClock.elapsedRealtime()
        }

        override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) {
            if (r.isForMainFrame) alFallar()
        }

        // Página caída o ruta que ya no existe. Los retos de Cloudflare también responden con error,
        // pero traen la cabecera cf-mitigated: esos sí deben mostrarse.
        override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, e: WebResourceResponse) {
            val esReto = e.responseHeaders.orEmpty().keys.any { it.equals("cf-mitigated", ignoreCase = true) }
            if (r.isForMainFrame && esReto) alPedirVerificacion()
            if (r.isForMainFrame && !esReto && (e.statusCode >= 500 || e.statusCode in setOf(404, 410))) alFallar()
        }

        override fun onReceivedSslError(v: WebView, h: SslErrorHandler, e: SslError) {
            h.cancel()
            if (bloqueador.esDelSitio(Uri.parse(e.url).host.orEmpty())) alFallar()
        }

        override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean {
            alFallar()
            return true
        }
    }
}

