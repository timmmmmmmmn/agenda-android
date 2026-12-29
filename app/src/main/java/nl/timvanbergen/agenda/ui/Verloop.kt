package nl.timvanbergen.agenda.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/**
 * Kleurverlopen zoals in Dartscheme. Daar komen de twee kleuren uit een vlag; hier uit de kleur
 * van een agenda (met een buurkleur ernaast) of uit de tijd van het jaar.
 */
class Duo(val a: Color, val b: Color)

private fun Color.draai(graden: Float): Color {
    val h = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), h)
    h[0] = (h[0] + graden + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(h))
}

/** De kleur zelf en een buurkleur: blauw loopt naar paars, groen naar turquoise, oranje naar roze. */
fun duo(kleur: Color): Duo {
    val h = FloatArray(3)
    android.graphics.Color.colorToHSV(kleur.toArgb(), h)
    return Duo(kleur, kleur.draai(if (h[0] < 70f) -34f else 42f))
}

private val MAANDEN = listOf(
    0xFF3FA0FF to 0xFF7C5CFF, // januari: ijs
    0xFFFF5C8A to 0xFF8B5CF6,
    0xFF2EC27E to 0xFF00A7C4,
    0xFFFF7EB6 to 0xFF5BC85B, // april: bloesem
    0xFF30C95A to 0xFFF2C200,
    0xFFFFB300 to 0xFFFF6048,
    0xFF00A8F0 to 0xFFFFC23C, // juli: zee en zon
    0xFFFF9500 to 0xFFFF375F,
    0xFFF07A3C to 0xFFA8522B,
    0xFFFF6A00 to 0xFF8E2DE2,
    0xFF5272D9 to 0xFF8A5A96,
    0xFFE5383B to 0xFF12905A, // december: kerst
).map { Duo(Color(it.first), Color(it.second)) }

fun seizoen(d: LocalDate) = MAANDEN[d.monthValue - 1]

private fun DrawScope.vlek(kleur: Color, sterkte: Float, x: Float, y: Float, straal: Float, kern: Float = .27f) {
    if (straal <= 0f) return
    drawRect(Brush.radialGradient(
        0f to kleur.copy(alpha = sterkte), .55f to kleur.copy(alpha = sterkte * kern), 1f to kleur.copy(alpha = 0f),
        center = Offset(x, y), radius = straal,
    ))
}

/** De gloed achter een grote kaart: links de ene kleur, rechts de andere (`Hero` in Dartscheme). */
fun Modifier.gloed(d: Duo, donker: Boolean) = drawBehind {
    val w = size.width
    val h = size.height
    val k = if (donker) 1f else .8f
    vlek(d.a, .62f * k, w * .12f, h * .1f, w * .62f)
    vlek(d.b, .56f * k, w * .95f, h * .55f, w * .62f)
    vlek(lerp(d.a, d.b, .5f), .2f * k, w * .45f, h * 1.1f, w * .5f)
}

/** Een zachte gloed boven aan een scherm of paneel, die naar beneden oplost. */
fun Modifier.hemel(a: Color, b: Color, hoog: Dp, donker: Boolean) = drawBehind {
    val h = hoog.toPx()
    val k = if (donker) .55f else .38f
    fun half(kleur: Color, x: Float, y: Float) = vlek(kleur, k, x, y, h * 1.15f)
    clip(h) { half(a, size.width * .08f, -h * .15f); half(b, size.width * .95f, -h * .05f) }
}

private inline fun DrawScope.clip(h: Float, teken: DrawScope.() -> Unit) {
    drawContext.canvas.save()
    drawContext.canvas.clipRect(0f, 0f, size.width, h * 1.2f)
    teken()
    drawContext.canvas.restore()
}

/** Een rij die vanaf de zijkanten kleur vangt (`MatchCell` in Dartscheme). */
fun Modifier.randkleur(d: Duo, donker: Boolean, sterkte: Float = 1f) = drawBehind {
    val s = (if (donker) .38f else .24f) * sterkte
    drawRect(Brush.horizontalGradient(
        0f to d.a.copy(alpha = s), .2f to d.a.copy(alpha = s * .55f), .52f to d.a.copy(alpha = 0f),
        .53f to d.b.copy(alpha = 0f), .85f to d.b.copy(alpha = s * .4f), 1f to d.b.copy(alpha = s * .75f),
    ))
}

/** Een vol verloop voor blokken met witte letters; iets donkerder, zodat de tekst goed leesbaar blijft. */
fun vol(d: Duo, donker: Boolean): Brush {
    val zwart = if (donker) .2f else .12f
    return Brush.linearGradient(listOf(lerp(d.a, Color.Black, zwart), lerp(lerp(d.a, d.b, .6f), Color.Black, zwart + .04f)))
}

/** Groep uit Dartscheme: een rustig vlak met ronde hoeken. */
@Composable
fun Kaart(modifier: Modifier = Modifier, hoek: Dp = 22.dp, inhoud: @Composable BoxScope.() -> Unit) {
    val p = LocalPalet.current
    Box(modifier.clip(RoundedCornerShape(hoek)).drawBehind { drawRect(p.vlak, Offset.Zero, Size(size.width, size.height)) }, Alignment.TopStart, content = inhoud)
}
