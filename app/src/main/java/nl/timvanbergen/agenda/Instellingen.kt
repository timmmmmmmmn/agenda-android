package nl.timvanbergen.agenda

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import nl.timvanbergen.agenda.ui.*
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

private val KLEUREN = listOf("#2F6FED", "#0E8A7E", "#1F9D61", "#E07A2E", "#D2552E", "#E5484D", "#8B5CF6", "#D6409F", "#5B6478")

@Composable
fun Instellingenlaag(stand: Agendastand) {
    AnimatedVisibility(stand.instellingen, enter = slideInHorizontally(tween(240)) { it / 6 } + fadeIn(tween(200)), exit = slideOutHorizontally(tween(200)) { it / 6 } + fadeOut(tween(160))) {
        BackHandler { stand.instellingen = false }
        Instellingen(stand)
    }
}

@Composable
private fun Instellingen(stand: Agendastand) {
    val p = LocalPalet.current
    val ik = stand.ik ?: return
    val scroll = rememberScrollState()
    var beheerPlek by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        stand.laad(ookKalenders = true)
        if (stand.naarBeheer) { snapshotFlow { beheerPlek }.collect { if (it > 0) { kotlinx.coroutines.delay(350); scroll.animateScrollTo(beheerPlek); throw CancellationException() } } }
    }
    Column(Modifier.fillMaxSize().background(p.bg).statusBarsPadding().displayCutoutPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RondeKnop(Iconen.left, "Terug") { stand.instellingen = false }
            Tekst("Instellingen", 32, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.05f)
        }
        val weergave = @Composable {
            Vak("Weergave", "Kies licht, donker, of volg de instelling van je telefoon.") {
                Segmenten(listOf(Optie("systeem", "Systeem"), Optie("licht", "Licht"), Optie("donker", "Donker")), stand.thema) { stand.zetThema(it) }
                val context = LocalContext.current
                var dagicoon by remember { mutableStateOf(Dagicoon.aan(context)) }
                Schakelaar("Datum van vandaag in het app-icoon", dagicoon) { dagicoon = it; Dagicoon.zet(context, it) }
            }
        }
        val beheer = @Composable { if (ik.beheerder) Box(Modifier.onGloballyPositioned { beheerPlek = it.positionInParent().y.toInt() }) { Beheer(stand, ik) } }
        val links = listOf<@Composable () -> Unit>(weergave, { Kalenders(stand) }, { Profiel(stand, ik) }, { WachtwoordVak(stand) }, beheer)
        val rechts = listOf<@Composable () -> Unit>({ Koppelen(stand, ik) }, { AppWachtwoorden(stand) }, { Links(stand) }, { Importeren(stand) }, { Backup(stand) })
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val twee = maxWidth >= 760.dp
            Row(
                Modifier.align(Alignment.TopCenter).widthIn(max = if (twee) 1100.dp else 640.dp).fillMaxWidth().vervaag(scroll).verticalScroll(scroll)
                    .padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    links.dropLast(1).forEach { it() }
                    if (!twee) rechts.forEach { it() }
                    links.last()()
                }
                if (twee) Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) { rechts.forEach { it() } }
            }
        }
    }
}

@Composable
private fun Vak(titel: String, uitleg: String? = null, inhoud: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalet.current
    Column(Modifier.fillMaxWidth().background(p.vlak, RoundedCornerShape(24.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Tekst(titel, 18, dikte = FontWeight.Bold)
            if (uitleg != null) Tekst(uitleg, 13, p.stil)
        }
        inhoud()
    }
}

@Composable
private fun Streep() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalPalet.current.lijn))

@Composable
private fun Stip(kleur: Color) = Box(Modifier.size(11.dp).background(kleur, CircleShape))

