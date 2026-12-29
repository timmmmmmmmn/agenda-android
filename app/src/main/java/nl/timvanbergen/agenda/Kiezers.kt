package nl.timvanbergen.agenda

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.ui.*
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val EERSTE: LocalDate = LocalDate.of(1970, 1, 1)
private fun maandNr(d: LocalDate) = ChronoUnit.MONTHS.between(EERSTE, d.withDayOfMonth(1)).toInt()

/** Een kleine maand om een dag in aan te wijzen; opzij vegen gaat naar een andere maand. */
@Composable
fun Maandkiezer(
    gekozen: LocalDate,
    vandaag: LocalDate,
    modifier: Modifier = Modifier,
    /** Kleuren van de stipjes onder een dag. */
    stippen: (LocalDate) -> List<Color> = { emptyList() },
    opMaand: (LocalDate) -> Unit = {},
    kopregel: Boolean = false,
    kies: (LocalDate) -> Unit,
) {
    val p = LocalPalet.current
    val pager = rememberPagerState(maandNr(gekozen)) { 2400 }
    val scope = rememberCoroutineScope()
    LaunchedEffect(gekozen) { val n = maandNr(gekozen); if (n != pager.currentPage) { if (abs(n - pager.currentPage) < 4) pager.animateScrollToPage(n) else pager.scrollToPage(n) } }
    LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { opMaand(EERSTE.plusMonths(it.toLong())) } }
    Column(modifier) {
        if (kopregel) Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            val m = EERSTE.plusMonths(pager.currentPage.toLong())
            Tekst("${m.maand.hoofd()} ${m.year}", 16, dikte = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            RondeKnop(Iconen.left, "Vorige maand", maat = 36.dp, vul = Color.Transparent) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
            RondeKnop(Iconen.right, "Volgende maand", maat = 36.dp, vul = Color.Transparent) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp)) {
            DG.forEach { Tekst(it, 12, p.stil, FontWeight.Medium, Modifier.weight(1f), uitlijnen = TextAlign.Center, vast = true) }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth(), beyondViewportPageCount = 1) { n ->
            val maand = EERSTE.plusMonths(n.toLong())
            val begin = maand.weekBegin
            Column(Modifier.fillMaxWidth()) {
                for (w in 0L until 6L) Row(Modifier.fillMaxWidth().height(42.dp)) {
                    for (k in 0L until 7L) {
                        val d = begin.plusDays(w * 7 + k)
                        if (d.month != maand.month) { Spacer(Modifier.weight(1f)); continue }
                        val aan = d == gekozen
                        val nu = d == vandaag
                        Column(
                            Modifier.weight(1f).fillMaxHeight().druk(schaal = .88f) { kies(d) }
                                .clearAndSetSemantics { contentDescription = "${d.dag} ${d.dayOfMonth} ${d.maand}"; selected = aan; onClick { kies(d); true } },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.size(32.dp).background(if (aan) (if (nu) p.accent else p.inkt) else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                                Tekst("${d.dayOfMonth}", 16, if (aan) (if (nu) Color.White else p.opInkt) else if (nu) p.accentInkt else p.tekst, if (aan || nu) FontWeight.Bold else FontWeight.Medium, letters = Letters.groot, vast = true)
                            }
                            Row(Modifier.padding(top = 2.dp).height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                                stippen(d).forEach { Box(Modifier.size(5.dp).background(it, CircleShape)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** De twaalf maanden van een jaar, elk in de eigen kleuren. */
@Composable
fun Jaarkiezer(gekozen: LocalDate, vandaag: LocalDate, modifier: Modifier = Modifier, kies: (LocalDate) -> Unit) {
    val p = LocalPalet.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(gekozen.year - 1970) { 200 }
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Tekst("${1970 + pager.currentPage}", 18, dikte = FontWeight.Bold, letters = Letters.groot, modifier = Modifier.weight(1f))
            RondeKnop(Iconen.left, "Vorig jaar", maat = 36.dp, vul = Color.Transparent) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
            RondeKnop(Iconen.right, "Volgend jaar", maat = 36.dp, vul = Color.Transparent) { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }
        }
        HorizontalPager(pager, Modifier.fillMaxWidth()) { n ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0 until 3) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (k in 0 until 4) {
                        val m = LocalDate.of(1970 + n, r * 4 + k + 1, 1)
                        val aan = m == gekozen.withDayOfMonth(1)
                        Kaart(Modifier.weight(1f).height(46.dp).druk(schaal = .94f) { kies(m) }, 14.dp) {
                            Box(Modifier.fillMaxSize().then(if (aan) Modifier.background(vol(seizoen(m), p.donker)) else Modifier.randkleur(seizoen(m), p.donker, .8f)), contentAlignment = Alignment.Center) {
                                Tekst(m.mnd, 15, if (aan) Color.White else if (m == vandaag.withDayOfMonth(1)) p.accentInkt else p.tekst, FontWeight.SemiBold, vast = true)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- Tijd ----------

private val RIJ = 40.dp

/** Houdt de rest van het scherm stil als je aan een wiel draait. */
private object Vast : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = available
    override suspend fun onPostFling(consumed: Velocity, available: Velocity) = available
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wiel(waarden: List<Int>, gekozen: Int, label: String, modifier: Modifier, kies: (Int) -> Unit) {
    val p = LocalPalet.current
    val rondes = 200
    val n = waarden.size
    val begin = remember { n * (rondes / 2) + waarden.indexOf(gekozen).coerceAtLeast(0) }
    val lijst = rememberLazyListState(begin)
    val tril = rememberTril()
    val scope = rememberCoroutineScope()
    val nuKies by rememberUpdatedState(kies)
    val nuGekozen by rememberUpdatedState(gekozen)
    val midden by remember { derivedStateOf { lijst.firstVisibleItemIndex + if (lijst.firstVisibleItemScrollOffset > (lijst.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1) / 2) 1 else 0 } }
    LaunchedEffect(lijst) {
        var eerste = true
        snapshotFlow { midden }.collect { m ->
            if (eerste) { eerste = false; return@collect }
            tril(Tril.Tik)
            waarden[m % n].let { if (it != nuGekozen) nuKies(it) }
        }
    }
    // Van buitenaf gewijzigd (een duur gekozen, een blok verschoven): meedraaien.
    LaunchedEffect(gekozen) {
        if (!lijst.isScrollInProgress && waarden[midden % n] != gekozen) {
            val i = waarden.indexOf(gekozen)
            if (i >= 0) lijst.scrollToItem(midden - midden % n + i)
        }
    }
    LazyColumn(
        modifier.height(RIJ * 5).nestedScroll(Vast).clearAndSetSemantics { contentDescription = "$label $gekozen" }, lijst,
        contentPadding = PaddingValues(vertical = RIJ * 2), flingBehavior = rememberSnapFlingBehavior(lijst), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        items(n * rondes) { i ->
            val ver = abs(i - midden)
            Box(Modifier.fillMaxWidth().height(RIJ).druk(schaal = .92f) { scope.launch { lijst.animateScrollToItem(i) } }.graphicsLayer { alpha = when (ver) { 0 -> 1f; 1 -> .5f; else -> .22f } }, contentAlignment = Alignment.Center) {
                Tekst("%02d".format(waarden[i % n]), 24, p.tekst, if (ver == 0) FontWeight.SemiBold else FontWeight.Normal, letters = Letters.groot, vast = true, tabel = true)
            }
        }
    }
}

/** Twee wielen, uren en minuten per vijf. */
@Composable
fun Tijdkiezer(tijd: LocalTime, modifier: Modifier = Modifier, kies: (LocalTime) -> Unit) {
    val p = LocalPalet.current
    val nu by rememberUpdatedState(tijd)
    val minuten = remember { ((0..55 step 5) + tijd.minute).distinct().sorted() }
    Box(modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.width(190.dp).height(RIJ).background(p.chip, RoundedCornerShape(12.dp)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wiel((0..23).toList(), tijd.hour, "Uur", Modifier.width(80.dp)) { kies(nu.withHour(it)) }
            Tekst(":", 24, dikte = FontWeight.SemiBold, letters = Letters.groot, vast = true)
            Wiel(minuten, tijd.minute, "Minuten", Modifier.width(80.dp)) { kies(nu.withMinute(it)) }
        }
    }
}
