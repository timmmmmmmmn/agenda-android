package nl.timvanbergen.agenda.ui

import android.graphics.BlurMaskFilter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

class Tab(val id: String, val titel: String, val icoon: String)

/** Een veer zoals Slint hem kent: duur in seconden en hoe ver hij doorveert (0 = niet). */
private fun <T> veer(duur: Float, bounce: Float) =
    spring<T>(dampingRatio = 1f - bounce, stiffness = (2f * Math.PI.toFloat() / duur).let { it * it })

/** Hoe hoog de balk met ruimte eronder is; lijsten houden dit onderaan vrij. */
@Composable
fun balkRuimte(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 100.dp

/**
 * De zwevende balk uit Dartscheme: een doorschijnende pil met een lens die naar het gekozen
 * tabblad schuift, en rechts een losse ronde knop. Maten, kleuren en veren komen uit
 * `TabBar` en `LiquidGlass` in Dartscheme (ui/app.slint en ui/theme.slint).
 */
@Composable
fun Balk(
    tabs: List<Tab>,
    actief: String,
    plusLabel: String,
    onTab: (String, Rect) -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalet.current
    val onder = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        // De inhoud loopt onder de balk weg in de achtergrondkleur.
        Box(
            Modifier.fillMaxWidth().height(onder + 110.dp).background(
                Brush.verticalGradient(
                    0f to p.bg.copy(alpha = 0f),
                    .55f to p.bg.copy(alpha = .6f),
                    1f to p.bg.copy(alpha = .9f),
                )
            )
        )
        BoxWithConstraints(Modifier.padding(start = 16.dp, end = 16.dp, bottom = onder + 14.dp).widthIn(max = 460.dp).fillMaxWidth().height(64.dp)) {
            val pil = maxWidth - 64.dp - 12.dp
            val vak = (pil - 8.dp) / tabs.size
            Box(Modifier.width(pil).height(64.dp).glasplaat(p.donker)) {
                val i = tabs.indexOfFirst { it.id == actief }
                val x by animateDpAsState(4.dp + vak * i.coerceAtLeast(0), veer(.42f, .3f), label = "lens")
                if (i >= 0) {
                    Box(
                        Modifier.offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 4.dp.roundToPx()) }
                            .size(vak, 56.dp)
                            .background(if (p.donker) Color.White.copy(alpha = .12f) else Color.Black.copy(alpha = .06f), CircleShape)
                    )
                }
                tabs.forEachIndexed { n, tab ->
                    BalkTab(tab, n == i, Modifier.offset(x = 4.dp + vak * n).size(vak, 64.dp)) { plek -> onTab(tab.id, plek) }
                }
            }
            val bron = remember { MutableInteractionSource() }
            val ingedrukt by bron.collectIsPressedAsState()
            val schaal by animateFloatAsState(if (ingedrukt) .85f else 1f, veer(.42f, .45f), label = "plus")
            val tik = rememberTril()
            Box(
                Modifier.align(Alignment.CenterEnd).size(64.dp).glasplaat(p.donker)
                    .clickable(bron, null, role = Role.Button) { tik(Tril.Tik); onPlus() }
                    .semantics { contentDescription = plusLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icoon(Iconen.plus, 27.dp, p.accentInkt, 2.4f, Modifier.graphicsLayer { scaleX = schaal; scaleY = schaal })
            }
        }
    }
}

@Composable
private fun BalkTab(tab: Tab, gekozen: Boolean, modifier: Modifier, onKlik: (Rect) -> Unit) {
    val p = LocalPalet.current
    val bron = remember { MutableInteractionSource() }
    val ingedrukt by bron.collectIsPressedAsState()
    val schaal by animateFloatAsState(if (ingedrukt) .85f else if (gekozen) 1.08f else 1f, veer(.42f, .45f), label = "tab")
    val tik = rememberTril()
    var plek by remember { mutableStateOf(Rect.Zero) }
    val kleur = if (gekozen) p.accentInkt else p.tekst
    Column(
        modifier
            .onGloballyPositioned { plek = it.boundsInWindow() }
            .selectable(gekozen, bron, null, role = Role.Tab) { tik(Tril.Tik); onKlik(plek) },
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icoon(tab.icoon, 24.dp, kleur, 2f, Modifier.graphicsLayer { scaleX = schaal; scaleY = schaal })
        Tekst(tab.titel, 12, kleur, FontWeight.SemiBold, regels = 1, vast = true)
    }
}

/** `LiquidGlass` uit Dartscheme: schaduw, vulling, rand die van linksboven licht vangt, glans op de bovenrand. */
fun Modifier.glasplaat(donker: Boolean) = drawBehind {
    val r = size.height / 2
    val hoek = CornerRadius(r, r)
    drawIntoCanvas { canvas ->
        val verf = Paint().asFrameworkPaint().apply {
            isAntiAlias = true
            color = Color.Black.copy(alpha = if (donker) .55f else .14f).toArgb()
            maskFilter = BlurMaskFilter(26.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
        }
        val dy = 10.dp.toPx()
        canvas.nativeCanvas.drawRoundRect(0f, dy, size.width, size.height + dy, r, r, verf)
    }
    drawRoundRect(if (donker) Color(28, 28, 30, 219) else Color(250, 250, 252, 224), cornerRadius = hoek)
    // 170 graden: vrijwel recht naar beneden, een tikje schuin.
    val a = Math.toRadians(170.0)
    val richting = Offset(sin(a).toFloat(), -cos(a).toFloat())
    val lengte = (kotlin.math.abs(size.width * richting.x) + kotlin.math.abs(size.height * richting.y)) / 2
    val midden = Offset(size.width / 2, size.height / 2)
    val rand = 1.dp.toPx()
    drawRoundRect(
        Brush.linearGradient(
            0f to Color.White.copy(alpha = if (donker) .30f else .95f),
            .45f to Color.White.copy(alpha = if (donker) .06f else .4f),
            1f to Color.White.copy(alpha = if (donker) .16f else .8f),
            start = midden - richting * lengte,
            end = midden + richting * lengte,
        ),
        topLeft = Offset(rand / 2, rand / 2),
        size = Size(size.width - rand, size.height - rand),
        cornerRadius = CornerRadius(r - rand / 2, r - rand / 2),
        style = androidx.compose.ui.graphics.drawscope.Stroke(rand),
    )
    val links = size.height * .4f
    drawRect(
        Brush.horizontalGradient(
            0f to Color.White.copy(alpha = 0f),
            .5f to Color.White.copy(alpha = if (donker) .35f else 1f),
            1f to Color.White.copy(alpha = 0f),
            startX = links,
            endX = size.width - links,
        ),
        topLeft = Offset(links, rand),
        size = Size(size.width - links * 2, rand),
    )
}