/** Iets wat je maar één keer te zien krijgt (of moet overtypen). */
@Composable
private fun Geheim(stand: Agendastand, uitleg: String, waarde: String, klaar: () -> Unit) {
    val p = LocalPalet.current
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().background(p.accentZacht, RoundedCornerShape(16.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Tekst(uitleg, 13, p.tekst2)
        SelectionContainer { Tekst(waarde, 19, p.accentInkt, FontWeight.SemiBold, letters = FontFamily.Monospace) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Knop("Kopieer", Soort.Vol, klein = true) { context.kopieer(waarde, stand.meldingen) }
            Knop("Klaar", klein = true, klik = klaar)
        }
    }
}

@Composable
private fun Profiel(stand: Agendastand, ik: Ik) {
    var naam by remember(ik) { mutableStateOf(ik.naam) }
    var email by remember(ik) { mutableStateOf(ik.email) }
    val fm = LocalFocusManager.current
    Vak("Profiel", "Gebruikersnaam: ${ik.gebruiker}") {
        MetKop("Volledige naam") { Veld(naam, { naam = it }, max = 100, hoofdletters = KeyboardCapitalization.Words, actie = ImeAction.Next, label = "Volledige naam") }
        MetKop("E-mailadres") { Veld(email, { email = it }, max = 200, soort = KeyboardType.Email, corrigeer = false, actie = ImeAction.Done, label = "E-mailadres") }
        Knop("Opslaan", Soort.Vol, aan = naam != ik.naam || email != ik.email) {
            fm.clearFocus()
            stand.doe {
                Server.vraag("me", "PATCH", json("full_name" to naam, "email" to email))
                stand.ik = Ik(ik.id, ik.gebruiker, naam.trim(), email.trim(), ik.beheerder)
                stand.meldingen.toon("Profiel opgeslagen")
            }
        }
    }
}

@Composable
private fun WachtwoordVak(stand: Agendastand) {
    var oud by remember { mutableStateOf("") }
    var nieuw by remember { mutableStateOf("") }
    val fm = LocalFocusManager.current
    Vak("Wachtwoord wijzigen") {
        MetKop("Huidig wachtwoord") { Veld(oud, { oud = it }, wachtwoord = true, actie = ImeAction.Next, label = "Huidig wachtwoord") }
        MetKop("Nieuw wachtwoord") { Veld(nieuw, { nieuw = it }, wachtwoord = true, actie = ImeAction.Done, label = "Nieuw wachtwoord"); Sterkte(nieuw) }
        Knop("Wachtwoord wijzigen", Soort.Vol, aan = oud.isNotEmpty() && nieuw.length >= 10) {
            fm.clearFocus()
            stand.doe {
                Server.vraag("me/password", "POST", json("current" to oud, "password" to nieuw))
                oud = ""; nieuw = ""
                stand.meldingen.toon("Wachtwoord gewijzigd")
            }
        }
    }
}

// ---------- Agenda's en delen ----------

@Composable
private fun Kalenders(stand: Agendastand) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    var nieuw by remember { mutableStateOf("") }
    fun wijzig(melding: String?, werk: suspend () -> Unit) = stand.doe { werk(); if (melding != null) stand.meldingen.toon(melding); stand.agendaVeranderd() }
    val eigen = stand.kalenders.filter { it.eigen }
    val gedeeld = stand.kalenders.filter { !it.eigen }
    Vak("Agenda's en delen", "Deel een agenda met iemand die ook een account heeft. Die persoon ziet hem dan ook op de eigen apparaten.") {
        eigen.forEach { k -> key(k.id) { Kalenderkaart(k, eigen.size > 1, ::wijzig) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Veld(nieuw, { nieuw = it }, Modifier.weight(1f), "Nieuwe agenda", max = 60, actie = ImeAction.Done)
            Knop("Toevoegen", Soort.Vol, aan = nieuw.isNotBlank()) {
                fm.clearFocus()
                wijzig("Agenda toegevoegd") { Server.vraag("calendars", "POST", json("name" to nieuw.trim(), "color" to KLEUREN.random())); nieuw = "" }
            }
        }
        if (gedeeld.isNotEmpty()) Kopje("Met jou gedeeld", Modifier.padding(top = 6.dp))
        gedeeld.forEach { k ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stip(k.kleur)
                Column(Modifier.weight(1f)) { Tekst(k.naam, 15, dikte = FontWeight.Medium); Tekst("van ${k.eigenaar} · ${if (k.schrijven) "kan bewerken" else "alleen bekijken"}", 13, p.stil) }
                ZekerKnop("Verwijderen", klein = true) { wijzig("Agenda verwijderd uit je lijst") { Server.vraag("calendars/${k.id}", "DELETE") } }
            }
        }
    }
}

