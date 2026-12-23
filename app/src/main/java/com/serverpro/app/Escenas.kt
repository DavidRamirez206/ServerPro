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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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

private val pared = Brush.verticalGradient(listOf(Color(0xFF3A4588), Color(0xFF2B3368)), startY = 0f, endY = 91f)
/** Con las luces apagadas, oscurece todo menos lo que alumbra el celular. */
private val penumbra = Brush.radialGradient(
    0f to Color(0x000A0E22), 0.22f to Color(0x140A0E22), 0.5f to Color(0x850A0E22), 1f to Color(0xB80A0E22), center = Offset(35f, 65f), radius = 60f,
)
private val haz = Brush.horizontalGradient(listOf(Color(0x00CDEBFF), Color(0x99CDEBFF)), startX = 30f, endX = 45f)
private val halo = Brush.radialGradient(listOf(Color(0x668CC8FF), Color(0x008CC8FF)), Offset(41f, 65f), 26f)
private val luzDeLuna = Brush.radialGradient(listOf(Color(0x59FFF3C4), Color(0x00FFF3C4)), Offset(82f, 28f), 11f)
private val desvanecer = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = -4f, endY = 18f)
private val Pijama = Color(0xFF8DB4F0)
private val Mueble = Color(0xFF94664F)
private val Cobija = Color(0xFF7466C8)
private val BANDERINES = listOf(Coral, Oro, Color(0xFF5CCBDB), Rosa, Color(0xFF47B96C))

private val cortinas by trazo("M65,15H76Q76,30 68.500,45H64Q66,30 65,15ZM99,15H88Q88,30 95.500,45H100Q98,30 99,15Z")
private val pantalla by trazo("M85.500,65.500L88,56.500H95L97.500,65.500Z")
private val manta by trazo("M25,86Q26,77 35,76T46,71Q51,62.500 57,63T67,73Q75,75 76.500,79V88Q68,91 58,89T40,89.500T25,88Z")
private val doblez by trazo("M27.500,86.500Q28.500,79 36,78T45,74")
private val rayo by trazo("M45.200,58.500L43,71L30,71.500Q25,62 29,53Z")
private val luna by trazo("M84,22A6.500,6.500 0 1 0 88.500,31.500A5.600,5.600 0 0 1 84,22Z")
private val estrellita by lazy(LazyThreadSafetyMode.NONE) { estrella(Offset.Zero, 1.6f) }

