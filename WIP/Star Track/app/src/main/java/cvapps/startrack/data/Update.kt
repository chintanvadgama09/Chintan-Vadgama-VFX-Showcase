package cvapps.startrack.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.max

/**
 * Which version this is, and whether a newer one is out. The APK files are in the Releases of the project on GitHub, which anybody can read without an account.
 * It looks once a day at most, only while the app is open, and sends nothing about you or the phone.
 */
object Update {
    /** The one address it looks at. A file there has to be called like StarTrack-2.1.0.apk to be found. */
    private const val PLACE = "https://api.github.com/repos/chintanvadgama09/Chintan-Vadgama-VFX-Showcase/releases?per_page=30"
    private val FILE = Regex("""StarTrack-(\d+(?:\.\d+){1,3})\.apk""", RegexOption.IGNORE_CASE); private const val DAY = 24 * 60 * 60_000L
    @Immutable class Release(val version: String, val url: String, val bytes: Long)
    enum class Look { Idle, Looking, Done, Failed }

    var look by mutableStateOf(Look.Idle); private set
    private var got by mutableStateOf<Release?>(null); private var no by mutableStateOf<String?>(null); private var version = ""
    fun version(ctx: Context): String { if (version.isEmpty()) version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""; return version }
    /** The newer version, if there is one. */
    val new: Release? get() = got?.takeIf { version.isNotEmpty() && newer(it.version, version) }
    /** The same, unless somebody waved it away. */
    val news: Release? get() = new?.takeIf { it.version != no }
    fun wave() { no = new?.version; Hub.note("update.no", no) }

    private fun parts(v: String) = v.split('.').map { it.toIntOrNull() ?: 0 }
    fun newer(a: String, b: String): Boolean { val x = parts(a); val y = parts(b); for (i in 0 until max(x.size, y.size)) { val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }; if (d != 0) return d > 0 }; return false }
    /** The newest APK of all releases. Drafts and trial versions do not count, and neither does a link that leads away from GitHub. */
    fun read(json: String): Release? { var best: Release? = null; val l = JSONArray(json)
        for (i in 0 until l.length()) { val r = l.getJSONObject(i); if (r.optBoolean("draft") || r.optBoolean("prerelease")) continue; val a = r.optJSONArray("assets") ?: continue
            for (k in 0 until a.length()) { val f = a.getJSONObject(k); val v = FILE.matchEntire(f.optString("name"))?.groupValues?.get(1) ?: continue; val url = f.optString("browser_download_url"); if (url.startsWith("https://github.com/") && (best == null || newer(v, best.version))) best = Release(v, url, f.optLong("size")) } }
        return best }

    fun check(ctx: Context, force: Boolean = false) { version(ctx); if (look == Look.Looking) return; val now = System.currentTimeMillis()
        if (got == null) { got = Hub.note("update.got")?.split('|')?.takeIf { it.size == 3 }?.let { Release(it[0], it[1], it[2].toLongOrNull() ?: 0) }; no = Hub.note("update.no") }
        if (!force && now - (Hub.note("update.at")?.toLongOrNull() ?: 0L) in 0 until DAY) return
        look = Look.Looking; val ui = Handler(Looper.getMainLooper())
        Thread { val r = runCatching { read((URL(PLACE).openConnection() as HttpURLConnection).run { connectTimeout = 8000; readTimeout = 8000; setRequestProperty("Accept", "application/vnd.github+json"); setRequestProperty("User-Agent", "StarTrack"); if (responseCode != 200) error("$responseCode"); inputStream.bufferedReader().use { it.readText() } }) }
            ui.post { r.onSuccess { x -> got = x; look = Look.Done; Hub.note("update.at", "$now"); Hub.note("update.got", x?.let { "${it.version}|${it.url}|${it.bytes}" }) }.onFailure { look = Look.Failed } } }.start() }
}
