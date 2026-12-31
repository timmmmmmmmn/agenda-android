package nl.timvanbergen.agenda

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.ui.Meldingen
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class Ik(val id: Long, val gebruiker: String, val naam: String, val email: String, val beheerder: Boolean) {
    companion object {
        fun van(o: JSONObject) = Ik(o.getLong("id"), o.tekst("username"), o.tekst("full_name"), o.tekst("email"), o.optBoolean("is_admin"))
    }
}

enum class Beeld { Laden, Inloggen, Agenda }
enum class Weergave(val id: String, val titel: String) { Planning("list", "Planning"), Dag("day", "Dag"), Week("week", "Week"), Maand("month", "Maand") }
enum class Verbinding { Goed, Bezig, Weg }

/** Alles wat de app weet en waar je naar kijkt. De schermen tekenen dit alleen. */
class Agendastand(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("agenda", Context.MODE_PRIVATE)
    val meldingen = Meldingen()

    var beeld by mutableStateOf(Beeld.Laden)
        private set
    var ik by mutableStateOf<Ik?>(null)
    var kalenders by mutableStateOf<List<Kalender>>(emptyList())
        private set
    var verborgen by mutableStateOf<Set<String>>(emptySet())
        private set
    var thema by mutableStateOf("systeem")
        private set
    var weergave by mutableStateOf(Weergave.Planning)
        private set
    /** De laatst gekozen dag-, week- of maandweergave; dat staat op het tabblad. */
    var kalenderWeergave by mutableStateOf(Weergave.Dag)
        private set
    /** Genoeg ruimte om de planning naast de kalender te zetten (tablet, uitgeklapt, liggend). */
    var breed by mutableStateOf(false)
        private set
    var dag: LocalDate by mutableStateOf(LocalDate.now())
    var vandaag: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var verbinding by mutableStateOf(Verbinding.Goed)
        private set
    var wachtenden by mutableStateOf(0)

    var zoeken by mutableStateOf(false)
    var instellingen by mutableStateOf(false)
    var naarBeheer = false
    var formulier by mutableStateOf<Formulier?>(null)
    /** Het blad met agenda's, thema en account. */
    var menublad by mutableStateOf(false)
    /** De dag waarvan het lijstje openstaat in de maandweergave. */
    var dagblad by mutableStateOf<LocalDate?>(null)
    /** Waar Terug naartoe gaat als je vanuit week, maand of planning een dag hebt geopend. */
    var terug by mutableStateOf<Weergave?>(null)
        private set
    /** Hoe hoog een uur is in de dag- en weekweergave; met twee vingers aan te passen. */
    var uurHoogte by mutableFloatStateOf(prefs.getFloat("uurhoogte", 58f))
        private set

    /** Een opdracht van de widget die wacht tot de agenda er staat. */
    private var straks: (() -> Unit)? = null

    val kalender: (String) -> Kalender? = { id -> kalenders.firstOrNull { it.id == id } }
    fun zichtbaar(lijst: List<Afspraak>) = lijst.filter { it.kalender !in verborgen && kalender(it.kalender) != null }

    // ---------- Begin ----------

    fun begin() {
        if (beeld != Beeld.Laden) return
        val context = getApplication<Application>()
        Verhuizing.ruimOp(context)
        viewModelScope.launch {
            if (Verhuizing.nodig(context)) {
                Sessie.cookie(context)
                Verhuizing.lees(context)?.let { neemOver(it) }
                Verhuizing.klaar(context)
            }
            leesVoorkeuren()
            if (Sessie.cookie(context) == null) { beeld = Beeld.Inloggen; return@launch }
            leesGeheugen()
            if (ik != null) toonAgenda()
            try {
                ik = haalIk()
                toonAgenda()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is ServerFout && e.status == 401) uitgelogd()
                else if (ik == null) { verbinding = Verbinding.Weg; beeld = Beeld.Inloggen }
            }
        }
    }

    private fun neemOver(oud: JSONObject) {
        fun waarde(k: String) = oud.tekst(k).trim('"')
        prefs.edit().apply {
            runCatching { JSONArray(oud.tekst("hiddenCals")) }.getOrNull()?.let { a -> putStringSet("verborgen", (0 until a.length()).map { a.getString(it) }.toSet()) }
            waarde("theme").takeIf { it in listOf("systeem", "licht", "donker") }?.let { putString("thema", it) }
            waarde("view").takeIf { v -> Weergave.entries.any { it.id == v && it != Weergave.Planning } }?.let { putString("weergave", it) }
        }.commit()
    }

    private fun leesVoorkeuren() {
        verborgen = prefs.getStringSet("verborgen", emptySet())!!.toSet()
        thema = prefs.getString("thema", "systeem")!!
        kalenderWeergave = Weergave.entries.firstOrNull { it.id == prefs.getString("weergave", "day") } ?: Weergave.Dag
    }

    private suspend fun haalIk(): Ik {
        val o = Server.obj("me")
        prefs.edit().putString("ik", o.toString()).apply()
        return Ik.van(o)
    }

    /** De vorige stand, zodat er meteen iets staat, ook zonder internet. */
    private fun leesGeheugen() {
        runCatching {
            ik = prefs.getString("ik", null)?.let { Ik.van(JSONObject(it)) }
            kalenders = JSONArray(prefs.getString("kalenders", "[]")).objecten().map { Kalender.van(it) }
            val snap = JSONObject(prefs.getString("planning", null) ?: return)
            if (snap.getString("dag") == LocalDate.now().toString()) {
                planning.clear()
                planning += snap.getJSONArray("afspraken").objecten().map { Afspraak.van(it) }
                planningTot = LocalDate.parse(snap.getString("tot"))
            }
        }
    }

    private fun toonAgenda() {
        if (beeld == Beeld.Agenda) return
        beeld = Beeld.Agenda
        spring = vandaag
        ververs()
        telWachtenden()
        straks?.let { straks = null; it() }
    }

    fun zodraKlaar(doe: () -> Unit) { if (beeld == Beeld.Agenda) doe() else straks = doe }

    suspend fun ingelogd() {
        ik = haalIk()
        weergave = Weergave.Planning
        dag = LocalDate.now()
        if (breed) weergave = kalenderWeergave
        toonAgenda()
        agendaVeranderd()
    }

    fun logUit() {
        viewModelScope.launch {
            runCatching { Server.vraag("logout", "POST") }
            uitgelogd()
        }
    }

    private fun uitgelogd() {
        val context = getApplication<Application>()
        Sessie.bewaar(context, null)
        prefs.edit().remove("ik").remove("kalenders").remove("planning").remove("verborgen").apply()
        ik = null
        kalenders = emptyList()
        verborgen = emptySet()
        geheugen.clear()
        planningOpnieuw()
        zoeken = false; instellingen = false; formulier = null; menublad = false; dagblad = null; wachtenden = 0
        weergave = Weergave.Planning
        beeld = Beeld.Inloggen
        Thread { AgendaSync.forget(context); AgendaWidget.forget(context) }.start()
    }

    // ---------- Voorkeuren ----------

    fun zetThema(t: String) { thema = t; prefs.edit().putString("thema", t).apply() }

    fun wisselKalender(id: String) {
        verborgen = if (id in verborgen) verborgen - id else verborgen + id
        prefs.edit().putStringSet("verborgen", verborgen).apply()
        VolgendeWidget.teken(getApplication<Application>())
    }

    fun zetBreed(b: Boolean) {
        if (b == breed) return
        breed = b
        if (b && weergave == Weergave.Planning) weergave = kalenderWeergave
        laad()
    }

    fun toon(w: Weergave) {
        if (w == weergave || (breed && w == Weergave.Planning)) return
        terug = null
        weergave = w
        if (w == Weergave.Planning) spring = dag
        if (w != Weergave.Planning) { kalenderWeergave = w; prefs.edit().putString("weergave", w.id).apply() }
        laad()
    }

    fun naarDag(d: LocalDate, w: Weergave = Weergave.Dag) {
        if (w != weergave) { terug = weergave.takeIf { !breed || it != Weergave.Planning }; toon2(w) }
        blader(d)
    }

    fun gaTerug() { val w = terug ?: Weergave.Planning; terug = null; toon(w) }

    /** Naar een dag springen in de weergave die openstaat. */
    fun ganaar(d: LocalDate) {
        if (weergave == Weergave.Planning || breed) springNaar(d)
        if (weergave != Weergave.Planning) blader(d)
    }

    /** De planning is naar deze dag gescrold; de kop en de andere weergaven volgen. */
    fun kijkt(d: LocalDate) { if (weergave == Weergave.Planning && spring == null) dag = d }

    fun zoom(hoogte: Float) { uurHoogte = hoogte.coerceIn(34f, 132f) }
    fun bewaarZoom() { prefs.edit().putFloat("uurhoogte", uurHoogte).apply() }

    /** Naar een andere dag, week of maand geveegd; wat er al is staat er meteen. */
    fun blader(d: LocalDate) {
        dag = d
        if (vers(stuk(weergave, d))) buren(weergave) else laad()
    }

    private fun toon2(w: Weergave) {
        weergave = w
        kalenderWeergave = w
        prefs.edit().putString("weergave", w.id).apply()
    }

    // ---------- Laden ----------

    /** Opgehaalde stukken kalender: weken voor de dag- en weekweergave, zes weken voor een maand. */
    private class Stuk(val lijst: List<Afspraak>, val versie: Int)
    private val geheugen = mutableStateMapOf<Pair<LocalDate, LocalDate>, Stuk>()
    private val bezig = HashSet<Pair<LocalDate, LocalDate>>()
    /** Loopt op bij elke verversing; oudere stukken blijven zichtbaar tot het nieuwe er is. */
    var versie by mutableIntStateOf(0)
        private set
    private fun vers(s: Pair<LocalDate, LocalDate>) = geheugen[s]?.versie == versie
    private var laadt: Job? = null

    fun stuk(w: Weergave, d: LocalDate): Pair<LocalDate, LocalDate> =
        if (w == Weergave.Maand) d.withDayOfMonth(1).weekBegin.let { it to it.plusDays(42) } else d.weekBegin.let { it to it.plusDays(7) }

    fun afspraken(w: Weergave, d: LocalDate): List<Afspraak> = geheugen[stuk(w, d)]?.lijst ?: emptyList()

    private suspend fun haal(van: LocalDate, tot: LocalDate): List<Afspraak> {
        val z = ZoneId.systemDefault()
        fun t(d: LocalDate) = Server.codeer(d.atStartOfDay(z).toInstant().toString())
        return Server.rij("events?from=${t(van)}&to=${t(tot)}").map { Afspraak.van(it) }
    }

    private suspend fun haalKalenders() {
        val a = Server.vraag("calendars") as? JSONArray ?: return
        kalenders = a.objecten().map { Kalender.van(it) }
        prefs.edit().putString("kalenders", a.toString()).apply()
    }

    /** Alles opnieuw ophalen: bij het openen, elke minuut en na een wijziging. */
    fun ververs() {
        if (beeld != Beeld.Agenda) return
        val nu = LocalDate.now()
        if (nu != vandaag) {
            if (dag == vandaag) dag = nu
            vandaag = nu
            planningOpnieuw()
        }
        versie++
        laad(ookKalenders = true)
    }

    fun laad(ookKalenders: Boolean = false) {
        if (beeld != Beeld.Agenda) return
        laadt?.cancel()
        val w = weergave
        val nummer = versie
        laadt = viewModelScope.launch {
            verbinding = Verbinding.Bezig
            try {
                coroutineScope {
                    val k = if (ookKalenders || kalenders.isEmpty()) async { haalKalenders() } else null
                    if (w == Weergave.Planning || breed) launch { laadPlanning() }
                    if (w != Weergave.Planning) {
                        val s = stuk(w, dag)
                        geheugen[s] = Stuk(haal(s.first, s.second), nummer)
                    }
                    k?.await()
                }
                if (geheugen.size > 40) geheugen.entries.filter { it.value.versie != nummer }.map { it.key }.forEach { geheugen.remove(it) }
                verbinding = Verbinding.Goed
                if (w != Weergave.Planning) buren(w)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is ServerFout && e.status == 401) uitgelogd() else verbinding = Verbinding.Weg
            }
        }
    }

    private fun buren(w: Weergave) {
        for (richting in listOf(1L, -1L)) {
            val d = if (w == Weergave.Maand) dag.withDayOfMonth(1).plusMonths(richting) else dag.plusWeeks(richting)
            haalStil(w, d)
        }
    }

    /** Op de achtergrond ophalen als het er nog niet (vers) is. */
    fun haalStil(w: Weergave, d: LocalDate) {
        val s = stuk(w, d)
        if (vers(s) || !bezig.add(s)) return
        val nummer = versie
        viewModelScope.launch {
            try { geheugen[s] = Stuk(haal(s.first, s.second), nummer) } catch (e: Exception) { if (e is CancellationException) throw e } finally { bezig.remove(s) }
        }
    }

    // ---------- Planning ----------

    val planning = mutableStateListOf<Afspraak>()
    var planningVan: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var planningTot: LocalDate by mutableStateOf(LocalDate.now())
        private set
    var planningOp by mutableStateOf(false)
        private set
    private var leeg = 0
    private var leegEerder = 0
    private var planningBezig = false
    /** De dag waar de planning naartoe moet scrollen zodra die geladen is. */
    var spring by mutableStateOf<LocalDate?>(null)

    private fun planningOpnieuw() {
        planning.clear()
        planningVan = LocalDate.now()
        planningTot = planningVan
        planningOp = false
        leeg = 0
        leegEerder = 0
        spring = planningVan
    }

    /** Naar een dag in de planning; wat ertussen zit wordt zo nodig eerst opgehaald. */
    fun springNaar(d: LocalDate) {
        spring = d
        if (d >= planningVan && d < planningTot) return
        viewModelScope.launch {
            try {
                val ver = if (d < planningVan) ChronoUnit.DAYS.between(d, planningTot) else ChronoUnit.DAYS.between(planningVan, d)
                if (ver > 330) {
                    // Te ver weg om alles ertussen te halen: daar opnieuw beginnen.
                    val van = d.minusDays(14)
                    val nieuw = haal(van, d.plusDays(STAP))
                    planning.clear()
                    planningVan = van; planningTot = d.plusDays(STAP); planningOp = false; leeg = 0; leegEerder = 0
                    voegIn(nieuw, van, planningTot)
                } else if (d < planningVan) {
                    val tot = planningVan
                    val nieuw = haal(d.minusDays(7), tot)
                    planningVan = d.minusDays(7)
                    voegIn(nieuw, planningVan, tot)
                } else {
                    val van = planningTot
                    val nieuw = haal(van, d.plusDays(STAP))
                    voegIn(nieuw, van, d.plusDays(STAP))
                    planningTot = maxOf(planningTot, d.plusDays(STAP))
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                spring = null
                meldingen.toon(e.uitleg())
            }
        }
    }

    private fun voegIn(nieuw: List<Afspraak>, van: LocalDate, tot: LocalDate) {
        val a = van.atStartOfDay()
        val b = tot.atStartOfDay()
        val alles = (planning.filter { !(it.begin >= a && it.begin < b) && !(van == planningVan && it.begin < a) } +
            nieuw.filter { it.begin >= a || van == planningVan })
            .distinctBy { it.occ }.sortedWith(compareBy({ it.begin }, { !it.heleDag }))
        if (alles != planning.toList()) { planning.clear(); planning.addAll(alles) }
    }

    private suspend fun laadPlanning() {
        val van = planningVan
        // Alles wat er al stond opnieuw (hooguit een jaar), en anders de eerste vier weken.
        val tot = if (planningTot > van) minOf(planningTot, van.plusDays(360)) else van.plusDays(STAP)
        val nieuw = haal(van, tot)
        if (van != planningVan) return
        voegIn(nieuw, van, tot)
        if (tot > planningTot) planningTot = tot
        if (van <= vandaag && tot > vandaag) bewaarPlanning(nieuw)
        // Meteen ook de afgelopen weken, zodat je gewoon omhoog kunt scrollen.
        if (van == vandaag) planningEerder()
    }

    private fun bewaarPlanning(nieuw: List<Afspraak>) {
        val van = vandaag
        val tot = van.plusDays(STAP)
        val z = ZoneId.systemDefault()
        fun t(d: LocalDateTime, hele: Boolean) = if (hele) d.toLocalDate().toString() else d.atZone(z).toInstant().toString()
        val rij = JSONArray()
        nieuw.filter { it.eind > van.atStartOfDay() && it.begin < tot.atStartOfDay() }.sortedWith(compareBy({ it.begin }, { !it.heleDag })).take(80).forEach {
            rij.put(json("id" to it.id, "key" to it.key, "calendar_id" to it.kalender, "can_write" to it.schrijven, "title" to it.titel, "location" to it.locatie, "notes" to it.notities,
                "allDay" to it.heleDag, "start" to t(it.begin, it.heleDag), "end" to t(it.eind, it.heleDag), "recurring" to it.herhaalt))
        }
        prefs.edit().putString("planning", json("dag" to van.toString(), "tot" to tot.toString(), "afspraken" to rij).toString()).apply()
    }

    fun planningVerder(doorgaan: Boolean = false) {
        if (doorgaan) { planningOp = false; leeg = 0 }
        if (planningBezig || planningOp || planningTot <= planningVan) return
        planningBezig = true
        viewModelScope.launch {
            try {
                val van = planningTot
                val tot = van.plusDays(STAP)
                val nieuw = haal(van, tot)
                if (van != planningTot) return@launch
                val eerst = planning.size
                voegIn(nieuw, van, tot)
                leeg = if (planning.size > eerst) 0 else leeg + STAP.toInt()
                if (leeg >= 365) planningOp = true
                planningTot = tot
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                verbinding = Verbinding.Weg
            } finally {
                planningBezig = false
            }
        }
    }

    fun planningEerder() {
        if (planningBezig || leegEerder >= 365 || planningTot <= planningVan) return
        planningBezig = true
        viewModelScope.launch {
            try {
                val tot = planningVan
                val van = tot.minusDays(STAP)
                val nieuw = haal(van, tot)
                if (tot != planningVan) return@launch
                val eerst = planning.size
                planningVan = van
                voegIn(nieuw, van, tot)
                leegEerder = if (planning.size > eerst) 0 else leegEerder + STAP.toInt()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                verbinding = Verbinding.Weg
            } finally {
                planningBezig = false
            }
        }
    }

    // ---------- Wijzigen ----------

    /** Na elke wijziging: opnieuw laden, en herinneringen en widget bijwerken. */
    fun agendaVeranderd() {
        ververs()
        val context = getApplication<Application>()
        Thread { AgendaSync.run(context); AgendaWidget.refresh(context) }.start()
    }

    private fun vervang(occ: String, door: Afspraak?) {
        geheugen.keys.toList().forEach { k -> geheugen[k]?.let { s -> if (s.lijst.any { it.occ == occ }) geheugen[k] = Stuk(s.lijst.mapNotNull { if (it.occ == occ) door else it }, s.versie) } }
        val i = planning.indexOfFirst { it.occ == occ }
        if (i >= 0) { if (door == null) planning.removeAt(i) else planning[i] = door }
    }

    /** Een afspraak is versleept; bij een herhaling gaat alleen dit ene voorkomen mee. */
    fun verplaats(a: Afspraak, begin: LocalDateTime, eind: LocalDateTime) {
        if (begin == a.begin && eind == a.eind) return
        vervang(a.occ, a.copy(begin = begin, eind = eind))
        fun t(d: LocalDateTime) = if (a.heleDag) d.toLocalDate().toString() else "${d.toLocalDate()}T${d.hm2()}"
        val body = json("move" to true, "allDay" to a.heleDag, "start" to t(begin), "end" to t(eind), "tz" to ZoneId.systemDefault().id)
        if (a.herhaalt) body.put("occurrence", a.key)
        viewModelScope.launch {
            try {
                Server.vraag("events/${a.id}", "PATCH", body)
                meldingen.toon(if (a.herhaalt) "Alleen deze keer verplaatst" else "Afspraak verplaatst")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                vervang(a.occ, a)
                meldingen.toon(e.uitleg())
            }
            agendaVeranderd()
        }
    }

    /** Alleen dit ene voorkomen ([key]) of alles. Een losse afspraak kun je daarna nog terughalen. */
    fun verwijder(id: Long, key: Long?, herhaalt: Boolean) {
        val weg = (geheugen.values.flatMap { it.lijst } + planning).filter { it.id == id && (key == null || it.key == key) }.map { it.occ }.distinct()
        weg.forEach { vervang(it, null) }
        viewModelScope.launch {
            try {
                val kopie = if (herhaalt) null else runCatching { Formulier(this@Agendastand).apply { compleet(Server.obj("events/$id")) }.body(nieuw = true) }.getOrNull()
                Server.vraag("events/$id" + if (key != null) "?occurrence=$key" else "", "DELETE")
                if (kopie != null) meldingen.toon("Afspraak verwijderd", "Ongedaan maken") {
                    doe { Server.vraag("events", "POST", kopie); agendaVeranderd() }
                } else meldingen.toon(if (key != null) "Deze keer is uit de reeks gehaald" else "Reeks verwijderd")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                meldingen.toon(e.uitleg())
            }
            agendaVeranderd()
        }
    }

    private fun schrijfbaar(): String? {
        val mijn = kalenders.filter { it.schrijven }
        val laatst = prefs.getString("laatste_kalender", null)
        return (mijn.firstOrNull { it.id == laatst && it.id !in verborgen } ?: mijn.firstOrNull { it.id !in verborgen } ?: mijn.firstOrNull())?.id
    }

    fun onthoudKalender(id: String) { prefs.edit().putString("laatste_kalender", id).apply() }

    /** Een nieuwe afspraak; staat er al een half ingevuld blaadje open, dan verschuift alleen de tijd. */
    fun nieuw(op: LocalDateTime? = null, heleDag: Boolean = false, tot: LocalDateTime? = null) {
        formulier?.let { f -> if (op != null && f.id == null && f.meer == null && !f.bezig) { f.heleDag = heleDag; f.zetBegin(op); if (tot != null) f.eind = tot; return } }
        val kal = schrijfbaar() ?: return meldingen.toon("Je hebt geen agenda waarin je mag schrijven.")
        val begin = op ?: run {
            val nu = LocalDateTime.now()
            val (van, eind) = stuk(weergave, dag)
            val hier = weergave == Weergave.Planning || dag == nu.toLocalDate() || (weergave != Weergave.Dag && nu.toLocalDate() >= van && nu.toLocalDate() < eind)
            if (hier) nu.toLocalDate().atTime(minOf(23, nu.hour + 1), 0) else dag.atTime(9, 0)
        }
        formulier = Formulier(this).apply { typen = op == null || weergave == Weergave.Maand; leeg(begin, heleDag, kal); if (tot != null) eind = tot }
    }

    /** Het blad dicht; wat je al had ingevuld is nog even terug te halen. */
    fun sluitFormulier() {
        val f = formulier ?: return
        formulier = null
        if (!f.kijken && f.geraakt && !f.bezig) meldingen.toon("Niet opgeslagen", "Terughalen") { f.typen = false; formulier = f }
    }

    fun dupliceer(a: Afspraak) {
        val kal = a.kalender.takeIf { a.schrijven } ?: schrijfbaar() ?: return meldingen.toon("Je hebt geen agenda waarin je mag schrijven.")
        formulier = Formulier(this).apply { voorlopig(a); alleenLezen = false; herhaal = "none"; melding = 15; kalender = kal; klaar = true; kijken = false; meer = "" }
    }

    /** Een afspraak openen om te bekijken, of meteen om te wijzigen. */
    fun openen(id: Long, key: Long?, bekend: Afspraak? = null, wijzig: Boolean = false) {
        val f = Formulier(this)
        val a = bekend ?: (planning + geheugen.values.flatMap { it.lijst }).firstOrNull { it.id == id && (key == null || it.key == key) }
        f.id = id
        f.kijken = !wijzig
        f.meer = ""
        if (a != null) { f.voorlopig(a); formulier = f }
        viewModelScope.launch {
            try {
                val o = Server.obj("events/$id" + if (key != null) "?occurrence=$key" else "")
                f.compleet(o)
                if (a == null) formulier = f
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (e is ServerFout || a == null) { if (formulier === f) formulier = null; meldingen.toon(e.uitleg()) }
                else if (wijzig) f.fout = e.uitleg()
            }
        }
    }

    fun telWachtenden() {
        if (ik?.beheerder != true) return
        viewModelScope.launch { runCatching { Server.rij("admin/users").count { it.tekst("status") == "pending" } }.onSuccess { wachtenden = it } }
    }

    fun doe(werk: suspend () -> Unit) = viewModelScope.launch {
        try { werk() } catch (e: Exception) { if (e is CancellationException) throw e; meldingen.toon(e.uitleg()) }
    }

    private companion object { const val STAP = 28L }
}