private fun DrawScope.cama() {
    // Pared con estrellitas, piso y alfombra
    drawRect(pared, Offset(0f, -5f), Size(100f, 97f))
    for (fila in 0..5) for (n in 0..6) {
        withTransform({ translate(4f + n * 16f + (fila % 2) * 8f, 8f + fila * 15f) }) { drawPath(estrellita, Oro, alpha = 0.22f) }
    }
    drawRect(Color(0xFF6B4A52), Offset(0f, 91f), Size(100f, 30f))
    drawRect(Color(0xFF5561A0), Offset(0f, 89.6f), Size(100f, 2f))
    ovalo(Color(0xFFD9668F), 44f, 97f, 74f, 7f)
    ovalo(Color(0xFFF2A3BF), 44f, 97f, 62f, 4.6f)

    // Banderines
    drawPath(Path().apply { moveTo(-1f, 15f); quadraticTo(30f, 33f, 63f, 14f) }, Crema, style = Stroke(0.6f))
    for (i in 0..8) {
        val t = 0.06f + i * 0.11f
        val x = (1 - t) * (1 - t) * -1 + 2 * t * (1 - t) * 30 + t * t * 63
        val y = (1 - t) * (1 - t) * 15 + 2 * t * (1 - t) * 33 + t * t * 14
        drawPath(Path().apply { moveTo(x - 2.3f, y); lineTo(x + 2.3f, y); lineTo(x, y + 5f); close() }, BANDERINES[i % BANDERINES.size])
    }

    // Un cuadro de su día en la playa
    drawRoundRect(Mueble, Offset(38f, 32f), Size(20f, 15f), CornerRadius(1.2f))
    drawRect(Color(0xFFBFE9F7), Offset(39.5f, 33.5f), Size(17f, 12f))
    drawRect(Color(0xFF3FA9D0), Offset(39.5f, 39.5f), Size(17f, 3f))
    drawRect(Color(0xFFF3D595), Offset(39.5f, 42.3f), Size(17f, 3.2f))
    drawCircle(Color(0xFFFFD84F), 1.7f, Offset(52.5f, 36.5f))
    drawLine(Mueble, Offset(43f, 43.5f), Offset(44f, 38f), 0.9f, StrokeCap.Round)
    for ((dx, dy) in listOf(-2.6f to 0.6f, -1.6f to -1.6f, 1.6f to -1.6f, 2.8f to 0.5f)) {
        drawLine(Color(0xFF2E9E5B), Offset(44f, 38f), Offset(44f + dx, 38f + dy), 0.9f, StrokeCap.Round)
    }

    // Mesita con su lámpara apagada
    drawRoundRect(Mueble, Offset(81f, 75f), Size(17f, 18f), CornerRadius(1.5f))
    drawRoundRect(Color(0xFFB07F63), Offset(79.5f, 73f), Size(20f, 2.8f), CornerRadius(1.2f))
    drawRoundRect(Color(0xFFB07F63), Offset(83f, 78f), Size(13f, 6f), CornerRadius(1f))
    drawCircle(Oro, 0.9f, Offset(89.5f, 81f))
    drawLine(Color(0xFFB07F63), Offset(91.5f, 72f), Offset(91.5f, 65f), 1.3f)
    ovalo(Color(0xFFB07F63), 91.5f, 72.6f, 7f, 1.9f)
    drawPath(pantalla, Color(0xFFF2C078))

    // Cama
    for (x in listOf(6f, 73.5f)) drawLine(Mueble, Offset(x, 86f), Offset(x, 95f), 2.6f, StrokeCap.Round)
    drawRoundRect(Mueble, Offset(2.5f, 51f), Size(6.5f, 40f), CornerRadius(3f))
    drawRoundRect(Color(0xFFE8ECFB), Offset(7f, 78f), Size(69f, 10f), CornerRadius(3f))
    rotate(14f, Offset(15f, 67f)) { drawRoundRect(Color(0xFFC9D3F2), Offset(9f, 54f), Size(12f, 26f), CornerRadius(5.5f)) }
    rotate(24f, Offset(20f, 70f)) { drawRoundRect(Color(0xFFF4F6FF), Offset(14f, 58f), Size(12f, 24f), CornerRadius(5.5f)) }

    // Estrellita recostada, mirando el celular
    rotate(38f, Offset(32f, 77f)) { ovalo(Pijama, 32f, 77f, 23f, 16f) }
    drawPath(manta, Cobija)
    drawPath(doblez, Color(0xFFA99FEA), style = Stroke(4f, cap = StrokeCap.Round))
    for ((x, y) in listOf(38f to 84f, 50f to 80f, 58f to 70f, 62f to 83f, 71f to 80f)) {
        withTransform({ translate(x, y) }) { drawPath(estrellita, Oro, alpha = 0.9f) }
    }
    drawLine(Color(0xFF7BA3E2), Offset(35f, 74.5f), Offset(44.5f, 70f), 6f, StrokeCap.Round) // el otro brazo, detrás
    brazo(brazoEnLaCama, Pijama, Color(0xFF4F6FB0))
    drawLine(Color(0xFFE3EDFF), Offset(42.6f, 71.4f), Offset(45.4f, 74.2f), 1.3f, StrokeCap.Round) // el puño de la manga
    withTransform({
        translate(24f, 62f)
        rotate(6f, Offset.Zero)
        scale(0.45f, 0.45f, Offset.Zero)
        translate(-50f, -63f)
    }) { cabezaDeLado(conGafas = false) }
    drawRoundRect(Mueble, Offset(4f, 87f), Size(72f, 4.6f), CornerRadius(1.5f))
    drawRoundRect(Mueble, Offset(74f, 72f), Size(5f, 20f), CornerRadius(2.4f))
    for (x in listOf(83f, 90f)) {
        ovalo(Rosa, x, 97.4f, 6.4f, 3.2f)
        ovalo(Color(0xFFFFD3E4), x - 1.2f, 96.9f, 2.8f, 1.6f)
    }

    // Solo alumbran la luna y el celular.
    drawRect(penumbra, Offset(0f, -5f), Size(100f, 130f))
    drawCircle(halo, 26f, Offset(41f, 65f))
    drawPath(rayo, haz)
    rotate(12f, Offset(46f, 65f)) {
        drawRoundRect(Color(0xFFE4F5FF), Offset(43.6f, 58f), Size(3f, 14f), CornerRadius(1.2f))
        drawRoundRect(Color(0xFF2A3050), Offset(44.8f, 58f), Size(4.4f, 14f), CornerRadius(1.2f))
        for (y in listOf(60.2f, 62.2f)) ovalo(Color(0xFF6C78A8), 47.3f, y, 1.2f)
    }
    ovalo(Color(0xFFF2CBA6), 46.3f, 70f, 4.4f, 4.2f)

    // Ventana con cortinas y el reloj de la mesita
    drawRoundRect(Color(0xFF47507E), Offset(69f, 16f), Size(26f, 26f), CornerRadius(1.5f))
    drawRect(Color(0xFF23306B), Offset(70.5f, 17.5f), Size(23f, 23f))
    drawCircle(luzDeLuna, 11f, Offset(82f, 28f))
    drawPath(luna, Color(0xFFFFF0B8))
    for ((x, y) in listOf(77.5f to 21f, 78f to 36f, 88.500f to 21f, 86f to 37.5f)) {
        withTransform({ translate(x, y) }) { drawPath(estrellita, Oro, alpha = 0.9f) }
    }
    drawLine(Color(0xFF47507E), Offset(70f, 29.5f), Offset(94f, 29.5f), 0.9f)
    drawPath(cortinas, Color(0xFF574B94))
    drawLine(Color(0xFF7A6A8C), Offset(63f, 14.6f), Offset(100.5f, 14.6f), 1.3f, StrokeCap.Round)
    drawRoundRect(Color(0xFF11142A), Offset(80.3f, 68.6f), Size(7.6f, 4.4f), CornerRadius(1f))
    for (x in listOf(81.8f, 83.1f, 85.1f, 86.4f)) drawLine(Color(0xFF6FE3C1), Offset(x, 69.8f), Offset(x, 71.8f), 0.6f)

    drawRect(desvanecer, Offset(0f, -200f), Size(100f, 325f), blendMode = BlendMode.DstIn)
}

private val brazoEnLaCama by trazo("M28,71Q35.500,84.500 44.500,72.500")
