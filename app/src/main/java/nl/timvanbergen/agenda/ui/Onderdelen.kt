package nl.timvanbergen.agenda.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.glass.GlassMenu
import nl.timvanbergen.agenda.glass.records.GlassMenuItemRecord
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

val NL: java.util.Locale = java.util.Locale.forLanguageTag("nl-NL")

// ---------- Knoppen ----------

enum class Soort { Vol, Gewoon, Zacht, Kaal, Gevaar }

@Composable
fun Knop(
    tekst: String,
    soort: Soort = Soort.Gewoon,
    modifier: Modifier = Modifier,
    aan: Boolean = true,
    klein: Boolean = false,
    icoon: String? = null,
    klik: () -> Unit,
) {
    val p = LocalPalet.current
    val (vul, kleur) = when (soort) {
        Soort.Vol -> p.inkt to p.opInkt
        Soort.Gewoon -> p.chip to p.tekst
        Soort.Zacht -> p.accentZacht to p.accentInkt
        Soort.Kaal -> Color.Transparent to p.tekst2
        Soort.Gevaar -> p.gevaar.copy(alpha = .1f) to p.gevaar
    }
    Row(
        modifier
            .druk(aan, klik = klik)
            .alpha(if (aan) 1f else .45f)
            .background(vul, CircleShape)
            .heightIn(min = if (klein) 36.dp else 48.dp)
            .padding(horizontal = if (klein) 12.dp else 18.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icoon != null) Icoon(icoon, if (klein) 16.dp else 19.dp, kleur, 2f)
        Tekst(tekst, if (klein) 13 else 15, kleur, FontWeight.SemiBold, uitlijnen = TextAlign.Center)
    }
}

/** Weggooien vraagt een tweede tik; na vier tellen staat de knop weer gewoon. */
@Composable
fun ZekerKnop(tekst: String, modifier: Modifier = Modifier, klein: Boolean = false, soort: Soort = Soort.Gevaar, vraag: String = "Zeker weten?", klik: () -> Unit) {
    var vragen by remember(tekst) { mutableStateOf(false) }
    LaunchedEffect(vragen) { if (vragen) { delay(4000); vragen = false } }
    Knop(if (vragen) vraag else tekst, soort, modifier, klein = klein) {
        if (vragen) { vragen = false; klik() } else vragen = true
    }
}

@Composable
fun RondeKnop(icoon: String, label: String, modifier: Modifier = Modifier, maat: Dp = 40.dp, vul: Color = LocalPalet.current.chip, kleur: Color = LocalPalet.current.tekst, klik: () -> Unit) {
    Box(
        modifier.druk(schaal = .9f, klik = klik).size(maat).background(vul, CircleShape).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Icoon(icoon, maat / 2, kleur, 2f) }
}

// ---------- Invoer ----------

@Composable
fun Veld(
    waarde: String,
    opWaarde: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String = "",
    wachtwoord: Boolean = false,
    soort: KeyboardType = KeyboardType.Text,
    hoofdletters: KeyboardCapitalization = KeyboardCapitalization.Sentences,
    actie: ImeAction = ImeAction.Default,
    opActie: (() -> Unit)? = null,
    regels: Int = 1,
    max: Int = Int.MAX_VALUE,
    aan: Boolean = true,
    corrigeer: Boolean = true,
    vul: Color = LocalPalet.current.chip,
    /** Naam voor schermlezers als er geen los kopje bij staat. */
    label: String = hint,
) {
    val p = LocalPalet.current
    val bron = remember { MutableInteractionSource() }
    val scherp by bron.collectIsFocusedAsState()
    val rand by animateColorAsState(if (scherp) p.accent else Color.Transparent, tween(140), label = "rand")
    var tonen by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    BasicTextField(
        waarde, { if (it.length <= max) opWaarde(it) },
        modifier.fillMaxWidth().alpha(if (aan) 1f else .6f).semantics { if (label.isNotEmpty()) contentDescription = label },
        enabled = aan,
        singleLine = regels == 1,
        minLines = regels,
        textStyle = stijl(16),
        cursorBrush = SolidColor(p.accent),
        interactionSource = bron,
        visualTransformation = if (wachtwoord && !tonen) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            capitalization = if (wachtwoord || soort != KeyboardType.Text) KeyboardCapitalization.None else hoofdletters,
            autoCorrectEnabled = corrigeer && !wachtwoord,
            keyboardType = if (wachtwoord) KeyboardType.Password else soort,
            imeAction = actie,
        ),
        keyboardActions = KeyboardActions(onAny = { if (opActie != null) opActie() else if (actie != ImeAction.Next) focus.clearFocus() else defaultKeyboardAction(actie) }),
        decorationBox = { binnen ->
            Row(
                Modifier.background(vul, RoundedCornerShape(14.dp)).border(1.5.dp, rand, RoundedCornerShape(14.dp))
                    .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = if (regels == 1) Alignment.CenterVertically else Alignment.Top,
            ) {
                Box(Modifier.weight(1f)) {
                    if (waarde.isEmpty() && hint.isNotEmpty()) Tekst(hint, 16, p.stil, regels = if (regels == 1) 1 else Int.MAX_VALUE)
                    binnen()
                }
                if (wachtwoord) Box(
                    Modifier.druk(schaal = .9f) { tonen = !tonen }.padding(start = 10.dp).semantics { contentDescription = if (tonen) "Wachtwoord verbergen" else "Wachtwoord tonen" }
                ) { Icoon(Iconen.eye, 21.dp, if (tonen) p.accentInkt else p.stil) }
            }
        },
    )
}

