package cvapps.startrack.data

import org.json.JSONArray
import org.json.JSONObject

/** Reads and writes backups. JSON holds everything; CSV is for a food list made in Excel or Google Sheets. */
object Port {
    class Bundle(val foods: List<Food>, val log: List<Entry> = emptyList(), val weights: List<Pair<Int, Float>> = emptyList(), val water: List<Pair<Int, Int>> = emptyList(), val moves: List<Move> = emptyList(), val profile: Profile? = null, val combos: List<Combo> = emptyList(), val stars: Set<String> = emptySet(),
                 val habits: List<Habit> = emptyList(), val goals: List<Triple<Int, String, Float>> = emptyList(), val routine: Routine? = null, val waiting: List<Routine> = emptyList(), /** The Cycle section, see cycle/Rows.kt. */ val her: JSONObject? = null)

    /** One food of your database as text, and back. */
    fun food(s: String): Food? = runCatching { foods(JSONArray().put(JSONObject(s))).firstOrNull() }.getOrNull()
    fun food(f: Food): JSONObject = JSONObject().put("id", f.id).put("name", f.name).put("brand", f.brand).put("category", f.cat).put("unit", f.u).put("serving", f.serving).put("serving_size", f.grams.toDouble()).put("flags", f.flags).put("barcode", f.barcode ?: "").put("ingredients", f.ingredients ?: "").put("made", f.made).put("per100", nutri(f.n))
    private fun nutri(n: Nutri) = JSONObject().also { o -> Nu.all.forEach { k -> n.orNull(k)?.let { o.put(k.key, Nutri.trim(it).toDouble()) } } }
    private fun nutri(o: JSONObject?): Nutri { if (o == null) return Nutri.EMPTY; val m = HashMap<Nu, Float>(); o.keys().forEach { k -> val v = o.optDouble(k); Nu.byKey[k]?.let { if (v.isFinite() && v >= 0) m[it] = v.toFloat() } }; return Nutri.EMPTY.with(m) }

    fun write(onlyFoods: Boolean, mine: List<Food>, log: Map<Int, List<Entry>>, weights: List<Pair<Int, Float>>, water: Map<Int, Int>, moves: Map<Int, List<Move>>, p: Profile, combos: List<Combo> = emptyList(), stars: Set<String> = emptySet(),
              habits: List<Habit> = emptyList(), goals: Map<Int, Map<String, Float>> = emptyMap(), routine: Routine? = null, waiting: Collection<Routine> = emptyList(), her: JSONObject? = null): String {
        val o = JSONObject().put("app", "Star Track").put("version", 1).put("foods", JSONArray(mine.map { food(it) }))
        if (!onlyFoods) {
            o.put("log", JSONArray(log.toSortedMap().values.flatten().map { e -> JSONObject().put("day", e.day.date().toString()).put("meal", e.meal.name).put("food", e.food).put("name", e.name).put("amount", e.amount.toDouble()).put("unit", if (e.ml) "ml" else "g").put("at", e.at).put("gid", e.gid).put("n", nutri(e.n)).also { j -> e.score?.let { j.put("score", it.toDouble()) } } }))
            o.put("weight", JSONObject().also { j -> weights.forEach { j.put(it.first.date().toString(), it.second.toDouble()) } }); o.put("water", JSONObject().also { j -> water.forEach { (d, v) -> j.put(d.date().toString(), v) } })
            o.put("activity", JSONArray(moves.values.flatten().map { JSONObject().put("day", it.day.date().toString()).put("name", it.name).put("minutes", it.mins).put("kcal", it.kcal).also { j -> if (it.x.isNotEmpty()) j.put("workout", JSONObject(it.x)) } })); if (routine != null) o.put("workouts", JSONObject(Routine.write(routine, waiting)))
            o.put("profile", profile(p)); if (combos.isNotEmpty()) o.put("meals", JSONArray(Wire.combos(combos))); if (stars.isNotEmpty()) o.put("starred", JSONArray(stars.toList()))
            if (habits.isNotEmpty()) o.put("plan", JSONArray(Habit.write(habits))); if (goals.isNotEmpty()) o.put("done", JSONObject().also { j -> goals.toSortedMap().forEach { (d, m) -> j.put(d.date().toString(), JSONObject(m.mapValues { it.value.toDouble() })) } }); if (her != null) o.put("cycle", her)
        }
        return o.toString(1)
    }

