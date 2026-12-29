package nl.timvanbergen.agenda

import java.time.LocalDate
import java.time.LocalTime

/** Een datum en/of tijd die in de titel is meegetypt. [titel] is wat er zonder die woorden overblijft. */
class Vondst(val titel: String, val dag: LocalDate?, val van: LocalTime?, val tot: LocalTime?)

private val TUSSEN = Regex("""\b(?:om\s+|van\s+)?(\d{1,2})(?:[:.](\d{2}))?\s*(?:u(?:ur)?)?\s*(?:-|–|tot)\s*(\d{1,2})(?:[:.](\d{2}))?\s*(?:u(?:ur)?)?(?!\d)\b""", RegexOption.IGNORE_CASE)
private val PRECIES = Regex("""\b(?:om\s+)?(\d{1,2})[:.](\d{2})(?:\s*u(?:ur)?)?\b""", RegexOption.IGNORE_CASE)
private val HEEL = Regex("""\b(?:om\s+(\d{1,2})(?:\s*u(?:ur)?)?|(\d{1,2})\s*u(?:ur)?)\b""", RegexOption.IGNORE_CASE)
private val HALF = Regex("""\b(?:om\s+)?half\s+(\d{1,2})\b""", RegexOption.IGNORE_CASE)
private val DATUM = Regex("""\b(?:op\s+)?(\d{1,2})\s+(jan|feb|mrt|maart|apr|mei|jun|jul|aug|sep|okt|nov|dec)[a-z]*\b""", RegexOption.IGNORE_CASE)
private val WOORD = Regex("""\b(vandaag|vanavond|vanmiddag|vanochtend|morgenavond|morgenmiddag|morgenochtend|overmorgen|morgen)\b""", RegexOption.IGNORE_CASE)
private val WEEKDAG = Regex("""\b(?:op\s+)?((?:volgende|aanstaande)\s+)?(maandag|dinsdag|woensdag|donderdag|vrijdag|zaterdag|zondag)\b""", RegexOption.IGNORE_CASE)

/** "Tandarts vrijdag 14:30" → vrijdag, half drie, met "Tandarts" als titel. Null als er niets in staat. */
fun leesZin(zin: String, vandaag: LocalDate): Vondst? {
    var rest = zin
    var dag: LocalDate? = null
    var laat = false
    fun weg(m: MatchResult) { rest = rest.replaceRange(m.range, " ") }

    DATUM.find(rest)?.let { m ->
        val maand = m.groupValues[2].lowercase().let { w -> if (w == "maart") 3 else MND.indexOf(w) + 1 }
        val d = runCatching { LocalDate.of(vandaag.year, maand, m.groupValues[1].toInt()) }.getOrNull() ?: return@let
        dag = if (d < vandaag) d.plusYears(1) else d
        weg(m)
    }
    if (dag == null) WOORD.find(rest)?.let { m ->
        val w = m.value.lowercase()
        dag = when { w == "overmorgen" -> vandaag.plusDays(2); w.startsWith("morgen") -> vandaag.plusDays(1); else -> vandaag }
        laat = w.endsWith("avond") || w.endsWith("middag")
        weg(m)
    }
    if (dag == null) WEEKDAG.find(rest)?.let { m ->
        val n = DAGEN.indexOf(m.groupValues[2].lowercase()) + 1
        var d = vandaag.plusDays(((n - vandaag.dayOfWeek.value + 7) % 7).toLong())
        if (d == vandaag) d = d.plusDays(7)
        if (m.groupValues[1].trim().equals("volgende", true) && d < vandaag.weekBegin.plusDays(7)) d = d.plusDays(7)
        dag = d
        weg(m)
    }

    fun tijd(u: String, m: String): LocalTime? {
        var uur = u.toIntOrNull() ?: return null
        val min = m.ifEmpty { "0" }.toInt()
        if (laat && uur in 1..11) uur += 12
        return if (uur in 0..23 && min in 0..59) LocalTime.of(uur, min) else null
    }
    var van: LocalTime? = null
    var tot: LocalTime? = null
    TUSSEN.find(rest)?.let { m ->
        val a = tijd(m.groupValues[1], m.groupValues[2])
        val b = tijd(m.groupValues[3], m.groupValues[4])
        if (a != null && b != null) { van = a; tot = b; weg(m) }
    }
    if (van == null) HALF.find(rest)?.let { m -> tijd(m.groupValues[1], "")?.let { van = it.minusMinutes(30); weg(m) } }
    if (van == null) PRECIES.find(rest)?.let { m -> tijd(m.groupValues[1], m.groupValues[2])?.let { van = it; weg(m) } }
    if (van == null) HEEL.find(rest)?.let { m -> tijd(m.groupValues[1].ifEmpty { m.groupValues[2] }, "")?.let { van = it; weg(m) } }

    if (dag == null && van == null) return null
    val titel = rest.replace(Regex("\\s+"), " ").trim().trim(',', '-', ' ')
    return Vondst(titel, dag, van, tot)
}