@Composable
fun MetKop(kop: String, modifier: Modifier = Modifier, inhoud: @Composable () -> Unit) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tekst(kop, 13, LocalPalet.current.stil, FontWeight.SemiBold)
        inhoud()
    }

/** Ziet eruit als een veld, maar opent iets (een datumkiezer of een menu). */
@Composable
fun VeldKnop(tekst: String, modifier: Modifier = Modifier, aan: Boolean = true, icoon: String? = null, letters: androidx.compose.ui.text.font.FontFamily = Letters.ui, maat: Int = 16, vul: Color = LocalPalet.current.chip, klik: () -> Unit) {
    val p = LocalPalet.current
    Row(
        modifier.fillMaxWidth().druk(aan, klik = klik).alpha(if (aan) 1f else .6f).background(vul, RoundedCornerShape(14.dp))
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tekst(tekst, maat, modifier = Modifier.weight(1f), regels = 1, letters = letters, dikte = if (letters == Letters.ui) FontWeight.Normal else FontWeight.Bold)
        if (icoon != null) Icoon(icoon, 16.dp, p.stil, 2f)
    }
}

class Optie<T>(val waarde: T, val tekst: String)

/** Keuzelijst die het glazen menu opent. */
@Composable
fun <T> Keuze(opties: List<Optie<T>>, gekozen: T, modifier: Modifier = Modifier, aan: Boolean = true, vul: Color = LocalPalet.current.chip, kies: (T) -> Unit) {
    val menu = LocalMenu.current
    var plek by remember { mutableStateOf(Rect.Zero) }
    val focus = LocalFocusManager.current
    VeldKnop(opties.firstOrNull { it.waarde == gekozen }?.tekst ?: "", modifier.onGloballyPositioned { plek = it.boundsInWindow() }, aan, Iconen.down, vul = vul) {
        focus.clearFocus()
        menu.open(plek) {
            opties.mapIndexed { i, o -> Rij(i.toString(), o.tekst, vink = o.waarde == gekozen) { kies(o.waarde) } }
        }
    }
}

@Composable
fun DatumKnop(datum: LocalDate, modifier: Modifier = Modifier, aan: Boolean = true, vul: Color = LocalPalet.current.chip, kies: (LocalDate) -> Unit) {
    val context = LocalContext.current
    val donker = LocalPalet.current.donker
    VeldKnop(datum.format(java.time.format.DateTimeFormatter.ofPattern(if (datum.year == LocalDate.now().year) "EEE d MMM" else "EEE d MMM yyyy", NL)).replace(".", ""), modifier, aan, vul = vul) {
        DatePickerDialog(context, dialoogStijl(donker), { _, y, m, d -> kies(LocalDate.of(y, m + 1, d)) }, datum.year, datum.monthValue - 1, datum.dayOfMonth)
            .apply { datePicker.firstDayOfWeek = java.util.Calendar.MONDAY }.show()
    }
}

