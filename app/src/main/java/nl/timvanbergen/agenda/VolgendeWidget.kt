package nl.timvanbergen.agenda

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import nl.timvanbergen.agenda.ui.Duo
import nl.timvanbergen.agenda.ui.duo
import nl.timvanbergen.agenda.ui.seizoen
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Kleine pil (2×1) met de eerstvolgende afspraak, zoals de widget van Dartscheme met de volgende partij.
 * De gloed links en rechts komt uit de kleur van de agenda. Tik erop om de afspraak te openen.
 */
class VolgendeWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext
        val wacht = goAsync()
        Thread {
            try { teken(app); ververs(app) } finally { wacht.finish() }
        }.start()
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, opties: Bundle) = teken(context)

    override fun onDisabled(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(wekker(context))

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == OPNIEUW) teken(context) else super.onReceive(context, intent)
    }

    companion object {
        private const val OPNIEUW = "nl.timvanbergen.agenda.VOLGENDE"

        /** Gemeten op een Samsung van 384 dp breed: 65,7 dp werd 154 px, en de eigen pillen zijn 185 px. */
        private const val SAMSUNG = 1.2f

        private fun ids(context: Context) =
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, VolgendeWidget::class.java))

        /** Blokkeert (netwerk): nieuwe gegevens halen en opnieuw tekenen. */
        fun ververs(context: Context) {
            if (ids(context).isEmpty()) return
            Widgetgegevens.haal(context)
            teken(context)
        }

        /** Tekenen met wat er bewaard is. */
        fun teken(context: Context) {
            val ids = ids(context)
            if (ids.isEmpty()) return
            val nu = LocalDateTime.now()
            val (events, cals) = Widgetgegevens.lees(context) ?: (null to null)
            // Agenda's die in de app verborgen zijn, tellen hier ook niet mee.
            val verborgen = context.getSharedPreferences("agenda", Context.MODE_PRIVATE).getStringSet("verborgen", null).orEmpty()
            val kalenders = cals.objecten().map(Kalender::van).associateBy { it.id }
            val lijst = events.objecten().map(Afspraak::van).filter { it.kalender in kalenders && it.kalender !in verborgen }
            val a = volgende(lijst, nu)

            val titel: String
            val wanneer: String
            when {
                a != null -> { titel = a.naam; wanneer = wanneer(a, nu) }
                Sessie.cookie(context) == null -> { titel = "Agenda"; wanneer = "Tik om in te loggen" }
                events == null -> { titel = "Agenda"; wanneer = "Nog niet opgehaald" }
                else -> { titel = "Niets gepland"; wanneer = "Komende twee weken" }
            }
            val kleuren = a?.let { duo(kalenders.getValue(it.kalender).kleur) } ?: seizoen(nu.toLocalDate())
            val open = PendingIntent.getActivity(
                context, 13,
                Intent(context, Venster::class.java).setData(Uri.parse(if (a != null) "agenda://open/${a.id}/${a.key}" else "agenda://app"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val manager = AppWidgetManager.getInstance(context)
            for (id in ids) {
                val o = manager.getAppWidgetOptions(id)
                val breed = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).let { if (it > 0) it else 160 }
                // Zo hoog als de pillen van One UI (en dus als een icoon): die groeien mee met de schermbreedte.
                // Het startscherm van Samsung tekent widgets van anderen op 5/6 van hun maat; dat rekenen we terug.
                val samsung = Build.MANUFACTURER.equals("samsung", true)
                val hoog = (context.resources.configuration.smallestScreenWidthDp * .171f).coerceIn(54f, 80f) * if (samsung) SAMSUNG else 1f
                // Is de widget breder gemaakt, dan past de plek er ook bij.
                val plek = a?.locatie?.lineSequence()?.first()?.trim().orEmpty()
                manager.updateAppWidget(id, RemoteViews(context.packageName, R.layout.volgende).apply {
                    // One UI laat om zijn eigen widgets iets meer ruimte dan wij krijgen.
                    if (samsung) (6.75f * context.resources.displayMetrics.density).toInt().let { setViewPadding(R.id.volgende_vak, it, 0, it, 0) }
                    setImageViewBitmap(R.id.volgende_bg, gloed(breed, hoog.toInt(), kleuren))
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setViewLayoutHeight(R.id.volgende_pil, hoog, TypedValue.COMPLEX_UNIT_DIP)
                    setTextViewText(R.id.volgende_titel, titel)
                    setTextViewText(R.id.volgende_wanneer, if (breed >= 230 && plek.isNotEmpty()) "$wanneer · $plek" else wanneer)
                    setOnClickPendingIntent(R.id.volgende_pil, open)
                })
            }
            plan(context, lijst, nu)
        }

        private fun wekker(context: Context) = PendingIntent.getBroadcast(
            context, 3, Intent(context, VolgendeWidget::class.java).setAction(OPNIEUW),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        /** Opnieuw tekenen zodra er iets begint of afloopt, en na middernacht. Maakt de telefoon er niet voor wakker. */
        private fun plan(context: Context, lijst: List<Afspraak>, nu: LocalDateTime) {
            val om = (lijst.flatMap { listOf(it.begin, it.begin.minusMinutes(STRAKS), it.eind) } + nu.toLocalDate().plusDays(1).atStartOfDay())
                .filter { it > nu }.min().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() + 1_000
            val am = context.getSystemService(AlarmManager::class.java)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) am.setExact(AlarmManager.RTC, om, wekker(context))
            else am.set(AlarmManager.RTC, om, wekker(context))
        }

        /** Donkere pil met links en rechts een zachte gloed, zoals in Dartscheme. */
        private fun gloed(breed: Int, hoog: Int, d: Duo): Bitmap {
            val schaal = 400f / maxOf(breed, hoog)
            val w = maxOf(8f, breed * schaal)
            val h = maxOf(8f, hoog * schaal)
            val beeld = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
            val doek = Canvas(beeld)
            val verf = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
            fun vlak(boven: Long, onder: Long) {
                verf.shader = LinearGradient(0f, 0f, 0f, h, boven.toInt(), onder.toInt(), Shader.TileMode.CLAMP)
                doek.drawRect(0f, 0f, w, h, verf)
            }
            fun vlek(x: Float, y: Float, straal: Float, kleur: Color, sterkte: Float) {
                // Lichte kleuren iets donkerder, zodat de witte letters leesbaar blijven.
                val k = lerp(kleur, Color.Black, ((kleur.luminance() - .3f) * .6f).coerceIn(0f, .35f))
                verf.shader = RadialGradient(
                    x, y, straal,
                    intArrayOf(k.copy(alpha = sterkte).toArgb(), k.copy(alpha = .42f * sterkte).toArgb(), k.copy(alpha = 0f).toArgb()),
                    floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP,
                )
                doek.drawCircle(x, y, straal, verf)
            }
            vlak(0xFF141A24, 0xFF0B0C0E)
            vlek(w * .02f, h * .15f, h * 1.6f, d.a, 1f)
            vlek(w * .18f, h * 1.05f, h * 1.2f, lerp(d.a, d.b, .35f), .7f)
            vlek(w * .98f, h * .15f, h * 1.6f, d.b, 1f)
            vlek(w * .82f, h * 1.05f, h * 1.2f, lerp(d.a, d.b, .65f), .7f)
            vlak(0x00000000, 0x40000000)
            return beeld
        }
    }
}

