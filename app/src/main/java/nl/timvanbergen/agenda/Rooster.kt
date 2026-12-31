package nl.timvanbergen.agenda

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import nl.timvanbergen.agenda.ui.*
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

private const val SNAP = 15

private val NUL: LocalDate = LocalDate.of(1970, 1, 5) // een maandag

internal fun paginaVan(w: Weergave, d: LocalDate): Int = when (w) {
    Weergave.Dag -> ChronoUnit.DAYS.between(NUL, d).toInt()
    Weergave.Week -> ChronoUnit.WEEKS.between(NUL, d.weekBegin).toInt()
    else -> ChronoUnit.MONTHS.between(NUL.withDayOfMonth(1), d.withDayOfMonth(1)).toInt()
}

internal fun dagVan(w: Weergave, p: Int): LocalDate = when (w) {
    Weergave.Dag -> NUL.plusDays(p.toLong())
    Weergave.Week -> NUL.plusWeeks(p.toLong())
    else -> NUL.withDayOfMonth(1).plusMonths(p.toLong())
}

/** Bladeren door dagen, weken of maanden; vegen en de knoppen bovenin sturen dezelfde dag aan. */
@Composable
fun Kalenderblad(stand: Agendastand, w: Weergave, strook: Boolean = true) {
    val pager = rememberPagerState(paginaVan(w, stand.dag)) { 60_000 }
    var stuurt by remember { mutableStateOf(false) }
    val tril = rememberTril()
    LaunchedEffect(stand.dag) {
        val doel = paginaVan(w, stand.dag)
        if (doel == pager.currentPage) return@LaunchedEffect
        stuurt = true
        try { if (abs(doel - pager.currentPage) <= 4) pager.animateScrollToPage(doel) else pager.scrollToPage(doel) } finally { stuurt = false }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { p ->
            if (!stuurt && p != paginaVan(w, stand.dag)) {
                val verschil = (p - paginaVan(w, stand.dag)).toLong()
                tril(Tril.Tik)
                stand.blader(if (w == Weergave.Week) stand.dag.plusWeeks(verschil) else dagVan(w, p))
            }
        }
    }
    val d = LocalDensity.current
    val scroll = rememberScrollState(with(d) { (stand.uurHoogte.dp * if (stand.vandaag in stukDagen(w, stand.dag)) (LocalDateTime.now().hour - 2).coerceAtLeast(0) else 7).roundToPx() })
    Column(Modifier.fillMaxSize()) {
        if (w == Weergave.Dag && strook) Weekstrook(stand)
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, key = { it }) { p ->
            val dag = dagVan(w, p)
            if (w == Weergave.Maand) Maandblad(stand, dag)
            else Tijdblad(stand, if (w == Weergave.Dag) listOf(dag) else List(7) { dag.plusDays(it.toLong()) }, scroll)
        }
    }
}

private fun stukDagen(w: Weergave, d: LocalDate) = if (w == Weergave.Dag) d..d else d.weekBegin..d.weekBegin.plusDays(6)