@Composable
fun TijdKnop(tijd: LocalTime, modifier: Modifier = Modifier, aan: Boolean = true, vul: Color = LocalPalet.current.chip, kies: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val donker = LocalPalet.current.donker
    VeldKnop("%02d:%02d".format(tijd.hour, tijd.minute), modifier, aan, maat = 16, vul = vul) {
        TimePickerDialog(context, dialoogStijl(donker), { _, h, m -> kies(LocalTime.of(h, m)) }, tijd.hour, tijd.minute, true).show()
    }
}

fun dialoogStijl(donker: Boolean) =
    if (donker) android.R.style.Theme_DeviceDefault_Dialog_Alert else android.R.style.Theme_DeviceDefault_Light_Dialog_Alert

@Composable
fun Schakelaar(tekst: String, aan: Boolean, modifier: Modifier = Modifier, bruikbaar: Boolean = true, zet: (Boolean) -> Unit) {
    val p = LocalPalet.current
    val x by animateDpAsState(if (aan) 20.dp else 0.dp, spring(.75f, 700f), label = "schakelaar")
    val baan by animateColorAsState(if (aan) Color(if (p.donker) 0xFF30D158 else 0xFF34C759) else p.stil.copy(alpha = .3f), label = "baan")
    Row(
        modifier.fillMaxWidth().druk(bruikbaar, .99f) { zet(!aan) }.heightIn(min = 44.dp)
            .semantics(mergeDescendants = true) { role = Role.Switch; stateDescription = if (aan) "aan" else "uit" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tekst(tekst, 16, modifier = Modifier.weight(1f))
        Box(Modifier.size(50.dp, 30.dp).background(baan, CircleShape).padding(3.dp)) {
            Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(24.dp).background(Color.White, CircleShape))
        }
    }
}

/** Een paar keuzes naast elkaar, met een blokje dat naar de gekozen schuift. */
@Composable
fun <T> Segmenten(opties: List<Optie<T>>, gekozen: T, modifier: Modifier = Modifier, kies: (T) -> Unit) {
    val p = LocalPalet.current
    BoxWithConstraints(modifier.fillMaxWidth().height(38.dp).background(p.chip, RoundedCornerShape(11.dp)).padding(2.dp)) {
        val w = maxWidth / opties.size
        val i = opties.indexOfFirst { it.waarde == gekozen }.coerceAtLeast(0)
        val x by animateDpAsState(w * i, spring(.75f, 500f), label = "segment")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.size(w, maxHeight).shadow(if (p.donker) 0.dp else 3.dp, RoundedCornerShape(9.dp)).background(if (p.donker) Color(0xFF636366) else Color.White, RoundedCornerShape(9.dp)))
        Row(Modifier.fillMaxSize()) {
            opties.forEachIndexed { n, o ->
                val kleur by animateColorAsState(if (n == i) p.tekst else p.tekst2, label = "segmenttekst")
                Box(Modifier.weight(1f).fillMaxHeight().druk { kies(o.waarde) }.semantics { selected = n == i }, contentAlignment = Alignment.Center) {
                    Tekst(o.tekst, 14, kleur, FontWeight.SemiBold, regels = 1)
                }
            }
        }
    }
}

@Composable
fun FoutVak(tekst: String?, modifier: Modifier = Modifier) {
    if (tekst == null) return
    val p = LocalPalet.current
    val tril = rememberTril()
    LaunchedEffect(tekst) { tril(Tril.Fout) }
    Box(modifier.fillMaxWidth().background(p.gevaar.copy(alpha = .1f), RoundedCornerShape(12.dp)).padding(14.dp, 12.dp)) { Tekst(tekst, 14, p.gevaar) }
}

