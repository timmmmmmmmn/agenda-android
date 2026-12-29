package nl.timvanbergen.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import nl.timvanbergen.agenda.ui.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Wat er in de lijst staat: maandkoppen en dagen met hun afspraken. */
sealed interface PlanRij {
    class Maand(val dag: LocalDate) : PlanRij
    class Dag(val dag: LocalDate, val afspraken: List<Afspraak>) : PlanRij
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
            if (d.monthValue != maand && !(d == vandaag && d == van)) add(PlanRij.Maand(d))
            maand = d.monthValue
            add(PlanRij.Dag(d, items ?: emptyList()))
        }
        d = d.plusDays(1)
    }
}

@Composable
fun Planning(stand: Agendastand, lijst: LazyListState) {
    val p = LocalPalet.current
    val tot = maxOf(stand.planningTot, stand.planningVan.plusDays(1))
    val afspraken = stand.zichtbaar(stand.planning)
    val rijen = remember(afspraken, stand.planningVan, tot, stand.vandaag) { planrijen(afspraken, stand.planningVan, tot, stand.vandaag) }
    var nu by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); nu = LocalDateTime.now() } }
    LaunchedEffect(lijst, stand.planningTot, stand.planningOp) {
        snapshotFlow { lijst.layoutInfo.let { i -> (i.visibleItemsInfo.lastOrNull()?.index ?: 0) >= i.totalItemsCount - 5 } }
            .distinctUntilChanged().collect { if (it) stand.planningVerder() }
    }
    LazyColumn(Modifier.fillMaxSize(), lijst, contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = balkRuimte())) {
        item("eerder") {
            Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
                Knop("Eerdere afspraken", Soort.Kaal, klein = true, icoon = Iconen.up) { stand.planningEerder() }
            }
        }
        items(rijen.size, { i -> when (val r = rijen[i]) { is PlanRij.Maand -> "m${r.dag}"; is PlanRij.Dag -> "d${r.dag}" } }, { i -> rijen[i]::class }) { i ->
            when (val r = rijen[i]) {
                is PlanRij.Maand -> Tekst(
                    (r.dag.maand + if (r.dag.year != stand.vandaag.year) " ${r.dag.year}" else "").uppercase(), 13, p.stil, FontWeight.Bold,
                    Modifier.animateItem().padding(start = 4.dp, top = 22.dp, bottom = 4.dp), spatie = .08.em,
                )
                is PlanRij.Dag -> Dagvak(stand, r, nu, Modifier.animateItem(), laatste = i == rijen.lastIndex || rijen[i + 1] is PlanRij.Maand)
            }
        }
        item("eind") {
            Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    stand.planningOp -> {
                        Tekst("Geen afspraken meer in het komende jaar.", 14, p.stil)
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
private fun Dagvak(stand: Agendastand, r: PlanRij.Dag, klok: LocalDateTime, modifier: Modifier, laatste: Boolean) {
    val p = LocalPalet.current
    val nu = r.dag == stand.vandaag
    val vol = "${r.dag.dag} ${r.dag.dayOfMonth} ${r.dag.maand}" + if (r.dag.year != stand.vandaag.year) " ${r.dag.year}" else ""
    val naam = when (ChronoUnit.DAYS.between(stand.vandaag, r.dag)) { 0L -> "Vandaag"; 1L -> "Morgen"; -1L -> "Gisteren"; else -> null }
    val straks = if (nu) r.afspraken.firstOrNull { !it.heleDag && it.begin > klok }?.takeIf { ChronoUnit.MINUTES.between(klok, it.begin) < 180 } else null
    Column(modifier.alpha(if (r.dag < stand.vandaag) .6f else 1f)) {
        Row(
            Modifier.fillMaxWidth().druk(schaal = .985f, label = "Dag openen") { stand.naarDag(r.dag) }.padding(start = 2.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(40.dp).background(if (nu) p.inkt else p.chip, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                Tekst("${r.dag.dayOfMonth}", 22, if (nu) p.opInkt else p.tekst, FontWeight.Bold, letters = Letters.groot, vast = true)
            }
            Column {
                Tekst(naam ?: vol.hoofd(), 16, dikte = FontWeight.Bold)
                if (naam != null) Tekst(vol, 13, p.stil)
            }
        }
        if (r.afspraken.isEmpty()) Tekst("Niets gepland", 14, p.stil, modifier = Modifier.padding(start = 54.dp, bottom = 8.dp))
        r.afspraken.forEach { a -> AfspraakRij(stand, a, r.dag, klok, a === straks) }
        Spacer(Modifier.height(8.dp))
        if (!laatste) Box(Modifier.fillMaxWidth().height(1.dp).background(p.lijn))
    }
}

private fun duur(van: LocalDateTime, tot: LocalDateTime): String {
    val m = ChronoUnit.MINUTES.between(van, tot).coerceAtLeast(0) + 1
    return if (m < 60) "$m min" else "${m / 60}u" + if (m % 60 > 0) " %02d".format(m % 60) else ""
}

@Composable
private fun AfspraakRij(stand: Agendastand, a: Afspraak, dag: LocalDate, klok: LocalDateTime, straks: Boolean) {
    val p = LocalPalet.current
    val kleur = stand.kalender(a.kalender)!!.vol(p.donker)
    val voorbij = !a.heleDag && a.eind <= klok
    val bezig = !a.heleDag && a.begin <= klok && a.eind > klok && dag == klok.toLocalDate()
    val merk = when {
        bezig -> "Nu · nog ${duur(klok, a.eind)}"
        straks -> "Over ${duur(klok, a.begin)}"
        else -> null
    }
    Row(
        Modifier.fillMaxWidth().druk(schaal = .985f) { stand.openen(a.id, a.key, a) }.height(IntrinsicSize.Min)
            .then(if (bezig) Modifier.background(kleur.copy(alpha = if (p.donker) .22f else .1f), RoundedCornerShape(14.dp)) else Modifier)
            .alpha(if (voorbij && dag == klok.toLocalDate()) .5f else 1f)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.width(44.dp).fillMaxHeight(), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.Center) {
            if (a.heleDag) Tekst("Hele dag", 12, dikte = FontWeight.Bold, uitlijnen = TextAlign.End, regel = 1.15f)
            else {
                Tekst(if (a.begin.toLocalDate() == dag) a.begin.hm2() else "…", 16, dikte = FontWeight.Bold, letters = Letters.groot, regels = 1, regel = 1.2f)
                Tekst(if (a.eind <= dag.plusDays(1).atStartOfDay()) a.eind.hm2() else "…", 12, p.stil, regels = 1)
            }
        }
        Box(Modifier.width(4.dp).fillMaxHeight().background(p.stil.copy(alpha = if (bezig) .3f else 0f), RoundedCornerShape(2.dp))) {
            // Bezig: het streepje loopt vol naarmate de afspraak vordert.
            val deel = if (bezig) (ChronoUnit.SECONDS.between(a.begin, klok).toFloat() / ChronoUnit.SECONDS.between(a.begin, a.eind).coerceAtLeast(1)).coerceIn(.06f, 1f) else 1f
            Box(Modifier.fillMaxWidth().fillMaxHeight(deel).background(kleur, RoundedCornerShape(2.dp)))
        }
        Column(Modifier.weight(1f).heightIn(min = 34.dp), verticalArrangement = Arrangement.Center) {
            Tekst(a.naam, 16, dikte = FontWeight.SemiBold, regels = 2, regel = 1.25f)
            if (a.locatie.isNotEmpty() || a.herhaalt) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                if (a.herhaalt) Icoon(Iconen.repeat, 13.dp, p.stil, 2f)
                Tekst(a.locatie.ifEmpty { "Herhaalt" }, 13, p.stil, regels = 1)
            }
        }
        if (merk != null) Box(Modifier.align(Alignment.CenterVertically).padding(end = 8.dp).background(if (bezig) kleur else p.accentZacht, CircleShape).padding(10.dp, 4.dp)) {
            Tekst(merk, 12, if (bezig) Color.White else p.accentInkt, FontWeight.SemiBold, regels = 1)
        }
    }
}