/** De week boven de dagweergave; vegen gaat een week verder en houdt dezelfde weekdag vast. */
@Composable
private fun Weekstrook(stand: Agendastand) {
    val p = LocalPalet.current
    val pager = rememberPagerState(paginaVan(Weergave.Week, stand.dag)) { 60_000 }
    var stuurt by remember { mutableStateOf(false) }
    LaunchedEffect(stand.dag) {
        val doel = paginaVan(Weergave.Week, stand.dag)
        if (doel == pager.currentPage) return@LaunchedEffect
        stuurt = true
        try { if (abs(doel - pager.currentPage) <= 3) pager.animateScrollToPage(doel) else pager.scrollToPage(doel) } finally { stuurt = false }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { n ->
            val verschil = (n - paginaVan(Weergave.Week, stand.dag)).toLong()
            if (!stuurt && verschil != 0L) stand.blader(stand.dag.plusWeeks(verschil))
        }
    }
    HorizontalPager(pager, Modifier.fillMaxWidth().padding(bottom = 8.dp), key = { it }) { n ->
        val begin = dagVan(Weergave.Week, n)
        val lijst = stand.zichtbaar(stand.afspraken(Weergave.Dag, begin))
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            for (i in 0L..6L) {
                val d = begin.plusDays(i)
                val aan = d == stand.dag
                val nu = d == stand.vandaag
                val kleuren = lijst.filter { it.op(d) }.mapNotNull { stand.kalender(it.kalender)?.kleur }.distinct().take(3)
                Column(
                    Modifier.weight(1f).druk(schaal = .92f) { if (!aan) stand.blader(d) }
                        .clearAndSetSemantics { contentDescription = "${d.dag} ${d.dayOfMonth} ${d.maand}"; selected = aan; onClick { stand.blader(d); true } },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Tekst(d.dg, 13, if (nu) p.accentInkt else p.stil, FontWeight.SemiBold, vast = true)
                    Box(Modifier.size(38.dp).background(if (!aan) Color.Transparent else if (nu) p.accent else p.inkt, CircleShape), contentAlignment = Alignment.Center) {
                        Tekst("${d.dayOfMonth}", 19, if (aan) (if (nu) Color.White else p.opInkt) else if (nu) p.accentInkt else p.tekst, FontWeight.SemiBold, letters = Letters.groot, vast = true)
                    }
                    Row(Modifier.height(5.dp), horizontalArrangement = Arrangement.spacedBy(2.5.dp)) { kleuren.forEach { Box(Modifier.size(5.dp).background(it, CircleShape)) } }
                }
            }
        }
    }
}

// ---------- Dag en week ----------

/** Wat er wordt versleept: het hele blok, of alleen de onderrand ([rek]). */
private class Sleep(val a: Afspraak, val rek: Boolean, val greep: Float, val dag: LocalDate, x: Float, y: Float) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var begin: LocalDateTime by mutableStateOf(a.begin)
    var eind: LocalDateTime by mutableStateOf(a.eind)
}

private fun leegBlok(van: LocalDateTime) = Afspraak(-1, 0, "", true, "Nieuwe afspraak", "", "", false, van, van.plusMinutes(30), false)

private fun minuten(van: LocalDate, t: LocalDateTime) = ChronoUnit.MINUTES.between(van.atStartOfDay(), t).toInt()

