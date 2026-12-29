package nl.timvanbergen.agenda

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Het afspraakscherm: wat er is ingevuld, en hoe dat naar de server gaat. */
class Formulier(private val stand: Agendastand) {
    var id by mutableStateOf<Long?>(null)
    var alleenLezen by mutableStateOf(false)
    /** Details (herhaling, melding) zijn binnen; tot die tijd kun je niet opslaan. */
    var klaar by mutableStateOf(true)
    var bezig by mutableStateOf(false)
    var fout by mutableStateOf<String?>(null)
    var geraakt = false
    /** Eerst laten zien; pas na het potlood wijzigen. */
    var kijken by mutableStateOf(false)
    /** Bij een nieuwe afspraak: null is het kleine blaadje, anders alle velden (met de naam van het veld dat je aantikte). */
    var meer by mutableStateOf<String?>(null)
    /** Meteen het toetsenbord erbij. */
    var typen = false

    var titel by mutableStateOf("")
    var heleDag by mutableStateOf(false)
    var begin: LocalDateTime by mutableStateOf(LocalDateTime.now())
    var eind: LocalDateTime by mutableStateOf(LocalDateTime.now())
    var kalender by mutableStateOf("")
    /** none, daily, weekly, monthly, yearly, workdays, rule, of custom (te ingewikkeld: blijft zoals het is). */
    var herhaal by mutableStateOf("none")
    var regel by mutableStateOf(Regel())
    /** Hoort bij een reeks, ook als de details daarvan nog onderweg zijn. */
    var herhaalt by mutableStateOf(false)
        private set
    var locatie by mutableStateOf("")
    var melding by mutableStateOf<Int?>(15)
    var notities by mutableStateOf("")

    /** "this" of "all" bij een herhaling die je mag wijzigen, anders null. */
    var bereik by mutableStateOf<String?>(null)
        private set
    var details by mutableStateOf<JSONObject?>(null)
        private set
    private var occ: Long? = null

    fun leeg(op: LocalDateTime, hele: Boolean, kal: String) {
        begin = op
        eind = if (hele) op else op.plusHours(1)
        heleDag = hele
        kalender = kal
    }

    fun voorlopig(a: Afspraak) {
        klaar = false
        alleenLezen = !a.schrijven
        titel = a.titel; locatie = a.locatie; notities = a.notities; kalender = a.kalender
        melding = null
        herhaalt = a.herhaalt
        tijden(a.heleDag, a.begin, a.eind)
    }

    private fun tijden(hele: Boolean, van: LocalDateTime, tot: LocalDateTime) {
        heleDag = hele
        if (hele) {
            begin = van.toLocalDate().atTime(9, 0)
            eind = maxOf(tot.toLocalDate().minusDays(1), van.toLocalDate()).atTime(10, 0)
        } else { begin = van; eind = tot }
    }

    private fun vul(o: JSONObject) {
        titel = o.tekst("title"); locatie = o.tekst("location"); notities = o.tekst("notes")
        melding = if (o.isNull("alarm")) null else o.optInt("alarm")
        val hele = o.optBoolean("allDay")
        tijden(hele, Afspraak.moment(o.getString("start"), hele), Afspraak.moment(o.getString("end"), hele))
    }

    /** De volledige afspraak van de server; wat je intussen al typte blijft staan. */
    fun compleet(o: JSONObject) {
        val wasGeraakt = geraakt
        details = o
        id = o.getLong("id")
        alleenLezen = !o.optBoolean("can_write")
        kalender = o.tekst("calendar_id")
        val voorkomen = o.optJSONObject("occurrence")
        occ = voorkomen?.optLong("key")
        zetHerhaling(o.tekst("repeat").ifEmpty { "none" }, o.optJSONObject("rule"))
        if (wasGeraakt) { if (melding == null && !o.isNull("alarm")) melding = o.optInt("alarm") } else vul(voorkomen ?: o)
        herhaalt = herhaal != "none"
        bereik = if (voorkomen != null && !alleenLezen) "this" else null
        klaar = true
    }

    private fun zetHerhaling(waarde: String, r: JSONObject?) {
        herhaal = waarde
        if (r == null) return
        val nieuw = Regel.van(r)
        if (waarde == "custom" && r.optBoolean("editable")) { regel = nieuw; herhaal = if (nieuw.werkdagen) "workdays" else "rule" }
    }

    fun kiesBereik(b: String) {
        bereik = b
        val o = details ?: return
        vul(if (b == "this") o.getJSONObject("occurrence") else o)
        if (b == "all") zetHerhaling(o.tekst("repeat").ifEmpty { "none" }, o.optJSONObject("rule"))
    }

