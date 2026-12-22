package cvapps.startrack.data

/** Every nutrient the app knows, in the same order as the columns of assets/foods.tsv. [day] is the FSSAI / ICMR-NIN daily reference; [cap] marks the ones to stay under. */
enum class Nu(val key: String, val label: String, val unit: String, val day: Float, val cap: Boolean) {
    KCAL("kcal", "Energy", "kcal", 2000f, false),
    PROTEIN("protein", "Protein", "g", 54f, false),
    CARB("carb", "Carbohydrate", "g", 275f, false),
    SUGAR("sugar", "Total sugar", "g", 90f, true),
    ADDED("added", "Added sugar", "g", 50f, true),
    FIBRE("fibre", "Fibre", "g", 30f, false),
    FAT("fat", "Total fat", "g", 67f, false),
    SAT("sat", "Saturated fat", "g", 22f, true),
    TRANS("trans", "Trans fat", "g", 2f, true),
    MUFA("mufa", "Monounsaturated", "g", 30f, false),
    PUFA("pufa", "Polyunsaturated", "g", 20f, false),
    CHOL("chol", "Cholesterol", "mg", 300f, true),
    SODIUM("sodium", "Sodium", "mg", 2000f, true),
    POTASSIUM("potassium", "Potassium", "mg", 3500f, false),
    CALCIUM("calcium", "Calcium", "mg", 1000f, false),
    IRON("iron", "Iron", "mg", 19f, false),
    MAGNESIUM("magnesium", "Magnesium", "mg", 385f, false),
    ZINC("zinc", "Zinc", "mg", 17f, false),
    VITC("vitc", "Vitamin C", "mg", 80f, false),
    VITA("vita", "Vitamin A", "\u00b5g", 1000f, false),
    VITD("vitd", "Vitamin D", "\u00b5g", 15f, false),
    FOLATE("folate", "Folate", "\u00b5g", 300f, false);

    companion object {
        val all = entries.toTypedArray()
        val byKey = all.associateBy { it.key }
        /** What an Indian label has to show, in the order it is printed. */
        val label = listOf(KCAL, PROTEIN, CARB, SUGAR, ADDED, FAT, SAT, TRANS, CHOL, SODIUM, FIBRE)
        val micros = listOf(POTASSIUM, CALCIUM, IRON, MAGNESIUM, ZINC, VITC, VITA, VITD, FOLATE)
    }
}

/** A set of nutrient amounts. NaN means "not known", which is not the same as zero. Never changed after it is made. */
class Nutri(private val v: FloatArray = FloatArray(Nu.all.size) { Float.NaN }) {
    operator fun get(n: Nu): Float = v[n.ordinal].let { if (it.isNaN()) 0f else it }
    fun has(n: Nu) = !v[n.ordinal].isNaN()
    fun orNull(n: Nu): Float? = v[n.ordinal].takeIf { !it.isNaN() }
    fun with(n: Nu, x: Float?) = Nutri(v.copyOf().also { it[n.ordinal] = x ?: Float.NaN })
    fun with(m: Map<Nu, Float>) = Nutri(v.copyOf().also { a -> m.forEach { (n, x) -> a[n.ordinal] = x } })
    operator fun times(k: Float) = Nutri(FloatArray(v.size) { v[it] * k })
    operator fun plus(o: Nutri) = Nutri(FloatArray(v.size) { i -> val a = v[i]; val b = o.v[i]; if (a.isNaN()) b else if (b.isNaN()) a else a + b })
    override fun equals(other: Any?) = other is Nutri && other.v.contentEquals(v)
    override fun hashCode() = v.contentHashCode()

    /** "kcal=384;protein=8.2" - short, readable, and safe when nutrients are added later. */
    fun encode() = buildString { Nu.all.forEach { n -> if (has(n)) { if (isNotEmpty()) append(';'); append(n.key).append('=').append(trim(v[n.ordinal])) } } }

    companion object {
        val EMPTY = Nutri()
        fun of(vararg p: Pair<Nu, Float>) = EMPTY.with(p.toMap())
        fun decode(s: String?): Nutri {
            val a = FloatArray(Nu.all.size) { Float.NaN }
            s?.split(';')?.forEach { kv -> val i = kv.indexOf('='); if (i > 0) Nu.byKey[kv.substring(0, i)]?.let { n -> kv.substring(i + 1).toFloatOrNull()?.takeIf { it.isFinite() && it >= 0 }?.let { a[n.ordinal] = it } } }
            return Nutri(a)
        }
        fun trim(x: Float): String { val r = Math.round(x * 1000) / 1000.0; return if (r == Math.floor(r) && r < 1e9) r.toLong().toString() else r.toString() }
    }
}
