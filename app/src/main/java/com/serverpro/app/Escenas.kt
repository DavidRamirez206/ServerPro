package com.serverpro.app

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import java.time.LocalTime

internal fun esDeNoche(hora: Int = LocalTime.now().hour) = hora !in 6..17

/** Estrellita descansando mientras la conexión funciona: de día en la playa y de noche en su cama. No se anima, para no gastar batería. */
@Composable
internal fun Escena(modifier: Modifier = Modifier, siempreNoche: Boolean = false) {
    var noche by remember { mutableStateOf(siempreNoche || esDeNoche()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            noche = siempreNoche || esDeNoche()
        }
    }
    val barra = WindowInsets.navigationBars.getBottom(LocalDensity.current).toFloat()
    // Se guarda como imagen: que la gráfica se mueva no obliga a dibujar la escena otra vez.
    Spacer(modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawBehind { escena(noche, barra) })
}

/**
 * El dibujo mide 100 unidades de ancho y se apoya abajo, en y = 100; el suelo sigue por detrás de la [barra] de navegación. Hacia arriba se desvanece en el fondo de la app,
 * y lo importante está por debajo de y = 45 para que se vea también en pantallas bajas. Necesita su propia capa: la noche se
 * desvanece borrando lo ya dibujado.
 */
internal fun DrawScope.escena(noche: Boolean, barra: Float = 0f) = withTransform({
    val unidad = size.width / 100
    translate(0f, size.height - barra - 100 * unidad)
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
    withTransform({
        translate(1f, -10f)
        scale(1.16f, 1.05f, Offset(51f, 52f))
    }) {
        rotate(4f, Offset(51f, 53.5f)) { ovalo(Color(0xFFC94F45), 51f, 53f, 49f, 7f) }
    }
    // El palo nace dentro: por delante del forro y por detrás de la tela.
    drawLine(Crema, Offset(54.5f, 26f), Offset(64f, 91f), 1.6f, StrokeCap.Round)
    withTransform({
        translate(1f, -10f)
        scale(1.16f, 1.05f, Offset(51f, 52f))
    }) {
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
    brazo(brazoEnLaPlaya, Pelo, PeloOscuro)
    withTransform({
        translate(43f, 65f)
        rotate(-12f, Offset.Zero)
        scale(0.46f, 0.46f, Offset.Zero)
        translate(-50f, -63f)
    }) { cabezaDeLado(conGafas = true) }
    // El coco, apoyado en la barriga, con la pajilla en la boca y el brazo que lo abraza
    drawPath(pajilla, Color(0xFFFFE066), style = Stroke(1f, cap = StrokeCap.Round))
    ovalo(Color(0xFF7B4B27), 61f, 76.5f, 9.4f, 8.8f)
    ovalo(Color(0xFF5E371B), 61f, 73.4f, 7.8f, 3f)
    ovalo(Color.White, 61f, 73.300f, 6.6f, 2.2f)
    ovalo(Rosa, 64.6f, 72.6f, 2.8f)
    ovalo(Oro, 64.6f, 72.6f, 1.1f)
    ovalo(Cara, 58.800f, 79.300f, 4.8f, 3.8f)

    // Estrella de mar
    withTransform({
        translate(89f, 90f)
        rotate(18f, Offset.Zero)
    }) { drawPath(estrellaDeMar, Coral) }
}

/** La cabeza girada a la derecha, con gafas de sol o con los ojos a la vista. Usa las mismas medidas que [cabeza], que mira de frente. */
private fun DrawScope.cabezaDeLado(conGafas: Boolean) {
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
    if (conGafas) {
        // La patilla va del lente a la oreja.
        drawLine(Tinta, Offset(49f, 59.3f), Offset(32f, 61f), 2f, StrokeCap.Round)
        drawLine(Tinta, Offset(62f, 59.3f), Offset(68f, 59.3f), 2f, StrokeCap.Round)
        drawPath(gafas, Tinta)
        for ((x, d) in listOf(51f to 4f, 68.5f to 2.8f)) drawLine(Color.White.copy(alpha = 0.7f), Offset(x + d, 60.3f), Offset(x, 65.3f), 1.7f, StrokeCap.Round)
    } else {
        ovalo(Tinta, 58.5f, 63f, 6.8f, 8.6f)
        ovalo(Tinta, 71.4f, 62.8f, 5.2f, 8.2f)
        for ((x, d) in listOf(60f to 2.7f, 72.5f to 2.2f)) ovalo(Color.White, x, 61f, d, 2.9f)
        for (x in listOf(57.4f, 70.6f)) ovalo(Color(0xFFBFE6FF), x, 65.2f, 1.6f)
        drawLine(Tinta, Offset(55.4f, 61.6f), Offset(53.2f, 60.7f), 1.1f, StrokeCap.Round)
    }
    ovalo(PeloOscuro, 29f, 65f, 18f)
    ovalo(Cara, 29.5f, 65f, 10.5f)
    withTransform({ translate(-25f, 4f) }) {
        drawPath(lazo, Rosa)
        drawPath(estrellaDelLazo, Oro)
    }
}

private val brazoEnLaPlaya by trazo("M44.500,73Q48,86.500 59,80")

/** Un brazo sin contorno, para que el hombro se funda con el cuerpo; solo lleva sombra por debajo. Va antes que la cabeza, que tapa el hombro. */
private fun DrawScope.brazo(forma: Path, color: Color, sombra: Color) {
    withTransform({ translate(0.2f, 0.8f) }) { drawPath(forma, sombra, alpha = 0.75f, style = Stroke(4.4f, cap = StrokeCap.Round)) }
    drawPath(forma, color, style = Stroke(4.6f, cap = StrokeCap.Round))
}

private val pajilla by trazo("M60,73.500L58,68.500L53,70")
private val velas by trazo("M81,50V57.500H76ZM82,48.500V57.500H87Z")
private val casco by trazo("M75.500,58.200H88L86,60.500H77.500Z")
private val estrellaDeMar by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset.Zero, 3.4f) }

