package nl.timvanbergen.agenda.ui

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import nl.timvanbergen.agenda.R

/** Rustig voor tekst, smal en vet voor datums en tijden. */
object Letters {
    @OptIn(ExperimentalTextApi::class)
    val ui = FontFamily(listOf(400, 500, 600, 700).map {
        Font(R.font.instrument_sans, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
    })
    val groot = FontFamily(Font(R.font.barlow_condensed_bold, FontWeight.Bold))
}

private val Licht = Palet(
    donker = false,
    bg = Color(0xFFFFFFFF),
    vlak = Color(0xFFF4F4F2),
    vlak2 = Color(0xFFFFFFFF),
    tekst = Color(0xFF0B0D10),
    tekst2 = Color(0xFF33373D),
    stil = Color(0xFF6B6F76),
    lijn = Color(0x140B0D10),
    chip = Color(0x0D0B0D10),
    accent = Color(0xFF0094E8),
    accentInkt = Color(0xFF0076BA),
    accentZacht = Color(0x1F0094E8),
    inkt = Color(0xFF0B0D10),
    opInkt = Color.White,
    gevaar = Color(0xFFC02626),
    ok = Color(0xFF1F9D61),
    waarschuwing = Color(0xFFB4640F),
)

private val Donker = Palet(
    donker = true,
    bg = Color(0xFF111316),
    vlak = Color(0xFF1A1C20),
    vlak2 = Color(0xFF22252A),
    tekst = Color(0xFFF2F3F5),
    tekst2 = Color(0xFFC4C8CF),
    stil = Color(0xFF8C929B),
    lijn = Color(0x14FFFFFF),
    chip = Color(0x12FFFFFF),
    accent = Color(0xFF39C6FF),
    accentInkt = Color(0xFF7FDBFF),
    accentZacht = Color(0x2439C6FF),
    inkt = Color(0xFFF2F3F5),
    opInkt = Color(0xFF0B0D10),
    gevaar = Color(0xFFFF8A8A),
    ok = Color(0xFF4CC38A),
    waarschuwing = Color(0xFFF0A45A),
)

@Composable
fun Thema(donker: Boolean, inhoud: @Composable () -> Unit) {
    val p = if (donker) Donker else Licht
    CompositionLocalProvider(
        LocalPalet provides p,
        LocalTextSelectionColors provides TextSelectionColors(p.accent, p.accent.copy(alpha = .28f)),
        content = inhoud,
    )
}
