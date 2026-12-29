package nl.timvanbergen.agenda

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.ui.*
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

@Composable
fun Hoofdscherm(stand: Agendastand, bijwerken: () -> Unit) {
    val menu = LocalMenu.current
    val context = LocalContext.current
    val planning = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    BackHandler(stand.weergave != Weergave.Planning && !stand.breed) { stand.toon(Weergave.Planning) }
    BackHandler(stand.zoeken) { stand.zoeken = false }

    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    fun naarVandaag() {
        scope.launch {
            val i = planrijen(stand.zichtbaar(stand.planning), stand.planningVan, maxOf(stand.planningTot, stand.planningVan.plusDays(1)), stand.vandaag)
                .indexOfFirst { it is PlanRij.Dag && it.dag == stand.vandaag }
            planning.animateScrollToItem(if (stand.planningVan == stand.vandaag) 0 else (i + 1).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(LocalPalet.current.bg)) {
        val lijstbreedte = (maxWidth * .38f).coerceIn(300.dp, 440.dp)
        val breed = maxWidth >= 760.dp
        val laag = maxHeight < 480.dp
        LaunchedEffect(breed) { stand.zetBreed(breed) }
        Row(Modifier.fillMaxSize()) {
        if (breed) {
            Column(Modifier.width(lijstbreedte).fillMaxHeight().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start + WindowInsetsSides.Top))) {
                Kop(stand, Weergave.Planning, ::naarVandaag)
                Planning(stand, planning)
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(LocalPalet.current.lijn))
        }
        AnimatedContent(
            if (stand.zoeken) null else stand.weergave,
            Modifier.weight(1f).fillMaxHeight(),
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(160)) },
            label = "scherm",
        ) { w ->
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only((if (breed) WindowInsetsSides.End else WindowInsetsSides.Horizontal) + WindowInsetsSides.Top))) {
                if (w == null) Zoeken(stand)
                else {
                    Kop(stand, w) {
                        if (w != Weergave.Planning) stand.naarDag(LocalDate.now(), w) else naarVandaag()
                    }
                    if (w == Weergave.Planning) Planning(stand, planning) else key(w) { Kalenderblad(stand, w, strook = !(breed && laag)) }
                }
            }
        }
        }
        val kal = stand.kalenderWeergave
        Balk(
            listOf(
                Tab("list", "Planning", Iconen.list),
                Tab("agenda", kal.titel, when (kal) { Weergave.Week -> Iconen.week; Weergave.Maand -> Iconen.month; else -> Iconen.day }),
                Tab("search", "Zoeken", Iconen.search),
                Tab("more", "Meer", Iconen.more),
            ),
            if (stand.zoeken) "search" else if (stand.weergave == Weergave.Planning) "list" else "agenda",
            "Nieuwe afspraak",
            { id, plek ->
                focus.clearFocus()
                when (id) {
                    "list" -> {
                        // Nog een tik op Planning (of als die er altijd al naast staat) gaat terug naar vandaag.
                        if (breed || (!stand.zoeken && stand.weergave == Weergave.Planning)) naarVandaag()
                        stand.zoeken = false
                        stand.toon(Weergave.Planning)
                    }
                    "search" -> stand.zoeken = !stand.zoeken
                    "agenda" -> menu.open(plek) {
                        listOf(Weergave.Dag to "day", Weergave.Week to "week", Weergave.Maand to "month").map { (w, icoon) ->
                            Rij(w.id, w.titel, icoon = icoon, vink = !stand.zoeken && stand.weergave == w) { stand.zoeken = false; stand.toon(w) }
                        }
                    }
                    "more" -> menu.open(plek) { meer(stand, context, ::open, bijwerken) }
                }
            },
            { focus.clearFocus(); stand.zoeken = false; stand.nieuw() },
            Modifier.align(Alignment.BottomCenter),
        )
    }
}

