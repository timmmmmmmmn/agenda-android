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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.withLink
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.ui.*
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** De afspraak: eerst om te lezen, met het potlood om te wijzigen, of een nieuwe. */
@Composable
fun Afspraakpaneel(stand: Agendastand) {
    var laatste by remember { mutableStateOf<Formulier?>(null) }
    val nu = stand.formulier
    LaunchedEffect(nu) { if (nu != null) laatste = nu }
    val f = nu ?: laatste
    val kleur = f?.let { stand.kalender(it.kalender)?.kleur } ?: LocalPalet.current.accent
    val klein = f != null && f.id == null && f.meer == null
    // Tijdens het maken van een nieuwe blijft het rooster bruikbaar: tik ergens anders en de tijd verschuift.
    val rooster = stand.weergave == Weergave.Dag || stand.weergave == Weergave.Week
    Paneel(
        nu != null, { if (f?.kijken == false && f.id != null && f.geraakt.not()) f.kijken = true else stand.sluitFormulier() },
        gloed = duo(kleur), sluier = !(klein && rooster),
        // Een bestaande afspraak komt midden in beeld; een nieuwe onderin, zodat je het rooster erboven blijft zien.
        midden = f?.id != null,
        kop = { if (f != null) Bladkop(stand, f) },
    ) {
        if (f == null) return@Paneel
        key(f) { if (f.kijken) Bekijken(stand, f) else Invullen(stand, f, klein) }
    }
}

@Composable
private fun Bladkop(stand: Agendastand, f: Formulier) {
    val p = LocalPalet.current
    val menu = LocalMenu.current
    val fm = LocalFocusManager.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RondeKnop(Iconen.close, "Sluiten", maat = 44.dp) { stand.sluitFormulier() }
        Spacer(Modifier.weight(1f))
        if (f.kijken) {
            if (!f.alleenLezen) Row(Modifier.druk(schaal = .92f) { f.kijken = false }.height(44.dp).background(p.chip, CircleShape).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icoon(Iconen.pencil, 19.dp, p.tekst, 2f); Tekst("Bewerken", 16, dikte = FontWeight.SemiBold)
            }
            var plek by remember { mutableStateOf(Rect.Zero) }
            RondeKnop(Iconen.more, "Meer", Modifier.onGloballyPositioned { plek = it.boundsInWindow() }, 44.dp) {
                menu.open(plek) {
                    buildList {
                        add(Rij("kopie", "Dupliceren", icoon = Iconen.copy) { stand.dupliceer(f.alsAfspraak()) })
                        if (!f.alleenLezen) {
                            add(streepRij())
                            if (f.herhaalt) {
                                add(Rij("een", "Alleen deze verwijderen", icoon = Iconen.trash, gevaar = true, uit = !f.klaar) { f.verwijder(false) })
                                add(Rij("alles", "Hele reeks verwijderen", icoon = Iconen.trash, gevaar = true, uit = !f.klaar) { f.verwijder(true) })
                            } else add(Rij("weg", "Verwijderen", icoon = Iconen.trash, gevaar = true, uit = !f.klaar) { f.verwijder(true) })
                        }
                    }
                }
            }
        } else {
            val kan = f.klaar && !f.bezig
            Box(Modifier.druk(kan, .94f) { fm.clearFocus(); f.opslaan() }.height(44.dp).background(p.accent.copy(alpha = if (kan) 1f else .45f), CircleShape).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
                Tekst(if (f.bezig) "Bezig…" else "Opslaan", 16, Color.White, FontWeight.Bold)
            }
        }
    }
}

// ---------- Bekijken ----------

private val LINK = Regex("""https?://[^\s<>"]+""")

private fun meldingTekst(m: Int?) = when {
    m == null -> "Geen melding"
    m == 0 -> "Op het moment zelf"
    m % 1440 == 0 -> if (m == 1440) "1 dag van tevoren" else "${m / 1440} dagen van tevoren"
    m % 60 == 0 -> "${m / 60} uur van tevoren"
    else -> "$m minuten van tevoren"
}

private fun herhaalTekst(f: Formulier): String {
    val d = f.begin.toLocalDate()
    return when (f.herhaal) {
        "none" -> "Niet herhalen"
        "daily" -> "Elke dag"
        "weekly" -> "Elke week op ${d.dag}"
        "monthly" -> "Elke maand op de ${d.dayOfMonth}e"
        "yearly" -> "Elk jaar op ${d.dayOfMonth} ${d.maand}"
        "workdays" -> "Elke werkdag"
        "rule" -> f.regel.uitleg(d).trimEnd('.')
        else -> "Aangepaste herhaling"
    }
}