    fun profile(p: Profile): JSONObject = JSONObject().put("name", p.name).put("male", p.male).put("born", p.born).put("cm", p.cm.toDouble()).put("goal", p.goal.name).put("active", p.active.name).put("target", p.target.toDouble()).put("kcal", p.kcal).put("avoid", JSONArray(p.avoid.toList())).put("diet", p.diet.name).put("eat_burned", p.eatBurned).put("cares", Care.write(p.cares)).put("focus", Focus.write(p.focus)).put("period_days", p.periodDays).put("told", p.told.write()).put("vrats", Vrat.write(p.vrats))
    fun profile(p: JSONObject): Profile? = runCatching { Profile(p.optString("name"), p.optBoolean("male", true), p.optInt("born", 1998), p.optDouble("cm", 170.0).toFloat(), Goal.valueOf(p.optString("goal", "Keep")), Active.valueOf(p.optString("active", "Light")), p.optDouble("target", 0.0).toFloat(), p.optInt("kcal"), strings(p.optJSONArray("avoid")), Diet.valueOf(p.optString("diet", "All")), eatBurned = p.optBoolean("eat_burned"), cares = Care.read(p.optString("cares")), focus = Focus.read(p.optString("focus")), periodDays = p.optBoolean("period_days"), told = Told.read(p.optString("told")), vrats = Vrat.read(p.optString("vrats"))) }.getOrNull()
    fun strings(a: JSONArray?): Set<String> = if (a == null) emptySet() else (0 until a.length()).map { a.getString(it) }.toSet()

    fun csv(mine: List<Food>): String { val q = { s: String -> "\"" + s.replace("\"", "\"\"") + "\"" }
        return (listOf("name,brand,category,unit,serving,serving_size,barcode," + Nu.all.joinToString(",") { it.key }) + mine.map { f -> listOf(q(f.name), q(f.brand), q(f.cat), f.u, q(f.serving), Nutri.trim(f.grams), f.barcode ?: "").joinToString(",") + "," + Nu.all.joinToString(",") { n -> f.n.orNull(n)?.let { Nutri.trim(it) } ?: "" } }).joinToString("\n") }

