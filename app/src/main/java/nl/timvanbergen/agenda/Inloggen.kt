package nl.timvanbergen.agenda

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.ui.*
import java.time.LocalDate

private val GEBRUIKER = Regex("^[a-z0-9._-]{3,32}$")
private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

@Composable
fun Inloggen(stand: Agendastand) {
    val p = LocalPalet.current
    var nieuw by rememberSaveable { mutableStateOf(false) }
    var wacht by rememberSaveable { mutableStateOf(false) }
    BackHandler(nieuw || wacht) { nieuw = false; wacht = false }
    val s = seizoen(LocalDate.now())
    Box(Modifier.fillMaxSize().background(p.bg).hemel(s.a, s.b, 420.dp, p.donker).systemBarsPadding().imePadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Het icoon van de app: de datum van vandaag.
            Box(Modifier.size(64.dp).background(p.inkt, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
                Tekst("${LocalDate.now().dayOfMonth}", 38, p.opInkt, FontWeight.Bold, letters = Letters.groot, vast = true)
            }
            when {
                wacht -> Wachten { wacht = false; nieuw = false }
                nieuw -> Registreren(stand, { nieuw = false }) { wacht = true }
                else -> Login(stand) { nieuw = true }
            }
        }
    }
}

@Composable
private fun Kopregel(titel: String, onder: String) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Tekst(titel, 38, dikte = FontWeight.Bold, letters = Letters.groot, regel = 1.1f)
    Tekst(onder, 15, LocalPalet.current.stil)
}

@Composable
private fun Login(stand: Agendastand, account: () -> Unit) {
    var naam by rememberSaveable { mutableStateOf("") }
    var ww by remember { mutableStateOf("") }
    var fout by remember { mutableStateOf<String?>(null) }
    var bezig by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun ga() {
        if (bezig) return
        bezig = true; fout = null
        scope.launch {
            try {
                Server.vraag("login", "POST", json("login" to naam.trim(), "password" to ww, "remember" to true))
                stand.ingelogd()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                fout = e.uitleg()
            } finally { bezig = false }
        }
    }
    Kopregel("Welkom terug", "Log in om je agenda te bekijken.")
    FoutVak(fout)
    MetKop("Gebruikersnaam of e-mail") {
        Veld(naam, { naam = it }, Modifier.semantics { contentType = ContentType.Username + ContentType.EmailAddress }, hoofdletters = KeyboardCapitalization.None, corrigeer = false, actie = ImeAction.Next, label = "Gebruikersnaam of e-mail")
    }
    MetKop("Wachtwoord") { Veld(ww, { ww = it }, Modifier.semantics { contentType = ContentType.Password }, wachtwoord = true, actie = ImeAction.Go, opActie = { ga() }, label = "Wachtwoord") }
    Knop(if (bezig) "Bezig…" else "Inloggen", Soort.Vol, Modifier.fillMaxWidth(), aan = !bezig && naam.isNotBlank() && ww.isNotEmpty()) { ga() }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Knop("Account aanmaken", Soort.Kaal, klein = true, klik = account)
        Knop("Wachtwoord vergeten?", Soort.Kaal, klein = true) { stand.meldingen.toon("Vraag de beheerder om je wachtwoord te resetten.") }
    }
}

@Composable
private fun Registreren(stand: Agendastand, terug: () -> Unit, wacht: () -> Unit) {
    val p = LocalPalet.current
    var gebruiker by rememberSaveable { mutableStateOf("") }
    var naam by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var ww by remember { mutableStateOf("") }
    var fout by remember { mutableStateOf<String?>(null) }
    var bezig by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val goed = GEBRUIKER.matches(gebruiker)
    Kopregel("Account aanmaken", "Je krijgt je eigen agenda, die je ook op je Mac en telefoon kunt koppelen.")
    FoutVak(fout)
    MetKop("Gebruikersnaam") {
        Veld(gebruiker, { s -> gebruiker = s.lowercase().filterNot { it.isWhitespace() } }, hint = "bijv. tim", hoofdletters = KeyboardCapitalization.None, corrigeer = false, max = 32, actie = ImeAction.Next, label = "Gebruikersnaam")
        Tekst(if (gebruiker.isNotEmpty() && !goed) "Gebruik 3–32 tekens: kleine letters, cijfers, . _ of -" else "Kleine letters, cijfers, punt of streepje. Dit is ook je login op andere apparaten.", 12, if (gebruiker.isNotEmpty() && !goed) p.waarschuwing else p.stil)
    }
    MetKop("Volledige naam") { Veld(naam, { naam = it }, hoofdletters = KeyboardCapitalization.Words, max = 100, actie = ImeAction.Next, label = "Volledige naam") }
    MetKop("E-mailadres") { Veld(email, { email = it }, soort = KeyboardType.Email, corrigeer = false, max = 200, actie = ImeAction.Next, label = "E-mailadres") }
    MetKop("Wachtwoord") { Veld(ww, { ww = it }, Modifier.semantics { contentType = ContentType.NewPassword }, wachtwoord = true, actie = ImeAction.Done, label = "Wachtwoord"); Sterkte(ww) }
    Knop(if (bezig) "Bezig…" else "Account aanmaken", Soort.Vol, Modifier.fillMaxWidth(), aan = !bezig && goed && naam.trim().length > 1 && EMAIL.matches(email.trim()) && ww.length >= 10) {
        bezig = true; fout = null
        scope.launch {
            try {
                val r = Server.obj("register", "POST", json("username" to gebruiker, "full_name" to naam.trim(), "email" to email.trim(), "password" to ww))
                if (r.tekst("status") == "active") stand.ingelogd() else wacht()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                fout = e.uitleg()
            } finally { bezig = false }
        }
    }
    Knop("Ik heb al een account", Soort.Kaal, Modifier.fillMaxWidth(), klik = terug)
}

@Composable
private fun Wachten(terug: () -> Unit) {
    val p = LocalPalet.current
    Box(Modifier.size(56.dp).background(p.accentZacht, CircleShape), contentAlignment = Alignment.Center) { Icoon(Iconen.hourglass, 26.dp, p.accentInkt) }
    Kopregel("Account aangemaakt", "Je account wacht nu op goedkeuring van de beheerder. Daarna kun je inloggen.")
    Knop("Naar inloggen", Soort.Vol, Modifier.fillMaxWidth(), klik = terug)
}
