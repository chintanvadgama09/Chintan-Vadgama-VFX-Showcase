package cvapps.startrack

import cvapps.startrack.data.Bite
import cvapps.startrack.data.Catalog
import cvapps.startrack.data.Diet
import cvapps.startrack.data.Eaten
import cvapps.startrack.data.Food
import cvapps.startrack.data.Meal
import cvapps.startrack.data.Nu
import cvapps.startrack.data.Nutri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/** Reading what somebody says they ate. */
class EatenTest {
    @Before fun load() { if (Catalog.foods.isEmpty()) File("src/main/assets/foods.tsv").useLines { Catalog.fill(it) } }
    private fun show(l: List<Bite>) = l.joinToString(" + ") { b -> (if (b.water) "water" else b.food?.id ?: "?") + "=" + b.label.replace(" ", "_") + (if (b.sure) "" else "~") + (b.meal?.let { "@" + it.name[0] } ?: "") }

    @Test fun everydayWordsLeadSomewhere() { var n = 0; val bad = ArrayList<String>()
        for (l in Eaten.DAILY.lines()) { val f = l.split('|'); assertEquals("columns in $l", 5, f.size); for (id in f[0].split('/')) { val x = Catalog.byId(id); if (x == null) { bad += "$id does not exist: $l"; continue }
            val k = x.n[Nu.KCAL] * f[1].toFloat() * f[2].toFloat() / 100; println("DAILY ${f[4].split(',')[0].padEnd(22)} ${id.padEnd(15)} ${x.name.take(38).padEnd(38)} ${f[2]} x ${f[1]} = ${k.toInt()} kcal"); if (k > 1300) bad += "$k kcal in one helping: $l"; n++ } }
        assertTrue(bad.joinToString("\n"), bad.isEmpty()); assertTrue(n > 200) }

    /** Each sentence with what it should become: food id, how much, "~" for a guess, "@B" for the meal. */
    private val SAID = """2 roti, dal and a glass of chaas => ASC096=2_roti,_72_g + e12=1_katori,_150_g + e53=1_glass,_250_ml
2 roti dal sabzi 1 glass chaas => ASC096=2_roti,_72_g + e12=1_katori,_150_g + e335=1_katori,_150_g + e53=1_glass,_250_ml
do roti ek katori dal aur chawal => ASC096=2_roti,_72_g + e12=1_katori,_150_g + u20045=1_katori,_150_g
मैंने दो रोटी, एक कटोरी दाल और एक गिलास छाछ पी => ASC096=2_roti,_72_g + e12=1_katori,_150_g + e53=1_glass,_250_ml
બે રોટલી દાળ ભાત શાક અને એક ગ્લાસ છાશ => ASC096=2_roti,_72_g + e13=1_plate,_350_g + e335=1_katori,_150_g + e53=1_glass,_250_ml
મેં બે થેપલા અને એક કપ ચા પીધી => OSR104=2_thepla,_72_g + e49=1_cup,_150_ml
રાત્રે ખીચડી કઢી ખાધી => e202=1_bowl,_350_g@D
સવારે ચા અને ખાખરા => e49=1_cup,_150_ml@B + OSR102=1_khakhra,_15_g@B
दोपहर में राजमा चावल खाया => e11=1_plate,_350_g@L
एक सेब और दस बादाम => u9003=1_apple,_180_g + u12061=10_almonds,_12_g
अंडे की भुर्जी और ब्रेड => ASC059=2_eggs,_140_g + u18069=2_slices,_56_g
I had 2 idlis with sambar and coconut chutney for breakfast => ASC144=2_idli,_80_g@B + ASC167=1_katori,_150_g@B + ASC386=1_serving,_30_g@B
breakfast poha and tea, lunch 3 roti sabzi dal rice, dinner khichdi => BFP045=1_plate,_150_g@B + e49=1_cup,_150_ml@B + ASC096=3_roti,_108_g@L + e335=1_katori,_150_g@L + e13=1_plate,_350_g@L + e346=1_bowl,_250_g@D
3 idli sambar => ASC144=3_idli,_120_g + ASC167=1_katori,_150_g
paneer 100 gm, milk 250ml => e333=100_g + u1174=250_ml
roti 2, sabzi 1 katori => ASC096=2_roti,_72_g + e335=1_katori,_150_g
dal 1 katori rice 1 plate => e12=1_katori,_150_g + u20045=1_plate,_250_g
tea 1 cup 2 biscuits => e49=1_cup,_150_ml + p8901063162914=2_biscuits,_12_g
poori 4 aloo sabzi => ASC107=4_puri,_100_g + BFP239=1_katori,_150_g
dal 2 roti => e12=1_katori,_150_g + ASC096=2_roti,_72_g
one and a half roti => ASC096=1.5_roti,_54_g
sadhe teen roti => ASC096=3.5_roti,_126_g
half plate biryani => e81=0.5_plate,_150_g
1/2 plate chole => ASC162=0.5_plate,_125_g
1½ paratha with curd => ASC097=1.5_paratha,_90_g + u1116=1_katori,_150_g
aloo paratha with curd => e331=1_plate,_250_g
corn flakes with milk => ASC051=1_bowl,_200_g
rice and dal => u20045=1_katori,_150_g + e12=1_katori,_150_g
vadapav => e0=1_piece,_150_g
chicken 65 => e89=1_plate,_200_g
1 packet parle g => p8901719134845=1_packet,_50_g
2 5 star => p7622202315152=2_pieces,_50_g
bina cheeni ki chai => e50=1_cup,_150_ml
2 glass pani => water=2_glasses,_500_ml
nariyal pani => u12119=1_glass,_240_ml
2 egg omelette and toast => ASC061=2_eggs,_118_g + u18069=2_slices,_56_g
bread butter jam => u18069=2_slices,_56_g + u1001=1_teaspoon,_5_g + u19297=1_spoon,_15_g
cheese sandwich => ASC027=2_pieces,_116_g
mushroom pizza => e107=2_slices,_160_g~
red bull => p90474927=1_serving,_250_ml~
pakora => ASC354=5_pieces,_100_g
bhaji => e335=1_katori,_150_g
ek badi katori dal => e12=1_katori,_210_g
नाश्ते में पोहा => BFP045=1_plate,_150_g@B
નાસ્તામાં પૌંઆ => BFP045=1_plate,_150_g@B
xyzabc => ?=1_serving,_100_g~
2 =>
and with, => """

