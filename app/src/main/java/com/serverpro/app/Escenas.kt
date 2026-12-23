package com.serverpro.app

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import java.time.LocalTime

internal fun esDeNoche(hora: Int = LocalTime.now().hour) = hora !in 6..17

/** Estrellita descansando mientras la conexión funciona: de día en la playa y de noche en su cama. No se anima, para no gastar batería. */
@Composable
internal fun Escena(modifier: Modifier = Modifier) {
    var noche by remember { mutableStateOf(esDeNoche()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            noche = esDeNoche()
        }
    }
    // Se guarda como imagen: que la gráfica se mueva no obliga a dibujar la escena otra vez.
    Spacer(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawBehind { escena(noche) })
}

/**
 * El dibujo mide 100 unidades de ancho y se apoya abajo, en y = 100. Hacia arriba se desvanece en el fondo de la app,
 * y lo importante está por debajo de y = 45 para que se vea también en pantallas bajas.
 */
internal fun DrawScope.escena(noche: Boolean) = withTransform({
    val unidad = size.width / 100
    translate(0f, size.height - 100 * unidad)
    scale(unidad, unidad, Offset.Zero)
}) { if (noche) cama() else playa() }

// ---- De día ----

private val cielo = Brush.verticalGradient(0f to Color(0x0084D2F4), 0.55f to Color(0xFF84D2F4), 1f to Color(0xFFD5F1FA), startY = -5f, endY = 58f)
private val mar = Brush.verticalGradient(listOf(Color(0xFF1E8FC4), Color(0xFF5CCBDB)), startY = 56f, endY = 73f)
private val arena = Brush.verticalGradient(listOf(Color(0xFFF9E3B0), Color(0xFFEBC67F)), startY = 68f, endY = 100f)
private val resplandor = Brush.radialGradient(listOf(Color(0xB3FFE58A), Color(0x00FFE58A)), Offset(84f, 24f), 17f)
private val Madera = Color(0xFF9A6236)
private val Coral = Color(0xFFFF6F61)
private val Crema = Color(0xFFFFF6E5)

private val orilla by trazo("M0,72Q14,68 30,71T62,70T100,73V101H0Z")
private val espuma by trazo("M0,72Q14,68 30,71T62,70T100,73")
private val tronco by trazo("M9,92C12,76 10,60 16,42L19,43C14.500,60 17,76 16,92Z")
private val hoja by trazo("M0,0C5,-7 14,-7 21,3C14,-1 6,0 0,0Z")
private val copa by trazo("M26,52C27,35 43,29 54,30.500C67,32 77,41 76,56Q71,51.500 66,54.700Q60,50 53,53.500Q46,49.300 39.500,52.700Q32,48.500 26,52Z")
private val franjas by trazo("M54,30.500C44,33 39,42 39.500,52.700Q46,49.300 53,53.500C52,44 52,36 54,30.500ZM54,30.500C62,34 66,43 66,54.700Q71,51.500 76,56C76,44 68,32 54,30.500Z")
private val gafas by trazo(
    "M48,57.500H62Q63.500,57.500 63.200,60Q62,69 55.500,69Q48.500,69 47.300,60Q47,57.500 48,57.500Z" +
        "M66.500,57.500H75.500Q77,57.500 76.700,60Q75.500,68.300 71.300,68.300Q67.200,68.300 66.200,60Q65.800,57.500 66.500,57.500Z",
)
private val sonrisa by trazo("M59.500,75.500Q65.500,81 72.500,76")