@Composable
private fun Tijdblad(stand: Agendastand, dagen: List<LocalDate>, scroll: ScrollState) {
    val p = LocalPalet.current
    val week = dagen.size > 1
    val goot = if (week) 34.dp else 50.dp
    val w = if (week) Weergave.Week else Weergave.Dag
    val lijst = stand.zichtbaar(stand.afspraken(w, dagen[0]))
    val hele = lijst.filter { it.heleDag && dagen.any(it::op) }
    val banen = remember(hele, dagen) { if (week) weekbanen(hele, dagen[0]) else listOf(hele) }
    Column(Modifier.fillMaxSize()) {
        if (week) Row(Modifier.padding(start = goot, bottom = 6.dp)) {
            dagen.forEach { d ->
                val nu = d == stand.vandaag
                Column(
                    Modifier.weight(1f).druk(schaal = .92f, label = "Dag openen") { stand.naarDag(d) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp),
                ) {
                    Tekst(d.dg, 13, if (nu) p.accentInkt else p.stil, FontWeight.SemiBold, vast = true)
                    Box(Modifier.size(34.dp).background(if (nu) p.accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                        Tekst("${d.dayOfMonth}", 18, if (nu) Color.White else p.tekst, FontWeight.SemiBold, letters = Letters.groot, vast = true)
                    }
                }
            }
        }
        // Hele dagen; op de lege ruimte tikken maakt een nieuwe.
        Row(Modifier.fillMaxWidth().heightIn(min = 20.dp).padding(bottom = 4.dp, end = if (week) 0.dp else 10.dp)) {
            Box(Modifier.width(goot).padding(top = 3.dp, end = 6.dp), contentAlignment = Alignment.TopEnd) {
                if (hele.isNotEmpty() && !week) Tekst("hele\ndag", 11, p.stil, uitlijnen = TextAlign.End, regel = 1.1f, vast = true)
            }
            dagen.forEachIndexed { k, d ->
                BoxWithConstraints(Modifier.weight(1f).heightIn(min = 18.dp).pointerInput(d) { detectTapGestures { stand.nieuw(d.atTime(9, 0), heleDag = true) } }) {
                    val cel = maxWidth
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        banen[k].forEach { a ->
                            if (a == null) Spacer(Modifier.height(20.dp))
                            else if (week) Loper(a, stand.kalender(a.kalender)!!.kleur, d, cel, 20.dp, Modifier.druk { stand.openen(a.id, a.key, a) }, 12)
                            else Box(
                                Modifier.fillMaxWidth().druk { stand.openen(a.id, a.key, a) }.background(vol(duo(stand.kalender(a.kalender)!!.kleur), p.donker), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 5.dp)
                            ) { Tekst(a.naam, 14, Color.White, FontWeight.SemiBold, regels = 1) }
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.lijn))
        Uren(stand, dagen, lijst, scroll, goot)
    }
}

@Composable
private fun Uren(stand: Agendastand, dagen: List<LocalDate>, lijst: List<Afspraak>, scroll: ScrollState, goot: Dp) {
    val p = LocalPalet.current
    val week = dagen.size > 1
    val UUR = stand.uurHoogte.dp
    val dichtheid = LocalDensity.current
    val scope = rememberCoroutineScope()
    val tril = rememberTril()
    val uurPx = with(dichtheid) { UUR.toPx() }
    val gootPx = with(dichtheid) { goot.toPx() }
    val rechts = if (week) 0.dp else 10.dp
    val rechtsPx = with(dichtheid) { rechts.toPx() }
    val blokken = remember(lijst, dagen) { dagen.map { indelen(lijst, it) } }
    val nuBlokken by rememberUpdatedState(blokken)
    var sleep by remember { mutableStateOf<Sleep?>(null) }
    var kijkHoogte by remember { mutableIntStateOf(0) }
    val onderPx = with(dichtheid) { balkRuimte().toPx() }
    val nu = rememberKlok()
    // De nieuwe afspraak die in het blaadje onderin wordt ingevuld, staat ook al in het rooster.
    val nieuwe = stand.formulier?.takeIf { it.id == null && it.meer == null && !it.heleDag }

    // De vinger staat op (x, y) in het zichtbare vak; de tijd volgt uit waar het rooster dan staat.
    fun volg(s: Sleep, breed: Float) {
        val yy = s.y + scroll.value
        val was = s.begin to s.eind
        val kolom = ((s.x - gootPx) / ((breed - gootPx) / dagen.size)).toInt().coerceIn(0, dagen.size - 1)
        fun snap(px: Float) = (px / uurPx * 60 / SNAP).roundToInt() * SNAP
        if (s.rek) {
            val van = minuten(s.dag, s.begin).coerceAtLeast(0)
            s.eind = s.dag.atStartOfDay().plusMinutes(snap(yy).coerceIn(van + SNAP, 1440).toLong())
        } else {
            val duur = Duration.between(s.a.begin, s.a.eind)
            val min = snap(yy - s.greep).coerceIn(0, 1440 - minOf(duur.toMinutes().toInt().coerceAtLeast(SNAP), 1440 - SNAP))
            s.begin = dagen[kolom].atStartOfDay().plusMinutes(min.toLong())
            s.eind = s.begin.plus(duur)
        }
        if (was != s.begin to s.eind) tril(Tril.Tik)
    }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().onSizeChanged { kijkHoogte = it.height }) {
        val breed = constraints.maxWidth - rechtsPx
        // In de dagweergave blijft er rechts wat lucht.
        val vak = (maxWidth - goot - rechts) / dagen.size
        LaunchedEffect(sleep) {
            val s = sleep ?: return@LaunchedEffect
            val zone = with(dichtheid) { 60.dp.toPx() }
            while (true) {
                withFrameNanos { }
                val v = if (s.y < zone) -minOf(14f, (zone - s.y) / 6) else if (s.y > kijkHoogte - onderPx - 20) minOf(14f, (s.y - (kijkHoogte - onderPx - 20)) / 6) else 0f
                if (v != 0f && scroll.scrollBy(v) != 0f) volg(s, breed)
            }
        }
        LaunchedEffect(nieuwe) {
            val f = nieuwe ?: return@LaunchedEffect
            withFrameNanos { }; withFrameNanos { }
            if (f.begin.toLocalDate() in dagen) scroll.animateScrollTo(((minuten(f.begin.toLocalDate(), f.begin) / 60f - 1.2f) * uurPx).roundToInt().coerceAtLeast(0))
        }
        Column(Modifier.fillMaxSize().vervaag(scroll, onder = balkRuimte()).pointerInput(Unit) {
            // Met twee vingers de uren hoger of lager maken; wat ertussen zit blijft op zijn plek.
            awaitEachGesture {
                awaitFirstDown(false, PointerEventPass.Initial)
                var bezig = false
                do {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.count { it.pressed } >= 2) {
                        bezig = true
                        val y = e.calculateCentroid(false).y
                        val oud = stand.uurHoogte
                        stand.zoom(oud * e.calculateZoom())
                        val k = stand.uurHoogte / oud
                        if (k != 1f) scope.launch { val doel = (scroll.value + y) * k - y; withFrameNanos { }; scroll.scrollTo(doel.roundToInt()) }
                        e.changes.forEach { it.consume() }
                    } else if (bezig) e.changes.forEach { it.consume() }
                } while (e.changes.any { it.pressed })
                if (bezig) stand.bewaarZoom()
            }
        }.verticalScroll(scroll)) {
            Box(
                Modifier.fillMaxWidth().height(UUR * 24)
                    .pointerInput(dagen, breed, uurPx) {
                        detectTapGestures { o ->
                            if (o.x < gootPx) return@detectTapGestures
                            val k = ((o.x - gootPx) / ((breed - gootPx) / dagen.size)).toInt().coerceIn(0, dagen.size - 1)
                            tril(Tril.Tik)
                            val b = raak(nuBlokken[k], (o.x - gootPx) / ((breed - gootPx) / dagen.size) - k, o.y, uurPx, 20.dp.toPx())
                            if (b != null) stand.openen(b.a.id, b.a.key, b.a)
                            else stand.nieuw(dagen[k].atStartOfDay().plusMinutes((floor(o.y / uurPx * 2) * 30).toLong().coerceAtMost(23 * 60 + 30)))
                        }
                    }
                    .pointerInput(dagen, breed, uurPx) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { o ->
                                val k = ((o.x - gootPx) / ((breed - gootPx) / dagen.size)).toInt().coerceIn(0, dagen.size - 1)
                                val b = if (o.x < gootPx) null else raak(nuBlokken[k], (o.x - gootPx) / ((breed - gootPx) / dagen.size) - k, o.y, uurPx, 20.dp.toPx())
                                if (b != null && b.a.schrijven) {
                                    tril(Tril.Lang)
                                    val top = b.van / 60f * uurPx
                                    val onder = top + maxOf((b.tot - b.van) / 60f * uurPx, 20.dp.toPx())
                                    val rek = o.y > onder - 16.dp.toPx() && onder - top > 30.dp.toPx() && b.a.eind <= dagen[k].plusDays(1).atStartOfDay()
                                    sleep = Sleep(b.a, rek, o.y - top, dagen[k], o.x, o.y - scroll.value)
                                } else if (b == null && o.x >= gootPx) {
                                    // Vasthouden op een leeg stuk en slepen: meteen een nieuwe met de goede lengte.
                                    tril(Tril.Lang)
                                    val van = dagen[k].atStartOfDay().plusMinutes((floor(o.y / uurPx * 2) * 30).toLong().coerceAtMost(23 * 60 + 30))
                                    sleep = Sleep(leegBlok(van), true, 0f, dagen[k], o.x, o.y - scroll.value)
                                }
                            },
                            onDrag = { c, _ ->
                                sleep?.let { s -> c.consume(); s.x = c.position.x; s.y = c.position.y - scroll.value; volg(s, breed) }
                            },
                            onDragEnd = { sleep?.let { s -> sleep = null; if (s.a.id < 0) stand.nieuw(s.begin, tot = s.eind) else stand.verplaats(s.a, s.begin, s.eind) } },
                            onDragCancel = { sleep = null },
                        )
                    }
                    .drawBehind {
                        val dun = 1.dp.toPx()
                        for (u in 1..23) drawLine(p.lijn, Offset(gootPx, u * uurPx), Offset(size.width, u * uurPx), dun)
                        if (week) for (k in 1 until dagen.size) {
                            val x = gootPx + (size.width - gootPx) / dagen.size * k
                            drawLine(p.lijn, Offset(x, 0f), Offset(x, size.height), dun)
                        }
                    }
            ) {
                for (u in 1..23) Tekst(if (week) "$u" else "$u:00", 12, p.stil, FontWeight.Medium, Modifier.offset(y = UUR * u - 8.dp).width(goot - 8.dp), uitlijnen = TextAlign.End, vast = true, tabel = true)
                blokken.forEachIndexed { k, rij ->
                    rij.forEach { b ->
                        val deel = vak / b.kolommen
                        Blokje(stand, b.a, week, (UUR * ((b.tot - b.van) / 60f) - 2.dp).coerceAtLeast(20.dp), b.a.begin, b.a.eind,
                            Modifier.offset(goot + vak * k + deel * b.kolom + 1.5.dp, UUR * (b.van / 60f) + 1.dp).width(deel - 3.dp)
                                .graphicsLayer { alpha = if (sleep?.a?.occ == b.a.occ) .25f else 1f })
                    }
                    if (dagen[k] == stand.vandaag) {
                        val y = UUR * ((nu.hour * 60 + nu.minute) / 60f)
                        Box(Modifier.offset(goot + vak * k - 4.dp, y - 5.dp).size(10.dp).background(Rood, CircleShape))
                        Box(Modifier.offset(goot + vak * k, y - 1.dp).size(vak, 2.dp).background(Rood))
                    }
                }
                nieuwe?.let { f ->
                    val k = dagen.indexOf(f.begin.toLocalDate())
                    if (k >= 0) {
                        val van = minuten(dagen[k], f.begin)
                        val tot = minuten(dagen[k], f.eind).coerceIn(van, 1440)
                        val kleur = stand.kalender(f.kalender)?.kleur ?: p.accent
                        Box(
                            Modifier.offset(goot + vak * k + 1.5.dp, UUR * (van / 60f) + 1.dp).width(vak - 3.dp).height((UUR * ((tot - van) / 60f) - 2.dp).coerceAtLeast(20.dp))
                                .shadow(12.dp, RoundedCornerShape(10.dp)).background(p.vlak, RoundedCornerShape(10.dp)).background(kleur.copy(alpha = .28f), RoundedCornerShape(10.dp))
                                .border(2.dp, kleur, RoundedCornerShape(10.dp)).padding(horizontal = if (week) 4.dp else 11.dp, vertical = 5.dp)
                        ) { if (tot - van >= 25) Tekst(f.titel.ifEmpty { "Nieuw" }, if (week) 11 else 15, p.tekst, FontWeight.SemiBold, regels = 1, regel = 1.2f) }
                    }
                }
                sleep?.let { s ->
                    val dag = s.begin.toLocalDate()
                    val k = if (s.rek) dagen.indexOf(s.dag) else dagen.indexOf(dag)
                    if (k >= 0) {
                        val van = minuten(dagen[k], s.begin).coerceIn(0, 1440)
                        val tot = minuten(dagen[k], s.eind).coerceIn(van, 1440)
                        Blokje(stand, s.a, week, (UUR * ((tot - van) / 60f) - 2.dp).coerceAtLeast(20.dp), s.begin, s.eind,
                            Modifier.offset(goot + vak * k + 1.5.dp, UUR * (van / 60f) + 1.dp).width(vak - 3.dp)
                                .graphicsLayer { scaleX = 1.02f; scaleY = 1.02f }.shadow(16.dp, RoundedCornerShape(10.dp)))
                    }
                }
            }
            Spacer(Modifier.height(if (nieuwe != null) this@BoxWithConstraints.maxHeight * .7f else balkRuimte()))
        }
    }
}