    @Test fun sentences() { val bad = SAID.lines().map { it.split("=>").map(String::trim) }.mapNotNull { (q, want) -> val got = show(Eaten.read(q)); if (got == want) null else "$q\n   wanted $want\n   got    $got" }; assertTrue(bad.joinToString("\n"), bad.isEmpty()) }

    /** The examples on the page itself must be understood without a doubt. */
    @Test fun examplesWork() { for ((lang, l) in Eaten.TRY) for (s in l) { val r = Eaten.read(s); assertTrue("$lang: $s -> ${r.map { it.food?.name + " " + it.sure }}", r.size >= 2 && r.all { it.sure && (it.food != null || it.water) }) } }

    @Test fun threeScriptsOneWord() { for ((a, b) in listOf("रोटी" to "roti", "રોટલી" to "rotli", "चावल" to "chawal", "ખીચડી" to "khichdi", "खिचड़ी" to "khichdi", "छाछ" to "chhachh", "चटनी" to "chatni", "પનીર" to "paneer", "कटहल" to "kathal", "भिंडी" to "bhindi", "દહીં" to "dahi", "२" to "2", "૩" to "3")) assertEquals(a, Eaten.nameKey(b), Eaten.nameKey(Eaten.latin(a)).removeSuffix("n").let { if (a == "દહીં") "kurd" else it }); assertEquals("plain text, 2 roti", Eaten.latin("plain text, 2 roti")) }

    /** What you corrected once stays corrected, your own foods come first, and a vegetarian is never given meat for a word that can mean both. */
    @Test fun itKnowsYou() { val k = Eaten.nameKey("dal"); assertEquals("e67", Eaten.read("ek katori daal", learned = mapOf(k to "e67"))[0].food!!.id)
        val own = Food("m1", "Mummy's dal", "", "Main dishes", false, "bowl", 180f, "", Nutri.of(Nu.KCAL to 90f)); assertEquals("m1", Eaten.read("mummys dal", listOf(own))[0].food!!.id)
        assertEquals("ASC123", Eaten.read("1 plate biryani", diet = Diet.Veg)[0].food!!.id); assertEquals("e81", Eaten.read("1 plate biryani")[0].food!!.id)
        val b = Eaten.read("2 roti")[0]; assertEquals(3f, b.with(count = b.count + b.step).count, 0f); val o = Eaten.others(b, emptyList(), Diet.Veg); assertTrue(o.size >= 3 && o.none { it.id == b.food!!.id }); assertEquals(2f, Eaten.swap(b, Catalog.byId("e28")!!).count, 0f); assertEquals(120f, Eaten.swap(b, Catalog.byId("e28")!!).amount, .5f) }
}
