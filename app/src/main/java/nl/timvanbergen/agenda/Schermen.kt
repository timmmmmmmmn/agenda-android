package nl.timvanbergen.agenda

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.graphicsLayer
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
fun Hoofdscherm(stand: Agendastand) {
    val p = LocalPalet.current
    val planning = rememberLazyListState()
    val focus = LocalFocusManager.current
    BackHandler(stand.weergave != Weergave.Planning && (!stand.breed || stand.terug != null)) { stand.gaTerug() }
    BackHandler(stand.zoeken) { stand.zoeken = false }
    var kiezer by remember { mutableStateOf(false) }
    BackHandler(kiezer) { kiezer = false }
    LaunchedEffect(stand.weergave, stand.zoeken) { kiezer = false }

    // De lucht bovenin heeft de kleuren van de maand waar je naar kijkt.
    val s = seizoen(stand.dag)
    val a by animateColorAsState(s.a, tween(700), label = "hemel a")
    val b by animateColorAsState(s.b, tween(700), label = "hemel b")

    BoxWithConstraints(Modifier.fillMaxSize().background(p.bg).hemel(a, b, 230.dp, p.donker)) {
        val lijstbreedte = (maxWidth * .4f).coerceIn(320.dp, 460.dp)
        val breed = maxWidth >= 760.dp
        val laag = maxHeight < 480.dp
        LaunchedEffect(breed) { stand.zetBreed(breed) }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
            AnimatedContent(stand.zoeken, Modifier.fillMaxSize(), transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) }, label = "zoeken") { zoeken ->
                if (zoeken) Zoeken(stand)
                else Column(Modifier.fillMaxSize()) {
                    Kop(stand, kiezer) { kiezer = !kiezer }
                    Springblad(stand, kiezer) { kiezer = false }
                    Row(Modifier.fillMaxSize()) {
                        if (breed) Box(Modifier.width(lijstbreedte).fillMaxHeight()) { Planning(stand, planning) }
                        AnimatedContent(
                            stand.weergave, Modifier.weight(1f).fillMaxHeight(),
                            transitionSpec = {
                                // Dieper inzoomen (maand → week → dag) groeit, terug krimpt.
                                val in_ = targetState.ordinal < initialState.ordinal && targetState != Weergave.Planning
                                (fadeIn(tween(200)) + scaleIn(tween(260), if (in_) .94f else 1.04f)) togetherWith fadeOut(tween(110))
                            }, label = "scherm",
                        ) { w ->
                            if (w == Weergave.Planning) { if (!breed) Planning(stand, planning) }
                            else Kalenderblad(stand, w, strook = !kiezer && !(breed && laag))
                        }
                    }
                }
            }
        }
        if (!stand.zoeken) Balk(
            listOfNotNull(
                if (breed) null else Tab("list", "Planning", Iconen.list),
                Tab("day", "Dag", Iconen.day), Tab("week", "Week", Iconen.week), Tab("month", "Maand", Iconen.month),
            ),
            stand.weergave.id, "Nieuwe afspraak",
            { id, _ ->
                focus.clearFocus()
                val w = Weergave.entries.first { it.id == id }
                // Nog een tik op dezelfde tab gaat terug naar vandaag.
                if (w == stand.weergave) stand.ganaar(LocalDate.now()) else stand.toon(w)
            },
            { focus.clearFocus(); stand.nieuw() },
            Modifier.align(Alignment.BottomCenter),
        )
    }
}