// ---- De noche ----

// La oscuridad está en los colores, azules y violetas, y no en una capa negra encima: así todo se ve tan limpio como de día.
private val pared = Brush.verticalGradient(listOf(Color(0xFF4A45A8), Color(0xFF332F85)), startY = 0f, endY = 88f)
private val cieloNocturno = Brush.verticalGradient(listOf(Color(0xFF16216B), Color(0xFF3550B5)), startY = 14f, endY = 45f)
private val brilloDeLuna = Brush.radialGradient(listOf(Color(0x73FFF3C4), Color(0x00FFF3C4)), Offset(82f, 28f), 14f)
private val brilloDelCelular = Brush.radialGradient(listOf(Color(0xB39FDCFF), Color(0x4D7FC4FF), Color(0x007FC4FF)), Offset(51f, 64f), 25f)
private val luzEnLaCara = Brush.radialGradient(listOf(Color(0x80D6F1FF), Color(0x00D6F1FF)), Offset(47f, 63f), 13f)
private val ladoOscuro = Brush.horizontalGradient(listOf(Color(0x4D3A1F7E), Color(0x003A1F7E)), startX = 17f, endX = 36f)
private val desvanecer = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = -4f, endY = 16f)
private val Madera2 = Color(0xFF8A527E)
private val MaderaClara = Color(0xFFA9699A)
private val Pijama = Color(0xFF7CC6F2)
private val PijamaOscuro = Color(0xFF4A93CE)
private val Cobija = Color(0xFF7A5CE0)
private val BANDERINES = listOf(Color(0xFFE86A8C), Color(0xFFF0B45A), Color(0xFF5DB9E0), Color(0xFFC77BE0), Color(0xFF58BFA0))

private val ventana by trazo("M69,45V28A13,13 0 0 1 95,28V45Z")
private val luna by trazo("M84.500,19.500A8.500,8.500 0 1 0 90.500,32.300A7.400,7.400 0 0 1 84.500,19.500Z")
private val cortinas by trazo("M64,13H76Q76.500,29 69,37Q71,42 71,49H63Q65,30 64,13ZM100,13H88Q87.500,29 95,37Q93,42 93,49H101Q99,30 100,13Z")
private val pliegues by trazo("M68,15Q69,28 66.500,36M72,15Q72.500,27 68,35M96,15Q95,28 97.500,36M92,15Q91.500,27 96,35")
private val claroDeLuna by trazo("M69,45H95L78,91H36Z")
private val pantalla by trazo("M87.500,66L90,57H96L98.500,66Z")
private val cobija by trazo("M39,91V86Q40,77 47,76Q58,74.500 66,76Q69.500,69.500 75,70.500Q81,72 81.500,81V91Q76,93 70.500,91T60,91T49.500,91T39,91Z")
private val sombraDeCobija by trazo("M39,91V88Q58,83 81.500,86V91Q76,93 70.500,91T60,91T49.500,91T39,91Z")
private val doblez by trazo("M41.500,88.500Q42,79.500 49,78.300")
private val brazoEnLaCama by trazo("M34,71Q39.500,85 51,72.500")
private val estrellita by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset.Zero, 1.6f) }

