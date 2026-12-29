package nl.timvanbergen.agenda

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

val MAANDEN = listOf("januari", "februari", "maart", "april", "mei", "juni", "juli", "augustus", "september", "oktober", "november", "december")
val MND = listOf("jan", "feb", "mrt", "apr", "mei", "jun", "jul", "aug", "sep", "okt", "nov", "dec")
val DAGEN = listOf("maandag", "dinsdag", "woensdag", "donderdag", "vrijdag", "zaterdag", "zondag")
val DG = listOf("ma", "di", "wo", "do", "vr", "za", "zo")

val LocalDate.dag get() = DAGEN[dayOfWeek.value - 1]
val LocalDate.dg get() = DG[dayOfWeek.value - 1]
val LocalDate.maand get() = MAANDEN[monthValue - 1]
val LocalDate.mnd get() = MND[monthValue - 1]
val LocalDate.weekBegin: LocalDate get() = minusDays((dayOfWeek.value - 1).toLong())
val LocalDate.weekNr get() = get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
fun String.hoofd() = replaceFirstChar { it.uppercase() }
fun LocalDateTime.hm() = "%d:%02d".format(hour, minute)
fun LocalDateTime.hm2() = "%02d:%02d".format(hour, minute)

class Deling(val id: Long, val gebruiker: String, val naam: String, val schrijven: Boolean)

class Kalender(
    val id: String, val naam: String, val hex: String, val eigen: Boolean, val schrijven: Boolean,
    val eigenaar: String, val gedeeld: List<Deling>,
) {
    val kleur = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Gray)
    fun vol(donker: Boolean) = lerp(kleur, Color.Black, if (donker) .12f else .14f)

    companion object {
        fun van(o: JSONObject) = Kalender(
            o.getString("id"), o.tekst("name"), o.tekst("color"), o.optBoolean("is_owner"), o.optBoolean("can_write"),
            o.optJSONObject("owner")?.tekst("full_name").orEmpty(),
            o.optJSONArray("shares").objecten().map { Deling(it.getLong("user_id"), it.tekst("username"), it.tekst("full_name"), it.optBoolean("can_write")) },
        )
    }
}

/** Eén keer dat een afspraak voorkomt. Bij "hele dag" is [eind] de dag erna om middernacht. */
data class Afspraak(
    val id: Long, val key: Long, val kalender: String, val schrijven: Boolean, val titel: String, val locatie: String, val notities: String,
    val heleDag: Boolean, val begin: LocalDateTime, val eind: LocalDateTime, val herhaalt: Boolean,
) {
    val occ get() = "$id|$key"
    val naam get() = titel.ifEmpty { "(geen titel)" }

    fun op(dag: LocalDate): Boolean {
        val van = dag.atStartOfDay()
        return begin < van.plusDays(1) && (eind > van || (eind == begin && begin >= van))
    }

    companion object {
        fun moment(s: String, heleDag: Boolean): LocalDateTime =
            if (heleDag) LocalDate.parse(s).atStartOfDay() else Instant.parse(s).atZone(ZoneId.systemDefault()).toLocalDateTime()

        fun van(o: JSONObject): Afspraak {
            val hele = o.optBoolean("allDay")
            return Afspraak(
                o.getLong("id"), o.optLong("key"), o.tekst("calendar_id"), o.optBoolean("can_write"), o.tekst("title"), o.tekst("location"),
                o.tekst("notes"), hele, moment(o.getString("start"), hele), moment(o.getString("end"), hele), o.optBoolean("recurring"),
            )
        }
    }
}

// ---------- Naast elkaar zetten ----------

class Blok(val a: Afspraak, val van: Int, val tot: Int) {
    var kolom = 0
    var kolommen = 1
}

private const val MINSTENS = 24

/** Overlappende afspraken van één dag naast elkaar zetten. */
fun indelen(afspraken: List<Afspraak>, dag: LocalDate): List<Blok> {
    val nul = dag.atStartOfDay()
    val blokken = afspraken.filter { !it.heleDag && it.op(dag) }.map {
        val s = ChronoUnit.MINUTES.between(nul, it.begin).toInt().coerceIn(0, 1440)
        val e = ChronoUnit.MINUTES.between(nul, it.eind).toInt().coerceIn(s, 1440)
        Blok(it, s, e)
    }.sortedWith(compareBy({ it.van }, { -(it.tot - it.van) }))
    var groep = ArrayList<Blok>()
    var grens = -1
    fun sluit() {
        val kolommen = ArrayList<Int>()
        for (b in groep) {
            val e = maxOf(b.tot, b.van + MINSTENS)
            val i = kolommen.indexOfFirst { it <= b.van }
            if (i < 0) { b.kolom = kolommen.size; kolommen += e } else { b.kolom = i; kolommen[i] = e }
        }
        groep.forEach { it.kolommen = kolommen.size }
        groep = ArrayList()
        grens = -1
    }
    for (b in blokken) {
        if (groep.isNotEmpty() && b.van >= grens) sluit()
        groep += b
        grens = maxOf(grens, maxOf(b.tot, b.van + MINSTENS))
    }
    sluit()
    return blokken
}