@Composable
private fun Kalenderkaart(k: Kalender, kanWeg: Boolean, wijzig: (String?, suspend () -> Unit) -> Any) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    var naam by remember(k.naam) { mutableStateOf(k.naam) }
    var met by remember { mutableStateOf("") }
    var schrijven by remember { mutableStateOf(true) }
    Column(Modifier.fillMaxWidth().border(1.dp, p.lijn, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stip(k.kleur)
            Veld(naam, { naam = it }, Modifier.weight(1f), max = 60, actie = ImeAction.Done, label = "Naam van de agenda")
            if (naam.trim() != k.naam && naam.isNotBlank()) Knop("Opslaan", Soort.Vol, klein = true) { fm.clearFocus(); wijzig("Naam opgeslagen") { Server.vraag("calendars/${k.id}", "PATCH", json("name" to naam.trim())) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            KLEUREN.forEach { hex ->
                val aan = hex.equals(k.hex, true)
                Box(
                    Modifier.druk(schaal = .88f) { if (!aan) wijzig(null) { Server.vraag("calendars/${k.id}", "PATCH", json("color" to hex)) } }
                        .size(30.dp).border(2.dp, if (aan) p.tekst else Color.Transparent, CircleShape).padding(4.dp)
                        .background(Color(android.graphics.Color.parseColor(hex)), CircleShape).semantics { contentDescription = "Kleur $hex"; selected = aan }
                )
            }
        }
        k.gedeeld.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f)) { Tekst(s.naam, 14, dikte = FontWeight.SemiBold, regels = 1); Tekst("@${s.gebruiker}", 12, p.stil, regels = 1) }
                Knop(if (s.schrijven) "Kan bewerken" else "Alleen bekijken", Soort.Zacht, klein = true) { wijzig(null) { Server.vraag("calendars/${k.id}/shares", "POST", json("username" to s.gebruiker, "can_write" to !s.schrijven)) } }
                Knop("Stoppen", Soort.Kaal, klein = true) { wijzig("Delen gestopt") { Server.vraag("calendars/${k.id}/shares/${s.id}", "DELETE") } }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Veld(met, { met = it }, Modifier.weight(1f), "Delen met gebruikersnaam", hoofdletters = KeyboardCapitalization.None, corrigeer = false, actie = ImeAction.Done)
        }
        if (met.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Keuze(listOf(Optie(true, "Kan bewerken"), Optie(false, "Alleen bekijken")), schrijven, Modifier.weight(1f)) { schrijven = it }
            Knop("Delen", Soort.Vol) { fm.clearFocus(); wijzig("Agenda gedeeld") { Server.vraag("calendars/${k.id}/shares", "POST", json("username" to met.trim(), "can_write" to schrijven)); met = "" } }
        }
        if (kanWeg) ZekerKnop("Agenda verwijderen", klein = true, vraag = "Ook alle afspraken weg?") { wijzig("Agenda verwijderd") { Server.vraag("calendars/${k.id}", "DELETE") } }
    }
}

// ---------- Andere apparaten ----------