private fun DrawScope.estrellitas(lugares: List<Pair<Float, Float>>, color: Color = Oro) {
    for ((x, y) in lugares) withTransform({ translate(x, y) }) { drawPath(estrellita, color) }
}

private fun DrawScope.cama() {
    // Pared, piso y alfombra
    drawRect(pared, Offset(0f, -5f), Size(100f, 95f))
    estrellitas(listOf(6f to 38f, 17f to 31f, 27f to 41f, 61f to 38f, 58f to 50f, 92f to 54f, 74f to 56f, 5f to 9f, 34f to 8f, 55f to 9f), Color(0xFF6A64C8))
    drawRect(Color(0xFF2A2468), Offset(0f, 89f), Size(100f, 32f))
    drawRect(Color(0xFF6A64C8), Offset(0f, 88f), Size(100f, 1.6f))
    drawPath(claroDeLuna, Color(0x17DCE6FF))
    ovalo(Color(0xFF8E4FA8), 43f, 97f, 78f, 7f)
    ovalo(Color(0xFFB673CC), 43f, 97f, 66f, 4.6f)

    // Banderines
    drawPath(Path().apply { moveTo(-1f, 14f); quadraticTo(30f, 31f, 62f, 13f) }, Color(0xFFD8D4FF), style = Stroke(0.6f))
    for (i in 0..8) {
        val t = 0.06f + i * 0.11f
        val x = (1 - t) * (1 - t) * -1 + 2 * t * (1 - t) * 30 + t * t * 62
        val y = (1 - t) * (1 - t) * 14 + 2 * t * (1 - t) * 31 + t * t * 13
        drawPath(Path().apply { moveTo(x - 2.4f, y); lineTo(x + 2.4f, y); lineTo(x, y + 5.2f); close() }, BANDERINES[i % BANDERINES.size])
    }

    // Un cuadro de su día en la playa
    drawRoundRect(MaderaClara, Offset(35f, 30f), Size(20f, 15f), CornerRadius(1.2f))
    drawRect(Color(0xFF8FC6EC), Offset(36.5f, 31.5f), Size(17f, 12f))
    drawRect(Color(0xFF3F87CC), Offset(36.5f, 37.5f), Size(17f, 3f))
    drawRect(Color(0xFFE0BC95), Offset(36.5f, 40.3f), Size(17f, 3.2f))
    drawCircle(Oro, 1.7f, Offset(49.5f, 34.5f))
    drawLine(Madera2, Offset(40f, 41.5f), Offset(41f, 36f), 0.9f, StrokeCap.Round)
    for ((dx, dy) in listOf(-2.6f to 0.6f, -1.6f to -1.6f, 1.6f to -1.6f, 2.8f to 0.5f)) {
        drawLine(Color(0xFF2F9A78), Offset(41f, 36f), Offset(41f + dx, 36f + dy), 0.9f, StrokeCap.Round)
    }

    // Ventana con la luna
    drawPath(ventana, Color(0xFFD8D4FF), style = Stroke(3f))
    drawPath(ventana, cieloNocturno)
    drawCircle(brilloDeLuna, 14f, Offset(82f, 28f))
    drawPath(luna, Color(0xFFFFF0B8))
    estrellitas(listOf(88.5f to 24.5f, 76f to 40f, 87f to 40.5f))
    drawPath(cortinas, Color(0xFFB07BE8))
    drawPath(pliegues, Color(0xFF8D5BC9), style = Stroke(0.8f, cap = StrokeCap.Round))
    for (x in listOf(64.500f, 95.500f)) drawLine(Oro, Offset(x, 37f), Offset(x + 4f, 37f), 1.4f, StrokeCap.Round)
    drawLine(Color(0xFFD8D4FF), Offset(62f, 12.6f), Offset(101f, 12.6f), 1.5f, StrokeCap.Round)

    // Mesita con la lámpara apagada y el reloj
    drawRoundRect(Madera2, Offset(85.5f, 76f), Size(14f, 17f), CornerRadius(1.5f))
    drawRoundRect(MaderaClara, Offset(84f, 73.8f), Size(17f, 2.8f), CornerRadius(1.2f))
    drawRoundRect(MaderaClara, Offset(87.5f, 79f), Size(10f, 6f), CornerRadius(1f))
    drawCircle(Oro, 0.9f, Offset(92.5f, 82f))
    drawLine(MaderaClara, Offset(93f, 73f), Offset(93f, 65f), 1.3f)
    ovalo(MaderaClara, 93f, 73.4f, 6.5f, 1.9f)
    drawPath(pantalla, Color(0xFFE3B4DC))
    drawRoundRect(Color(0xFF1B1748), Offset(84.6f, 69.6f), Size(6.6f, 4.2f), CornerRadius(1f))
    for (x in listOf(85.900f, 87f, 88.800f, 89.900f)) drawLine(Color(0xFF7DF0CF), Offset(x, 70.8f), Offset(x, 72.6f), 0.55f)

    // Cama
    for (x in listOf(8f, 77.5f)) drawLine(Madera2, Offset(x, 90f), Offset(x, 96f), 2.8f, StrokeCap.Round)
    drawRoundRect(MaderaClara, Offset(3f, 48f), Size(8f, 46f), CornerRadius(4f))
    drawRoundRect(Madera2, Offset(6f, 88f), Size(75f, 5f), CornerRadius(2f))
    drawRoundRect(Color(0xFFDAD8FF), Offset(8f, 80f), Size(73f, 9.5f), CornerRadius(3.5f))
    rotate(-14f, Offset(17f, 68f)) { drawRoundRect(Color(0xFFB9B4F0), Offset(9.5f, 52f), Size(14f, 31f), CornerRadius(6.5f)) }
    rotate(-26f, Offset(23f, 72f)) { drawRoundRect(Color(0xFFF1EFFF), Offset(16.5f, 58f), Size(14f, 28f), CornerRadius(6.5f)) }

    // La luz del celular en la pared, detrás de ella para no quitarle color
    drawCircle(brilloDelCelular, 25f, Offset(51f, 64f))

    // Estrellita, en la misma postura que en la playa
    enCapa {
        drawLine(PijamaOscuro, Offset(39f, 74.5f), Offset(51f, 69f), 4.6f, StrokeCap.Round)
        rotate(38f, Offset(39f, 77f)) { ovalo(Pijama, 39f, 77f, 23f, 16f) }
        drawPath(cobija, Cobija)
        drawPath(sombraDeCobija, Color(0xFF6246C4))
        drawPath(doblez, Color(0xFFBBA9FF), style = Stroke(4.4f, cap = StrokeCap.Round))
        estrellitas(listOf(53f to 81f, 60f to 87.5f, 64f to 80.5f, 73f to 76f, 75.500f to 85f, 50f to 88f))
        brazo(brazoEnLaCama, Pijama, PijamaOscuro)
        drawLine(Color.White, Offset(48.4f, 71.6f), Offset(51.6f, 74.6f), 1.4f, StrokeCap.Round) // el puño de la manga
        withTransform({
            translate(31f, 62.500f)
            rotate(-3f, Offset.Zero)
            scale(0.46f, 0.46f, Offset.Zero)
            translate(-50f, -63f)
        }) { cabezaDeLado(conGafas = false) }
        // La cara recibe la luz y la nuca queda en sombra.
        drawRect(ladoOscuro, Offset(0f, 40f), Size(60f, 40f), blendMode = BlendMode.SrcAtop)
        drawRect(luzEnLaCara, Offset(30f, 48f), Size(30f, 30f), blendMode = BlendMode.SrcAtop)
    }

    // El celular
    rotate(12f, Offset(53.5f, 64f)) {
        drawRoundRect(Color.White, Offset(50.6f, 56f), Size(4f, 15.5f), CornerRadius(1.4f))
        drawRoundRect(Color(0xFF2B2560), Offset(52.3f, 56f), Size(5f, 15.5f), CornerRadius(1.4f))
        for (y in listOf(58.5f, 60.8f)) ovalo(Color(0xFF8F88DC), 55.2f, y, 1.4f)
    }
    ovalo(Cara, 52.8f, 70.3f, 4.8f, 4.4f)

    for (x in listOf(70f, 77f)) {
        ovalo(Color(0xFFF07FB0), x, 97.6f, 6.2f, 3.2f)
        ovalo(Color(0xFFFFC4DC), x - 1.2f, 97.1f, 2.8f, 1.6f)
    }
    drawRect(desvanecer, Offset(0f, -200f), Size(100f, 325f), blendMode = BlendMode.DstIn)
}

/** Dibuja aparte, para que la luz y la sombra que se pinten dentro caigan solo sobre lo dibujado. */
private inline fun DrawScope.enCapa(dibujo: DrawScope.() -> Unit) {
    drawContext.canvas.saveLayer(Rect(0f, -5f, 100f, 125f), Paint())
    dibujo()
    drawContext.canvas.restore()
}