@Composable
fun Draaier(maat: Dp = 22.dp, kleur: Color = LocalPalet.current.stil) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "draaier")
    val hoek by t.animateFloat(0f, 360f, androidx.compose.animation.core.infiniteRepeatable(tween(800, easing = androidx.compose.animation.core.LinearEasing)), label = "hoek")
    androidx.compose.foundation.Canvas(Modifier.size(maat).graphicsLayer { rotationZ = hoek }) {
        val s = 2.2.dp.toPx()
        drawArc(kleur, 0f, 270f, false, androidx.compose.ui.geometry.Offset(s / 2, s / 2), androidx.compose.ui.geometry.Size(size.width - s, size.height - s), style = androidx.compose.ui.graphics.drawscope.Stroke(s, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}

/** Sterkte van een nieuw wachtwoord: vier streepjes en een woord. */
@Composable
fun Sterkte(ww: String) {
    val p = LocalPalet.current
    var score = 0
    if (ww.length >= 10) score++
    if (ww.any { it in 'a'..'z' } && ww.any { it in 'A'..'Z' }) score++
    if (ww.any { it.isDigit() }) score++
    if (ww.any { !it.isLetterOrDigit() }) score++
    if (ww.isNotEmpty() && ww.length < 10) score = minOf(score, 1)
    val kleuren = listOf(Color(0xFFD2552E), Color(0xFFE08A2E), Color(0xFF2F6FED), Color(0xFF1F9D61))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { i ->
                val k by animateColorAsState(if (i < score) kleuren[score - 1] else p.chip, label = "sterkte")
                Box(Modifier.weight(1f).height(5.dp).background(k, CircleShape))
            }
        }
        Tekst(
            when {
                ww.isEmpty() -> "Minimaal 10 tekens"
                ww.length < 10 -> "Nog ${10 - ww.length} tekens"
                else -> listOf("Zwak", "Redelijk", "Goed", "Sterk")[(score - 1).coerceAtLeast(0)]
            }, 12, p.stil
        )
    }
}

// ---------- Paneel van onderen ----------

/** Een paneel dat van onderen inschuift, of met [midden] als kaart midden in beeld komt; omlaag vegen, ernaast tikken of terug sluit het. */
@Composable
fun Paneel(
    open: Boolean,
    sluit: () -> Unit,
    vul: Color = LocalPalet.current.blad,
    scroll: Boolean = true,
    /** Kleuren die bovenin het paneel oplichten. */
    gloed: Duo? = null,
    /** Zonder sluier blijft het scherm erachter bruikbaar. */
    sluier: Boolean = true,
    midden: Boolean = false,
    kop: (@Composable () -> Unit)? = null,
    voet: (@Composable () -> Unit)? = null,
    inhoud: @Composable ColumnScope.() -> Unit,
) {
    var hoogte by remember { mutableIntStateOf(0) }
    val sleep = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val zicht by animateFloatAsState(if (open) 1f else 0f, if (open) spring(.86f, 380f) else tween(200), label = "paneel")
    val focus = LocalFocusManager.current
    val donker = LocalPalet.current.donker
    LaunchedEffect(open) { if (open) sleep.snapTo(0f) else focus.clearFocus() }
    if (!open && zicht <= 0.001f) return
    BackHandler(open) { sluit() }
    Box(Modifier.fillMaxSize()) {
        val dim by animateFloatAsState(if (sluier) 1f else 0f, tween(200), label = "sluier")
        if (sluier || dim > .01f) Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = zicht.coerceIn(0f, 1f) * dim }.background(Color.Black.copy(alpha = .5f))
                .clickable(remember { MutableInteractionSource() }, null, enabled = open, onClickLabel = "Sluiten") { sluit() }
        )
        val vorm = if (midden) RoundedCornerShape(30.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Column(
            // De kaart in het midden schuift met het toetsenbord mee omhoog.
            (if (midden) Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp).wrapContentSize(Alignment.Center).widthIn(max = 520.dp)
            else Modifier.align(Alignment.BottomCenter).statusBarsPadding().padding(top = 8.dp).widthIn(max = 640.dp)).fillMaxWidth()
                .onSizeChanged { hoogte = it.height }
                .graphicsLayer {
                    if (midden) {
                        val z = zicht.coerceIn(0f, 1f)
                        alpha = z; scaleX = .9f + .1f * zicht; scaleY = scaleX
                        translationY = sleep.value
                    } else translationY = (1f - zicht) * (if (hoogte == 0) 4000f else hoogte.toFloat()) + sleep.value
                }
                .then(if (sluier) Modifier else Modifier.shadow(24.dp, vorm))
                .clip(vorm)
                .background(vul)
                .then(if (gloed != null) Modifier.hemel(gloed.a, gloed.b, 300.dp, donker) else Modifier)
                .clickable(remember { MutableInteractionSource() }, null) { focus.clearFocus() }
                .then(if (midden) Modifier else Modifier.imePadding())
        ) {
            Box(
                Modifier.fillMaxWidth().draggable(
                    rememberDraggableState { d -> scope.launch { sleep.snapTo((sleep.value + d).coerceAtLeast(0f)) } },
                    Orientation.Vertical,
                    onDragStopped = { v -> if (sleep.value > hoogte * .28f || v > 1400f) sluit() else sleep.animateTo(0f, spring(.8f, 500f)) },
                ),
            ) {
                if (!midden) Box(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).size(38.dp, 5.dp).background(LocalPalet.current.stil.copy(alpha = .45f), CircleShape))
                Box(Modifier.padding(start = 14.dp, end = 14.dp, top = if (midden) 14.dp else if (kop == null) 24.dp else 20.dp, bottom = if (kop == null) 0.dp else 8.dp)) { kop?.invoke() }
            }
            val rol = rememberScrollState()
            Column(
                Modifier.weight(1f, false).then(if (scroll) Modifier.vervaag(rol, boven = 28.dp).verticalScroll(rol) else Modifier)
                    .padding(start = 16.dp, end = 16.dp, bottom = 18.dp).then(if (voet == null && !midden) Modifier.navigationBarsPadding() else Modifier),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = inhoud,
            )
            // De knoppen blijven altijd in beeld, ook met het toetsenbord open.
            if (voet != null) Box(Modifier.background(vul).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 12.dp)) { voet() }
        }
    }
}

