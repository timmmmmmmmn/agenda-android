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

/** Google Sans Flex: strak voor tekst, met ronde hoeken voor koppen en getallen. */
object Letters {
    @OptIn(ExperimentalTextApi::class)
    private fun familie(rond: Float) = FontFamily(listOf(400, 500, 600, 700, 800).map {
        Font(R.font.google_sans_flex, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it), FontVariation.Setting("ROND", rond)))
    })
    val ui = familie(0f)
    val groot = familie(100f)
}

// De vlakken en grijstinten van Dartscheme.
private val Licht = Palet(
    donker = false,
    bg = Color(0xFFF2F2F7),
    vlak = Color(0xFFFFFFFF),
    blad = Color(0xFFF2F2F7),
    tekst = Color(0xFF000000),
    tekst2 = Color(0xFF2C2C2E),
    stil = Color(0xFF6C6C70),
    lijn = Color(0x1F3C3C43),
    chip = Color(0x14787880),
    accent = Color(0xFF007AFF),
    accentInkt = Color(0xFF0068D9),
    accentZacht = Color(0x1F007AFF),
    inkt = Color(0xFF000000),
    opInkt = Color.White,
    gevaar = Color(0xFFD70015),
    ok = Color(0xFF248A3D),
    waarschuwing = Color(0xFFB25000),
)

private val Donker = Palet(
    donker = true,
    bg = Color(0xFF000000),
    vlak = Color(0xFF1C1C1E),
    blad = Color(0xFF0E0E10),
    tekst = Color(0xFFFFFFFF),
    tekst2 = Color(0xFFD1D1D6),
    stil = Color(0xFF98989F),
    lijn = Color(0x33545458),
    chip = Color(0x33787880),
    accent = Color(0xFF0A84FF),
    accentInkt = Color(0xFF5EB0FF),
    accentZacht = Color(0x330A84FF),
    inkt = Color(0xFFFFFFFF),
    opInkt = Color(0xFF000000),
    gevaar = Color(0xFFFF6961),
    ok = Color(0xFF30D158),
    waarschuwing = Color(0xFFFFB340),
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