/** Loopt over meer dagen (of duurt de hele dag) en hoort dus als balk bovenaan. */
val Afspraak.balk get() = heleDag || eind > begin.toLocalDate().plusDays(1).atStartOfDay()

/**
 * Per dag van een week wat er onder elkaar staat. Balken houden de hele week dezelfde regel,
 * zodat ze doorlopen; null is een lege plek ertussen. Losse afspraken vullen de gaten op.
 */
fun weekbanen(lijst: List<Afspraak>, begin: LocalDate): List<List<Afspraak?>> {
    val dagen = List(7) { ArrayList<Afspraak?>() }
    for (a in lijst.filter { it.balk }.sortedWith(compareBy({ it.begin }, { -ChronoUnit.HOURS.between(it.begin, it.eind) }))) {
        val op = (0..6).filter { a.op(begin.plusDays(it.toLong())) }
        if (op.isEmpty()) continue
        var baan = 0
        while (op.any { dagen[it].getOrNull(baan) != null }) baan++
        op.forEach { d -> while (dagen[d].size <= baan) dagen[d] += null; dagen[d][baan] = a }
    }
    for (a in lijst.filter { !it.balk }.sortedBy { it.begin }) for (d in 0..6) if (a.op(begin.plusDays(d.toLong()))) {
        val gat = dagen[d].indexOf(null)
        if (gat >= 0) dagen[d][gat] = a else dagen[d] += a
    }
    return dagen
}

// ---------- Herhalen ----------

val WEEKDAGEN = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
val WERKDAGEN = WEEKDAGEN.take(5)
val LocalDate.wd get() = WEEKDAGEN[dayOfWeek.value - 1]
private val RANG = listOf("eerste", "tweede", "derde", "vierde", "vijfde")

data class Regel(
    val soort: String = "WEEKLY", val elke: Int = 1, val dagen: List<String> = emptyList(), val maandelijks: String = "day",
    val einde: String = "never", val tot: LocalDate? = null, val aantal: Int = 10,
) {
    val werkdagen get() = soort == "WEEKLY" && elke == 1 && einde == "never" && dagen == WERKDAGEN

    fun naarJson(begin: LocalDate) = json(
        "freq" to soort, "interval" to elke,
        "byday" to org.json.JSONArray(dagen.ifEmpty { listOf(begin.wd) }),
        "monthly" to maandelijks, "end" to einde, "until" to (tot?.toString() ?: ""), "count" to aantal,
    )

    fun uitleg(begin: LocalDate): String {
        var t = if (elke > 1) "Elke $elke ${eenheid(soort, true)}" else "Elke ${eenheid(soort, false)}"
        if (soort == "YEARLY") t = if (elke > 1) "Elke $elke jaar" else "Elk jaar"
        if (soort == "WEEKLY") {
            val d = dagen.ifEmpty { listOf(begin.wd) }
            t += " op " + WEEKDAGEN.filter { it in d }.joinToString(", ") { DG[WEEKDAGEN.indexOf(it)] }
        }
        if (soort == "MONTHLY") t += " op " + (maandOpties(begin).firstOrNull { it.first == maandelijks } ?: maandOpties(begin)[0]).second
        if (einde == "until" && tot != null) t += ", tot en met ${tot.dayOfMonth} ${tot.maand} ${tot.year}"
        if (einde == "count") t += ", $aantal keer"
        return "$t."
    }

    companion object {
        fun eenheid(soort: String, meer: Boolean) = when (soort) {
            "DAILY" -> if (meer) "dagen" else "dag"
            "WEEKLY" -> if (meer) "weken" else "week"
            "MONTHLY" -> if (meer) "maanden" else "maand"
            else -> "jaar"
        }

        /** Op welke manieren een maandelijkse herhaling vanaf deze dag kan vallen. */
        fun maandOpties(d: LocalDate): List<Pair<String, String>> = buildList {
            val n = (d.dayOfMonth + 6) / 7
            add("day" to "dag ${d.dayOfMonth}")
            if (n <= 4) add("nth" to "de ${RANG[n - 1]} ${d.dag}")
            if (d.dayOfMonth + 7 > d.lengthOfMonth()) add("last" to "de laatste ${d.dag}")
        }

        fun van(o: JSONObject) = Regel(
            o.tekst("freq").ifEmpty { "WEEKLY" }, o.optInt("interval", 1).coerceAtLeast(1),
            o.optJSONArray("byday").let { a -> if (a == null) emptyList() else List(a.length()) { a.getString(it) } }.sortedBy { WEEKDAGEN.indexOf(it) },
            o.tekst("monthly").ifEmpty { "day" }, o.tekst("end").ifEmpty { "never" },
            o.tekst("until").let { runCatching { LocalDate.parse(it) }.getOrNull() }, o.optInt("count", 10).let { if (it < 1) 10 else it },
        )
    }
}