private fun meer(stand: Agendastand, context: android.content.Context, open: (String) -> Unit, bijwerken: () -> Unit): List<Rij> = buildList {
    val ik = stand.ik
    if (ik != null) add(kopRij("${ik.naam} · @${ik.gebruiker}"))
    if (stand.kalenders.isNotEmpty()) add(kopRij("Agenda's"))
    stand.kalenders.forEach { k -> add(Rij("cal-${k.id}", k.naam, kleur = k.kleur, vink = k.id !in stand.verborgen, blijf = true) { stand.wisselKalender(k.id) }) }
    add(streepRij())
    add(kopRij("Weergave"))
    listOf("systeem" to "Systeem", "licht" to "Licht", "donker" to "Donker").forEach { (t, n) -> add(Rij("thema-$t", n, vink = stand.thema == t, blijf = true) { stand.zetThema(t) }) }
    add(streepRij())
    add(Rij("instellingen", "Instellingen en apparaten") { stand.naarBeheer = false; stand.instellingen = true })
    if (ik?.beheerder == true) add(Rij("beheer", "Gebruikers beheren" + if (stand.wachtenden > 0) " (${stand.wachtenden})" else "") { stand.naarBeheer = true; stand.instellingen = true })
    add(Rij("bron-web", "Broncode website") { open("https://github.com/timmmmmmmmn/agenda") })
    add(Rij("bron-app", "Broncode Android-app") { open("https://github.com/timmmmmmmmn/agenda-android") })
    add(Rij("bijwerken", "App bijwerken", sub = "Versie ${Updater.currentName(context)}", doe = bijwerken))
    add(streepRij())
    add(Rij("uit", "Uitloggen", gevaar = true) { stand.logUit() })
}

@Composable
private fun Kop(stand: Agendastand, w: Weergave, naarVandaag: () -> Unit) {
    val p = LocalPalet.current
    val d = stand.dag
    val (titel, onder) = when (w) {
        Weergave.Planning -> "Planning" to stand.vandaag.let { "Vandaag · ${it.dag} ${it.dayOfMonth} ${it.maand}" }
        Weergave.Dag -> "${d.dag} ${d.dayOfMonth} ${d.mnd}".hoofd() to "${d.year} · week ${d.weekNr}"
        Weergave.Week -> {
            val a = d.weekBegin
            val b = a.plusDays(6)
            (if (a.month == b.month) "${a.dayOfMonth} – ${b.dayOfMonth} ${b.mnd} ${b.year}" else "${a.dayOfMonth} ${a.mnd} – ${b.dayOfMonth} ${b.mnd}") to "Week ${a.weekNr}"
        }
        Weergave.Maand -> d.maand.hoofd() to "${d.year}"
    }
    Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Tekst(titel, 32, dikte = FontWeight.Bold, letters = Letters.groot, regels = 1, regel = 1.05f)
            Tekst((if (stand.verbinding == Verbinding.Weg) "Niet verbonden" else onder).uppercase(), 12, if (stand.verbinding == Verbinding.Weg) p.gevaar else p.stil, FontWeight.SemiBold, spatie = .06.em, regels = 1)
        }
        Row(Modifier.height(40.dp).background(p.chip, CircleShape), verticalAlignment = Alignment.CenterVertically) {
            fun stap(n: Long) = stand.blader(when (w) { Weergave.Dag -> d.plusDays(n); Weergave.Week -> d.plusWeeks(n); else -> d.withDayOfMonth(1).plusMonths(n) })
            if (w != Weergave.Planning) RondeKnop(Iconen.left, "Vorige", vul = Color.Transparent) { stap(-1) }
            Box(Modifier.druk(schaal = .94f, klik = naarVandaag).fillMaxHeight().padding(horizontal = if (w == Weergave.Planning) 16.dp else 4.dp), contentAlignment = Alignment.Center) { Tekst("Vandaag", 14, dikte = FontWeight.SemiBold) }
            if (w != Weergave.Planning) RondeKnop(Iconen.right, "Volgende", vul = Color.Transparent) { stap(1) }
        }
    }
}