// ---------- Korte meldingen ----------

class Meldingen {
    class Bericht(val tekst: String, val knop: String? = null, val actie: (() -> Unit)? = null)

    var nu by mutableStateOf<Bericht?>(null)
        private set

    fun toon(tekst: String, knop: String? = null, actie: (() -> Unit)? = null) { nu = Bericht(tekst, knop, actie) }
    fun weg() { nu = null }
}

@Composable
fun MeldingLaag(m: Meldingen, onder: Dp) {
    val p = LocalPalet.current
    var laatste by remember { mutableStateOf<Meldingen.Bericht?>(null) }
    LaunchedEffect(m.nu) {
        val b = m.nu ?: return@LaunchedEffect
        laatste = b
        delay(if (b.actie != null) 8000 else 3200)
        if (m.nu === b) m.weg()
    }
    Box(Modifier.fillMaxSize().imePadding().padding(start = 20.dp, end = 20.dp, bottom = onder), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(m.nu != null, enter = fadeIn(tween(160)) + androidx.compose.animation.slideInVertically { it / 2 }, exit = fadeOut(tween(160))) {
            val b = m.nu ?: laatste ?: return@AnimatedVisibility
            Row(
                Modifier.background(p.inkt, RoundedCornerShape(16.dp)).padding(start = 18.dp, end = if (b.knop != null) 6.dp else 18.dp, top = 5.dp, bottom = 5.dp).heightIn(min = 38.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tekst(b.tekst, 14, p.opInkt, FontWeight.Medium, Modifier.weight(1f, false))
                if (b.knop != null) Box(Modifier.druk { m.weg(); b.actie?.invoke() }.padding(12.dp, 10.dp)) { Tekst(b.knop, 14, p.opInkt, FontWeight.Bold, streep = androidx.compose.ui.text.style.TextDecoration.Underline) }
            }
        }
    }
}

fun Context.kopieer(tekst: String, m: Meldingen) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("tekst", tekst))
    // Vanaf Android 13 laat het systeem zelf zien dat er iets is gekopieerd.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) m.toon("Gekopieerd")
}

// ---------- Menu's ----------

/** Een rij in een menu. [blijf]: het menu blijft open na het tikken (vinkjes). */
class Rij(
    val id: String,
    val titel: String,
    val sub: String? = null,
    val icoon: String? = null,
    val vink: Boolean? = null,
    val gevaar: Boolean = false,
    val uit: Boolean = false,
    val blijf: Boolean = false,
    val kleur: Color? = null,
    val kop: Boolean = false,
    val streep: Boolean = false,
    val doe: () -> Unit = {},
)

fun kopRij(titel: String) = Rij("", titel, kop = true)
fun streepRij() = Rij("", "", streep = true)

val LocalMenu = staticCompositionLocalOf<Menu> { error("geen menu") }

/**
 * Menu's groeien als glas uit de knop waar je op tikt. De shaders daarvoor bestaan pas vanaf
 * Android 13; op oudere toestellen toont [MenuLaag] dezelfde rijen in een gewoon venstertje.
 */