@Composable
private fun Kop(stand: Agendastand, open: Boolean, klik: () -> Unit) {
    val p = LocalPalet.current
    val d = stand.dag
    val draai by animateFloatAsState(if (open) 180f else 0f, spring(.7f, 420f), label = "pijl")
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f).druk(schaal = .98f, label = "Naar een datum", klik = klik)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AnimatedContent(d.withDayOfMonth(1), Modifier.weight(1f, false), transitionSpec = {
                    val op = if (targetState > initialState) 1 else -1
                    (slideInVertically(tween(240)) { it / 2 * op } + fadeIn(tween(240))) togetherWith (slideOutVertically(tween(180)) { -it / 2 * op } + fadeOut(tween(140)))
                }, label = "maand") { m ->
                    Tekst(m.maand.hoofd() + if (m.year != stand.vandaag.year) " ${m.year}" else "", 30, dikte = FontWeight.Bold, letters = Letters.groot, regels = 1, regel = 1.1f)
                }
                Icoon(Iconen.down, 20.dp, p.stil, 2.4f, Modifier.padding(top = 3.dp).graphicsLayer { rotationZ = draai })
            }
            val weg = stand.verbinding == Verbinding.Weg
            Tekst(if (weg) "Geen verbinding" else "Week ${d.weekNr}", 14, if (weg) p.gevaar else p.stil, FontWeight.Medium, regels = 1)
        }
        // Het blaadje met de datum van vandaag, net als het app-icoon.
        Box(Modifier.druk(schaal = .88f, label = "Naar vandaag") { stand.ganaar(LocalDate.now()) }.size(44.dp).background(p.vlak, CircleShape), contentAlignment = Alignment.Center) {
            Icoon(Iconen.today, 25.dp, p.tekst, 2f)
            Tekst("${stand.vandaag.dayOfMonth}", 11, p.tekst, FontWeight.Bold, Modifier.padding(top = 1.dp), Letters.groot, vast = true)
        }
        RondeKnop(Iconen.search, "Zoeken", maat = 44.dp, vul = p.vlak) { stand.zoeken = true }
        Box(Modifier.druk(schaal = .88f, label = "Agenda's en account") { stand.menublad = true }) {
            Naamrondje(stand.ik?.naam.orEmpty(), 44)
            if (stand.wachtenden > 0) Box(Modifier.align(Alignment.TopEnd).size(13.dp).background(p.bg, CircleShape).padding(2.dp).background(p.gevaar, CircleShape))
        }
    }
}

@Composable
private fun Naamrondje(naam: String, maat: Int) {
    val p = LocalPalet.current
    Box(Modifier.size(maat.dp).background(vol(Duo(Color(0xFF0A84FF), Color(0xFF9B5CFF)), p.donker), CircleShape), contentAlignment = Alignment.Center) {
        Tekst(naam.trim().take(1).uppercase(), maat * 2 / 5, Color.White, FontWeight.Bold, letters = Letters.groot, vast = true)
    }
}

/** Klapt open onder de maandnaam: een dag aanwijzen, of in de maandweergave een maand. */
@Composable
private fun Springblad(stand: Agendastand, open: Boolean, dicht: () -> Unit) {
    AnimatedVisibility(open, enter = expandVertically(spring(.86f, 420f)) + fadeIn(tween(160)), exit = shrinkVertically(tween(200)) + fadeOut(tween(120))) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val m = Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 8.dp)
            if (stand.weergave == Weergave.Maand) Jaarkiezer(stand.dag, stand.vandaag, m) { stand.ganaar(if (it.withDayOfMonth(1) == stand.vandaag.withDayOfMonth(1)) stand.vandaag else it); dicht() }
            else {
                var maand by remember { mutableStateOf(stand.dag) }
                LaunchedEffect(maand, stand.versie) { stand.haalStil(Weergave.Maand, maand) }
                Maandkiezer(stand.dag, stand.vandaag, m, stippen = { d ->
                    stand.zichtbaar(stand.afspraken(Weergave.Maand, d)).filter { it.op(d) }.mapNotNull { stand.kalender(it.kalender)?.kleur }.distinct().take(3)
                }, opMaand = { maand = it }) { stand.ganaar(it) }
            }
        }
    }
}

// ---------- Eén dag uit de maand ----------

