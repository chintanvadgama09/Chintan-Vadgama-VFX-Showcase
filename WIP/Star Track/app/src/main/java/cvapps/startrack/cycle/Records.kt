package cvapps.startrack.cycle

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/** What can be kept in the health records. [unit] is empty for things without a number, [two] for blood pressure with its two. */
enum class Kind(val label: String, val icon: String, val unit: String = "", val low: Float = 0f, val high: Float = 0f, val step: Float = 1f, val usual: Float = 0f, val two: Boolean = false) {
    Hb("Haemoglobin", "drop2", "g/dL", 3f, 20f, .1f, 12f), Pressure("Blood pressure", "heart", "mmHg", 60f, 250f, 1f, 120f, two = true), Sugar("Blood sugar, fasting", "bolt", "mg/dL", 30f, 500f, 1f, 90f), Ferritin("Iron stores (ferritin)", "drop2", "ng/mL", 1f, 1000f, 1f, 30f),
    Tsh("Thyroid (TSH)", "scale", "mIU/L", .01f, 100f, .1f, 2.5f), VitD("Vitamin D", "sun", "ng/mL", 1f, 200f, 1f, 30f), B12("Vitamin B12", "bolt", "pg/mL", 50f, 2000f, 10f, 300f),
    Scan("Scan or X-ray", "scan"), Screen("Pap or HPV test", "shield"), Vaccine("Vaccine", "shield"), Diagnosis("Diagnosis", "note"), Medicine("Medicine", "pill"), Surgery("Operation", "note"), Other("Something else", "note");
    val number get() = unit.isNotEmpty()
}

/** One line of the health records. [v] is the number, [w] the second one of a blood pressure. */
@Immutable data class Record(val id: String, val day: Int, val kind: Kind, val v: Float = 0f, val w: Float = 0f, val title: String = "", val note: String = "") {
    /** "11.4 g/dL", "118/76 mmHg", or nothing. */
    val said: String get() = if (!kind.number || v <= 0) "" else (if (kind.two) "${n(v)}/${n(w)}" else n(v)) + " " + kind.unit
    /** What a number means, only where the limits are the same everywhere. For the others the range on the report counts. */
    fun word(pregnant: Boolean): Pair<String, Boolean>? = when (kind) {
        // WHO: anaemia under 12, in a pregnancy under 11.
        Kind.Hb -> { val ok = if (pregnant) 11f else 12f; if (v >= ok) "In the usual range" to true else if (v >= 8) "Low. Ask your doctor about iron" to false else "Very low. See your doctor soon" to false }
        Kind.Pressure -> if (v >= 160 || w >= 110) "Very high. Get help today" to false else if (v >= 140 || w >= 90) "High. Show it to your doctor" to false else if (v >= 130 || w >= 85) "At the upper end" to true else if (v < 90 || w < 60) "Low" to true else "In the usual range" to true
        Kind.Sugar -> if (pregnant) { if (v >= 92) "High for a pregnancy. Show it to your doctor" to false else "In the usual range" to true } else if (v >= 126) "High. Show it to your doctor" to false else if (v >= 100) "A little high" to false else if (v < 70) "Low" to false else "In the usual range" to true
        else -> null }
    companion object {
        private fun n(x: Float) = (if (x >= 100 || x == x.toInt().toFloat()) "%.0f" else if (x < 1) "%.2f" else "%.1f").format(java.util.Locale.ENGLISH, x)
        fun write(l: List<Record>): String = JSONArray(l.map { r -> JSONObject().put("id", r.id).put("day", r.day).put("kind", r.kind.name).also { o -> if (r.v > 0) o.put("v", r.v.toDouble()); if (r.w > 0) o.put("w", r.w.toDouble()); if (r.title.isNotEmpty()) o.put("title", r.title); if (r.note.isNotEmpty()) o.put("note", r.note) } }).toString()
        fun read(s: String?): List<Record> = runCatching { val a = JSONArray(s ?: "[]"); (0 until a.length()).mapNotNull { i -> runCatching { a.getJSONObject(i).let { o -> Record(o.getString("id"), o.getInt("day"), Kind.valueOf(o.getString("kind")), o.optDouble("v", 0.0).toFloat(), o.optDouble("w", 0.0).toFloat(), o.optString("title").take(120), o.optString("note").take(2000)) } }.getOrNull() }.sortedByDescending { it.day } }.getOrDefault(emptyList())
    }
}
