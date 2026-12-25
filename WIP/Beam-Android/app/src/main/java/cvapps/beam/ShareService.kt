package cvapps.beam

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject

/** Keeps Beam going while you're in another app: sharing this phone, or listening with the screen off. */
class ShareService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var projection: MediaProjection? = null
    private var current: String? = null
    private var switching = false
    private var watching = false
    private var title = ""
    private var wake: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        inst = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Sharing and watching", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        Hub.changed = ::renote
    }

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) {
            SHARE -> { foreground(true); share(i) }
            WATCH -> { watching = true; title = i.getStringExtra("title") ?: ""; foreground(current != null) }
            PAUSE -> Hub.act("pause")
            MIC -> Hub.act("mic")
            STOP -> if (current != null) Hub.act("stop") else { Hub.act("leave"); unwatch() }
            BUBBLE -> Hub.overlay?.bring()
            else -> if (current == null && !watching) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun foreground(share: Boolean) {
        var t = 0
        if (Build.VERSION.SDK_INT >= 29) {
            t = if (share) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION else ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            // Lets your voice through while you're in another app
            if (Build.VERSION.SDK_INT >= 30 && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        try { ServiceCompat.startForeground(this, 1, note(share), t) }
        catch (e: Exception) { android.util.Log.w("beam", "foreground", e); if (Build.VERSION.SDK_INT >= 30) try { ServiceCompat.startForeground(this, 1, note(share), t and ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE.inv()) } catch (_: Exception) {} }
        if (wake == null) {
            wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "beam:room").apply { setReferenceCounted(false); acquire(12 * 3600_000L) }
            @Suppress("DEPRECATION") val mode = if (Build.VERSION.SDK_INT >= 29) WifiManager.WIFI_MODE_FULL_LOW_LATENCY else WifiManager.WIFI_MODE_FULL_HIGH_PERF
            wifi = applicationContext.getSystemService(WifiManager::class.java)?.createWifiLock(mode, "beam:room")?.apply { setReferenceCounted(false); acquire() }
        }
    }

    private fun share(i: Intent) {
        val done = pending ?: return
        pending = null
        val opts = JSONObject(i.getStringExtra("opts") ?: "{}")
        @Suppress("DEPRECATION") val data: Intent = i.getParcelableExtra("data") ?: return done(null, "no permission")
        switching = current != null
        val p = try { getSystemService(MediaProjectionManager::class.java).getMediaProjection(i.getIntExtra("code", 0), data) } catch (e: Exception) { null }
        if (p == null) { switching = false; if (current == null) stopSelf(); return done(null, "Android didn't allow it") }
        var cap: Rtc.Capture? = null
        var early: Pair<Int, Int>? = null
        p.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                val c = cap ?: return
                if (current == c.id && !switching) {
                    // Stopped by Android: its own stop button, or the shared app was closed
                    android.widget.Toast.makeText(applicationContext, "Beam stopped sharing", android.widget.Toast.LENGTH_LONG).show()
                    Rtc.emit("track", JSONObject().put("id", c.id).put("ev", "ended")); end(c.id)
                }
            }
            override fun onCapturedContentResize(w: Int, h: Int) { val c = cap; if (c == null) early = w to h else c.screen.captured(w, h) }
            override fun onCapturedContentVisibilityChanged(v: Boolean) = Hub.visible(v)
        }, main)
        Rtc.capture(this, p, opts, { c, r ->
            cap = c
            early?.let { c.screen.captured(it.first, it.second) }
            val old = projection
            projection = p
            current = c.id
            switching = false
            Hub.kind = opts.optString("kind", "app")
            Hub.visible(true)
            if (Hub.overlay == null && Settings.canDrawOverlays(this)) Hub.overlay = Overlay(this)
            old?.stop()
            renote()
            done(r, "")
        }, { e -> switching = false; p.stop(); if (current == null) stopSelf(); done(null, e) })
    }

    /** That picture is finished with. If it was the current one, sharing is over. */
    private fun end(id: String) {
        Rtc.drop(id)
        if (current != id) return
        current = null
        projection?.stop(); projection = null
        Hub.overlay?.close(); Hub.overlay = null
        Hub.ended()
        if (watching) foreground(false) else quit()
    }

    private fun unwatch() { watching = false; if (current == null) quit() }

    private fun quit() {
        wake?.release(); wake = null
        wifi?.release(); wifi = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun intent(a: String) = PendingIntent.getService(this, a.hashCode(), Intent(this, ShareService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun note(share: Boolean): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_note).setOngoing(true).setContentIntent(open).setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).setCategory(NotificationCompat.CATEGORY_CALL).setSilent(true)
        if (share) {
            b.setContentTitle(if (Hub.paused) "Paused" else "Sharing this phone")
            b.setContentText(when (Hub.viewers) { 0 -> "Nobody is watching yet"; 1 -> "1 person watching"; else -> "${Hub.viewers} people watching" })
            b.addAction(0, if (Hub.paused) "Resume" else "Pause", intent(PAUSE)).addAction(0, if (Hub.mic) "Mic off" else "Mic on", intent(MIC)).addAction(0, "Stop", intent(STOP))
        } else b.setContentTitle(if (title.isBlank()) "Watching" else "Watching $title").setContentText("Tap to go back").addAction(0, "Leave", intent(STOP))
        return b.build()
    }

    private fun renote() { if (current != null || watching) getSystemService(NotificationManager::class.java).notify(1, note(current != null)) }

    // Swiped away from the recents list: that means stop
    override fun onTaskRemoved(i: Intent?) { current?.let { end(it) }; watching = false; quit() }

    override fun onDestroy() {
        current?.let { end(it) }
        Hub.changed = null
        inst = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "room"
        private const val SHARE = "share"; private const val WATCH = "watch"; private const val PAUSE = "pause"; private const val MIC = "mic"; private const val STOP = "stop"; private const val BUBBLE = "bubble"
        private var inst: ShareService? = null
        private var pending: ((JSONObject?, String) -> Unit)? = null
        val sharing get() = inst?.current != null

        fun share(ctx: Context, code: Int, data: Intent, opts: JSONObject, done: (JSONObject?, String) -> Unit) {
            pending = done
            ContextCompat.startForegroundService(ctx, Intent(ctx, ShareService::class.java).setAction(SHARE).putExtra("code", code).putExtra("data", data).putExtra("opts", opts.toString()))
        }
        /** "*" is whatever is being shared right now */
        fun stop(id: String) { val s = inst; val c = if (id == "*") s?.current ?: return else id; if (s != null) s.end(c) else Rtc.drop(c) }
        fun watch(ctx: Context, on: Boolean, title: String) {
            if (on) try { ContextCompat.startForegroundService(ctx, Intent(ctx, ShareService::class.java).setAction(WATCH).putExtra("title", title)) } catch (e: Exception) { android.util.Log.w("beam", "watch", e) }
            else inst?.unwatch()
        }
        /** The microphone was allowed after sharing began */
        fun micAllowed() { inst?.let { if (it.current != null || it.watching) it.foreground(it.current != null) } }
        /** "Display over other apps" was allowed after sharing began */
        fun overlayAllowed() { val s = inst ?: return; if (s.current != null && Hub.overlay == null && Settings.canDrawOverlays(s)) Hub.overlay = Overlay(s) }
    }
}