@Composable
fun Dagblad(stand: Agendastand) {
    var laatste by remember { mutableStateOf<LocalDate?>(null) }
    val nu = stand.dagblad
    LaunchedEffect(nu) { if (nu != null) laatste = nu }
    val d = nu ?: laatste
    val p = LocalPalet.current
    val klok = rememberKlok()
    Paneel(nu != null, { stand.dagblad = null }, gloed = d?.let { seizoen(it) }, kop = {
        if (d != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).padding(start = 6.dp).druk(schaal = .98f, label = "Dag openen") { stand.dagblad = null; stand.naarDag(d) }) {
                Tekst(when (ChronoUnit.DAYS.between(stand.vandaag, d)) { 0L -> "Vandaag"; 1L -> "Morgen"; -1L -> "Gisteren"; else -> d.dag.hoofd() }, 26, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.15f)
                Tekst("${d.dayOfMonth} ${d.maand}" + if (d.year != stand.vandaag.year) " ${d.year}" else "", 15, p.stil, FontWeight.Medium)
            }
            Knop("Open dag", klein = true) { stand.dagblad = null; stand.naarDag(d) }
            RondeKnop(Iconen.plus, "Nieuwe afspraak op deze dag") { stand.dagblad = null; stand.nieuw(d.atTime(if (d == stand.vandaag) minOf(23, klok.hour + 1) else 9, 0)) }
        }
    }) {
        if (d == null) return@Paneel
        val lijst = stand.zichtbaar(stand.afspraken(Weergave.Maand, stand.dag)).filter { it.op(d) }.sortedWith(compareBy({ !it.heleDag }, { it.begin }))
        if (lijst.isEmpty()) Tekst("Niets op deze dag", 16, p.stil, modifier = Modifier.padding(6.dp, 14.dp, 6.dp, 24.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { lijst.forEach { a -> key(a.occ) { AfspraakKaart(stand, a, d, klok) } } }
    }
}

// ---------- Agenda's, thema en account ----------

@Composable
fun Menublad(stand: Agendastand, bijwerken: () -> Unit) {
    val p = LocalPalet.current
    val context = LocalContext.current
    fun open(url: String) = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    fun dicht(doe: () -> Unit) { stand.menublad = false; doe() }
    Paneel(stand.menublad, { stand.menublad = false }, gloed = Duo(Color(0xFF0A84FF), Color(0xFF9B5CFF))) {
        val ik = stand.ik ?: return@Paneel
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(start = 4.dp, top = 4.dp, bottom = 6.dp)) {
            Naamrondje(ik.naam, 52)
            Column(Modifier.weight(1f)) { Tekst(ik.naam, 22, dikte = FontWeight.Bold, letters = Letters.groot, regels = 1, regel = 1.2f); Tekst("@${ik.gebruiker}", 15, p.stil, regels = 1) }
        }
        Groep(stand.kalenders.map { k ->
            {
                val aan = k.id !in stand.verborgen
                Row(
                    Modifier.fillMaxWidth().druk(schaal = .985f) { stand.wisselKalender(k.id) }.then(if (aan) Modifier.randkleur(duo(k.kleur), p.donker, .8f) else Modifier).heightIn(min = 52.dp).padding(16.dp, 8.dp)
                        .semantics(mergeDescendants = true) { selected = aan },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(Modifier.size(24.dp).then(if (aan) Modifier.background(k.kleur, CircleShape) else Modifier.border(2.dp, k.kleur, CircleShape)), contentAlignment = Alignment.Center) { if (aan) Icoon(Iconen.check, 15.dp, Color.White, 3f) }
                    Column(Modifier.weight(1f)) {
                        Tekst(k.naam, 17, if (aan) p.tekst else p.stil, FontWeight.Medium, regels = 1)
                        if (!k.eigen) Tekst("van ${k.eigenaar}", 13, p.stil, regels = 1)
                    }
                }
            }
        })
        Segmenten(listOf(Optie("systeem", "Systeem"), Optie("licht", "Licht"), Optie("donker", "Donker")), stand.thema) { stand.zetThema(it) }
        Groep(listOfNotNull(
            { Regel(Iconen.gear, "Instellingen en apparaten") { dicht { stand.naarBeheer = false; stand.instellingen = true } } },
            if (ik.beheerder) ({ Regel(Iconen.user, "Gebruikers beheren", if (stand.wachtenden > 0) "${stand.wachtenden} wacht" else null) { dicht { stand.naarBeheer = true; stand.instellingen = true } } }) else null,
            { Regel(Iconen.download, "App bijwerken", Updater.currentName(context)) { dicht(bijwerken) } },
            { Regel(Iconen.code, "Broncode website") { open("https://github.com/timmmmmmmmn/agenda") } },
            { Regel(Iconen.code, "Broncode Android-app") { open("https://github.com/timmmmmmmmn/agenda-android") } },
            { Regel(Iconen.out, "Uitloggen", kleur = p.gevaar) { dicht { stand.logUit() } } },
        ))
    }
}