private fun DrawScope.playa() {
    drawRect(cielo, Offset(0f, -5f), Size(100f, 64f))
    drawCircle(resplandor, 17f, Offset(84f, 24f))
    drawCircle(Color(0xFFFFD84F), 7f, Offset(84f, 24f))
    for ((x, y, escala) in listOf(Triple(25f, 19f, 0.9f), Triple(92f, 41f, 0.7f))) {
        for ((dx, dy, d) in listOf(Triple(-5f, 0.8f, 5f), Triple(0f, -0.8f, 8f), Triple(5.5f, 0.6f, 5.6f))) {
            ovalo(Color.White.copy(alpha = 0.8f), x + dx * escala, y + dy * escala, d * 1.35f * escala, d * 0.75f * escala)
        }
    }

    drawRect(mar, Offset(0f, 56f), Size(100f, 18f))
    for ((x, y, largo) in listOf(Triple(26f, 59.5f, 6f), Triple(82f, 60f, 8f), Triple(88f, 64f, 5f), Triple(23f, 65f, 7f), Triple(78f, 67f, 5f))) {
        drawLine(Color.White.copy(alpha = 0.55f), Offset(x, y), Offset(x + largo, y), 0.6f, StrokeCap.Round)
    }
    // Un velero a lo lejos.
    drawPath(velas, Crema)
    drawPath(casco, Coral)
    drawPath(orilla, arena)
    drawPath(espuma, Color.White, style = Stroke(1.6f, cap = StrokeCap.Round))
    // La arena sigue por debajo del borde, detrás de la barra de navegación.
    drawRect(Color(0xFFEBC67F), Offset(0f, 99.5f), Size(100f, 20f))

    // Palmera
    ovalo(Color(0x33835A20), 16f, 92f, 20f, 3f)
    drawPath(tronco, Madera)
    for (i in 0..6) drawLine(Color(0xFF7A4A26), Offset(10.8f + 0.55f * i, 86f - 6.4f * i), Offset(15.2f + 0.25f * i, 85.4f - 6.4f * i), 0.6f, StrokeCap.Round)
    for ((i, giro) in listOf(-155f, -118f, -80f, -35f, 5f, 38f, 140f).withIndex()) {
        withTransform({
            translate(17.5f, 42f)
            rotate(giro, Offset.Zero)
        }) { drawPath(hoja, if (i % 2 == 0) Color(0xFF2E9E5B) else Color(0xFF47B96C)) }
    }
    for ((x, y) in listOf(15.6f to 44f, 19.4f to 44.4f)) ovalo(Color(0xFF6B4222), x, y, 3.6f)

    // Sombrilla, bien por encima de ella, y su sombra
    ovalo(Color(0x47835A20), 54f, 92.5f, 78f, 10f)
    drawLine(Crema, Offset(54.5f, 26f), Offset(64f, 91f), 1.6f, StrokeCap.Round)
    withTransform({
        translate(1f, -10f)
        scale(1.16f, 1.05f, Offset(51f, 52f))
    }) {
        rotate(4f, Offset(51f, 53.5f)) { ovalo(Color(0xFFC94F45), 51f, 53f, 49f, 6f) }
        drawPath(copa, Coral)
        drawPath(franjas, Crema)
        drawCircle(Coral, 1.3f, Offset(54f, 29.8f))
    }

    // Silla
    for ((desde, hasta) in listOf(Offset(47f, 86f) to Offset(43f, 94f), Offset(76f, 86f) to Offset(80f, 94f), Offset(35f, 70f) to Offset(40f, 94f))) {
        drawLine(Madera, desde, hasta, 1.7f, StrokeCap.Round)
    }
    drawLine(Color(0xFF2C7FB8), Offset(33f, 62f), Offset(48f, 86f), 4.6f, StrokeCap.Round)
    drawLine(Color(0xFF2C7FB8), Offset(48f, 86f), Offset(79f, 86f), 4.6f, StrokeCap.Round)
    drawLine(Crema, Offset(34f, 63.5f), Offset(47.5f, 85.300f), 1f, StrokeCap.Round)
    drawLine(Crema, Offset(48.5f, 86f), Offset(78f, 86f), 1f, StrokeCap.Round)

    // Estrellita recostada, con gafas de sol y un coco
    drawLine(PeloOscuro, Offset(57f, 82f), Offset(68f, 79f), 5f, StrokeCap.Round)
    drawLine(Pelo, Offset(56f, 83f), Offset(72f, 83f), 5f, StrokeCap.Round)
    ovalo(Cara, 69.5f, 78f, 4f, 5.4f)
    ovalo(Cara, 74f, 82f, 4f, 5.6f)
    rotate(38f, Offset(51.5f, 78f)) {
        ovalo(Pelo, 51.5f, 78f, 20f, 14.5f)
        ovalo(Dorado, 52.5f, 77f, 13f, 9f)
    }
    withTransform({
        translate(43f, 65f)
        rotate(-12f, Offset.Zero)
        scale(0.46f, 0.46f, Offset.Zero)
        translate(-50f, -63f)
    }) { cabezaDeLado() }
    drawLine(Color(0xFFFFE066), Offset(63f, 69.5f), Offset(65.5f, 62.500f), 0.8f, StrokeCap.Round)
    ovalo(Color(0xFF7B4B27), 62f, 72f, 7.6f, 7f)
    ovalo(Color.White, 62f, 69.6f, 6f, 2.2f)
    drawLine(Pelo, Offset(52f, 74.5f), Offset(59f, 74.5f), 3.5f, StrokeCap.Round)
    ovalo(Cara, 59.3f, 74f, 4f)

    // Estrella de mar
    withTransform({
        translate(89f, 90f)
        rotate(18f, Offset.Zero)
    }) { drawPath(estrellaDeMar, Coral) }
}