@Composable
private fun Kopieerregel(stand: Agendastand, kop: String, waarde: String) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) { Tekst(kop, 12, LocalPalet.current.stil); Tekst(waarde, 14, dikte = FontWeight.Medium, letters = FontFamily.Monospace) }
        Knop("Kopieer", Soort.Zacht, klein = true) { context.kopieer(waarde, stand.meldingen) }
    }
}

@Composable
private fun Stappen(vararg stappen: String) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    stappen.forEachIndexed { i, s ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Tekst("${i + 1}.", 14, LocalPalet.current.stil, FontWeight.Bold); Tekst(s, 14, LocalPalet.current.tekst2) }
    }
}

@Composable
private fun Koppelen(stand: Agendastand, ik: Ik) {
    val host = BuildConfig.SERVER.substringAfter("://")
    Vak("Andere apparaten", "Je agenda in Apple Agenda of Samsung Agenda, met wijzigingen heen en terug.") {
        Tekst("MacBook en iPhone", 15, dikte = FontWeight.SemiBold)
        Stappen("Maak hieronder een app-wachtwoord aan", "Open Agenda › Instellingen › Accounts › +", "Kies Ander agenda-account › CalDAV-account", "Accounttype Handmatig, vul onderstaande gegevens in")
        Kopieerregel(stand, "Serveradres", host)
        Kopieerregel(stand, "Gebruikersnaam", ik.gebruiker)
        Streep()
        Tekst("Samsung Agenda", 15, dikte = FontWeight.SemiBold)
        Stappen("Installeer DAVx⁵ (Play Store of F-Droid)", "Kies Inloggen met URL en gebruikersnaam", "Vul de basis-URL, je gebruikersnaam en een app-wachtwoord in", "Vink je agenda's aan; ze verschijnen in Samsung Agenda")
        Kopieerregel(stand, "Basis-URL", "${BuildConfig.SERVER}/dav/")
    }
}

@Composable
private fun AppWachtwoorden(stand: Agendastand) {
    val p = LocalPalet.current
    val fm = LocalFocusManager.current
    var lijst by remember { mutableStateOf<List<JSONObject>?>(null) }
    var naam by remember { mutableStateOf("") }
    var nieuw by remember { mutableStateOf<Pair<String, String>?>(null) }
    suspend fun laad() { lijst = Server.rij("app-passwords") }
    LaunchedEffect(Unit) { runCatching { laad() } }
    Vak("App-wachtwoorden", "Eén per apparaat, los in te trekken.") {
        nieuw?.let { (n, w) -> Geheim(stand, "Wachtwoord voor $n. Je ziet het maar één keer; vul het nu in op je apparaat.", w) { nieuw = null } }
        lijst?.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stip(if (a.isNull("last_used_at")) p.stil else p.ok)
                Column(Modifier.weight(1f)) { Tekst(a.tekst("name"), 15, dikte = FontWeight.Medium); Tekst("Laatst gebruikt: ${moment(a.optLong("last_used_at"))}", 12, p.stil) }
                ZekerKnop("Intrekken", klein = true) { stand.doe { Server.vraag("app-passwords/${a.getLong("id")}", "DELETE"); stand.meldingen.toon("App-wachtwoord ingetrokken"); laad() } }
            }
        }
        if (lijst?.isEmpty() == true) Tekst("Nog geen app-wachtwoorden.", 14, p.stil)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Veld(naam, { naam = it }, Modifier.weight(1f), "Bijv. MacBook", max = 60, actie = ImeAction.Done)
            Knop("Aanmaken", Soort.Vol, aan = naam.isNotBlank()) {
                fm.clearFocus()
                stand.doe {
                    val r = Server.obj("app-passwords", "POST", json("name" to naam.trim()))
                    nieuw = r.tekst("name") to r.tekst("password")
                    naam = ""
                    laad()
                }
            }
        }
    }
}

private fun moment(ms: Long): String = if (ms <= 0) "nog niet gebruikt"
else Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime().let { "${it.dayOfMonth} ${it.toLocalDate().mnd} ${it.hm2()}" }

