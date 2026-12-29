package nl.timvanbergen.agenda

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import nl.timvanbergen.agenda.ui.LocalMenu
import nl.timvanbergen.agenda.ui.LocalPalet
import nl.timvanbergen.agenda.ui.MeldingLaag
import nl.timvanbergen.agenda.ui.Menu
import nl.timvanbergen.agenda.ui.MenuLaag
import nl.timvanbergen.agenda.ui.Thema
import nl.timvanbergen.agenda.ui.balkRuimte

/** Het enige venster van de app. Alles wat je ziet is Compose; wat het laat zien staat in [Agendastand]. */
class Venster : ComponentActivity() {
    private val stand: Agendastand by viewModels()

    // Toestemming voor meldingen (Android 13+); daarna meteen herinneringen ophalen.
    private val vraagMeldingen = registerForActivityResult(ActivityResultContracts.RequestPermission()) { synchroniseer() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Server.start(this)

        // Tekenen tot onder status- en navigatiebalk.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false

        stand.begin()
        val eigen = window.decorView as ViewGroup
        setContent {
            val donker = when (stand.thema) { "licht" -> false; "donker" -> true; else -> isSystemInDarkTheme() }
            Thema(donker) {
                val p = LocalPalet.current
                CompositionLocalProvider(LocalMenu provides menu) {
                    LaunchedEffect(donker) {
                        WindowCompat.getInsetsController(window, eigen).apply { isAppearanceLightStatusBars = !donker; isAppearanceLightNavigationBars = !donker }
                        window.setBackgroundDrawable(ColorDrawable(p.bg.toArgb()))
                        menu.donker = donker
                        menu.ververs()
                        // Wisselt de telefoon zelf van thema, dan zet Android de kleur van de klok daarna nog een keer terug.
                        delay(300)
                        WindowCompat.getInsetsController(window, eigen).apply { isAppearanceLightStatusBars = !isAppearanceLightStatusBars; isAppearanceLightStatusBars = !donker; isAppearanceLightNavigationBars = !donker }
                    }
                    Box(Modifier.fillMaxSize().background(p.bg)) {
                        when (stand.beeld) {
                            Beeld.Laden -> Unit
                            Beeld.Inloggen -> Inloggen(stand)
                            Beeld.Agenda -> {
                                Hoofdscherm(stand)
                                Dagblad(stand)
                                Menublad(stand) { Updater.check(this@Venster, manual = true) }
                                Instellingenlaag(stand)
                                Afspraakpaneel(stand)
                            }
                        }
                        MeldingLaag(stand.meldingen, balkRuimte())
                        MenuLaag(menu)
                    }
                }
            }
        }

        // Verversen zodra de app in beeld komt, en daarna elke minuut.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { stand.ververs(); delay(60_000) } }
        }

        AgendaSync.createChannels(this)
        AgendaSync.scheduleBackground(this)
        if (savedInstanceState == null) volgLink(intent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && savedInstanceState == null &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) vraagMeldingen.launch(Manifest.permission.POST_NOTIFICATIONS)
        Updater.checkQuietly(this)
    }

    private val menu by lazy { Menu(window.decorView as ViewGroup) }

    /** Vanuit de widget: een afspraak openen of een nieuwe maken. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action != Intent.ACTION_MAIN) menu.sluit()
        volgLink(intent)
    }

    private fun volgLink(intent: Intent?) {
        val data = intent?.data ?: return
        when (data.host) {
            "open" -> {
                val id = data.pathSegments.getOrNull(0)?.toLongOrNull() ?: return
                val key = data.pathSegments.getOrNull(1)?.toLongOrNull() ?: return
                stand.zodraKlaar { stand.openen(id, key) }
            }
            "nieuw" -> stand.zodraKlaar { stand.nieuw() }
        }
    }

    override fun onResume() {
        super.onResume()
        synchroniseer()
        Updater.resume(this)
    }

    override fun onStart() {
        super.onStart()
        inBeeld = true
    }

    override fun onStop() {
        super.onStop()
        inBeeld = false
        if (!isChangingConfigurations) Dagicoon.verlaten(applicationContext)
    }

    companion object {
        @Volatile var inBeeld = false
            private set
    }

    private fun synchroniseer() {
        val app = applicationContext
        Thread { AgendaSync.run(app); AgendaWidget.refresh(app) }.start()
    }
}