// ---------- Zoeken ----------

private class Treffer(o: JSONObject) {
    val id = o.getLong("id")
    val key = o.optLong("key")
    val kalender = o.tekst("calendar_id")
    val titel = o.tekst("title").ifEmpty { "(geen titel)" }
    private val hele = o.optBoolean("allDay")
    val begin = Afspraak.moment(o.getString("start"), hele)
    val wanneer = begin.toLocalDate().let { d ->
        "${d.dg} ${d.dayOfMonth} ${d.mnd}" + (if (d.year != LocalDate.now().year) " ${d.year}" else "") + (if (hele) "" else ", ${begin.hm()}") +
            (if (o.optBoolean("recurring")) " · herhaalt" else "") + o.tekst("location").let { if (it.isEmpty()) "" else " · $it" }
    }
}

@Composable
private fun Zoeken(stand: Agendastand) {
    val p = LocalPalet.current
    var q by remember { mutableStateOf("") }
    var uit by remember { mutableStateOf<List<Treffer>?>(null) }
    var fout by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(q) {
        val z = q.trim()
        if (z.length < 2) { uit = null; fout = null; return@LaunchedEffect }
        delay(250)
        try { uit = Server.rij("search?q=${Server.codeer(z)}").map { Treffer(it) }; fout = null } catch (e: Exception) { if (e is CancellationException) throw e; fout = e.uitleg() }
    }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Tekst("Zoeken", 32, dikte = FontWeight.Bold, letters = Letters.groot, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp), regel = 1.05f)
        Veld(q, { q = it }, Modifier.focusRequester(focus), "Zoek op titel, plek of notitie", actie = ImeAction.Search, opActie = { fm.clearFocus() })
        LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = PaddingValues(top = 10.dp, bottom = balkRuimte())) {
            if (fout != null) item { Tekst(fout!!, 14, p.gevaar, modifier = Modifier.padding(4.dp, 14.dp)) }
            else if (uit?.isEmpty() == true) item { Tekst("Niets gevonden", 15, p.stil, modifier = Modifier.padding(4.dp, 14.dp)) }
            items(uit ?: emptyList(), { "${it.id}|${it.key}" }) { t ->
                Row(
                    Modifier.fillMaxWidth().druk(schaal = .985f) {
                        fm.clearFocus()
                        stand.zoeken = false
                        stand.naarDag(t.begin.toLocalDate(), stand.kalenderWeergave)
                        stand.openen(t.id, t.key)
                    }.padding(4.dp, 11.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).background(stand.kalender(t.kalender)?.kleur ?: p.stil, CircleShape))
                    Column { Tekst(t.titel, 16, dikte = FontWeight.SemiBold, regels = 2); Tekst(t.wanneer, 13, p.stil, regels = 1) }
                }
            }
        }
    }
}

// ---------- Afspraak ----------

@Composable
fun Afspraakpaneel(stand: Agendastand) {
    var laatste by remember { mutableStateOf<Formulier?>(null) }
    val nu = stand.formulier
    LaunchedEffect(nu) { if (nu != null) laatste = nu }
    val f = nu ?: laatste
    Paneel(nu != null, { stand.formulier = null }, voet = if (f == null || f.alleenLezen) null else ({ AfspraakKnoppen(f) })) {
        if (f == null) return@Paneel
        key(f) { AfspraakInhoud(stand, f) }
    }
}

