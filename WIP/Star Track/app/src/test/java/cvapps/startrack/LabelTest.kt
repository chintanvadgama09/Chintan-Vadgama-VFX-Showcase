package cvapps.startrack

import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import cvapps.startrack.scan.Fusion
import cvapps.startrack.scan.LabelParser
import cvapps.startrack.scan.Rater
import cvapps.startrack.scan.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Replays words that the text reader saw in real photos of Indian packs. expected.tsv holds what is printed on each one. */
class LabelTest {
    private fun words(f: File): List<Pair<String, List<Word>>> { val out = ArrayList<Pair<String, MutableList<Word>>>()
        f.readLines().forEach { l -> if (l.startsWith("#") && '\t' !in l) out += l.drop(1) to ArrayList() else { val p = l.split('\t'); if (p.size == 7) out.last().second += Word(p[0], p[1].toFloat(), p[2].toFloat(), p[3].toFloat(), p[4].toFloat(), p[5].toFloat(), p[6].toInt()) } }
        return out }
    private val weight = mapOf("whole" to 1.4f, "crop" to 1.8f, "punch" to 1.5f, "crop27" to 1.3f)

    @Test fun realPhotos() {
        val dir = File("src/test/labels"); val rows = File(dir, "expected.tsv").readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        var ok = 0; var all = 0; val report = StringBuilder()
        for (r in rows) { val (code, name, vals) = r.split('\t'); val f = File(dir, "$code.tsv"); if (!f.exists()) { report.append("no words for $name\n"); continue }
            val fu = Fusion(); val seen = ArrayList<Pair<String, cvapps.startrack.scan.Pass>>(); val passes = words(f); val turned = passes.any { it.first.startsWith("turned") }
            passes.forEach { (n, w) -> val p = LabelParser.parse(w); if (p != null && !(turned && n == "whole")) fu.add(p, weight[n] ?: 1.4f); if (p != null) seen += n to p }
            val got = fu.solve(); val miss = ArrayList<String>()
            Nutri.decode(vals).let { want -> Nu.all.filter { want.has(it) }.forEach { n -> all++; val g = got?.values?.get(n)?.value
                if (g != null && abs(g - want[n]) <= max(.051f, want[n] * .012f)) ok++ else miss += "${n.key} want ${Nutri.trim(want[n])} got ${g?.let { Nutri.trim(it) }}(${got?.values?.get(n)?.sure})" + seen.joinToString("", "\n        ") { (k, p) -> " $k:" + p.cands.filter { it.nu == n }.joinToString(",") { "${Nutri.trim(it.value)}@${Nutri.trim(it.cost)}" } + "|" + (p.rda[n] ?: "") } } }
            report.append("${if (miss.isEmpty()) "ok  " else "MISS"} $name  serve=${got?.serving} pack=${got?.pack} ${got?.basis}  ${miss.joinToString("; ")}\n") }
        println(report); println("READ $ok of $all values")
        assertTrue("only $ok of $all\n$report", ok >= all * .93)
    }

    /** The Maggi pack says "Contains Wheat & Nut. May contain Milk, Oats and Soy", away from the ingredient list. */
    @Test fun allergyNoteIsFound() {
        val fu = Fusion(); words(File("src/test/labels/8901058017687.tsv")).forEach { (n, w) -> LabelParser.parse(w)?.let { fu.add(it, weight[n] ?: 1.4f) } }; val l = fu.solve()!!
        println("ALLERGY ${l.allergy}"); assertTrue("${l.allergy}", Rater.allergens(l.allergy).containsAll(listOf("milk", "gluten", "soy", "nuts"))); assertTrue(Rater.allergens("Pack contains 1 serve").isEmpty())
    }

    private fun line(y: Float, id: Int, vararg w: Pair<String, Float>) = w.map { (t, x) -> Word(t, x, y, x + t.length * 11f, y, 22f, id * 100 + (x / 200).toInt()) }
    private fun solve(vararg l: List<Word>) = Fusion().also { f -> f.add(LabelParser.parse(l.toList().flatten())!!) }.solve()!!

