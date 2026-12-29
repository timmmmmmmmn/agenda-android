package nl.timvanbergen.agenda

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Eenmalig, na de overstap van de webversie van deze app naar de echte app: leest wat de pagina
 * in haar opslag bewaarde. Daarna gaat de oude opslag weg en komt er geen WebView meer aan te pas.
 */
object Verhuizing {
    private const val PREFS = "verhuizing"

    fun nodig(context: Context): Boolean =
        !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("klaar", false) && oudeWebmap(context).isDirectory

    /** De oude localStorage, of null als die (nu) niet te lezen is. Moet op de hoofddraad. */
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun lees(context: Context): JSONObject? = withContext(Dispatchers.Main) {
        val klaar = CompletableDeferred<JSONObject?>()
        val web = runCatching { WebView(context) }.getOrNull() ?: return@withContext null
        try {
            web.settings.javaScriptEnabled = true
            web.settings.domStorageEnabled = true
            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String?) {
                    view.evaluateJavascript("JSON.stringify(Object.assign({}, localStorage))") { uit ->
                        klaar.complete(runCatching { JSONObject(JSONTokener(uit).nextValue() as String) }.getOrNull())
                    }
                }
            }
            web.loadDataWithBaseURL("${BuildConfig.SERVER}/", "<!doctype html><title>.</title>", "text/html", "utf-8", null)
            withTimeoutOrNull(10_000) { klaar.await() }
        } finally {
            web.destroy()
        }
    }

    fun klaar(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("klaar", true).commit()
    }

    /** Bij een volgende start, als er geen WebView meer draait: de oude opslag weggooien. */
    fun ruimOp(context: Context) {
        if (!context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("klaar", false)) return
        val map = oudeWebmap(context)
        if (map.isDirectory) Thread { map.deleteRecursively() }.start()
    }
}