private fun datumTekst(d: LocalDate, vandaag: LocalDate, kort: Boolean = false) = when (ChronoUnit.DAYS.between(vandaag, d)) {
    0L -> if (kort) "Vandaag" else "Vandaag, ${d.dayOfMonth} ${d.maand}"
    1L -> if (kort) "Morgen" else "Morgen, ${d.dayOfMonth} ${d.maand}"
    else -> if (kort) "${d.dg} ${d.dayOfMonth} ${d.mnd}".hoofd() + (if (d.year != vandaag.year) " ${d.year}" else "") else "${d.dag.hoofd()} ${d.dayOfMonth} ${d.maand}" + if (d.year != vandaag.year) " ${d.year}" else ""
}

@Composable
private fun Bekijken(stand: Agendastand, f: Formulier) {
    val p = LocalPalet.current
    val context = LocalContext.current
    val klok = rememberKlok()
    val van = f.begin.toLocalDate()
    val tot = f.eind.toLocalDate()
    Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tekst(f.titel.ifEmpty { "(geen titel)" }, 32, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.14f)
        val zin = when {
            f.heleDag && van == tot -> datumTekst(van, stand.vandaag)
            f.heleDag -> "${datumTekst(van, stand.vandaag, true)} t/m ${datumTekst(tot, stand.vandaag, true).replaceFirstChar { it.lowercase() }}"
            van == tot -> "${datumTekst(van, stand.vandaag)}\n${f.begin.hm()} – ${f.eind.hm()}"
            else -> "${datumTekst(van, stand.vandaag, true)}, ${f.begin.hm()} –\n${datumTekst(tot, stand.vandaag, true)}, ${f.eind.hm()}"
        }
        Tekst(zin, 18, p.tekst.copy(alpha = .8f), FontWeight.Medium, regel = 1.35f)
        if (!f.heleDag) {
            val duur = duurTekst(ChronoUnit.MINUTES.between(f.begin, f.eind))
            val m = ChronoUnit.MINUTES.between(klok, f.begin) + 1
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                val bezig = f.begin <= klok && f.eind > klok
                if (bezig) Nustip()
                Tekst(duur + when { bezig -> " · nu bezig"; m in 1..720 && f.begin > klok -> " · over ${duurTekst(m)}"; else -> "" }, 15, p.stil)
            }
        }
    }
    val k = stand.kalender(f.kalender)
    Groep(buildList {
        if (f.locatie.isNotEmpty()) add {
            val link = LINK.find(f.locatie)?.value
            Regel(if (link != null) Iconen.link else Iconen.pin, f.locatie, if (link != null) "Open" else "Kaart") {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link ?: "geo:0,0?q=${Uri.encode(f.locatie)}"))) }.onFailure { stand.meldingen.toon("Geen app gevonden om dit te openen") }
            }
        }
        if (f.herhaalt) add { Regel(Iconen.repeat, if (f.details == null) "Herhaalt" else herhaalTekst(f)) }
        if (f.details != null) add { Regel(Iconen.bell, meldingTekst(f.melding)) }
        if (k != null) add {
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(16.dp).background(k.kleur, CircleShape)) }
                Tekst(k.naam + if (k.eigen) "" else " · van ${k.eigenaar}", 17, modifier = Modifier.weight(1f))
                if (f.alleenLezen) Tekst("Alleen bekijken", 14, p.stil)
            }
        }
        if (f.notities.isNotEmpty()) add {
            Row(Modifier.fillMaxWidth().padding(16.dp, 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icoon(Iconen.lines, 22.dp, p.stil, 2f)
                val tekst = remember(f.notities) {
                    buildAnnotatedString {
                        var i = 0
                        for (m in LINK.findAll(f.notities)) {
                            append(f.notities.substring(i, m.range.first))
                            withLink(LinkAnnotation.Url(m.value, TextLinkStyles(SpanStyle(color = p.accentInkt)))) { append(m.value) }
                            i = m.range.last + 1
                        }
                        append(f.notities.substring(i))
                    }
                }
                androidx.compose.foundation.text.BasicText(tekst, Modifier.weight(1f), stijl(17))
            }
        }
    })
}

// ---------- Invullen ----------