@Composable
private fun AfspraakInhoud(stand: Agendastand, f: Formulier) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    val focus = remember { FocusRequester() }
    val kan = !f.alleenLezen
    LaunchedEffect(Unit) { if (f.id == null) { delay(180); runCatching { focus.requestFocus() } } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Tekst(if (f.id == null) "Nieuwe afspraak" else if (kan) "Afspraak bewerken" else "Afspraak", 28, dikte = FontWeight.Bold, letters = Letters.groot, modifier = Modifier.weight(1f), regel = 1.1f)
        RondeKnop(Iconen.close, "Sluiten") { stand.formulier = null }
    }
    FoutVak(f.fout)
    f.bereik?.let { b -> Segmenten(listOf(Optie("this", "Alleen deze"), Optie("all", "Hele reeks")), b) { f.kiesBereik(it) } }
    MetKop("Titel") { Veld(f.titel, { f.titel = it; f.geraakt = true }, Modifier.focusRequester(focus), "Bijv. Tandarts", max = 200, aan = kan, actie = ImeAction.Done, label = "Titel") }
    Schakelaar("Hele dag", f.heleDag, bruikbaar = kan) { f.heleDag = it; f.geraakt = true }
    for (eindeOok in listOf(false, true)) {
        val t = if (eindeOok) f.eind else f.begin
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetKop(if (eindeOok) "Eindigt" else "Begint", Modifier.weight(1.6f)) { DatumKnop(t.toLocalDate(), aan = kan) { fm.clearFocus(); f.zetDatum(eindeOok, it) } }
            if (!f.heleDag) MetKop(if (eindeOok) "Tot" else "Om", Modifier.weight(1f)) { TijdKnop(t.toLocalTime(), aan = kan) { fm.clearFocus(); f.zetTijd(eindeOok, it) } }
        }
    }
    val kiesbaar = stand.kalenders.filter { it.schrijven || it.id == f.kalender }
    MetKop("Agenda") {
        Keuze(kiesbaar.map { Optie(it.id, it.naam + if (it.eigen) "" else " (${it.eigenaar})") }, f.kalender, aan = kan && f.bereik != "this") { f.kalender = it; f.geraakt = true }
    }
    if (f.bereik != "this") {
        MetKop("Herhalen") {
            Keuze(
                listOf(Optie("none", "Niet"), Optie("daily", "Elke dag"), Optie("weekly", "Elke week"), Optie("monthly", "Elke maand"), Optie("yearly", "Elk jaar"), Optie("workdays", "Elke werkdag (ma–vr)"), Optie("rule", "Aangepast…")) +
                    if (f.herhaal == "custom") listOf(Optie("custom", "Aangepast (ingesteld op ander apparaat)")) else emptyList(),
                f.herhaal, aan = kan,
            ) { f.kiesHerhaling(it) }
        }
        if (f.herhaal == "rule") Regelvak(f, kan)
    }
    MetKop("Locatie") { Veld(f.locatie, { f.locatie = it; f.geraakt = true }, hint = "Adres of online", max = 300, aan = kan, actie = ImeAction.Done, label = "Locatie") }
    MetKop("Melding") {
        val vast = listOf<Pair<Int?, String>>(null to "Geen", 0 to "Op het moment zelf", 5 to "5 minuten van tevoren", 15 to "15 minuten van tevoren", 30 to "30 minuten van tevoren", 60 to "1 uur van tevoren", 1440 to "1 dag van tevoren")
        val m = f.melding
        Keuze((vast + if (vast.none { it.first == m }) listOf(m to "$m minuten van tevoren") else emptyList()).map { Optie(it.first, it.second) }, m, aan = kan) { f.melding = it; f.geraakt = true }
    }
    MetKop("Notities") { Veld(f.notities, { f.notities = it; f.geraakt = true }, regels = 3, max = 5000, aan = kan, label = "Notities") }
    when {
        f.alleenLezen -> Tekst("Deze agenda is met je gedeeld om te bekijken; je kunt deze afspraak niet wijzigen.", 13, p.stil)
        f.bereik == "this" -> Tekst("Je wijzigt alleen deze ene afspraak; de rest van de reeks blijft zoals hij is.", 13, p.stil)
        f.bereik == "all" -> Tekst("Wijzigingen gelden voor de hele reeks.", 13, p.stil)
    }
}

