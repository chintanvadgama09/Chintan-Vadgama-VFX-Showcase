package cvapps.beam

import org.json.JSONArray
import org.json.JSONObject

/** What's going on in the room. The page, the bubble and the notification all meet here. Main thread only. */
object Hub {
    class Msg(val id: String, val name: String, val text: String, val mine: Boolean, val note: Boolean, val reName: String, val reText: String) { var seen = false; var told = false; var rx: List<Rx> = emptyList() }
    class Rx(val id: String, val emoji: String, val img: String, val color: String, val fx: String, val n: Int = 1, val own: Boolean = false)

    var live = false; private set
    var paused = false; private set
    var mic = false; private set
    var viewers = 0; private set
    var since = 0L; private set
    /** "app": one app, the bubble stays private. "screen": everything, bubble included. */
    var kind = "app"
    /** The shared app went to the background */
    var hidden = false; private set
    val names = HashMap<String, String>()
    val chat = ArrayList<Msg>()

    // Settings, kept by the page
    var side = "right"; private set
    var scale = 0.75f; private set
    var bubble = true; private set
    var showRx = true; private set
    var showChat = true; private set
    var showNames = true; private set
    var calm = false; private set
    var quick: List<Rx> = listOf("❤️", "😂", "😮", "😭", "👏", "🔥", "🎉", "😍").map { Rx(it, it, "", "", "") }; private set

    /** Asks the page to do something: act("say", "hello") */
    var page: ((JSONArray) -> Unit)? = null
    var overlay: Overlay? = null
    var changed: (() -> Unit)? = null // the notification

    fun act(vararg a: Any?) { page?.invoke(JSONArray().also { l -> a.forEach { l.put(it ?: JSONObject.NULL) } }) }

    fun rx(o: JSONObject) = Rx(o.optString("id"), o.optString("e"), o.optString("img"), o.optString("c"), o.optString("fx"), o.optInt("n", 1), o.optBoolean("own"))
    /** You saw these: the ticks turn green for whoever wrote them */
    fun saw(l: List<Msg>) { val n = l.filter { !it.mine && !it.note && !it.told && it.id.isNotEmpty() }; if (n.isEmpty()) return; n.forEach { it.told = true }; act("seen", JSONArray(n.map { it.id })) }

    fun config(o: JSONObject) {
        side = o.optString("side", side)
        scale = when (o.optString("size")) { "m" -> 1f; "l" -> 1.4f; else -> 0.75f }
        bubble = o.optBoolean("bubble", bubble)
        showRx = o.optBoolean("rx", showRx)
        showChat = o.optBoolean("chat", showChat)
        showNames = o.optBoolean("names", showNames)
        calm = o.optBoolean("calm", calm)
        o.optJSONArray("quick")?.let { l -> quick = List(l.length()) { rx(l.getJSONObject(it)) } }
        overlay?.config()
    }

    fun event(name: String, d: Any?) {
        val o = d as? JSONObject
        when (name) {
            "state" -> {
                if (o == null) return
                val was = live
                live = o.optBoolean("live"); paused = o.optBoolean("paused"); mic = o.optBoolean("mic"); viewers = o.optInt("viewers")
                if (live && !was) since = System.currentTimeMillis()
                overlay?.state()
                changed?.invoke()
            }
            "people" -> { names.clear(); (d as? JSONArray)?.let { l -> for (i in 0 until l.length()) l.getJSONObject(i).let { names[it.optString("id")] = it.optString("n") } } }
            "chat" -> {
                if (o == null) return
                val re = o.optJSONObject("re")
                val m = Msg(o.optString("id"), o.optString("name"), o.optString("text").take(500), o.optString("from") == "host", o.optBoolean("sys"), if (re == null) "" else if (re.optString("f") == "host") "You" else re.optString("n"), re?.optString("t") ?: "")
                if (m.text.isBlank()) return
                chat.add(m); if (chat.size > 60) chat.removeAt(0)
                overlay?.message(m)
            }
            "mrx" -> if (o != null) {
                val m = chat.lastOrNull { it.id == o.optString("id") }
                if (m != null) { m.rx = o.optJSONArray("rx")?.let { l -> List(l.length()) { rx(l.getJSONObject(it)) } } ?: emptyList(); overlay?.changed(m) }
                if (o.optBoolean("mine") && showChat) { val t = o.optString("text"); overlay?.note(o.optString("n") + " reacted " + o.optString("e") + " to “" + (if (t.length > 44) t.take(42) + "…" else t) + "”", 4000) }
            }
            "mseen" -> o?.optJSONArray("ids")?.let { l -> for (i in 0 until l.length()) chat.lastOrNull { it.id == l.optString(i) }?.let { if (!it.seen) { it.seen = true; overlay?.changed(it) } } }
            "clear" -> chat.clear()
            "react" -> if (o != null && !o.optBoolean("self")) o.optJSONObject("def")?.let { overlay?.react(rx(it), o.optString("name")) }
            "join" -> if (o != null) { val n = o.optString("name"); if (o.optBoolean("big", true)) overlay?.big(n, "$n joined", if (o.optInt("n") > 1) "${o.optInt("n")} watching" else o.optString("device")) else overlay?.note("👋 $n joined") }
            "knock" -> if (o != null) overlay?.big(o.optString("name"), o.optString("name") + " wants to join", "Open Beam to let them in", 9000)
            "closing" -> { val s = o?.optInt("s") ?: 0; overlay?.note(if (s > 0) "Beam closes in " + (if (s > 50) "a minute" else "$s seconds") + ". Open it to stay longer." else "Beam stays open", if (s > 0) 9000 else 2500) }
            "poll" -> if (o != null) poll(o)
            "leave" -> overlay?.note(o?.optString("name") + " left")
            "ask" -> overlay?.note("✋ " + o?.optString("name") + " asked to pause", 9000)
            "levels" -> if (o != null) {
                var top = 0.0; var who = ""
                o.keys().forEach { k -> if (k != "host" && o.optDouble(k, 0.0) > top) { top = o.optDouble(k); who = k } }
                overlay?.level(top.toFloat() / 9f, names[who])
            }
            "ink" -> if (o != null) overlay?.ink(o)
        }
    }

    private var pollId = ""
    /** The question when it starts, the answer when it's over */
    private fun poll(p: JSONObject) {
        val id = p.optString("id"); val open = p.optBoolean("open")
        if (open && id != pollId) { pollId = id; overlay?.note("📊 " + p.optString("q").take(90), 6000) }
        if (open || id != pollId) return
        pollId = ""
        val names = p.optJSONArray("o") ?: return; val c = p.optJSONArray("c") ?: return
        val top = (0 until c.length()).maxOfOrNull { c.optInt(it) } ?: 0
        val win = (0 until names.length()).filter { c.optInt(it) == top }.joinToString(" and ") { names.optString(it).take(40) }
        overlay?.note(if (top == 0) "📊 Nobody voted" else "📊 $win · $top of ${p.optInt("n")}", 6000)
    }

    private val late = android.os.Handler(android.os.Looper.getMainLooper())
    /** One-app sharing: viewers see a still picture while that app is in the background */
    fun visible(on: Boolean) {
        if (hidden == !on) return
        hidden = !on
        late.removeCallbacksAndMessages(null)
        if (hidden) late.postDelayed({ if (hidden && live) overlay?.note("You left the app you share. Viewers see a still picture.", 6000) }, 1300) // not for a quick look
        overlay?.state()
    }

    fun ended() { live = false; paused = false; hidden = false; viewers = 0 }
}