/** La cabeza girada hacia el mar, con gafas de sol. Usa las mismas medidas que [cabeza], que mira de frente. */
private fun DrawScope.cabezaDeLado() {
    ovalo(PeloOscuro, 73f, 59f, 11f, 16f) // la oreja del otro lado apenas asoma
    ovalo(Pelo, 50f, 63f, 51f, 49f)
    withTransform({ translate(10f, 0.5f) }) { drawPath(copete, Dorado) }
    ovalo(Cara, 56f, 62f, 21f, 23f)
    ovalo(Cara, 69.5f, 62f, 13f, 21f)
    ovalo(Cara, 62f, 72.5f, 31f, 22f)
    ovalo(Hocico, 67f, 74f, 22f, 16f)
    ovalo(Rubor, 52f, 73f, 7f, 4.6f)
    ovalo(Tinta, 72f, 70.5f, 4.2f, 2.9f)
    drawPath(sonrisa, Tinta, style = Stroke(1.8f, cap = StrokeCap.Round))
    // La patilla va del lente a la oreja.
    drawLine(Tinta, Offset(49f, 59.3f), Offset(32f, 61f), 2f, StrokeCap.Round)
    drawLine(Tinta, Offset(62f, 59.3f), Offset(68f, 59.3f), 2f, StrokeCap.Round)
    drawPath(gafas, Tinta)
    for ((x, d) in listOf(51f to 4f, 68.5f to 2.8f)) drawLine(Color.White.copy(alpha = 0.7f), Offset(x + d, 60.3f), Offset(x, 65.3f), 1.7f, StrokeCap.Round)
    ovalo(PeloOscuro, 29f, 65f, 18f)
    ovalo(Cara, 29.5f, 65f, 10.5f)
    withTransform({ translate(-25f, 4f) }) {
        drawPath(lazo, Rosa)
        drawPath(estrellaDelLazo, Oro)
    }
}

private val velas by trazo("M81,50V57.500H76ZM82,48.500V57.500H87Z")
private val casco by trazo("M75.500,58.200H88L86,60.500H77.500Z")
private val estrellaDeMar by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset.Zero, 3.4f) }

// ---- De noche ----

private val cuarto = Brush.verticalGradient(0f to Color(0x00161C3A), 0.28f to Color(0xFF161C3A), 1f to Color(0xFF0D1127), startY = -5f, endY = 100f)
/** Oscurece todo menos lo que alumbra el celular. */
private val penumbra = Brush.radialGradient(
    0f to Color(0x000A0E22), 0.36f to Color(0x140A0E22), 0.62f to Color(0x800A0E22), 1f to Color(0xB80A0E22), center = Offset(50f, 74f), radius = 42f,
)
private val luzDelCelular = Brush.radialGradient(listOf(Color(0x8CBFE6FF), Color(0x409AD2FF), Color(0x009AD2FF)), Offset(50f, 78f), 15f)
private val halo = Brush.radialGradient(listOf(Color(0x388CC8FF), Color(0x008CC8FF)), Offset(50f, 76f), 34f)
private val luzDeLuna = Brush.radialGradient(listOf(Color(0x59FFF3C4), Color(0x00FFF3C4)), Offset(82f, 30f), 11f)
private val Pijama = Color(0xFF7FA8E8)
private val Marco = Color(0xFF47507E)

private val manta by trazo("M10,101V88Q10,81 18,81.500Q34,84 50,83.500T82,81.500Q90,81 90,88V101Z")
private val doblez by trazo("M10,88Q10,81 18,81.500Q34,84 50,83.500T82,81.500Q90,81 90,88Q70,90.500 50,90T10,88Z")
private val cuello by trazo("M44,75.500L50,80L56,75.500L54,82L50,80L46,82Z")
private val luna by trazo("M84,24A6.500,6.500 0 1 0 88.500,33.500A5.600,5.600 0 0 1 84,24Z")
private val estrellita by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset.Zero, 1.6f) }

