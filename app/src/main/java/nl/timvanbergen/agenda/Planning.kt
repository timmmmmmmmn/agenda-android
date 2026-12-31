package nl.timvanbergen.agenda

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import nl.timvanbergen.agenda.ui.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Wat er in de lijst staat: maandkoppen, de grote kaart van vandaag, en dagen met hun afspraken. */
sealed interface PlanRij {
    val dag: LocalDate
    class Maand(override val dag: LocalDate) : PlanRij
    class Vandaag(override val dag: LocalDate) : PlanRij
    class Dag(override val dag: LocalDate, val afspraken: List<Afspraak>) : PlanRij
}

fun planrijen(lijst: List<Afspraak>, van: LocalDate, tot: LocalDate, vandaag: LocalDate): List<PlanRij> = buildList {
    val perDag = HashMap<LocalDate, MutableList<Afspraak>>()
    for (a in lijst) {
        val eerste = a.begin.toLocalDate()
        var d = maxOf(eerste, van)
        while (d < tot && a.op(d)) {
            // Een lange afspraak met tijden herhaalt zich hooguit een week lang.
            if (d == eerste || d == van || a.heleDag || ChronoUnit.DAYS.between(eerste, d) < 7) perDag.getOrPut(d) { ArrayList() } += a
            d = d.plusDays(1)
        }
    }
    var maand = 0
    var d = van
    while (d < tot) {
        val items = perDag[d]
        if (items != null || d == vandaag) {
            if (d.monthValue != maand && maand != 0) add(PlanRij.Maand(d.withDayOfMonth(1)))
            maand = d.monthValue
            if (d == vandaag) add(PlanRij.Vandaag(d))
            if (items != null) add(PlanRij.Dag(d, items.sortedWith(compareBy({ !it.heleDag }, { it.begin }))))
        }
        d = d.plusDays(1)
    }
}

@Composable
fun rememberKlok(): LocalDateTime {
    var nu by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); nu = LocalDateTime.now() } }
    return nu
}

@Composable
fun Planning(stand: Agendastand, lijst: LazyListState) {
    val p = LocalPalet.current
    val tot = maxOf(stand.planningTot, stand.planningVan.plusDays(1))
    val afspraken = stand.zichtbaar(stand.planning)
    val rijen = remember(afspraken, stand.planningVan, tot, stand.vandaag) { planrijen(afspraken, stand.planningVan, tot, stand.vandaag) }
    val nuRijen by rememberUpdatedState(rijen)
    val nu = rememberKlok()

    // Naar de gevraagde dag zodra die geladen is; is daar niets, dan naar het eerstvolgende.
    LaunchedEffect(stand.spring, rijen) {
        val doel = stand.spring ?: return@LaunchedEffect
        if (stand.planningTot <= stand.planningVan || doel < stand.planningVan || doel >= stand.planningTot) return@LaunchedEffect
        var i = rijen.indexOfFirst { it.dag >= doel && it !is PlanRij.Maand }
        if (i < 0) i = rijen.lastIndex
        if (i > 0 && doel.dayOfMonth == 1 && rijen[i - 1] is PlanRij.Maand) i--
        if (i >= 0) {
            if (kotlin.math.abs(i - lijst.firstVisibleItemIndex) < 12) lijst.animateScrollToItem(i) else lijst.scrollToItem(i)
        }
        stand.dag.let { if (stand.weergave == Weergave.Planning) stand.dag = doel }
        stand.spring = null
    }
    // Aan beide kanten bijladen ruim voordat je bij het einde bent.
    LaunchedEffect(lijst) {
        snapshotFlow { lijst.layoutInfo.let { i -> Triple((i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 6, lijst.firstVisibleItemIndex < 4 && lijst.isScrollInProgress, stand.planningTot) } }
            .distinctUntilChanged().collect { (eind, begin, _) -> if (eind) stand.planningVerder(); if (begin) stand.planningEerder() }
    }
    LaunchedEffect(lijst) {
        snapshotFlow { if (lijst.isScrollInProgress) nuRijen.getOrNull(lijst.firstVisibleItemIndex)?.dag else null }.distinctUntilChanged().collect { if (it != null) stand.kijkt(it) }
    }
    LazyColumn(Modifier.fillMaxSize().vervaag(lijst, onder = balkRuimte()), lijst, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = balkRuimte())) {
        items(rijen.size, { i -> when (val r = rijen[i]) { is PlanRij.Maand -> "m${r.dag}"; is PlanRij.Vandaag -> "nu"; is PlanRij.Dag -> "d${r.dag}" } }, { i -> rijen[i]::class }) { i ->
            when (val r = rijen[i]) {
                is PlanRij.Maand -> Maandkop(r.dag, stand.vandaag, Modifier.animateItem())
                is PlanRij.Vandaag -> Vandaagkaart(stand, afspraken, nu, Modifier.animateItem())
                is PlanRij.Dag -> Dagvak(stand, r, nu, Modifier.animateItem())
            }
        }
        item("eind") {
            Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    stand.planningOp -> {
                        Tekst("Het komende jaar staat er verder niets", 14, p.stil)
                        Knop("Verder kijken", klein = true) { stand.planningVerder(doorgaan = true) }
                    }
                    stand.verbinding == Verbinding.Weg -> {
                        Tekst("Geen verbinding", 14, p.stil)
                        Knop("Opnieuw proberen", klein = true) { stand.ververs() }
                    }
                    else -> Draaier()
                }
            }
        }
    }
}