    fun kiesHerhaling(h: String) {
        geraakt = true
        herhaal = h
        if (h == "rule") regel = Regel(dagen = listOf(begin.toLocalDate().wd), tot = begin.toLocalDate().plusDays(90))
    }

    /** Het begin verschuiven neemt het einde mee. */
    fun zetBegin(b: LocalDateTime) {
        geraakt = true
        val duur = Duration.between(begin, eind)
        begin = b
        eind = b.plus(duur)
        if (Regel.maandOpties(b.toLocalDate()).none { it.first == regel.maandelijks }) regel = regel.copy(maandelijks = "day")
    }

    /** Zoals de server hem wil hebben. */
    fun body(nieuw: Boolean = false): JSONObject {
        val van = begin.toLocalDate()
        fun t(d: LocalDateTime) = "${d.toLocalDate()}T${d.hm2()}"
        val body = json(
            "title" to titel.trim(), "location" to locatie.trim(), "notes" to notities.trim(), "allDay" to heleDag,
            "start" to if (heleDag) van.toString() else t(begin),
            "end" to if (heleDag) eind.toLocalDate().plusDays(1).toString() else t(eind),
            "tz" to ZoneId.systemDefault().id, "alarm" to (melding ?: "none"),
        )
        if (bereik == "this" && !nieuw) body.put("scope", "this").put("occurrence", occ)
        else {
            body.put("calendar_id", kalender)
            when (herhaal) {
                "rule" -> body.put("repeat", "rule").put("rule", regel.naarJson(van))
                "workdays" -> body.put("repeat", "rule").put("rule", Regel(dagen = WERKDAGEN).naarJson(van))
                else -> body.put("repeat", herhaal)
            }
        }
        return body
    }

    fun opslaan() {
        if (bezig || !klaar || alleenLezen) return
        val van = begin.toLocalDate()
        val metRegel = bereik != "this" && herhaal == "rule"
        fout = when {
            metRegel && regel.einde == "until" && (regel.tot ?: LocalDate.MIN) < van -> "De herhaling stopt voordat de afspraak begint."
            heleDag && eind.toLocalDate() < van -> "De einddatum ligt voor de begindatum."
            !heleDag && eind < begin -> "De eindtijd ligt voor de begintijd."
            else -> null
        }
        if (fout != null) return
        val body = body()
        bezig = true
        val nummer = id
        stand.doe {
            try {
                if (nummer == null) Server.vraag("events", "POST", body) else Server.vraag("events/$nummer", "PATCH", body)
                if (stand.formulier === this) stand.formulier = null
                if (nummer == null) stand.onthoudKalender(kalender)
                stand.meldingen.toon(if (nummer == null) "Afspraak toegevoegd" else "Afspraak bijgewerkt")
                stand.agendaVeranderd()
            } catch (e: ServerFout) {
                fout = e.uitleg()
            } catch (e: java.io.IOException) {
                fout = e.uitleg()
            } finally {
                bezig = false
            }
        }
    }

    fun verwijder(heleReeks: Boolean) {
        val nummer = id ?: return
        stand.formulier = null
        stand.verwijder(nummer, if (heleReeks) null else occ, herhaalt)
    }

    fun alsAfspraak() = Afspraak(
        id ?: 0, occ ?: 0, kalender, !alleenLezen, titel, locatie, notities, heleDag,
        if (heleDag) begin.toLocalDate().atStartOfDay() else begin, if (heleDag) eind.toLocalDate().plusDays(1).atStartOfDay() else eind, herhaalt,
    )

    fun zetDuur(minuten: Long) { geraakt = true; eind = begin.plusMinutes(minuten) }

    fun vult(v: Vondst) {
        titel = v.titel
        val dag = v.dag ?: begin.toLocalDate()
        if (v.van != null) {
            heleDag = false
            begin = dag.atTime(v.van)
            eind = if (v.tot != null) dag.atTime(v.tot).let { if (it <= begin) it.plusDays(1) else it } else begin.plusHours(1)
        } else zetDatum(false, dag)
        geraakt = true
    }

    fun zetTijd(eindeOok: Boolean, t: LocalTime) { if (eindeOok) { geraakt = true; eind = eind.with(t).let { e -> if (e <= begin && e.toLocalDate() == begin.toLocalDate()) e.plusDays(1) else if (e.toLocalDate() == begin.toLocalDate().plusDays(1) && e.minusDays(1) > begin && t > begin.toLocalTime()) e.minusDays(1) else e } } else zetBegin(begin.with(t)) }
    fun zetDatum(eindeOok: Boolean, d: LocalDate) { if (eindeOok) { geraakt = true; eind = maxOf(d.atTime(eind.toLocalTime()), begin) } else zetBegin(d.atTime(begin.toLocalTime())) }
}