/** Wat er uitgeklapt is onder begin of eind. */
private enum class Prik { Geen, VanDag, VanTijd, TotDag, TotTijd }

@Composable
private fun Invullen(stand: Agendastand, f: Formulier, klein: Boolean) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    val menu = LocalMenu.current
    val focus = remember { FocusRequester() }
    var prik by remember { mutableStateOf(Prik.Geen) }
    val veld = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (f.id == null && f.typen) { delay(160); runCatching { focus.requestFocus() } } }
    LaunchedEffect(f.meer) { if (f.meer == "locatie" || f.meer == "notities") { delay(120); runCatching { veld.requestFocus() } } }

    FoutVak(f.fout)
    BasicTextField(
        f.titel, { if (it.length <= 200) { f.titel = it.replace("\n", " "); f.geraakt = true } },
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).focusRequester(focus).semantics { contentDescription = "Titel" },
        textStyle = stijl(28, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.2f), cursorBrush = SolidColor(p.accent), maxLines = 4,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { fm.clearFocus() }),
        decorationBox = { binnen -> Box { if (f.titel.isEmpty()) Tekst("Titel", 28, p.stil.copy(alpha = .7f), FontWeight.Bold, letters = Letters.groot, regel = 1.2f); binnen() } },
    )
    // "Tandarts vrijdag 14:30" herkennen en met één tik overnemen.
    val vondst = if (f.id == null) remember(f.titel, stand.vandaag) { leesZin(f.titel, stand.vandaag) } else null
    AnimatedVisibility(vondst != null) {
        var v by remember { mutableStateOf(vondst) }
        if (vondst != null) v = vondst
        v?.let { x ->
            val zin = listOfNotNull(x.dag?.let { datumTekst(it, stand.vandaag, true) }, x.van?.let { "%d:%02d".format(it.hour, it.minute) + (x.tot?.let { t -> " – %d:%02d".format(t.hour, t.minute) } ?: "") }).joinToString(" · ")
            Row(Modifier.druk { f.vult(x) }.background(p.accentZacht, CircleShape).padding(14.dp, 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icoon(Iconen.spark, 17.dp, p.accentInkt, 2f)
                Tekst("Zet op ${zin.replaceFirstChar { it.lowercase() }}", 15, p.accentInkt, FontWeight.SemiBold)
            }
        }
    }
    f.bereik?.let { b -> Segmenten(listOf(Optie("this", "Alleen deze"), Optie("all", "Hele reeks")), b) { f.kiesBereik(it) } }

    fun wissel(x: Prik) { fm.clearFocus(); prik = if (prik == x) Prik.Geen else x }
    // Klein blaadje: dag en tijden op één regel, met de duur eronder.
    val kort = buildList<@Composable () -> Unit> {
        add {
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pil(datumTekst(f.begin.toLocalDate(), stand.vandaag, true), prik == Prik.VanDag) { wissel(Prik.VanDag) }
                    Spacer(Modifier.weight(1f))
                    if (f.heleDag) {
                        if (f.eind.toLocalDate() != f.begin.toLocalDate()) Tekst("t/m", 15, p.stil)
                        Pil(if (f.eind.toLocalDate() != f.begin.toLocalDate()) datumTekst(f.eind.toLocalDate(), stand.vandaag, true) else "Hele dag", prik == Prik.TotDag) { wissel(Prik.TotDag) }
                    } else {
                        Pil(f.begin.hm2(), prik == Prik.VanTijd) { wissel(Prik.VanTijd) }
                        Tekst("–", 16, p.stil)
                        Pil(f.eind.hm2(), prik == Prik.TotTijd) { wissel(Prik.TotTijd) }
                    }
                }
                AnimatedVisibility(prik == Prik.VanDag || prik == Prik.TotDag) {
                    val einde = prik == Prik.TotDag
                    Maandkiezer((if (einde) f.eind else f.begin).toLocalDate(), stand.vandaag, Modifier.padding(horizontal = 8.dp).padding(bottom = 6.dp), kopregel = true) { f.zetDatum(einde, it); prik = Prik.Geen }
                }
                AnimatedVisibility(prik == Prik.VanTijd && !f.heleDag) { Tijdkiezer(f.begin.toLocalTime(), Modifier.padding(bottom = 10.dp)) { f.zetTijd(false, it) } }
                AnimatedVisibility(prik == Prik.TotTijd && !f.heleDag) { Tijdkiezer(f.eind.toLocalTime(), Modifier.padding(bottom = 10.dp)) { f.zetTijd(true, it) } }
            }
        }
        add {
            val nu = ChronoUnit.MINUTES.between(f.begin, f.eind)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp, 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(30L, 60L, 120L).forEach { m -> Pil(duurTekst(m), !f.heleDag && nu == m) { fm.clearFocus(); f.heleDag = false; f.zetDuur(m) } }
                Pil("Hele dag", f.heleDag) { prik = Prik.Geen; f.heleDag = !f.heleDag; f.geraakt = true }
            }
        }
    }
    val tijdregels = if (klein) kort else buildList<@Composable () -> Unit> {
        for (einde in listOf(false, true)) {
            val t = if (einde) f.eind else f.begin
            val dagPrik = if (einde) Prik.TotDag else Prik.VanDag
            val tijdPrik = if (einde) Prik.TotTijd else Prik.VanTijd
            add {
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Tekst(if (einde) "Eindigt" else "Begint", 17, modifier = Modifier.weight(1f))
                        Pil(datumTekst(t.toLocalDate(), stand.vandaag, true), prik == dagPrik) { wissel(dagPrik) }
                        if (!f.heleDag) Pil("%02d:%02d".format(t.hour, t.minute), prik == tijdPrik) { wissel(tijdPrik) }
                    }
                    AnimatedVisibility(prik == dagPrik) {
                        Maandkiezer(t.toLocalDate(), stand.vandaag, Modifier.padding(horizontal = 8.dp).padding(bottom = 6.dp), kopregel = true) { f.zetDatum(einde, it); prik = Prik.Geen }
                    }
                    AnimatedVisibility(prik == tijdPrik && !f.heleDag) { Tijdkiezer(t.toLocalTime(), Modifier.padding(bottom = 10.dp)) { f.zetTijd(einde, it) } }
                }
            }
        }
        if (!f.heleDag) add {
            val nu = ChronoUnit.MINUTES.between(f.begin, f.eind)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(10.dp, 9.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (listOf(15L, 30L, 45L, 60L, 90L, 120L, 180L)).forEach { m -> Pil(duurTekst(m), nu == m) { fm.clearFocus(); f.zetDuur(m) } }
            }
        }
        add { Box(Modifier.padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)) { Schakelaar("Hele dag", f.heleDag) { prik = Prik.Geen; f.heleDag = it; f.geraakt = true } } }
    }
    Groep(tijdregels, inspring = 16)

    val kiesbaar = stand.kalenders.filter { it.schrijven }
    if (f.bereik != "this" && kiesbaar.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        kiesbaar.forEach { k ->
            val aan = k.id == f.kalender
            Row(
                Modifier.druk(schaal = .95f) { f.kalender = k.id; f.geraakt = true }.height(42.dp)
                    .then(if (aan) Modifier.background(vol(duo(k.kleur), p.donker), CircleShape) else Modifier.background(p.vlak, CircleShape)).padding(horizontal = 16.dp).semantics { selected = aan },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!aan) Box(Modifier.size(10.dp).background(k.kleur, CircleShape))
                Tekst(k.naam, 15, if (aan) Color.White else p.tekst, FontWeight.SemiBold, regels = 1)
            }
        }
    }

    if (klein) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple("locatie", "Locatie", Iconen.pin), Triple("herhaal", "Herhalen", Iconen.repeat), Triple("melding", "Melding", Iconen.bell), Triple("notities", "Notitie", Iconen.lines)).forEach { (id, naam, icoon) ->
                Row(Modifier.druk(schaal = .95f) { f.meer = id }.height(42.dp).background(p.chip, CircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Icoon(icoon, 17.dp, p.tekst2, 2f); Tekst(naam, 15, p.tekst2, FontWeight.Medium)
                }
            }
        }
        return
    }

    Groep(buildList {
        add { Tekstregel(Iconen.pin, f.locatie, "Locatie toevoegen", 300, false, if (f.meer == "locatie") veld else null) { f.locatie = it; f.geraakt = true } }
        if (f.bereik != "this") add {
            Column {
                Keuzeregel(Iconen.repeat, herhaalTekst(f)) { plek ->
                    menu.open(plek) {
                        (listOf("none" to "Niet herhalen", "daily" to "Elke dag", "weekly" to "Elke week", "workdays" to "Elke werkdag", "monthly" to "Elke maand", "yearly" to "Elk jaar", "rule" to "Aangepast…") +
                            if (f.herhaal == "custom") listOf("custom" to "Zoals ingesteld") else emptyList()).map { (id, naam) -> Rij(id, naam, vink = f.herhaal == id) { f.kiesHerhaling(id) } }
                    }
                }
                if (f.herhaal == "rule") Regelvak(f, true)
            }
        }
        add {
            Keuzeregel(Iconen.bell, meldingTekst(f.melding)) { plek ->
                menu.open(plek) {
                    (listOf(null, 0, 5, 10, 15, 30, 60, 120, 1440) + f.melding).distinct().map { m -> Rij("$m", meldingTekst(m), vink = m == f.melding) { f.melding = m; f.geraakt = true } }
                }
            }
        }
        add { Tekstregel(Iconen.lines, f.notities, "Notitie toevoegen", 5000, true, if (f.meer == "notities") veld else null) { f.notities = it; f.geraakt = true } }
    })
    if (f.bereik != null) Tekst(if (f.bereik == "this") "Alleen deze ene keer verandert; de rest van de reeks blijft zoals hij is." else "Dit geldt voor de hele reeks.", 14, p.stil, modifier = Modifier.padding(horizontal = 6.dp))
}

