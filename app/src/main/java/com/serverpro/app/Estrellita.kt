package com.serverpro.app

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Los colores del mono aullador rojo: pelaje cobrizo y dorado. La cara es clara para que se vea más tierna.
internal val Pelo = Color(0xFFC24A20)
internal val PeloOscuro = Color(0xFF8E3014)
internal val Dorado = Color(0xFFF2AC42)
internal val Cara = Color(0xFFFFD9B3)
internal val Hocico = Color(0xFFFFEBD6)
internal val Tinta = Color(0xFF2E150D)
internal val Rubor = Color(0xFFFF9C8A)
private val Lengua = Color(0xFFFF8A98)
internal val Rosa = Color(0xFFFF7FB5)
internal val Oro = Color(0xFFFFD95A)

internal fun trazo(datos: String) = lazy(LazyThreadSafetyMode.NONE) { PathParser().parsePathString(datos).toPath() }

private val cola by trazo("M61,110C83,116 96,99 90,84C86,75 75,77 76,85C77,90 83,89 83,85")
internal val copete by trazo("M42,43Q41,35 47,33Q46,36 48,38Q49,32 55,32Q53,35 54,38Q57,35 60,37Q58,42 54,44Z")
private val bocaCerrada by trazo("M45,73.5Q47.5,77 50,74Q52.5,77 55,73.5")
internal val lazo by trazo("M66,41L55,34.5Q52,41 55,47.5ZM66,41L77,34.5Q80,41 77,47.5Z")
internal val estrellaDelLazo by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset(66f, 41f), 6.4f) }
private val brillo by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset.Zero, 4f) }
private val LADOS = listOf(-1, 1)

private val colaDormida by trazo("M72,50.5C83,53 88,44 82,39.5C78,37 74.5,40.5 77,43.5")
private val letraZ by trazo("M0,0h4.6l-4.6,5h4.6")

/** Estrellita echando una siesta, en la misma postura del icono. */
@Composable
fun EstrellitaDurmiendo(modifier: Modifier = Modifier) {
    val ciclo = rememberInfiniteTransition(label = "siesta")
    val tiempo by ciclo.animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing)), label = "respiración")
    val sombra = MaterialTheme.colorScheme.outlineVariant
    val letras = MaterialTheme.colorScheme.onSurfaceVariant

    // El lienzo mide 76 x 50 unidades del icono, que empieza en (20, 10).
    Canvas(modifier.size(274.dp, 180.dp)) {
        val aire = sin(tiempo * 2 * PI).toFloat() // 1 con los pulmones llenos
        withTransform({
            scale(size.width / 76, size.width / 76, Offset.Zero)
            translate(-20f, -10f)
        }) {
            drawOval(sombra, Offset(25f, 51f), Size(62f, 6f))
            drawPath(colaDormida, PeloOscuro, style = Stroke(3f, cap = StrokeCap.Round))
            drawPath(colaDormida, Pelo, style = Stroke(1.3f, cap = StrokeCap.Round))
            // El lomo sube y baja al respirar.
            scale(1f, 1 + 0.035f * aire, Offset(62f, 54f)) {
                ovalo(Pelo, 60.5f, 45f, 29f, 18.6f)
                ovalo(Dorado, 62.5f, 47.4f, 17.2f, 11.2f)
            }
            ovalo(PeloOscuro, 70f, 52.2f, 10.4f, 5.4f)
            withTransform({
                translate(42f, 42.8f - 0.35f * aire)
                scale(0.45f, 0.45f, Offset.Zero)
                translate(-50f, -63f)
            }) { cabeza(0f, 0f, Ojos.Cerrados) }
            for (x in listOf(35f, 49f)) ovalo(Cara, x, 53f, 6.8f, 4.2f)

            // Tres zetas que suben, crecen y se desvanecen por turnos.
            for (i in 0..2) {
                val avance = (tiempo + i / 3f) % 1f
                withTransform({
                    translate(59f + 13f * avance, 32f - 19f * avance)
                    scale(0.6f + 0.6f * avance, 0.6f + 0.6f * avance, Offset.Zero)
                }) { drawPath(letraZ, letras, sin(avance * PI).toFloat(), Stroke(1.5f, cap = StrokeCap.Round)) }
            }
        }
    }
}

private const val SUELO = 120f

/** Parte del ciclo que pasa en el suelo, entre que cae y vuelve a saltar. */
private const val APOYO = 0.28f

