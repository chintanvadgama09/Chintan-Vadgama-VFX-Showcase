package cvapps.startrack

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import cvapps.startrack.data.Db
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.data.Tint
import cvapps.startrack.data.today
import kotlin.math.abs
import kotlin.math.max

/** The home screen widget: calories left, protein and water, with buttons to scan, add food and drink a glass. It reads the database itself, so it works while the app is closed. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, m: AppWidgetManager, ids: IntArray) { val wait = goAsync(); Thread { runCatching { draw(ctx.applicationContext) }; wait.finish() }.start() }
    override fun onAppWidgetOptionsChanged(ctx: Context, m: AppWidgetManager, id: Int, o: android.os.Bundle) = onUpdate(ctx, m, intArrayOf(id))
    override fun onReceive(ctx: Context, i: Intent) { if (i.action == DRINK) { val wait = goAsync(); Hub.start(ctx); Hub.whenReady { Hub.tick(); Hub.drink(today(), 250); Hub.io.execute { wait.finish() } } } else super.onReceive(ctx, i) }

    companion object {
        private const val DRINK = "cvapps.startrack.DRINK"
        private val ui = Handler(Looper.getMainLooper()); private var next: Runnable? = null
        /** Redraws a moment after the last change, and only when there is a widget on the home screen. */
        fun refresh(ctx: Context) { val m = AppWidgetManager.getInstance(ctx) ?: return; if (m.getAppWidgetIds(ComponentName(ctx, Widget::class.java)).isEmpty()) return
            next?.let { ui.removeCallbacks(it) }; next = Runnable { Hub.io.execute { runCatching { draw(ctx) } } }.also { ui.postDelayed(it, 400) } }

        private fun draw(ctx: Context) { val m = AppWidgetManager.getInstance(ctx); val me = ComponentName(ctx, Widget::class.java); val sp = ctx.getSharedPreferences("startrack", Context.MODE_PRIVATE); val d = today()
            val db = Db.open(ctx); val n = db.log(d).fold(Nutri.EMPTY) { a, e -> a + e.n }; val burned = if (sp.getBoolean("w.counted", false)) 0 else db.moves(d).sumOf { it.kcal }; val ml = db.waterOn(d) ?: 0
            val goal = sp.getFloat("w.kcal", 2000f) + burned; val left = goal - n[Nu.KCAL]; val dark = when (sp.getInt("theme", 0)) { 1 -> false; 2 -> true; else -> ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES }
            val id = sp.getInt("accent", 0); val look = Tint.look(if (id == Tint.WALL) (if (android.os.Build.VERSION.SDK_INT >= 31) Tint.OWN + Tint.hueOf(ctx.getColor(android.R.color.system_accent1_500)) else 0) else id, dark)
            val ink = if (dark) 0xFFF3F5EE.toInt() else 0xFF151810.toInt(); val soft = if (dark) 0xFFA3A89B.toInt() else 0xFF62685A.toInt()
            fun open(what: String?, code: Int) = PendingIntent.getActivity(ctx, code, Intent(ctx, MainActivity::class.java).apply { if (what != null) putExtra("open", what) }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            fun view(layout: Int) = RemoteViews(ctx.packageName, layout).apply {
                setInt(R.id.root, "setBackgroundResource", if (dark) R.drawable.widget_dark else R.drawable.widget_light); setImageViewBitmap(R.id.ring, ring(if (goal > 0) n[Nu.KCAL] / goal else 0f, look.fill, if (dark) 0xFF2B2E28.toInt() else 0xFFE0E4D7.toInt()))
                setTextViewText(R.id.left, "%,d".format(Math.round(abs(left)))); setTextColor(R.id.left, ink); setTextViewText(R.id.word, if (left >= 0) "kcal left" else "kcal over"); setTextColor(R.id.word, soft)
                setTextViewText(R.id.protein, "Protein ${Math.round(n[Nu.PROTEIN])} / ${Math.round(sp.getFloat("w.protein", 60f))} g"); setTextColor(R.id.protein, ink); setTextViewText(R.id.water, "Water %.2f / %.2f L".format(ml / 1000f, sp.getInt("w.water", 2500) / 1000f).replace(Regex("\\.?0+(?= )"), "")); setTextColor(R.id.water, ink)
                listOf(R.id.scan to open("scan", 31), R.id.add to open("add", 32), R.id.drink to PendingIntent.getBroadcast(ctx, 33, Intent(ctx, Widget::class.java).setAction(DRINK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).forEach { (b, p) -> setOnClickPendingIntent(b, p) }
                setInt(R.id.scan, "setColorFilter", look.ink); setImageViewBitmap(R.id.scanBack, dot(look.fill)); listOf(R.id.add, R.id.drink).forEach { setInt(it, "setColorFilter", ink) }; listOf(R.id.addBack, R.id.drinkBack).forEach { setImageViewBitmap(it, dot(if (dark) 0xFF242722.toInt() else 0xFFEBEEE4.toInt())) }
                setOnClickPendingIntent(R.id.root, open(null, 30)) }
            // Home screens with tall cells leave room for a bigger one. In portrait a widget is MIN_WIDTH by MAX_HEIGHT.
            for (w in m.getAppWidgetIds(me)) { val o = m.getAppWidgetOptions(w); val tall = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) >= 206 && o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 240; m.updateAppWidget(w, view(if (tall) R.layout.widget_tall else R.layout.widget)) } }

        private fun dot(c: Int): Bitmap { val b = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888); Canvas(b).drawCircle(60f, 60f, 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c }); return b }
        private fun ring(v: Float, c: Int, back: Int): Bitmap { val s = 300; val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val k = Canvas(b); val w = 26f; val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = w; strokeCap = Paint.Cap.ROUND }
            p.color = back; k.drawArc(w, w, s - w, s - w, 135f, 270f, false, p); if (v > .005f) { p.color = c; k.drawArc(w, w, s - w, s - w, 135f, 270f * v.coerceAtMost(1f), false, p) }; if (v > 1f) { p.color = 0xFFFF6A45.toInt(); k.drawArc(w, w, s - w, s - w, 135f, 270f * max(.01f, (v - 1).coerceAtMost(1f)), false, p) }
            return b }
    }
}
