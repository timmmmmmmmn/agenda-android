package nl.timvanbergen.agenda

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import nl.timvanbergen.agenda.ui.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

fun duurTekst(minuten: Long): String {
    val m = minuten.coerceAtLeast(0)
    val u = m / 60
    val r = m % 60
    return when {
        m < 60 -> "$m min"
        m >= 2880 && u % 24 == 0L -> "${u / 24} dagen"
        r == 0L -> "$u uur"
        r == 30L -> "$u½ uur"
        else -> "$u uur $r min"
    }
}

/** "19:30 – 21:00", of hoe een afspraak die over middernacht loopt er op deze dag uitziet. */
fun Afspraak.tijdOp(dag: LocalDate): String {
    if (heleDag) {
        val dagen = ChronoUnit.DAYS.between(begin.toLocalDate(), eind.toLocalDate())
        return if (dagen > 1) "Hele dag · dag ${ChronoUnit.DAYS.between(begin.toLocalDate(), dag) + 1} van $dagen" else "Hele dag"
    }
    val vanDag = begin.toLocalDate() == dag
    val totDag = eind <= dag.plusDays(1).atStartOfDay()
    return when {
        vanDag && totDag -> if (eind == begin) begin.hm() else "${begin.hm()} – ${eind.hm()}"
        vanDag -> "Vanaf ${begin.hm()}"
        totDag -> "Tot ${eind.hm()}"
        else -> "De hele dag"
    }
}

/** Het rode stipje van iets dat nu bezig is. */
@Composable
fun Nustip(maat: Dp = 8.dp) {
    val t = rememberInfiniteTransition(label = "nu")
    val a by t.animateFloat(.4f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "nu")
    Box(Modifier.size(maat).graphicsLayer { alpha = a }.background(Color(0xFFFF3B30), CircleShape))
}

/** Eén afspraak als kaart, met aan de zijkanten de kleur van de agenda. Vasthouden opent een snelmenu. */
@Composable
fun AfspraakKaart(stand: Agendastand, a: Afspraak, dag: LocalDate, klok: LocalDateTime, modifier: Modifier = Modifier, extra: String? = null, klik: () -> Unit = { stand.openen(a.id, a.key, a) }) {
    val p = LocalPalet.current
    val menu = LocalMenu.current
    val kleur = stand.kalender(a.kalender)?.kleur ?: p.stil
    val verloop = remember(kleur) { duo(kleur) }
    val voorbij = a.eind <= klok
    val bezig = !a.heleDag && a.begin <= klok && a.eind > klok
    var plek by remember { mutableStateOf(Rect.Zero) }
    Kaart(
        modifier.fillMaxWidth().onGloballyPositioned { plek = it.boundsInWindow() }
            .druk(schaal = .975f, lang = { menu.open(plek) { snelmenu(stand, a) } }, klik = klik)
            .alpha(if (voorbij) .55f else 1f), 18.dp,
    ) {
        Row(
            Modifier.fillMaxWidth().randkleur(verloop, p.donker).heightIn(min = if (a.heleDag) 44.dp else 60.dp).padding(16.dp, if (a.heleDag) 6.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Tekst(a.naam, 17, dikte = FontWeight.SemiBold, regels = 2, regel = 1.22f)
                val regel = listOfNotNull(extra, if (a.heleDag) null else a.tijdOp(dag), a.locatie.ifEmpty { null }).joinToString(" · ")
                if (regel.isNotEmpty()) Tekst(regel, 14, p.stil, regels = 1)
            }
            if (a.heleDag && extra == null) a.tijdOp(dag).removePrefix("Hele dag").removePrefix(" · ").let { if (it.isNotEmpty()) Tekst(it.hoofd(), 14, p.stil, regels = 1) }
            if (bezig) Nustip()
            if (a.herhaalt) Icoon(Iconen.repeat, 15.dp, p.stil.copy(alpha = .7f), 2f)
        }
    }
}

fun snelmenu(stand: Agendastand, a: Afspraak): List<Rij> = buildList {
    if (a.schrijven) add(Rij("wijzig", "Bewerken", icoon = Iconen.pencil) { stand.openen(a.id, a.key, a, wijzig = true) })
    add(Rij("kopie", "Dupliceren", icoon = Iconen.copy) { stand.dupliceer(a) })
    if (a.schrijven) {
        add(streepRij())
        if (a.herhaalt) {
            add(Rij("weg-een", "Alleen deze verwijderen", icoon = Iconen.trash, gevaar = true) { stand.verwijder(a.id, a.key, true) })
            add(Rij("weg-alles", "Hele reeks verwijderen", icoon = Iconen.trash, gevaar = true) { stand.verwijder(a.id, null, true) })
        } else add(Rij("weg", "Verwijderen", icoon = Iconen.trash, gevaar = true) { stand.verwijder(a.id, null, false) })
    }
}