    private fun day(s: String) = java.time.LocalDate.parse(s).toEpochDay().toInt()
    private inline fun <T> each(a: JSONArray?, f: (JSONObject) -> T): List<T> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i -> runCatching { f(a.getJSONObject(i)) }.getOrNull() }

    fun read(text0: String): Bundle {
        val text = text0.trimStart('\uFEFF', ' ', '\n', '\r', '\t')
        if (text.startsWith("[")) return Bundle(foods(JSONArray(text)))
        if (!text.startsWith("{")) return Bundle(csvFoods(text))
        val o = JSONObject(text); require(o.has("foods") || o.has("log")) { "not ours" }
        val w = o.optJSONObject("weight"); val h = o.optJSONObject("water"); val plans = Routine.all(o.optJSONObject("workouts")?.toString())
        return Bundle(foods(o.optJSONArray("foods")),
            each(o.optJSONArray("log")) { Entry(0, day(it.getString("day")), Meal.valueOf(it.getString("meal")), it.optString("food"), it.getString("name"), it.getDouble("amount").toFloat(), it.optString("unit") == "ml", nutri(it.optJSONObject("n")), it.optLong("at"), if (it.has("score")) it.getDouble("score").toFloat() else null, it.optString("gid")) },
            w?.keys()?.asSequence()?.mapNotNull { k -> runCatching { day(k) to w.getDouble(k).toFloat() }.getOrNull() }?.filter { it.second in 20f..400f }?.toList() ?: emptyList(),
            h?.keys()?.asSequence()?.mapNotNull { k -> runCatching { day(k) to h.getInt(k) }.getOrNull() }?.toList() ?: emptyList(),
            each(o.optJSONArray("activity")) { Move(0, day(it.getString("day")), it.getString("name"), it.getInt("minutes"), it.getInt("kcal"), x = it.optJSONObject("workout")?.toString() ?: "") },
            o.optJSONObject("profile")?.let { profile(it) }, Wire.combos(o.optJSONArray("meals")?.toString()), strings(o.optJSONArray("starred")), Habit.read(o.optJSONArray("plan")?.toString()),
            o.optJSONObject("done")?.let { j -> j.keys().asSequence().flatMap { k -> runCatching { val d = day(k); val m = j.getJSONObject(k); m.keys().asSequence().map { Triple(d, it, m.getDouble(it).toFloat()) }.filter { it.third > 0 && it.third.isFinite() }.toList() }.getOrDefault(emptyList()) }.toList() } ?: emptyList(), plans.firstOrNull(), plans.drop(1), o.optJSONObject("cycle"))
    }

    private var n = 0
    private fun id() = "m" + java.lang.Long.toString(System.currentTimeMillis(), 36) + "i" + n++
    private fun foods(a: JSONArray?) = each(a) { f -> val name = f.getString("name").trim(); require(name.isNotEmpty())
        Food(f.optString("id").takeIf { it.startsWith("m") } ?: id(), name, "", f.optString("category").ifEmpty { "Packaged" }, f.optString("unit") == "ml", f.optString("serving").ifEmpty { "serving" }, f.optDouble("serving_size", 100.0).toFloat().takeIf { it > 0 && it.isFinite() } ?: 100f, f.optString("flags"), nutri(f.optJSONObject("per100")), f.optString("brand"), f.optString("barcode").ifEmpty { null }, f.optString("ingredients").ifEmpty { null }, f.optLong("made", System.currentTimeMillis())) }

    fun split(l: String): List<String> { val out = ArrayList<String>(); val b = StringBuilder(); var q = false; var i = 0
        while (i < l.length) { val c = l[i]; if (c == '"') { if (q && l.getOrNull(i + 1) == '"') { b.append('"'); i++ } else q = !q } else if (c == ',' && !q) { out += b.toString(); b.clear() } else b.append(c); i++ }
        out += b.toString(); return out.map { it.trim() } }
    /** Column names are matched loosely, so "Protein (g)" or "Saturated fat" from someone's own sheet work too. */
    fun csvFoods(t: String): List<Food> {
        val rows = t.lines().filter { it.isNotBlank() }; val head = split(rows.first()).map { it.lowercase() }; fun find(vararg k: String): Int = head.indexOfFirst { h -> k.any { h == it } }.let { i -> if (i >= 0) i else head.indexOfFirst { h -> k.any { h.startsWith(it) } } }
        val name = find("name", "food", "product", "item"); require(name >= 0) { "no name column" }
        val cols = Nu.all.associateWith { n -> val l = n.label.lowercase(); head.indexOfFirst { it == n.key }.let { i -> if (i >= 0) i else when (n) { Nu.KCAL -> find("energy", "calorie", "kcal"); Nu.CARB -> find("carb"); Nu.SUGAR -> find("total sugar", "sugar"); Nu.FAT -> find("total fat", "fat"); Nu.SAT -> find("saturated", "sat"); Nu.FIBRE -> find("fibre", "fiber", "dietary fi"); else -> find(l) } } }
        require(cols.values.any { it >= 0 }) { "no nutrients" }
        val brand = find("brand"); val cat = find("category"); val unit = find("unit"); val serv = head.indexOf("serving"); val size = find("serving_size", "serving size"); val code = find("barcode")
        return rows.drop(1).mapNotNull { r -> val c = split(r); val nm = c.getOrNull(name)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null; val g = { i: Int -> c.getOrNull(i)?.takeIf { it.isNotEmpty() } }
            Food(id(), nm, "", g(cat) ?: "Packaged", g(unit) == "ml", g(serv) ?: "serving", g(size)?.toFloatOrNull()?.takeIf { it > 0 } ?: 100f, "", Nutri.EMPTY.with(cols.mapNotNull { (n, i) -> g(i)?.toFloatOrNull()?.takeIf { it >= 0 }?.let { n to it } }.toMap()), g(brand) ?: "", g(code), null, System.currentTimeMillis()) }
    }
}