/** Zo lang van tevoren gaat de volgende afspraak vóór een die nog bezig is. */
private const val STRAKS = 15L

/**
 * Wat er nu bezig is of als eerste komt. Een afspraak met een tijd gaat voor een hele dag;
 * iets dat al dagen loopt (vakantie) komt pas als er verder niets is.
 */
internal fun volgende(lijst: List<Afspraak>, nu: LocalDateTime): Afspraak? {
    val vandaag = nu.toLocalDate()
    val open = lijst.filter { it.eind > nu || it.begin >= nu }
    val straks = open.filter { !it.balk && it.begin > nu }.minByOrNull { it.begin }
    if (straks != null && straks.begin <= nu.plusMinutes(STRAKS)) return straks
    return open.minWithOrNull(compareBy({ it.balk && it.begin.toLocalDate() < vandaag }, { if (it.balk) it.begin.toLocalDate().atTime(23, 59) else it.begin }))
}

internal fun wanneer(a: Afspraak, nu: LocalDateTime): String {
    val vandaag = nu.toLocalDate()
    fun dag(d: LocalDate) = when (d) {
        vandaag -> "Vandaag"
        vandaag.plusDays(1) -> "Morgen"
        else -> "${d.dg.hoofd()} ${d.dayOfMonth} ${d.mnd}"
    }
    val begin = a.begin.toLocalDate()
    return when {
        a.balk && begin < vandaag -> "T/m ${dag(a.eind.minusNanos(1).toLocalDate()).replaceFirstChar { it.lowercase() }}"
        a.heleDag -> "${dag(begin)} · hele dag"
        a.begin <= nu -> "Nu · tot ${a.eind.hm()}"
        else -> "${dag(begin)} ${a.begin.hm()}"
    }
}
