package nl.timvanbergen.agenda.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Alle kleuren van de app, één set voor licht en één voor donker (zie Thema.kt). */
class Palet(
    val donker: Boolean,
    val bg: Color,
    val vlak: Color,
    /** Achtergrond van een paneel dat over het scherm schuift. */
    val blad: Color,
    val tekst: Color,
    val tekst2: Color,
    val stil: Color,
    val lijn: Color,
    val chip: Color,
    val accent: Color,
    val accentInkt: Color,
    val accentZacht: Color,
    /** De volle knop: vulling en letters. */
    val inkt: Color,
    val opInkt: Color,
    val gevaar: Color,
    val ok: Color,
    val waarschuwing: Color,
)

val LocalPalet = staticCompositionLocalOf<Palet> { error("geen palet") }

// ---------- Trillen ----------

enum class Tril { Tik, Bevestig, Fout, Lang }

fun View.tril(soort: Tril) {
    val nieuw = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    performHapticFeedback(
        when (soort) {
            Tril.Tik -> HapticFeedbackConstants.CLOCK_TICK
            Tril.Bevestig -> if (nieuw) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
            Tril.Fout -> if (nieuw) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
            Tril.Lang -> HapticFeedbackConstants.LONG_PRESS
        }
    )
}

@Composable
fun rememberTril(): (Tril) -> Unit {
    val view = LocalView.current
    return remember(view) { { view.tril(it) } }
}

// ---------- Tekst ----------

@Composable
fun stijl(
    maat: Int,
    kleur: Color = LocalPalet.current.tekst,
    dikte: FontWeight = FontWeight.Normal,
    letters: FontFamily = Letters.ui,
    regel: Float = 1.35f,
    spatie: TextUnit = TextUnit.Unspecified,
    uitlijnen: TextAlign = TextAlign.Unspecified,
    streep: TextDecoration? = null,
    tabel: Boolean = false,
) = TextStyle(
    fontFeatureSettings = if (tabel) "tnum" else null,
    color = kleur,
    fontSize = maat.sp,
    fontWeight = dikte,
    fontFamily = letters,
    lineHeight = regel.em,
    letterSpacing = spatie,
    textAlign = uitlijnen,
    textDecoration = streep,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

@Composable
fun Tekst(
    tekst: String,
    maat: Int = 15,
    kleur: Color = LocalPalet.current.tekst,
    dikte: FontWeight = FontWeight.Normal,
    modifier: Modifier = Modifier,
    letters: FontFamily = Letters.ui,
    regels: Int = Int.MAX_VALUE,
    regel: Float = 1.35f,
    uitlijnen: TextAlign = TextAlign.Unspecified,
    streep: TextDecoration? = null,
    spatie: TextUnit = TextUnit.Unspecified,
    /** Niet meegroeien met de lettergrootte van het toestel, voor vakken met een vaste maat. */
    vast: Boolean = false,
    /** Cijfers even breed, zodat tijden onder elkaar uitlijnen. */
    tabel: Boolean = false,
) {
    var s = stijl(maat, kleur, dikte, letters, regel, spatie, uitlijnen, streep, tabel)
    if (vast) s = s.copy(fontSize = (maat / LocalDensity.current.fontScale).sp)
    BasicText(tekst, modifier, s, maxLines = regels, overflow = TextOverflow.Ellipsis)
}

/** Klein tussenkopje. */
@Composable
fun Kopje(tekst: String, modifier: Modifier = Modifier) =
    Tekst(tekst, 14, LocalPalet.current.stil, FontWeight.SemiBold, modifier)

// ---------- Iconen ----------

private val paden = HashMap<String, Path>()
private fun pad(d: String): Path = paden.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** Een lijn-icoon van 24×24 uit SVG-paddata. */
@Composable
fun Icoon(pad: String, maat: Dp, kleur: Color, dikte: Float = 1.8f, modifier: Modifier = Modifier) {
    val vorm = remember(pad) { pad(pad) }
    Canvas(modifier.size(maat)) {
        scale(size.width / 24f, androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(vorm, kleur, style = Stroke(dikte, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

// ---------- Tikken ----------

/** Klikbaar zonder rimpel: het onderdeel veert een beetje in en de telefoon tikt mee. */
fun Modifier.druk(
    aan: Boolean = true,
    schaal: Float = .97f,
    label: String? = null,
    lang: (() -> Unit)? = null,
    klik: () -> Unit,
): Modifier = composed {
    val bron = remember { MutableInteractionSource() }
    val in_ by bron.collectIsPressedAsState()
    val s by animateFloatAsState(if (in_ && aan) schaal else 1f, tween(if (in_) 70 else 160), label = "druk")
    val tril = rememberTril()
    val basis = graphicsLayer { scaleX = s; scaleY = s }
    if (lang == null) basis.clickable(bron, null, aan, label, Role.Button) { tril(Tril.Tik); klik() }
    else basis.combinedClickable(
        bron, null, aan, label, Role.Button,
        onLongClick = { tril(Tril.Lang); lang() },
        onClick = { tril(Tril.Tik); klik() },
    )
}