/** Dónde brillan las estrellitas en lo más alto; se turnan con cada salto. */
private val BRILLOS = listOf(Offset(12f, 48f), Offset(90f, 58f), Offset(22f, 24f), Offset(84f, 26f))

private const val SALTO_MS = 950

/** Milisegundos hasta que Estrellita aterriza, si lleva [transcurrido] saltando; como mínimo hace los dos saltos. */
fun faltaParaAterrizar(transcurrido: Long): Long {
    val dos = 2L * SALTO_MS
    return if (transcurrido <= dos) dos - transcurrido.coerceAtLeast(0) else (SALTO_MS - transcurrido % SALTO_MS) % SALTO_MS
}

internal enum class Ojos { Abiertos, Cerrados, Felices }

/**
 * Estrellita, una monita aulladora roja que salta sin parar.
 * El icono de la app (drawable/ic_frente.xml) usa las mismas medidas para la cabeza: si cambia una, hay que cambiar el otro.
 */
@Composable
fun EstrellitaSaltando(modifier: Modifier = Modifier) {
    val ciclo = rememberInfiniteTransition(label = "estrellita")
    // Dos saltos por vuelta, ladeándose a un lado y al otro.
    val tiempo by ciclo.animateFloat(0f, 2f, infiniteRepeatable(tween(2 * SALTO_MS, easing = LinearEasing)), label = "saltos")
    val parpadeo by ciclo.animateFloat(0f, 1f, infiniteRepeatable(tween(3100, easing = LinearEasing)), label = "parpadeo")
    val sombra = MaterialTheme.colorScheme.outlineVariant

    // El dibujo usa un lienzo de 100 x 130 unidades.
    Canvas(modifier.size(180.dp, 234.dp)) {
        val segundo = tiempo >= 1f
        val lado = if (segundo) -1 else 1
        val fase = tiempo % 1f
        val altura: Float // 0 en el suelo, 1 en lo más alto
        val impulso: Float // 1 al despegar, 0 arriba, -1 al caer
        val encogida: Float
        if (fase < APOYO) {
            val giro = fase / APOYO * PI
            altura = 0f
            impulso = -cos(giro).toFloat()
            encogida = sin(giro).toFloat()
        } else {
            val aire = (fase - APOYO) / (1 - APOYO)
            altura = 4 * aire * (1 - aire)
            impulso = 1 - 2 * aire
            encogida = 0f
        }
        val alto = 1 + 0.07f * abs(impulso) - 0.2f * encogida
        val ojos = when {
            segundo && altura > 0.6f -> Ojos.Felices
            parpadeo > 0.95f -> Ojos.Cerrados
            else -> Ojos.Abiertos
        }

        scale(size.width / 100, size.width / 100, Offset.Zero) {
            val ancho = 48f - 22f * altura
            drawOval(sombra, Offset(50 - ancho / 2, SUELO - 2), Size(ancho, 7f), alpha = 1 - 0.45f * altura)
            polvo(sombra, fase / APOYO)
            brillos(altura, if (segundo) 2 else 0)
            withTransform({
                translate(0f, -30f * altura)
                scale(1 / alto, alto, Offset(50f, SUELO))
                rotate(lado * 5f * altura, Offset(50f, SUELO))
            }) { monita(altura, impulso, lado, ojos) }
        }
    }
}

/** Dos nubecitas que se abren al caer. */
private fun DrawScope.polvo(color: Color, avance: Float) {
    if (avance >= 1f) return
    for (lado in LADOS) {
        drawCircle(color, 2.2f + 1.8f * avance, Offset(50 + lado * (22f + 14f * avance), SUELO - 1 - 4f * avance), alpha = 1 - avance)
    }
}

private fun DrawScope.brillos(altura: Float, desde: Int) {
    val fuerza = ((altura - 0.45f) / 0.55f).coerceIn(0f, 1f)
    if (fuerza == 0f) return
    for (i in desde..desde + 1) {
        withTransform({
            translate(BRILLOS[i].x, BRILLOS[i].y - 6f * fuerza)
            rotate(40f * fuerza, Offset.Zero)
            scale(fuerza, fuerza, Offset.Zero)
        }) { drawPath(brillo, Oro, alpha = fuerza) }
    }
}

internal fun DrawScope.ovalo(color: Color, x: Float, y: Float, ancho: Float, alto: Float = ancho) =
    drawOval(color, Offset(x - ancho / 2, y - alto / 2), Size(ancho, alto))