// ---------- Abonneren, importeren, back-up ----------

@Composable
private fun Links(stand: Agendastand) {
    val p = LocalPalet.current
    val context = LocalContext.current
    val links = remember { mutableStateMapOf<String, String?>() }
    val ids = stand.kalenders.map { it.id }
    LaunchedEffect(ids) {
        coroutineScope { ids.map { id -> async { runCatching { links[id] = Server.obj("calendars/$id/feed").tekst("url").ifEmpty { null } } } }.awaitAll() }
    }
    Vak("Abonneer-link", "Volg een agenda (alleen lezen) in Google Agenda, Outlook of een andere app. Wie de link heeft kan meekijken, dus deel hem alleen met mensen die je vertrouwt. Met Nieuwe link werkt de oude niet meer.") {
        stand.kalenders.forEach { k ->
            val url = links[k.id]
            fun maak() = stand.doe {
                val nieuw = Server.obj("calendars/${k.id}/feed", "POST").tekst("url")
                links[k.id] = nieuw
                context.kopieer(nieuw, stand.meldingen)
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Stip(k.kleur)
                    Tekst(k.naam, 15, dikte = FontWeight.Medium, modifier = Modifier.weight(1f))
                    if (url == null) Knop("Link maken", Soort.Zacht, klein = true) { maak() }
                }
                if (url != null) {
                    Tekst(url, 12, p.stil, letters = FontFamily.Monospace, regels = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Knop("Kopieer", Soort.Zacht, klein = true) { context.kopieer(url, stand.meldingen) }
                        ZekerKnop("Nieuwe link", klein = true, soort = Soort.Kaal) { maak() }
                        ZekerKnop("Stoppen", klein = true) { stand.doe { Server.vraag("calendars/${k.id}/feed", "DELETE"); links[k.id] = null; stand.meldingen.toon("Link werkt niet meer") } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Importeren(stand: Agendastand) {
    val p = LocalPalet.current
    val context = LocalContext.current
    val fm = LocalFocusManager.current
    val schrijfbaar = stand.kalenders.filter { it.schrijven }
    var naar by remember { mutableStateOf<String?>(null) }
    val doel = schrijfbaar.firstOrNull { it.id == naar } ?: schrijfbaar.firstOrNull()
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var goed by remember { mutableStateOf<Boolean?>(null) }

    suspend fun importeer(tekst: String) {
        val k = doel ?: throw ServerFout(0, "Je hebt geen agenda waarin je mag schrijven.")
        if (!tekst.contains("BEGIN:VCALENDAR", true)) throw ServerFout(0, "Dit is geen agendabestand (.ics).")
        val (stukken, totaal) = withContext(Dispatchers.Default) { splitsIcs(tekst) }
        if (totaal == 0) throw ServerFout(0, "Er staan geen afspraken in dit bestand.")
        var erbij = 0
        var over = 0
        stukken.forEachIndexed { i, s ->
            status = "Importeren… ${minOf(totaal, (i + 1) * PER_STUK)} van $totaal"
            val r = Server.obj("calendars/${k.id}/import", "POST", json("ics" to s))
            erbij += r.optInt("added"); over += r.optInt("skipped")
        }
        goed = true
        status = "$erbij ${if (erbij == 1) "afspraak" else "afspraken"} in ${k.naam} gezet" + if (over > 0) " ($over overgeslagen)." else "."
        stand.agendaVeranderd()
    }
    fun start(eerst: String, werk: suspend () -> Unit) {
        goed = null; status = eerst
        stand.doe { try { werk() } catch (e: Exception) { if (e is CancellationException) throw e; goed = false; status = e.uitleg() } }
    }
    val kies = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) start("Lezen…") {
            val tekst = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { s ->
                    val b = java.io.ByteArrayOutputStream()
                    val hap = ByteArray(65536)
                    while (true) { val n = s.read(hap); if (n < 0) break; b.write(hap, 0, n); if (b.size() > 8_000_000) throw ServerFout(0, "Dit bestand is te groot (max. 8 MB).") }
                    b.toString("UTF-8")
                }
            } ?: throw ServerFout(0, "Dit bestand kon niet worden gelezen.")
            importeer(tekst)
        }
    }
    Vak("Importeren", "Zet afspraken uit een .ics-bestand of van een link (bijv. een rooster of feestdagen) in een van je agenda's. Komt een afspraak al voor, dan wordt hij bijgewerkt.") {
        MetKop("Naar agenda") { Keuze(schrijfbaar.map { Optie(it.id, it.naam + if (it.eigen) "" else " (${it.eigenaar})") }, doel?.id ?: "") { naar = it } }
        Knop("Kies een .ics-bestand", icoon = Iconen.upload, modifier = Modifier.fillMaxWidth(), aan = goed != null || status == null) { kies.launch("*/*") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Veld(url, { url = it }, Modifier.weight(1f), "https://… of webcal://…", soort = KeyboardType.Uri, corrigeer = false, actie = ImeAction.Done)
            Knop("Ophalen", Soort.Vol, aan = url.isNotBlank()) { fm.clearFocus(); start("Ophalen…") { importeer(Server.obj("import/fetch", "POST", json("url" to url.trim())).tekst("ics")); url = "" } }
        }
        status?.let { s ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (goed == null) Draaier(18.dp) else if (goed == true) Icoon(Iconen.check, 18.dp, p.ok, 2.2f)
                Tekst(s, 14, if (goed == false) p.gevaar else if (goed == true) p.ok else p.stil)
            }
        }
    }
}

private const val PER_STUK = 150

/** Een .ics in stukjes opdelen (per afspraak), zodat grote bestanden in delen naar de server gaan. */
fun splitsIcs(tekst: String): Pair<List<String>, Int> {
    val regels = tekst.replace("\r\n", "\n").replace('\r', '\n').replace(Regex("\n[ \t]"), "").split('\n')
    val zones = ArrayList<String>()
    val groepen = LinkedHashMap<String, MutableList<String>>()
    var diep = 0
    var nu: MutableList<String>? = null
    var soort = ""
    for (r in regels) {
        val hoofd = r.uppercase()
        if (hoofd.startsWith("BEGIN:")) { diep++; if (diep == 2) { soort = hoofd.substring(6).trim(); nu = ArrayList() } }
        nu?.add(r)
        if (hoofd.startsWith("END:")) {
            val n = nu
            if (diep == 2 && n != null) {
                if (soort == "VTIMEZONE") zones += n.joinToString("\r\n")
                else if (soort == "VEVENT") {
                    val uid = n.firstOrNull { it.startsWith("UID:", true) || it.startsWith("UID;", true) }?.substringAfter(':')?.trim().orEmpty().ifEmpty { "zonder-${groepen.size}" }
                    groepen.getOrPut(uid) { ArrayList() } += n.joinToString("\r\n")
                }
                nu = null
            }
            diep--
        }
    }
    val stukken = groepen.values.chunked(PER_STUK).map { deel ->
        (listOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//timvanbergen.nl//Agenda import//NL") + zones + deel.flatten() + "END:VCALENDAR").joinToString("\r\n")
    }
    return stukken to groepen.size
}

@Composable
private fun Backup(stand: Agendastand) {
    val context = LocalContext.current
    Vak("Back-up", "Download al je afspraken. Terugzetten kan hierboven met Importeren; de bestanden openen ook in Apple Agenda en Google Agenda.") {
        Knop("Alles downloaden (.zip)", Soort.Vol, Modifier.fillMaxWidth(), icoon = Iconen.download) { download(context, stand, "export", "agenda.zip", "application/zip") }
        stand.kalenders.forEach { k ->
            Row(
                Modifier.fillMaxWidth().druk(schaal = .985f) { download(context, stand, "export?calendar=${Server.codeer(k.id)}", "${k.naam.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "agenda" }}.ics", "text/calendar") }.heightIn(min = 40.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) { Stip(k.kleur); Tekst(k.naam, 15, modifier = Modifier.weight(1f)); Icoon(Iconen.download, 18.dp, LocalPalet.current.stil) }
        }
    }
}

private fun download(context: Context, stand: Agendastand, pad: String, naam: String, soort: String) {
    try {
        val r = DownloadManager.Request(Uri.parse("${BuildConfig.SERVER}/api/$pad"))
            .addRequestHeader("Cookie", Sessie.cookie(context) ?: "")
            .setMimeType(soort).setTitle(naam)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, naam)
        context.getSystemService(DownloadManager::class.java).enqueue(r)
        stand.meldingen.toon("Downloaden naar Downloads…")
    } catch (_: Exception) {
        stand.meldingen.toon("Downloaden lukte niet")
    }
}

// ---------- Beheer ----------

@Composable
private fun Beheer(stand: Agendastand, ik: Ik) {
    val p = LocalPalet.current
    var lijst by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var tijdelijk by remember { mutableStateOf<Pair<String, String>?>(null) }
    suspend fun laad() { lijst = Server.rij("admin/users"); stand.wachtenden = lijst.count { it.tekst("status") == "pending" } }
    LaunchedEffect(Unit) { runCatching { laad() } }
    fun doe(melding: String?, werk: suspend () -> Unit) = stand.doe { werk(); if (melding != null) stand.meldingen.toon(melding); laad() }
    Vak("Gebruikers beheren", "Nieuwe accounts kunnen pas inloggen nadat jij ze hebt goedgekeurd.") {
        tijdelijk?.let { (n, w) -> Geheim(stand, "Tijdelijk wachtwoord voor $n. Geef dit door; het kan daarna in Instellingen worden gewijzigd.", w) { tijdelijk = null } }
        lijst.forEachIndexed { i, u ->
            val id = u.getLong("id")
            val status = u.tekst("status")
            val naam = u.tekst("full_name")
            if (i > 0) Streep()
            key(id) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Tekst(naam + if (u.optBoolean("is_admin")) " · beheerder" else "", 15, dikte = FontWeight.SemiBold)
                            Tekst("${u.tekst("username")} · ${u.tekst("email")}", 13, p.stil)
                        }
                        val (woord, kleur) = when (status) { "pending" -> "Wacht" to p.waarschuwing; "active" -> "Actief" to p.ok; else -> "Uit" to p.stil }
                        Box(Modifier.background(kleur.copy(alpha = .14f), CircleShape).padding(10.dp, 3.dp)) { Tekst(woord, 12, kleur, FontWeight.SemiBold) }
                    }
                    if (id != ik.id) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        fun zet(s: String) = doe(if (s == "active") "Account geactiveerd" else "Account uitgeschakeld") { Server.vraag("admin/users/$id", "PATCH", json("status" to s)) }
                        when (status) {
                            "pending" -> Knop("Goedkeuren", Soort.Vol, klein = true) { zet("active") }
                            "active" -> Knop("Uitschakelen", klein = true) { zet("disabled") }
                            else -> Knop("Activeren", klein = true) { zet("active") }
                        }
                        if (status != "pending") ZekerKnop("Reset", klein = true, soort = Soort.Gewoon) { doe(null) { tijdelijk = naam to Server.obj("admin/users/$id/reset-password", "POST").tekst("password") } }
                        ZekerKnop(if (status == "pending") "Weigeren" else "Verwijderen", klein = true) { doe("Account verwijderd") { Server.vraag("admin/users/$id", "DELETE") } }
                    }
                }
            }
        }
    }
}