private val Rood = Color(0xFFFF3B30)

/** Welk blok ligt onder de vinger? [x] is het deel van de kolom, [y] de hoogte in pixels. */
private fun raak(blokken: List<Blok>, x: Float, y: Float, uur: Float, minstens: Float): Blok? = blokken.lastOrNull {
    val top = it.van / 60f * uur
    y >= top && y <= top + maxOf((it.tot - it.van) / 60f * uur, minstens) && x >= it.kolom.toFloat() / it.kolommen && x <= (it.kolom + 1f) / it.kolommen
}

@Composable
private fun Blokje(stand: Agendastand, a: Afspraak, week: Boolean, hoog: Dp, begin: LocalDateTime, eind: LocalDateTime, modifier: Modifier) {
    val p = LocalPalet.current
    val kleur = stand.kalender(a.kalender)?.kleur ?: if (a.id < 0) p.accent else return
    val vul = remember(kleur, p.donker) { vol(duo(kleur), p.donker) }
    val vorm = RoundedCornerShape(if (week) 7.dp else 10.dp)
    val kort = hoog < 42.dp
    val tijd = if (week && !kort) begin.hm() else "${begin.hm()} – ${eind.hm()}" + if (a.locatie.isNotEmpty() && !week) " · ${a.locatie}" else ""
    val voorbij = eind <= LocalDateTime.now()
    Box(
        modifier.height(hoog).clip(vorm).background(p.bg).graphicsLayer { alpha = if (voorbij) .55f else 1f }.background(vul)
            .clearAndSetSemantics { contentDescription = "${a.naam}, ${begin.hm()} tot ${eind.hm()}"; onClick("Openen") { stand.openen(a.id, a.key, a); true } }
            .padding(horizontal = if (week) 4.dp else 11.dp, vertical = if (kort) 1.dp else if (week) 3.dp else 6.dp),
        contentAlignment = if (kort) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (kort) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Tekst(a.naam, if (week) 11 else 14, Color.White, FontWeight.SemiBold, Modifier.weight(1f, false), regels = 1, regel = 1.15f)
            if (!week) Tekst(tijd, 12, Color.White.copy(alpha = .85f), regels = 1, regel = 1.15f)
        } else Column {
            Tekst(a.naam, if (week) 11 else 15, Color.White, FontWeight.SemiBold, regel = 1.2f, regels = ((hoog.value - 26) / 18).toInt().coerceAtLeast(1))
            Tekst(tijd, if (week) 10 else 13, Color.White.copy(alpha = .85f), regels = 1)
        }
    }
}