private fun DrawScope.monita(altura: Float, impulso: Float, lado: Int, ojos: Ojos) {
    // La cola y los pies van un poco detrás del cuerpo.
    rotate(11f * impulso, Offset(61f, 110f)) {
        drawPath(cola, PeloOscuro, style = Stroke(5.5f, cap = StrokeCap.Round))
        drawPath(cola, Pelo, style = Stroke(2.6f, cap = StrokeCap.Round))
    }
    for (l in LADOS) ovalo(PeloOscuro, 50 + l * (10.5f + 1.5f * altura), 116f + 2.5f * altura, 17f, 9f)
    ovalo(Pelo, 50f, 101f, 35f)
    ovalo(Dorado, 50f, 104f, 23f, 25f)

    // Los brazos suben con el salto y arriba saludan.
    val saludo = sin(altura * PI * 3).toFloat() * 2.5f * altura
    for (l in LADOS) {
        val mano = Offset(50 + l * (21f + 9f * altura) + saludo, 105f - 31f * altura)
        drawLine(Pelo, Offset(50 + l * 14f, 92f), mano, 7.5f, StrokeCap.Round)
        ovalo(Cara, mano.x, mano.y, 8.8f)
    }
    withTransform({
        translate(0f, 1.6f * impulso)
        rotate(lado * 6f * altura, Offset(50f, 86f))
    }) { cabeza(altura, impulso, ojos) }
}

internal fun DrawScope.cabeza(altura: Float, impulso: Float, ojos: Ojos) {
    for (l in LADOS) {
        ovalo(PeloOscuro, 50 + l * 24.5f, 63f + 1.5f * impulso, 18f)
        ovalo(Cara, 50 + l * 24.5f, 63f + 1.5f * impulso, 10f)
    }
    ovalo(Pelo, 50f, 63f, 51f, 49f)
    drawPath(copete, Dorado)
    for (l in LADOS) ovalo(Cara, 50 + l * 8f, 62f, 22f, 23f)
    ovalo(Cara, 50f, 72f, 36f, 22f)
    ovalo(Hocico, 50f, 73.5f, 25f, 16.5f)

    val linea = Stroke(1.7f, cap = StrokeCap.Round)
    for (l in LADOS) {
        val x = 50 + l * 9f
        when (ojos) {
            Ojos.Abiertos -> {
                ovalo(Tinta, x, 63f, 7f, 8.4f)
                ovalo(Color.White, x + 1.2f, 60.9f, 2.7f)
                ovalo(Color.White, x - 1.2f, 65f, 1.4f)
                drawLine(Tinta, Offset(x + l * 3f, 61.6f), Offset(x + l * 5.2f, 60.9f), 1.1f, StrokeCap.Round)
            }
            Ojos.Cerrados -> {
                drawArc(Tinta, 20f, 140f, false, Offset(x - 3.8f, 59f), Size(7.6f, 6.4f), style = linea)
                drawLine(Tinta, Offset(x + l * 3.57f, 63.3f), Offset(x + l * 5.4f, 64f), 1.1f, StrokeCap.Round)
            }
            Ojos.Felices -> drawArc(Tinta, 200f, 140f, false, Offset(x - 3.8f, 60.5f), Size(7.6f, 7f), style = linea)
        }
        ovalo(Rubor, 50 + l * 15f, 71f, 6.4f, 4.2f)
    }
    ovalo(Tinta, 50f, 69.4f, 3.6f, 2.5f)

    // En el aire se ríe.
    if (altura > 0.2f) {
        val fondo = 76f + 5 * altura
        val boca = Path().apply {
            moveTo(44.5f, 73.5f)
            lineTo(55.5f, 73.5f)
            quadraticTo(55.5f, fondo, 50f, fondo)
            quadraticTo(44.5f, fondo, 44.5f, 73.5f)
            close()
        }
        drawPath(boca, Tinta)
        ovalo(Lengua, 50f, 75.2f + 3 * altura, 5f, 2.6f * altura)
    } else {
        drawPath(bocaCerrada, Tinta, style = linea)
    }

    // Su moño, con una estrella en el centro.
    rotate(9f * impulso, Offset(66f, 41f)) {
        drawPath(lazo, Rosa)
        drawPath(estrellaDelLazo, Oro)
    }
}