@Composable
private fun Pil(tekst: String, aan: Boolean, klik: () -> Unit) {
    val p = LocalPalet.current
    val vul by animateColorAsState(if (aan) p.accentZacht else p.chip, label = "pil")
    Box(Modifier.druk(schaal = .94f, klik = klik).height(36.dp).background(vul, RoundedCornerShape(10.dp)).padding(horizontal = 11.dp).semantics { selected = aan }, contentAlignment = Alignment.Center) {
        Tekst(tekst, 16, if (aan) p.accentInkt else p.tekst, if (aan) FontWeight.SemiBold else FontWeight.Medium, regels = 1, tabel = true)
    }
}

@Composable
private fun Keuzeregel(icoon: String, tekst: String, klik: (Rect) -> Unit) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().menuKnop(.985f) { fm.clearFocus(); klik(it) }.heightIn(min = 52.dp).padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icoon(icoon, 22.dp, p.stil, 2f)
        Tekst(tekst, 17, modifier = Modifier.weight(1f))
        Icoon(Iconen.down, 16.dp, p.stil, 2.2f)
    }
}

@Composable
private fun Tekstregel(icoon: String, waarde: String, hint: String, max: Int, meer: Boolean, focus: FocusRequester?, zet: (String) -> Unit) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.height(52.dp), contentAlignment = Alignment.Center) { Icoon(icoon, 22.dp, p.stil, 2f) }
        BasicTextField(
            waarde, { if (it.length <= max) zet(it) }, Modifier.weight(1f).then(if (focus != null) Modifier.focusRequester(focus) else Modifier).semantics { contentDescription = hint },
            textStyle = stijl(17), cursorBrush = SolidColor(p.accent), singleLine = !meer,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (meer) ImeAction.Default else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { fm.clearFocus() }),
            decorationBox = { binnen -> Box(Modifier.heightIn(min = 52.dp).padding(vertical = 14.dp), contentAlignment = Alignment.CenterStart) { if (waarde.isEmpty()) Tekst(hint, 17, p.stil); binnen() } },
        )
    }
}

@Composable
private fun Regelvak(f: Formulier, kan: Boolean) {
    val p = LocalPalet.current
    val r = f.regel
    val begin = f.begin.toLocalDate()
    fun zet(n: Regel) { f.regel = n; f.geraakt = true }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    }.height(40.dp).background(if (aan) p.accent else p.chip, CircleShape).semantics { selected = aan; contentDescription = DAGEN[i] },
                    contentAlignment = Alignment.Center,
                ) { Tekst(DG[i], 14, if (aan) Color.White else p.tekst, FontWeight.SemiBold, vast = true) }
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
    }
}

@Composable
private fun Getal(waarde: Int, max: Int, modifier: Modifier, aan: Boolean, label: String, zet: (Int) -> Unit) {
    var t by remember { mutableStateOf("$waarde") }
    Veld(t, { s -> t = s.filter { it.isDigit() }.take(4); t.toIntOrNull()?.let { zet(it.coerceIn(1, max)) } }, modifier, soort = KeyboardType.Number, actie = ImeAction.Done, aan = aan, label = label)
}