/** Regels bij elkaar in één vlak, met een dun lijntje ertussen. */
@Composable
fun Groep(regels: List<@Composable () -> Unit>, modifier: Modifier = Modifier, inspring: Int = 54) {
    val p = LocalPalet.current
    if (regels.isEmpty()) return
    Kaart(modifier.fillMaxWidth()) {
        Column {
            regels.forEachIndexed { i, r ->
                if (i > 0) Box(Modifier.padding(start = inspring.dp).fillMaxWidth().height(1.dp).background(p.lijn))
                r()
            }
        }
    }
}

@Composable
fun Regel(icoon: String, tekst: String, waarde: String? = null, kleur: Color = LocalPalet.current.tekst, modifier: Modifier = Modifier, klik: (() -> Unit)? = null) {
    val p = LocalPalet.current
    Row(
        modifier.fillMaxWidth().then(if (klik != null) Modifier.druk(schaal = .985f, klik = klik) else Modifier).heightIn(min = 52.dp).padding(16.dp, 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icoon(icoon, 22.dp, if (kleur == p.tekst) p.stil else kleur, 2f)
        Tekst(tekst, 17, kleur, modifier = Modifier.weight(1f))
        if (waarde != null) Tekst(waarde, 16, p.stil, regels = 1)
    }
}

// ---------- Zoeken ----------

@Composable
private fun Zoeken(stand: Agendastand) {
    val p = LocalPalet.current
    var q by remember { mutableStateOf("") }
    var uit by remember { mutableStateOf<List<Afspraak>?>(null) }
    var fout by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val fm = LocalFocusManager.current
    val klok = rememberKlok()
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(q, stand.versie) {
        val z = q.trim()
        if (z.length < 2) { uit = null; fout = null; return@LaunchedEffect }
        delay(200)
        try { uit = Server.rij("search?q=${Server.codeer(z)}").map { Afspraak.van(it) }; fout = null } catch (e: Exception) { if (e is CancellationException) throw e; fout = e.uitleg() }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RondeKnop(Iconen.left, "Terug", maat = 48.dp, vul = p.vlak) { fm.clearFocus(); stand.zoeken = false }
            Veld(q, { q = it }, Modifier.weight(1f).focusRequester(focus), "Zoek in je agenda", actie = ImeAction.Search, opActie = { fm.clearFocus() }, vul = p.vlak)
        }
        val lijst = uit ?: emptyList()
        val (straks, eerder) = lijst.partition { it.eind > klok }
        val rol = rememberLazyListState()
        LazyColumn(Modifier.widthIn(max = 700.dp).fillMaxSize().imePadding().vervaag(rol), rol, contentPadding = PaddingValues(top = 12.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (fout != null) item { Tekst(fout!!, 15, p.gevaar, modifier = Modifier.padding(6.dp, 14.dp)) }
            else if (uit?.isEmpty() == true) item { Tekst("Niets gevonden voor “${q.trim()}”", 16, p.stil, modifier = Modifier.padding(6.dp, 14.dp)) }
            for ((kop, deel) in listOf("Komt nog" to straks, "Eerder" to eerder)) {
                if (deel.isEmpty()) continue
                item(kop) { Kopje(kop, Modifier.padding(start = 6.dp, top = 10.dp, bottom = 2.dp)) }
                items(deel, { it.occ }) { a ->
                    val d = a.begin.toLocalDate()
                    AfspraakKaart(stand, a, d, klok, extra = "${d.dg} ${d.dayOfMonth} ${d.mnd}" + if (d.year != stand.vandaag.year) " ${d.year}" else "") { fm.clearFocus(); stand.openen(a.id, a.key, a) }
                }
            }
        }
    }
}
