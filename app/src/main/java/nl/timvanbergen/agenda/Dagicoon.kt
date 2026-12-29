package nl.timvanbergen.agenda

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
import java.time.ZoneId

/**
 * Het icoon met de datum van vandaag. Android kan een icoon niet zelf laten veranderen; daarom staan er in het
 * manifest 31 ingangen naar de app (.Dag1 t/m .Dag31), elk met een eigen icoon, en staat er steeds één aan.
 *
 * Er wordt nooit gewisseld terwijl de app in beeld is: Android sluit de app dan.
 */
object Dagicoon {
    private const val PAKKET = "nl.timvanbergen.agenda"
    private const val VOORKEUR = "dagicoon"

    private fun prefs(context: Context) = context.getSharedPreferences("dagicoon", Context.MODE_PRIVATE)

    fun aan(context: Context) = prefs(context).getBoolean(VOORKEUR, true)

    /** Gaat in zodra je de app verlaat. */
    fun zet(context: Context, aan: Boolean) = prefs(context).edit().putBoolean(VOORKEUR, aan).putBoolean("wacht", true).apply()

    /** De app verdwijnt uit beeld: een net gewijzigde instelling uitvoeren. */
    fun verlaten(context: Context) {
        if (!prefs(context).getBoolean("wacht", false)) return
        prefs(context).edit().remove("wacht").apply()
        werkBij(context)
    }

    @Synchronized
    fun werkBij(context: Context) {
        plan(context)
        if (Venster.inBeeld) return
        val pm = context.packageManager
        val dag = if (aan(context)) LocalDate.now().dayOfMonth else 0
        // 0 is het gewone icoon; dat staat in het manifest aan, de dagen staan uit.
        val anders = (0..31).mapNotNull { n ->
            val naam = ComponentName(context.packageName, if (n == 0) "$PAKKET.MainActivity" else "$PAKKET.Dag$n")
            val moet = if (n == dag) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            val nu = pm.getComponentEnabledSetting(naam)
            val nuAan = nu == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || nu == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && n == 0
            if (nuAan == (n == dag)) null else naam to moet
        }.sortedBy { it.second } // eerst de nieuwe aan, dan pas de oude uit
        if (anders.isEmpty()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.setComponentEnabledSettings(anders.map { (naam, moet) -> PackageManager.ComponentEnabledSetting(naam, moet, PackageManager.DONT_KILL_APP) })
        } else {
            anders.forEach { (naam, moet) -> pm.setComponentEnabledSetting(naam, moet, PackageManager.DONT_KILL_APP) }
        }
    }

    /** Vlak na middernacht weer kijken. */
    private fun plan(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            context, 2,
            Intent(context, SyncReceiver::class.java).setAction("$PAKKET.DAG"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        if (!aan(context)) return am.cancel(pi)
        val om = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 2_000
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, om, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, om, pi)
    }
}