class Menu(private val wortel: ViewGroup) {
    private val glas: GlassMenu? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) GlassMenu(wortel) else null
    private var bron: () -> List<Rij> = { emptyList() }
    var donker = false

    internal var gewoon by mutableStateOf<List<Rij>?>(null)
    internal var plek = Rect.Zero

    private var kiest = false

    fun open(van: Rect, rijen: () -> List<Rij>) {
        // Een menu dat vanuit een ander menu opent, wacht tot die keuze is afgehandeld.
        if (kiest) { wortel.post { open(van, rijen) }; return }
        bron = rijen
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) toonGlas(van)
        else { plek = van; gewoon = rijen() }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun toonGlas(van: Rect) {
        glas?.show(android.graphics.RectF(van.left, van.top, van.right, van.bottom), records(), donker) { kies(it) }
    }

    internal fun kies(id: String) {
        val rij = bron().firstOrNull { it.id == id && !it.kop && !it.streep } ?: return
        wortel.tril(Tril.Tik)
        kiest = true
        try { rij.doe() } finally { kiest = false }
        if (rij.blijf) ververs() else gewoon = null
    }

    fun sluit() {
        gewoon = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) glas?.dismiss()
    }

    /** Vinkjes of kleuren zijn veranderd terwijl het menu open staat. */
    fun ververs() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) wortel.post { glas?.refresh(records(), donker) }
        else if (gewoon != null) gewoon = bron()
    }

    private fun records() = bron().map {
        GlassMenuItemRecord(
            id = it.id, title = it.titel, subtitle = it.sub, icon = it.icoon, checked = it.vink, destructive = it.gevaar,
            disabled = it.uit, keepOpen = it.blijf, separator = it.streep, heading = it.kop, color = it.kleur?.toArgb(),
        )
    }
}

/** Het gewone menu voor Android 8 tot en met 12. */
@Composable
fun MenuLaag(menu: Menu) {
    val rijen = menu.gewoon ?: return
    val p = LocalPalet.current
    BackHandler { menu.gewoon = null }
    BoxWithConstraints(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null) { menu.gewoon = null }) {
        val d = LocalDensity.current
        val breed = with(d) { 260.dp.toPx() }
        val b = constraints.maxWidth
        val h = constraints.maxHeight
        val onder = menu.plek.center.y < h / 2
        val x = (menu.plek.center.x - breed / 2).coerceIn(with(d) { 12.dp.toPx() }, b - breed - with(d) { 12.dp.toPx() })
        Column(
            Modifier.align(if (onder) Alignment.TopStart else Alignment.BottomStart)
                .offset { IntOffset(x.roundToInt(), if (onder) menu.plek.bottom.roundToInt() + 8.dp.roundToPx() else -(h - menu.plek.top.roundToInt()) - 8.dp.roundToPx()) }
                .width(260.dp).heightIn(max = with(d) { (if (onder) h - menu.plek.bottom else menu.plek.top).toDp() } - 40.dp)
                .background(p.vlak, RoundedCornerShape(22.dp)).border(1.dp, p.lijn, RoundedCornerShape(22.dp))
                .verticalScroll(rememberScrollState()).padding(8.dp)
        ) {
            rijen.forEach { r ->
                when {
                    r.streep -> Box(Modifier.padding(12.dp, 5.dp).fillMaxWidth().height(1.dp).background(p.lijn))
                    r.kop -> Kopje(r.titel, Modifier.padding(12.dp, 8.dp, 12.dp, 4.dp))
                    else -> Row(
                        Modifier.fillMaxWidth().druk(!r.uit) { menu.kies(r.id) }.alpha(if (r.uit) .4f else 1f).heightIn(min = 46.dp).padding(12.dp, 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (r.kleur != null) Box(Modifier.size(12.dp).background(r.kleur, CircleShape))
                        Column(Modifier.weight(1f)) {
                            Tekst(r.titel, 15, if (r.gevaar) p.gevaar else p.tekst, FontWeight.Medium)
                            if (r.sub != null) Tekst(r.sub, 12, p.stil)
                        }
                        if (r.vink == true) Icoon(Iconen.check, 18.dp, p.accentInkt, 2.2f)
                    }
                }
            }
        }
    }
}

/** Onthoudt waar dit onderdeel staat, om er een menu uit te laten groeien. */
fun Modifier.menuKnop(schaal: Float = .92f, label: String? = null, klik: (Rect) -> Unit): Modifier = composed {
    var plek by remember { mutableStateOf(Rect.Zero) }
    onGloballyPositioned { plek = it.boundsInWindow() }.druk(schaal = schaal, label = label) { klik(plek) }
}
