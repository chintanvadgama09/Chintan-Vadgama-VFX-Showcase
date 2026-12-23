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

    // ── the scan for ingredients only ──
    private fun best(code: String) = words(File("src/test/labels/$code.tsv")).mapNotNull { (n, w) -> LabelParser.list(w)?.let { n to it } }.maxByOrNull { it.second.score }

    /** Three of the saved photos have the list in view, next to the table, addresses and cooking steps. */
    @Test fun ingredientsFromRealPhotos() { listOf("8901058017687", "8901764042904", "8906010500337").forEach { c -> println("LIST $c ${best(c)?.let { (n, l) -> "$n hits=${l.hits} items=${l.items} ${l.whole()}" }}") }
        val maggi = best("8901058017687")!!.second; assertTrue(maggi.text, maggi.items >= 8); assertTrue(maggi.text, Rater.tags(maggi.text).let { 'P' in it && 'M' in it }); assertTrue("gluten" in Rater.allergens(maggi.text)); assertTrue("no cooking steps", !Regex("boil|minutes|FSSAI", RegexOption.IGNORE_CASE).containsMatchIn(maggi.text))
        val cola = best("8901764042904")!!.second; assertTrue(cola.text, cola.text.startsWith("CARBONATED WATER")); val sev = best("8906010500337")!!.second; assertTrue(sev.text, sev.items >= 4 && Regex("oil", RegexOption.IGNORE_CASE).containsMatchIn(sev.text)); assertTrue("no table rows: ${sev.text}", !Regex("SATURATED|TOTAL|386|618").containsMatchIn(sev.text)) }

    /** A nutrition table with no list next to it must not pass for one. */
    @Test fun tablesAreNotIngredients() { val wrong = File("src/test/labels").listFiles()!!.filter { it.name != "expected.tsv" }.map { it.name.removeSuffix(".tsv") }.filter { it !in setOf("8901058017687", "8901764042904", "8906010500337") }.mapNotNull { c -> best(c)?.let { "$c ${it.second.hits}/${it.second.items} ${it.second.text.take(160)}" } }
        println("NOTLIST ${wrong.size}\n" + wrong.joinToString("\n")); assertTrue("one shows the end of a real list, the others none: $wrong", wrong.all { it.startsWith("8901719134845") }) }

    @Test fun ingredientsWithoutTheirHeading() {
        fun row(y: Float, id: Int, t: String, x0: Float = 0f): List<Word> { var x = x0; return t.split(' ').map { w -> Word(w, x, y, x + w.length * 11f, y, 22f, id).also { x += w.length * 11f + 9f } } }
        val l = LabelParser.list(row(0f, 1, "Refined Wheat Flour (Maida), Sugar, Edible Vege-") + row(30f, 2, "table Oil (Palm), Invert Sugar Syrup, Milk Solids,") + row(60f, 3, "Raising Agents (INS 5O3(ii), INS 500(ii)), Iodised Salt,") + row(90f, 4, "Emulsifiers (INS 322, INS 47l) and Colour (INS 150d).") + row(200f, 5, "Mfd. by Some Foods Ltd, Plot 4, Pune 411001") + row(0f, 6, "Energy 480 kcal", 900f))!!
        println("LIST made up: ${l.text}"); assertTrue(l.text, "Edible Vegetable Oil" in l.text && "INS 503(ii)" in l.text && "INS 471" in l.text && "Pune" !in l.text && "Energy" !in l.text); assertTrue(Rater.additives(l.text).map { it.code }.containsAll(listOf("503", "500", "322", "471", "150"))); assertEquals(8, l.items)
        assertEquals("the heading is not an ingredient", "Water, Sugar, Citric Acid (INS 330)", LabelParser.tidyList("lNGREDIENTS: Water, Sugar, Citric Acid (INS 33O)")); assertEquals("Iodised Salt, Emulsifiers [INS 322(i), INS 471], Starch (INS 1420), (INS 223)", LabelParser.tidyList("lodised Salt., Emulsifiers [lNS 3220), INS 471], Starch (INS 1420), (NS 223)")); assertEquals("mono- and diglycerides, 30 g", LabelParser.tidyList("mono- and diglycerides, 30 g"))
        assertTrue(LabelParser.list(row(0f, 1, "Best before nine months from packaging, see the crimp") + row(30f, 2, "Store in a cool, dry place, away from sunlight, always")) == null)
        // The pack's own allergy note is kept when it adds something.
        val n = cvapps.startrack.scan.Listed("Sugar, Wheat Flour", 3, 2, listOf("Contains Wheat", "May contain Peanut"), FloatArray(4), 20f); assertEquals("Sugar, Wheat Flour\n\nAllergy note: May contain Peanut.", n.whole())
    }
}