    @Test fun misreadLettersAndUnits() {
        val r = solve(line(0f, 1, "Nutritional" to 0f, "Information" to 130f), line(40f, 2, "Per" to 420f, "100g" to 460f), line(80f, 3, "Energy" to 0f, "507" to 420f, "Kcal" to 460f), line(120f, 4, "PRCTEIN" to 0f, "10.99" to 420f),
            line(160f, 5, "Carbohydrales" to 0f, "60.6" to 420f, "9" to 470f), line(200f, 6, "Total" to 20f, "Sugars" to 80f, "90" to 420f, "g" to 445f), line(240f, 7, "TOTAL" to 0f, "FAT" to 65f, "23.4g" to 420f), line(280f, 8, "SODIUM" to 0f, "809" to 420f, "rng" to 460f))
        assertEquals(10.9f, r.values.getValue(Nu.PROTEIN).value, .01f); assertEquals(60.6f, r.values.getValue(Nu.CARB).value, .01f); assertEquals(809f, r.values.getValue(Nu.SODIUM).value, .01f); assertEquals(23.4f, r.values.getValue(Nu.FAT).value, .01f)
        assertEquals("a lost decimal point is found again", 9f, r.values.getValue(Nu.SUGAR).value, .01f); assertTrue(r.balanced)
    }

    @Test fun ratings() {
        fun s(d: Boolean, tags: String, vararg p: Pair<Nu, Float>) = Rater.rate(Nutri.of(*p), d, tags)!!.score
        val oats = s(false, "", Nu.KCAL to 379f, Nu.PROTEIN to 13f, Nu.CARB to 68f, Nu.SUGAR to 1f, Nu.ADDED to 0f, Nu.FIBRE to 10f, Nu.FAT to 6.5f, Nu.SAT to 1.1f, Nu.SODIUM to 6f)
        val noodles = s(false, "PMGU", Nu.KCAL to 384f, Nu.PROTEIN to 8.2f, Nu.CARB to 59.6f, Nu.SUGAR to 1.8f, Nu.ADDED to 1.1f, Nu.FAT to 12.5f, Nu.SAT to 8.2f, Nu.TRANS to .13f, Nu.SODIUM to 1000f)
        val cola = s(true, "", Nu.KCAL to 44f, Nu.PROTEIN to 0f, Nu.CARB to 10.6f, Nu.SUGAR to 10.6f, Nu.ADDED to 10.6f, Nu.FAT to 0f, Nu.SODIUM to 5f)
        val milk = s(true, "", Nu.KCAL to 58f, Nu.PROTEIN to 3f, Nu.CARB to 4.7f, Nu.SUGAR to 4.7f, Nu.ADDED to 0f, Nu.FAT to 3f, Nu.SAT to 2f, Nu.SODIUM to 40f)
        val dal = s(false, "", Nu.KCAL to 105f, Nu.PROTEIN to 5.6f, Nu.CARB to 13f, Nu.SUGAR to 1f, Nu.ADDED to 0f, Nu.FIBRE to 3.2f, Nu.FAT to 3.6f, Nu.SAT to 1.2f, Nu.SODIUM to 310f)
        println("oats $oats noodles $noodles cola $cola milk $milk dal $dal")
        assertTrue(oats >= 8.5f); assertTrue(noodles < 3f); assertTrue(cola < 3f); assertTrue(milk in 5.5f..8f); assertTrue(dal >= 7f)
    }

    @Test fun servingAndPack() { assertEquals(15.8f, LabelParser.serving("SERVE SIZE: 15.8 g PER SERVE")!!.first); assertEquals(200f, LabelParser.serving("SERVING = 200 ml : 1.3 SERVINGS")!!.first); assertEquals(30f, LabelParser.serving("RDA PER 30g")!!.first); assertEquals(70f, LabelParser.pack("NET WEIGHT: 70 g")!!) }
}
