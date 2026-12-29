package nl.timvanbergen.agenda

import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** De server zei nee; [status] is de HTTP-code en de tekst komt van de server. */
class ServerFout(val status: Int, tekst: String) : Exception(tekst)

fun Exception.uitleg(): String = when (this) {
    is ServerFout -> message ?: "Er ging iets mis"
    is IOException -> "Geen verbinding met de server"
    else -> "Er ging iets mis"
}

/** De inlogsleutel van deze telefoon (dezelfde sessiecookie die de website gebruikt). */
object Sessie {
    private const val PREFS = "sessie"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** De waarde voor de Cookie-kop, of null als er niemand is ingelogd. */
    @Synchronized
    fun cookie(context: Context): String? {
        val p = prefs(context)
        if (!p.getBoolean("overgenomen", false)) {
            // Tot versie 1.0.x was de app een webpagina; de inlog van toen verhuist eenmalig mee.
            val oud = if (Verhuizing.nodig(context)) {
                runCatching { CookieManager.getInstance().getCookie(BuildConfig.SERVER) }.getOrNull()
                    ?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("sid=") }
            } else null
            p.edit().putBoolean("overgenomen", true).putString("cookie", oud).commit()
        }
        return p.getString("cookie", null)
    }

    fun bewaar(context: Context, cookie: String?) {
        prefs(context).edit().putBoolean("overgenomen", true).putString("cookie", cookie).commit()
    }
}

object Server {
    private lateinit var app: Context

    fun start(context: Context) { app = context.applicationContext }

    fun codeer(s: String): String = Uri.encode(s)

    /** Blokkeert (netwerk). Geeft een JSONObject, JSONArray of null terug. */
    fun vraagNu(context: Context, pad: String, methode: String = "GET", body: JSONObject? = null): Any? {
        val conn = URL("${BuildConfig.SERVER}/api/$pad").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = methode
            conn.connectTimeout = 12_000
            conn.readTimeout = 25_000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("Accept", "application/json")
            Sessie.cookie(context)?.let { conn.setRequestProperty("Cookie", it) }
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = conn.responseCode
            val tekst = (if (status >= 400) conn.errorStream else conn.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            val data = runCatching { if (tekst.isBlank()) null else JSONTokener(tekst).nextValue() }.getOrNull()
            if (status !in 200..299) throw ServerFout(status, (data as? JSONObject)?.optString("error")?.ifEmpty { null } ?: "Er ging iets mis ($status)")
            conn.headerFields.entries.filter { it.key.equals("set-cookie", true) }.flatMap { it.value }.forEach { kop ->
                val sid = kop.substringBefore(';').trim()
                if (sid.startsWith("sid=")) Sessie.bewaar(context, sid.takeIf { it.length > 4 })
            }
            return data
        } finally {
            conn.disconnect()
        }
    }

    suspend fun vraag(pad: String, methode: String = "GET", body: JSONObject? = null): Any? =
        withContext(Dispatchers.IO) { vraagNu(app, pad, methode, body) }

    suspend fun obj(pad: String, methode: String = "GET", body: JSONObject? = null): JSONObject =
        vraag(pad, methode, body) as? JSONObject ?: JSONObject()

    suspend fun rij(pad: String): List<JSONObject> = (vraag(pad) as? JSONArray).objecten()
}

fun JSONArray?.objecten(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }

/** Een tekstveld dat ook echt null kan zijn (org.json maakt daar "null" van). */
fun JSONObject.tekst(naam: String): String = if (isNull(naam)) "" else optString(naam)

fun json(vararg paren: Pair<String, Any?>) = JSONObject().apply { paren.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }

/** De map waarin de oude app (een webpagina) zijn gegevens bewaarde. */
fun oudeWebmap(context: Context) = File(context.dataDir, "app_webview")