private val muebles by lazy(LazyThreadSafetyMode.NONE) {
    val cabecera = Path().apply { addRoundRect(RoundRect(12f, 45.5f, 88f, 100f, CornerRadius(9f))) }
    val abajo = Path().apply { addRect(Rect(10f, 99.5f, 90f, 120f)) }
    Path.combine(PathOperation.Union, Path.combine(PathOperation.Union, cabecera, manta), abajo)
}

private fun DrawScope.cama() {
    drawRect(cuarto, Offset(0f, -5f), Size(100f, 125f))

    // Cabecera y almohada
    drawRoundRect(Color(0xFF6B4A3E), Offset(12f, 45.5f), Size(76f, 54.5f), CornerRadius(9f))
    drawRoundRect(Color(0xFF80594A), Offset(16f, 49.5f), Size(68f, 48.5f), CornerRadius(6f))
    drawRoundRect(Color(0xFFC9D3F2), Offset(25f, 57f), Size(50f, 25f), CornerRadius(11f))
    drawRoundRect(Color(0xFFDDE4FA), Offset(27f, 58f), Size(46f, 21f), CornerRadius(10f))

    // Estrellita en pijama
    ovalo(Pijama, 50f, 84f, 25f, 21f)
    drawPath(cuello, Color(0xFFDCE8FF))
    withTransform({
        translate(50f, 63f)
        scale(0.5f, 0.5f, Offset.Zero)
        translate(-50f, -63f)
    }) { cabeza(0f, 0f, Ojos.Abiertos) }

    drawPath(manta, Color(0xFF5A4FA0))
    drawPath(doblez, Color(0xFF8379C9))
    drawRect(Color(0xFF5A4FA0), Offset(10f, 99.5f), Size(80f, 20f))
    for ((x, y) in listOf(18f to 95f, 31f to 97f, 70f to 96.5f, 83f to 94.5f)) {
        withTransform({ translate(x, y) }) { drawPath(estrellita, Oro, alpha = 0.8f) }
    }

    // Con las luces apagadas solo alumbran la luna y el celular.
    clipPath(muebles) { drawRect(penumbra, Offset(0f, 45f), Size(100f, 75f)) }
    drawCircle(halo, 34f, Offset(50f, 76f))
    drawCircle(luzDelCelular, 15f, Offset(50f, 78f))

    // Las mangas y el celular, de espaldas a nosotros
    for (l in listOf(-1, 1)) {
        drawLine(Color(0xFF5F82C0), Offset(50 + l * 11f, 85f), Offset(50 + l * 6.5f, 83.500f), 4.6f, StrokeCap.Round)
    }
    drawRoundRect(Color(0xFFCDEBFF), Offset(44.3f, 76f), Size(11.4f, 15f), CornerRadius(1.8f))
    drawRoundRect(Color(0xFF20243A), Offset(44.6f, 76.6f), Size(10.8f, 14.4f), CornerRadius(1.6f))
    drawRoundRect(Color(0xFF3A4060), Offset(45.6f, 77.6f), Size(3f, 4.4f), CornerRadius(0.9f))
    for (y in listOf(78.9f, 80.7f)) ovalo(Color(0xFF11142A), 47.1f, y, 1.3f)
    for (l in listOf(-1, 1)) ovalo(Color(0xFFD9B595), 50 + l * 5.7f, 84f, 3.4f, 4.4f)

    // Ventana
    withTransform({ translate(0f, -4f) }) {
        drawRoundRect(Marco, Offset(67f, 17f), Size(28f, 28f), CornerRadius(2.5f))
        drawRoundRect(Color(0xFF23306B), Offset(68.6f, 18.6f), Size(24.8f, 24.8f), CornerRadius(1.5f))
        drawCircle(luzDeLuna, 11f, Offset(82f, 30f))
        drawPath(luna, Color(0xFFFFF0B8))
        for ((x, y) in listOf(72.5f to 23f, 75f to 38f, 90.5f to 22f, 71.5f to 31f)) {
            withTransform({ translate(x, y) }) { drawPath(estrellita, Oro, alpha = 0.9f) }
        }
        drawLine(Marco, Offset(78f, 18f), Offset(78f, 44f), 1f)
        drawRoundRect(Color(0xFF5B659A), Offset(65f, 44f), Size(32f, 2.4f), CornerRadius(1.2f))
    }
}
