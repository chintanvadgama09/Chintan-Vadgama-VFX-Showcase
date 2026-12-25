package cvapps.beam

import org.json.JSONArray
import org.json.JSONObject

/** What's going on in the room. The page, the bubble and the notification all meet here. Main thread only. */
object Hub {
    class Msg(val name: String, val text: String, val mine: Boolean, val note: Boolean)
    class Rx(val id: String, val emoji: String, val img: String, val color: String, val fx: String)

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

    fun rx(o: JSONObject) = Rx(o.optString("id"), o.optString("e"), o.optString("img"), o.optString("c"), o.optString("fx"))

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
                val m = Msg(o.optString("name"), o.optString("text").take(500), o.optString("from") == "host", o.optBoolean("sys"))
                if (m.text.isBlank()) return
                chat.add(m); if (chat.size > 60) chat.removeAt(0)
                overlay?.message(m)
            }
            "clear" -> chat.clear()
            "react" -> if (o != null && !o.optBoolean("self")) o.optJSONObject("def")?.let { overlay?.react(rx(it), o.optString("name")) }
            "join" -> overlay?.note("👋 " + o?.optString("name") + " joined")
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
