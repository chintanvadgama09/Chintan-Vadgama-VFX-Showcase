package cvapps.startrack.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject

/**
 * Steps from the phone's own step sensor. Nothing leaves the phone except the day's total, and only to your own account.
 * The sensor keeps one running count since the phone started; each reading is compared with the one before.
 */
object Steps {
    fun has(ctx: Context) = ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_STEP_COUNTER)
    fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 29 || ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED
    private val ui = Handler(Looper.getMainLooper()); private var live: SensorEventListener? = null; private var last: Pair<Long, Long>? = null

    /** While the app is open the sensor reports about once a minute, batched by the phone so it costs next to no battery. */
    fun watch(ctx: Context, on: Boolean) { val sm = ctx.getSystemService(SensorManager::class.java) ?: return
        live?.let { sm.unregisterListener(it); live = null; flush(ctx) }
        if (!on || !Hub.autoSteps || !allowed(ctx)) return; val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        live = object : SensorEventListener { override fun onSensorChanged(e: SensorEvent) { last = e.values[0].toLong() to System.currentTimeMillis(); ui.removeCallbacks(later); ui.postDelayed(later, 20_000) }; override fun onAccuracyChanged(s: Sensor?, a: Int) {} }
        sm.registerListener(live, s, SensorManager.SENSOR_DELAY_NORMAL, 60_000_000) }
    private val later = Runnable { flush(Hub.app) }
    private fun flush(ctx: Context) { last?.let { (n, at) -> last = null; book(ctx, n, at) } }

    /** One reading, for the background check. [done] runs when it is booked, or after a few seconds without one. */
    fun sample(ctx: Context, done: () -> Unit = {}) { val sm = ctx.getSystemService(SensorManager::class.java); val s = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (s == null || !Hub.autoSteps || !allowed(ctx)) { done(); return }
        var finished = false; fun end() { if (!finished) { finished = true; done() } }
        val l = object : SensorEventListener { override fun onSensorChanged(e: SensorEvent) { sm.unregisterListener(this); book(ctx, e.values[0].toLong(), System.currentTimeMillis()); end() }; override fun onAccuracyChanged(s: Sensor?, a: Int) {} }
        sm.registerListener(l, s, SensorManager.SENSOR_DELAY_NORMAL); ui.postDelayed({ sm.unregisterListener(l); end() }, 8000) }

    /** Turning it on only notes where the count is now. Steps from before that are not known for sure, so none are made up. */
    fun reset(ctx: Context) { ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE).edit().remove("steps.n").remove("steps.at").apply() }

    @Synchronized private fun book(ctx: Context, n: Long, at: Long) { val sp = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE)
        val n0 = sp.getLong("steps.n", -1); val at0 = sp.getLong("steps.at", 0)
        val days = runCatching { JSONObject(sp.getString("steps.days", "{}")!!) }.getOrDefault(JSONObject())
        if (n0 >= 0 && at > at0) {
            // The phone restarted in between when it has been on for less time than since the last reading.
            val restarted = n < n0 || SystemClock.elapsedRealtime() < at - at0
            val parts = Pace.split(Pace.Reading(if (restarted) 0 else n0, if (restarted) maxOf(at0, at - SystemClock.elapsedRealtime()) else at0), Pace.Reading(n, at))
            parts.forEach { (d, k) -> if (k in 1..120_000) days.put(d.toString(), days.optInt(d.toString()) + k) }
        }
        val keep = today() - 7; days.keys().asSequence().toList().forEach { if ((it.toIntOrNull() ?: 0) < keep) days.remove(it) }
        sp.edit().putLong("steps.n", n).putLong("steps.at", at).putString("steps.days", days.toString()).apply()
        val totals = days.keys().asSequence().associate { it.toInt() to days.getInt(it) }
        ui.post { Hub.whenReady { totals.forEach { (d, k) -> Hub.counted(d, k) } } } }
}