// ---------- Maand ----------

private class Maandsleep(val a: Afspraak, val van: Int, x: Float, y: Float) {
    var x by mutableFloatStateOf(x)
    var y by mutableFloatStateOf(y)
    var naar by mutableIntStateOf(van)
}

@Composable
private fun Maandblad(stand: Agendastand, maand: LocalDate) {
    val p = LocalPalet.current
    val begin = maand.weekBegin
    val lijst = stand.zichtbaar(stand.afspraken(Weergave.Maand, maand)).sortedWith(compareBy({ !it.heleDag }, { it.begin }))
    val weken = if (begin.plusDays(28).month != maand.month) 4 else if (begin.plusDays(35).month != maand.month) 5 else 6
    val perDag = remember(lijst, begin) { List(6) { w -> weekbanen(lijst, begin.plusWeeks(w.toLong())) }.flatten() }
    val nuPerDag by rememberUpdatedState(perDag)
    val d = LocalDensity.current
    val tril = rememberTril()
    var sleep by remember { mutableStateOf<Maandsleep?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            DG.forEach { Tekst(it, 13, p.stil, FontWeight.SemiBold, Modifier.weight(1f), uitlijnen = TextAlign.Center, vast = true) }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val rij = ((maxHeight - balkRuimte() + 14.dp) / weken).coerceAtLeast(82.dp)
            val kop = 34.dp
            val chip = 19.dp
            val passen = ((rij - kop) / chip).toInt().coerceAtLeast(2)
            val vakPx = constraints.maxWidth / 7f
            val ruim = maxWidth / 7 > 84.dp
            val rijPx = with(d) { rij.toPx() }
            fun cel(o: Offset) = (o.y / rijPx).toInt().coerceIn(0, weken - 1) * 7 + (o.x / vakPx).toInt().coerceIn(0, 6)
            fun chipBij(o: Offset, c: Int): Pair<Afspraak?, Boolean> {
                val i = floor((o.y - (c / 7) * rijPx - with(d) { kop.toPx() }) / with(d) { chip.toPx() }).toInt()
                val dezeDag = nuPerDag[c]
                val getoond = if (dezeDag.size > passen) passen - 1 else dezeDag.size
                return if (i < 0) null to false else if (i < getoond) dezeDag[i] to false else null to (dezeDag.size > passen && i == getoond)
            }
            val scroll = rememberScrollState()
            Box(Modifier.fillMaxSize().vervaag(scroll, onder = balkRuimte()).verticalScroll(scroll)) {
                Column(
                    Modifier.fillMaxWidth()
                        .pointerInput(maand, rijPx, passen) {
                            detectTapGestures { o ->
                                val c = cel(o)
                                val dag = begin.plusDays(c.toLong())
                                tril(Tril.Tik)
                                stand.dagblad = dag
                            }
                        }
                        .pointerInput(maand, rijPx, passen) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { o ->
                                    val c = cel(o)
                                    val a = chipBij(o, c).first
                                    if (a != null && a.schrijven) { tril(Tril.Lang); sleep = Maandsleep(a, c, o.x, o.y) }
                                },
                                onDrag = { c, _ ->
                                    sleep?.let { s ->
                                        c.consume()
                                        s.x = c.position.x; s.y = c.position.y
                                        val n = cel(c.position)
                                        if (n != s.naar) { s.naar = n; tril(Tril.Tik) }
                                    }
                                },
                                onDragEnd = {
                                    sleep?.let { s -> sleep = null; val n = (s.naar - s.van).toLong(); if (n != 0L) stand.verplaats(s.a, s.a.begin.plusDays(n), s.a.eind.plusDays(n)) }
                                },
                                onDragCancel = { sleep = null },
                            )
                        }
                ) {
                    for (r in 0 until weken) Row(Modifier.fillMaxWidth().height(rij)) {
                        for (k in 0 until 7) {
                            val i = r * 7 + k
                            val dag = begin.plusDays(i.toLong())
                            val buiten = dag.month != maand.month
                            val nu = dag == stand.vandaag
                            val af = perDag[i]
                            Column(
                                Modifier.weight(1f).fillMaxHeight()
                                    .background(if (sleep?.naar == i) p.accentZacht else Color.Transparent)
                                    .drawBehind { drawLine(p.lijn, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
                                    .clearAndSetSemantics {
                                        contentDescription = "${dag.dag} ${dag.dayOfMonth} ${dag.maand}" + if (af.all { it == null }) "" else ", " + af.filterNotNull().joinToString { it.naam }
                                        onClick("Dag openen") { stand.dagblad = dag; true }
                                    }
                                    .graphicsLayer { alpha = if (buiten) .38f else 1f }
                            ) {
                                Box(Modifier.height(kop).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(27.dp).background(if (nu) p.accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                                        Tekst("${dag.dayOfMonth}", 15, if (nu) Color.White else p.tekst, FontWeight.SemiBold, letters = Letters.groot, vast = true)
                                    }
                                }
                                val tonen = if (af.size > passen) passen - 1 else af.size
                                af.take(tonen).forEach { a ->
                                    val m = Modifier.graphicsLayer { alpha = if (a != null && sleep?.a?.occ == a.occ) .3f else 1f }
                                    if (a == null) Spacer(Modifier.height(chip))
                                    else if (a.balk) Loper(a, stand.kalender(a.kalender)!!.kleur, dag, with(d) { vakPx.toDp() }, 17.dp, m.padding(bottom = 2.dp), 11)
                                    else Maandchip(a, stand.kalender(a.kalender)!!.kleur, m, ruim)
                                }
                                if (af.size > passen) Box(Modifier.height(chip).padding(start = 3.dp), contentAlignment = Alignment.CenterStart) {
                                    Tekst("+${af.drop(tonen).count { it != null }}", 12, p.stil, FontWeight.Bold, regels = 1, vast = true)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(balkRuimte() - 14.dp))
                }
                sleep?.let { s ->
                    Maandchip(s.a, stand.kalender(s.a.kalender)!!.kleur, Modifier
                        .offset { IntOffset((s.x - vakPx / 2).roundToInt(), (s.y - 34.dp.toPx()).roundToInt()) }
                        .width(with(d) { vakPx.toDp() } + 20.dp).shadow(12.dp, RoundedCornerShape(5.dp)))
                }
            }
        }
    }
}

/**
 * Eén dag van een balk die over meer dagen loopt. Elke dag tekent zijn eigen stuk van hetzelfde
 * verloop en dezelfde tekst, zodat het samen één balk lijkt.
 */
@Composable
private fun Loper(a: Afspraak, kleur: Color, dag: LocalDate, cel: Dp, hoog: Dp, modifier: Modifier, letter: Int) {
    val p = LocalPalet.current
    val week = dag.weekBegin
    val eerste = maxOf(a.begin.toLocalDate(), week)
    val laatste = minOf(a.eind.minusNanos(1).toLocalDate(), week.plusDays(6))
    val k = ChronoUnit.DAYS.between(eerste, dag).toInt()
    val n = ChronoUnit.DAYS.between(eerste, laatste).toInt() + 1
    val celPx = with(LocalDensity.current) { cel.toPx() }
    val l = if (dag == a.begin.toLocalDate()) 6.dp else 0.dp
    val r = if (dag == a.eind.minusNanos(1).toLocalDate()) 6.dp else 0.dp
    val vul = remember(kleur, p.donker, k, n, celPx) {
        val d = duo(kleur)
        val zwart = if (p.donker) .2f else .12f
        Brush.horizontalGradient(listOf(lerp(d.a, Color.Black, zwart), lerp(lerp(d.a, d.b, .6f), Color.Black, zwart + .04f)), -k * celPx, (n - k) * celPx)
    }
    Box(
        modifier.fillMaxWidth().height(hoog).padding(start = if (l > 0.dp) 1.5.dp else 0.dp, end = if (r > 0.dp) 1.5.dp else 0.dp)
            .clip(RoundedCornerShape(l, r, r, l)).background(vul),
        contentAlignment = Alignment.CenterStart,
    ) {
        Tekst(a.naam, letter, Color.White, FontWeight.SemiBold, Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset(x = 5.dp - cel * k).width(cel * n - 10.dp), regels = 1, regel = 1.1f, vast = true)
    }
}

/** Een losse afspraak in de maand, of de balk die je aan het verslepen bent. */
@Composable
private fun Maandchip(a: Afspraak, kleur: Color, modifier: Modifier, tijd: Boolean = false) {
    val p = LocalPalet.current
    Box(
        modifier.fillMaxWidth().height(19.dp).padding(start = 1.5.dp, end = 1.5.dp, bottom = 2.dp)
            .background(p.bg, RoundedCornerShape(5.dp)).background(kleur.copy(alpha = if (p.donker) .42f else .2f), RoundedCornerShape(5.dp)).padding(horizontal = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        androidx.compose.foundation.text.BasicText(if (tijd && !a.heleDag) "${a.begin.hm()}  ${a.naam}" else a.naam, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
            style = stijl(11, p.tekst, FontWeight.SemiBold, regel = 1.1f).let { it.copy(fontSize = it.fontSize / LocalDensity.current.fontScale) })
    }
}
