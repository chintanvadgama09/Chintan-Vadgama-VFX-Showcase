package cvapps.expense

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.widget.RemoteViews
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import cvapps.expense.data.Lang
import cvapps.expense.data.Snap
import cvapps.expense.data.money
import cvapps.expense.data.monthOf
import cvapps.expense.data.t
import cvapps.expense.data.today
import kotlin.math.abs

/** Home-screen widget: what is left this month and a button to add an entry. */
class Widget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = m.updateAppWidget(ids, views(c))

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("widget", Context.MODE_PRIVATE)

        fun sync(c: Context, sn: Snap, accent: Int, hidden: Boolean, total: Boolean) {
            val line = listOf(sn.a.m, sn.a.monthOut, sn.a.budget, sn.cur, accent, hidden, Lang.code, total, sn.a.carry).joinToString("|")
            if (prefs(c).getString("line", null) == line) return
            prefs(c).edit { putString("line", line) }
            push(c)
        }
        fun clear(c: Context) { prefs(c).edit { clear() }; push(c) }
        private fun push(c: Context) {
            val m = AppWidgetManager.getInstance(c); val ids = m.getAppWidgetIds(ComponentName(c, Widget::class.java))
            if (ids.isNotEmpty()) m.updateAppWidget(ids, views(c))
        }

        private fun views(c: Context): RemoteViews {
            val f = prefs(c).getString("line", null)?.split("|")
            val v = RemoteViews(c.packageName, R.layout.widget)
            val accent = f?.getOrNull(4)?.toIntOrNull() ?: 0xFFFF6A2B.toInt()
            if (f != null) Lang.set(f[6])
            val fresh = f != null && f[0].toInt() == monthOf(today()) // a new month starts again at zero, even before the app is opened
            val out = if (fresh) f!![1].toDouble() else 0.0; val budget = f?.get(2)?.toDouble() ?: 0.0; val cur = f?.get(3) ?: "INR"
            val hidden = f?.get(5) == "true"; val left = budget - out
            val total = f?.getOrNull(7) == "true" && budget > 0
            // the month that just ended hands on what it had left
            val carry = (f?.getOrNull(8)?.toDoubleOrNull() ?: 0.0) + if (f != null && !fresh && f[1].toDouble() > 0) budget - f[1].toDouble() else 0.0
            v.setTextViewText(R.id.w_title, t(if (total) "bal.total" else if (budget <= 0) "d.k_spent" else if (left < 0) "app.bud_over" else "h.left_m"))
            v.setTextViewText(R.id.w_value, if (hidden) "• • • •" else money(if (total) carry + left else if (budget > 0) abs(left) else out, cur, dec = 0))
            v.setViewVisibility(R.id.w_bar, if (budget > 0) android.view.View.VISIBLE else android.view.View.GONE)
            v.setImageViewBitmap(R.id.w_bar, bar(if (budget > 0 && !hidden) (out / budget).toFloat() else 0f, if (left < 0) 0xFFFF5D5D.toInt() else accent))
            v.setInt(R.id.w_add_bg, "setColorFilter", accent)
            v.setInt(R.id.w_add, "setColorFilter", if (androidx.compose.ui.graphics.Color(accent).luminance() > .2f) 0xFF120D0A.toInt() else -1)
            fun go(action: String, code: Int) = PendingIntent.getActivity(c, code, Intent(c, MainActivity::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            v.setOnClickPendingIntent(R.id.w_root, go(Intent.ACTION_MAIN, 20))
            v.setOnClickPendingIntent(R.id.w_plus, go("cvapps.expense.ADD_EXPENSE", 21))
            v.setContentDescription(R.id.w_plus, t("pal.add_exp"))
            return v
        }
        private fun bar(q: Float, color: Int): Bitmap = Bitmap.createBitmap(600, 18, Bitmap.Config.ARGB_8888).also { b ->
            val p = Paint(Paint.ANTI_ALIAS_FLAG); val g = Canvas(b)
            p.color = 0xFF2B2B2F.toInt(); g.drawRoundRect(0f, 0f, 600f, 18f, 9f, 9f, p)
            val w = 600 * q.coerceIn(0f, 1f); if (w > 1) { p.color = color; g.drawRoundRect(0f, 0f, w.coerceAtLeast(18f), 18f, 9f, 9f, p) }
        }
    }
}
