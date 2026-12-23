package com.serverpro.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import java.text.Normalizer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Países con bandera dibujada. Para agregar uno: su nombre sin tildes y cómo se dibuja. */
private val banderas: Map<String, DrawScope.() -> Unit> = mapOf(
    "estados unidos" to { estadosUnidos() },
    "canada" to { canada() },
    "mexico" to { mexico() },
)

fun sinTildes(texto: String) =
    Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** Bandera del país; un rayo si es null (automático) y un globo si el país no tiene bandera dibujada. */
@Composable
fun Bandera(pais: String?, modifier: Modifier = Modifier) {
    val colores = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(6.dp)
    val dibujo = pais?.let { banderas[sinTildes(it)] }
    Canvas(modifier.size(48.dp, 32.dp).clip(forma).border(1.dp, colores.outlineVariant, forma)) {
        when {
            dibujo != null -> dibujo()
            else -> {
                drawRect(colores.primary)
                if (pais == null) rayo(colores.onPrimary) else globo(colores.onPrimary)
            }
        }
    }
}

private fun DrawScope.estadosUnidos() {
    val azul = Color(0xFF3C3B6E)
    val franja = size.height / 13
    drawRect(Color.White)
    for (i in 0..12 step 2) drawRect(Color(0xFFB22234), Offset(0f, i * franja), Size(size.width, franja))
    val cuadro = Size(size.width * 0.42f, franja * 7)
    drawRect(azul, size = cuadro)
    // Menos estrellas que las 50 reales: a este tamaño no se distinguirían.
    for (fila in 0..3) for (columna in 0..4) {
        val centro = Offset(cuadro.width * (columna + 0.5f) / 5, cuadro.height * (fila + 0.5f) / 4)
        drawPath(estrella(centro, cuadro.height * 0.1f), Color.White)
    }
}

internal fun estrella(centro: Offset, radio: Float) = Path().apply {
    for (i in 0..9) {
        val r = if (i % 2 == 0) radio else radio * 0.4f
        val angulo = -PI / 2 + i * PI / 5
        val x = centro.x + r * cos(angulo).toFloat()
        val y = centro.y + r * sin(angulo).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Hoja de arce en un lienzo de 9600 x 4800, las medidas de la bandera oficial. */
private val hojaDeArce: Path by lazy {
    PathParser().parsePathString(
        "M4890 4430l-45-863a95 95 0 0 1 111-98l859 151-116-320a65 65 0 0 1 20-73l941-762-212-99a65 65 0 0 1-34-79" +
            "l186-572-542 115a65 65 0 0 1-73-38l-105-247-423 454a65 65 0 0 1-111-57l204-1052-327 189a65 65 0 0 1-91-27" +
            "l-332-652-332 652a65 65 0 0 1-91 27l-327-189 204 1052a65 65 0 0 1-111 57l-423-454-105 247a65 65 0 0 1-73 38" +
            "l-542-115 186 572a65 65 0 0 1-34 79l-212 99 941 762a65 65 0 0 1 20 73l-116 320 859-151a95 95 0 0 1 111 98l-45 863z",
    ).toPath()
}

private fun DrawScope.canada() {
    val rojo = Color(0xFFD80621)
    drawRect(Color.White)
    val lado = size.width * 0.25f
    drawRect(rojo, size = Size(lado, size.height))
    drawRect(rojo, Offset(size.width - lado, 0f), Size(lado, size.height))
    val escala = size.height * 0.92f / 4800
    withTransform({
        translate(center.x - 4800 * escala, center.y - 2400 * escala)
        scale(escala, escala, Offset.Zero)
    }) { drawPath(hojaDeArce, rojo) }
}

private fun DrawScope.mexico() {
    val banda = size.width / 3
    drawRect(Color.White)
    drawRect(Color(0xFF006847), size = Size(banda, size.height))
    drawRect(Color(0xFFCE1126), Offset(banda * 2, 0f), Size(banda, size.height))
    // Escudo simplificado: el águila con las alas abiertas sobre su corona de laurel.
    val u = size.height / 32
    val cafe = Color(0xFF7A4B1E)
    val aguila = Path().apply {
        moveTo(center.x - 4.6f * u, center.y - 3.6f * u)
        quadraticTo(center.x - 1.5f * u, center.y - 3.4f * u, center.x - 0.6f * u, center.y - 1.2f * u)
        quadraticTo(center.x - 0.4f * u, center.y - 4.4f * u, center.x + 1.8f * u, center.y - 4.2f * u)
        quadraticTo(center.x + 1.2f * u, center.y - 2.6f * u, center.x + 1.4f * u, center.y - 1.4f * u)
        quadraticTo(center.x + 2.6f * u, center.y - 3.2f * u, center.x + 4.6f * u, center.y - 3f * u)
        quadraticTo(center.x + 4f * u, center.y + 1.6f * u, center.x + 0.4f * u, center.y + 2.6f * u)
        quadraticTo(center.x - 4f * u, center.y + 1.6f * u, center.x - 4.6f * u, center.y - 3.6f * u)
        close()
    }
    drawPath(aguila, cafe)
    drawArc(
        Color(0xFF2E7D32), 15f, 150f, false,
        Offset(center.x - 5f * u, center.y - 5.2f * u), Size(10f * u, 10.4f * u), style = Stroke(1.3f * u),
    )
}

private fun DrawScope.rayo(color: Color) {
    val u = size.height / 32
    val puntos = listOf(2f to -10f, -6f to 2f, -0.5f to 2f, -2f to 10f, 6f to -2.5f, 0.5f to -2.5f)
    drawPath(
        Path().apply {
            puntos.forEachIndexed { i, (x, y) ->
                if (i == 0) moveTo(center.x + x * u, center.y + y * u) else lineTo(center.x + x * u, center.y + y * u)
            }
            close()
        },
        color,
    )
}

private fun DrawScope.globo(color: Color) {
    val r = size.height * 0.32f
    val trazo = Stroke(size.height / 20)
    drawCircle(color, r, style = trazo)
    drawOval(color, Offset(center.x - r * 0.45f, center.y - r), Size(r * 0.9f, r * 2), style = trazo)
    drawLine(color, Offset(center.x - r, center.y), Offset(center.x + r, center.y), size.height / 20)
}