@Composable
private fun Maandkop(maand: LocalDate, vandaag: LocalDate, modifier: Modifier) {
    val p = LocalPalet.current
    Kaart(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp).height(84.dp), 24.dp) {
        Row(Modifier.fillMaxSize().gloed(seizoen(maand), p.donker).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Tekst(maand.maand.hoofd(), 28, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.1f)
            if (maand.year != vandaag.year) Tekst("${maand.year}", 28, p.tekst.copy(alpha = .55f), FontWeight.Bold, letters = Letters.groot, regel = 1.1f)
        }
    }
}

/** De grote kaart van vandaag: wat er nu is, wat er straks komt, of dat je vrij bent. */
@Composable
private fun Vandaagkaart(stand: Agendastand, lijst: List<Afspraak>, klok: LocalDateTime, modifier: Modifier) {
    val p = LocalPalet.current
    val dag = stand.vandaag
    val vandaag = lijst.filter { !it.heleDag && it.op(dag) }.sortedBy { it.begin }
    val bezig = vandaag.filter { it.begin <= klok && it.eind > klok }.maxByOrNull { it.begin }
    val straks = vandaag.firstOrNull { it.begin > klok }
    val hele = lijst.firstOrNull { it.heleDag && it.op(dag) }
    val a = bezig ?: straks
    val kleur = (a ?: hele)?.let { stand.kalender(it.kalender)?.kleur }
    val verloop = if (kleur != null) duo(kleur) else seizoen(dag)
    fun min(t: LocalDateTime) = ChronoUnit.MINUTES.between(klok, t) + 1
    val kop: String
    val onder: String
    when {
        bezig != null -> { kop = bezig.naam; onder = "Nu bezig · nog ${duurTekst(min(bezig.eind))}" + if (straks != null) "\nDaarna ${straks.naam} om ${straks.begin.hm()}" else "" }
        straks != null -> { kop = straks.naam; onder = (if (min(straks.begin) <= 180) "Over ${duurTekst(min(straks.begin))}, om ${straks.begin.hm()}" else "Vandaag om ${straks.begin.hm()}") + if (straks.locatie.isNotEmpty()) " · ${straks.locatie}" else "" }
        else -> {
            val volgende = lijst.filter { it.begin.toLocalDate() > dag }.minByOrNull { it.begin }
            kop = if (vandaag.isNotEmpty()) "Klaar voor vandaag" else hele?.naam ?: "Niets op de planning"
            onder = if (volgende == null) "Geniet ervan" else {
                val d = volgende.begin.toLocalDate()
                val wanneer = when (ChronoUnit.DAYS.between(dag, d)) { 1L -> "Morgen"; in 2L..6L -> d.dag.hoofd(); else -> "${d.dayOfMonth} ${d.maand}" }
                "$wanneer" + (if (volgende.heleDag) "" else " om ${volgende.begin.hm()}") + ": ${volgende.naam}"
            }
        }
    }
    Kaart(modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp).druk(schaal = .985f) { if (a != null) stand.openen(a.id, a.key, a) else stand.naarDag(dag) }, 26.dp) {
        Box(Modifier.matchParentSize().gloed(verloop, p.donker).clipToBounds()) {
            // Het dagnummer, groot en half uit beeld.
            Tekst("${dag.dayOfMonth}", 190, p.tekst.copy(alpha = if (p.donker) .09f else .07f), FontWeight.ExtraBold,
                Modifier.align(Alignment.TopEnd).wrapContentSize(unbounded = true).graphicsLayer { translationX = 22.dp.toPx(); translationY = -26.dp.toPx() },
                Letters.groot, regel = 1f, spatie = (-.06).em, vast = true)
        }
        Column(Modifier.fillMaxWidth().padding(22.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (bezig != null) Nustip()
                Tekst("${dag.dag.hoofd()} ${dag.dayOfMonth} ${dag.maand}", 15, p.tekst.copy(alpha = .72f), FontWeight.SemiBold)
            }
            Tekst(kop, 32, dikte = FontWeight.Bold, letters = Letters.groot, regels = 2, regel = 1.12f, modifier = Modifier.padding(end = 24.dp))
            Tekst(onder, 16, p.tekst.copy(alpha = .72f), regel = 1.35f)
            if (bezig != null) {
                val deel = (ChronoUnit.SECONDS.between(bezig.begin, klok).toFloat() / ChronoUnit.SECONDS.between(bezig.begin, bezig.eind).coerceAtLeast(1)).coerceIn(.03f, 1f)
                Box(Modifier.padding(top = 10.dp).fillMaxWidth().height(6.dp).background(p.tekst.copy(alpha = .13f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(deel).fillMaxHeight().background(Color(0xFFFF453A), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun Dagvak(stand: Agendastand, r: PlanRij.Dag, klok: LocalDateTime, modifier: Modifier) {
    val p = LocalPalet.current
    val nu = r.dag == stand.vandaag
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier.width(48.dp).druk(schaal = .92f, label = "${r.dag.dag} ${r.dag.dayOfMonth} ${r.dag.maand} openen") { stand.naarDag(r.dag) }.padding(top = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Tekst(r.dag.dg, 13, if (nu) p.accentInkt else p.stil, FontWeight.SemiBold, vast = true)
            Box(Modifier.size(40.dp).background(if (nu) p.accent else Color.Transparent, CircleShape), contentAlignment = Alignment.Center) {
                Tekst("${r.dag.dayOfMonth}", 24, if (nu) Color.White else if (r.dag < stand.vandaag) p.stil else p.tekst, FontWeight.SemiBold, letters = Letters.groot, vast = true)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Wat vandaag al voorbij is klapt in, zodat je meteen ziet wat er nog komt.
            val klaar = if (nu) r.afspraken.filter { !it.heleDag && it.eind <= klok } else emptyList()
            var toon by remember(r.dag) { mutableStateOf(false) }
            if (klaar.size > 1) {
                Row(Modifier.fillMaxWidth().druk(schaal = .985f) { toon = !toon }.heightIn(min = 40.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tekst(if (toon) "Eerder vandaag" else "${klaar.size} eerder vandaag", 15, p.stil, FontWeight.Medium, Modifier.weight(1f))
                    val draai by animateFloatAsState(if (toon) 180f else 0f, label = "pijl")
                    Icoon(Iconen.down, 16.dp, p.stil, 2.2f, Modifier.graphicsLayer { rotationZ = draai })
                }
            }
            r.afspraken.filter { toon || klaar.size < 2 || it !in klaar }.forEach { a -> key(a.occ) { AfspraakKaart(stand, a, r.dag, klok) } }
        }
    }
}