@Composable
private fun AfspraakKnoppen(f: Formulier) {
    val fm = LocalFocusManager.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (f.id != null && f.klaar) ZekerKnop(when (f.bereik) { "this" -> "Deze verwijderen"; "all" -> "Reeks verwijderen"; else -> "Verwijderen" }, Modifier.weight(1f)) { f.verwijder() }
        Knop(if (f.bezig) "Bezig…" else "Opslaan", Soort.Vol, Modifier.weight(1f), aan = f.klaar && !f.bezig) { fm.clearFocus(); f.opslaan() }
    }
}

@Composable
private fun Regelvak(f: Formulier, kan: Boolean) {
    val p = LocalPalet.current
    val r = f.regel
    val begin = f.begin.toLocalDate()
    fun zet(n: Regel) { f.regel = n; f.geraakt = true }
    Column(Modifier.fillMaxWidth().border(1.dp, p.lijn, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tekst("Elke", 15, modifier = Modifier.width(44.dp))
            Getal(r.elke, 999, Modifier.width(76.dp), kan, "Hoe vaak") { zet(r.copy(elke = it)) }
            Keuze(listOf("DAILY", "WEEKLY", "MONTHLY", "YEARLY").map { Optie(it, Regel.eenheid(it, r.elke > 1)) }, r.soort, Modifier.weight(1f), kan) { zet(r.copy(soort = it)) }
        }
        if (r.soort == "WEEKLY") Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            WEEKDAGEN.forEachIndexed { i, wd ->
                val dagen = r.dagen.ifEmpty { listOf(begin.wd) }
                val aan = wd in dagen
                Box(
                    Modifier.weight(1f).druk(kan, .9f) {
                        if (!aan || dagen.size > 1) zet(r.copy(dagen = WEEKDAGEN.filter { it in if (aan) dagen - wd else dagen + wd }))
                    }.height(40.dp).background(if (aan) p.inkt else p.chip, RoundedCornerShape(12.dp)).semantics { selected = aan; contentDescription = DAGEN[i] },
                    contentAlignment = Alignment.Center,
                ) { Tekst(DG[i], 14, if (aan) p.opInkt else p.tekst, FontWeight.SemiBold, vast = true) }
            }
        }
        if (r.soort == "MONTHLY") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tekst("Op", 15, modifier = Modifier.width(44.dp))
            Keuze(Regel.maandOpties(begin).map { Optie(it.first, it.second) }, r.maandelijks, Modifier.weight(1f), kan) { zet(r.copy(maandelijks = it)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tekst("Stopt", 15, modifier = Modifier.width(44.dp))
            Keuze(listOf(Optie("never", "Nooit"), Optie("until", "Op datum"), Optie("count", "Na aantal keer")), r.einde, Modifier.weight(1f), kan) { zet(r.copy(einde = it, tot = r.tot ?: begin.plusDays(90))) }
            if (r.einde == "until") DatumKnop(r.tot ?: begin.plusDays(90), Modifier.weight(1f), kan) { zet(r.copy(tot = it)) }
            if (r.einde == "count") Getal(r.aantal, 9999, Modifier.width(80.dp), kan, "Aantal keer") { zet(r.copy(aantal = it)) }
        }
        Tekst(r.uitleg(begin), 13, p.stil)
    }
}

@Composable
private fun Getal(waarde: Int, max: Int, modifier: Modifier, aan: Boolean, label: String, zet: (Int) -> Unit) {
    var t by remember { mutableStateOf("$waarde") }
    Veld(t, { s -> t = s.filter { it.isDigit() }.take(4); t.toIntOrNull()?.let { zet(it.coerceIn(1, max)) } }, modifier, soort = KeyboardType.Number, actie = ImeAction.Done, aan = aan, label = label)
}
