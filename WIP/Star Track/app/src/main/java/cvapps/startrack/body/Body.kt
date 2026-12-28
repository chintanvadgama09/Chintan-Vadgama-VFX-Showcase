package cvapps.startrack.body

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The bones that move, in the order of the file tools/body.py writes. The left side starts at [L], the right side at [R], and the rest is counted from there. */
object Bone {
    const val PELVIS = 0; const val SPINE = 1; const val CHEST = 5; const val NECK = 6; const val HEAD = 9; const val L = 10; const val R = 38; const val COUNT = 66
    const val CLAV = 0; const val SHOULDER = 1; const val ARM = 2; const val ARM2 = 3; const val FORE = 4; const val FORE2 = 5; const val HAND = 6; const val FINGER = 7; const val THIGH = 22; const val THIGH2 = 23; const val SHIN = 24; const val SHIN2 = 25; const val FOOT = 26; const val TOE = 27
    fun side(s: Int) = if (s == 0) L else R
}

/** The muscles that can light up. [code] is how the list of moves writes them. */
enum class Muscle(val code: String, val label: String) {
    Chest("ch", "Chest"), FrontDelt("fd", "Front shoulders"), SideDelt("sd", "Side shoulders"), RearDelt("rd", "Rear shoulders"), Biceps("bi", "Biceps"), Triceps("tr", "Triceps"), Forearm("fa", "Forearms"), Traps("ut", "Neck and shoulder line"), MidBack("mb", "Between the shoulder blades"), Lats("la", "Lats"), LowBack("lb", "Lower back"),
    Abs("ab", "Abs"), Obliques("ob", "Sides of the waist"), HipFlexor("hf", "Front of the hips"), Glutes("gl", "Glutes"), SideGlute("sg", "Side of the hips"), Quads("qu", "Front of thighs"), Hams("ha", "Back of thighs"), Inner("ad", "Inner thighs"), Calves("ca", "Calves"), Shins("sh", "Shins"), Neck("ne", "Neck"), Feet("fe", "Feet and ankles"), Hands("hn", "Hands and wrists");
    companion object { private val by = entries.associateBy { it.code }; fun of(code: String) = by[code] }
}

/** One of the two people: the mesh, where the joints are when nothing is bent, and measures taken from them. No Android in here. */
class Body(bytes: ByteArray, val woman: Boolean) {
    val points: Int; val skin: Int; val bare: Int; val shoes: Int
    /** Where each joint is in the mesh as it is stored, arms half raised. */
    val rest: Array<V3>
    /** The ends of the fingers, five left and five right, and the top of the head. */
    val tips: Array<V3>
    /** Points all over the skin, to find out what touches the floor. */
    val feel: IntArray
    val low: V3; val unit: Float
    /** [STRIDE] bytes for each point: place, shade, normal, bones, weights, muscles, weights, clothes. Straight to the graphics chip. */
    val verts: ByteBuffer
    val index: ByteBuffer
    init {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN); require(b.int == 0x31425453) { "not a body" }; points = b.int; skin = b.int; bare = b.int; shoes = b.int; val bones = b.int; val n = b.int; val tip = b.int; require(bones == Bone.COUNT)
        fun v() = V3(b.float, b.float, b.float)
            low = v(); unit = b.float; rest = Array(bones) { v() }; tips = Array(tip) { v() }; feel = IntArray(n) { b.short.toInt() and 0xFFFF }
        fun part(size: Int): ByteBuffer { val a = ByteArray(size); b.get(a); return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).put(a).also { it.rewind() } }
        verts = part(points * STRIDE); index = part((skin + bare + shoes) * 2)
    }
    fun point(i: Int): V3 { val o = i * STRIDE; fun c(k: Int) = (verts.getShort(o + k).toInt() and 0xFFFF) * unit
        return V3(low.x + c(0), low.y + c(2), low.z + c(4)) }
    fun normal(i: Int): V3 { val o = i * STRIDE + 8; return V3(verts.get(o) / 127f, verts.get(o + 1) / 127f, verts.get(o + 2) / 127f) }
    private fun byte(o: Int) = verts.get(o).toInt() and 0xFF
    fun shade(i: Int) = byte(i * STRIDE + 6) / 255f
    fun bone(i: Int, k: Int) = byte(i * STRIDE + 12 + k)
        fun weight(i: Int, k: Int) = byte(i * STRIDE + 16 + k) / 255f
    fun muscle(i: Int, k: Int) = byte(i * STRIDE + 20 + k)
        fun strength(i: Int, k: Int) = byte(i * STRIDE + 24 + k) / 255f
    fun paint(i: Int, k: Int) = (byte(i * STRIDE + 28 + k) / 255f - .5f) * 5
    fun corner(i: Int) = index.getShort(i * 2).toInt() and 0xFFFF

    /** One arm as the mesh has it: the lengths, and which way everything points, so that it can be turned to anywhere. */
    inner class ArmAt(s: Int) { val o = Bone.side(s); val sign = if (s == 0) 1f else -1f; val shoulder = rest[o + Bone.ARM]; val elbow = rest[o + Bone.FORE]; val wrist = rest[o + Bone.HAND]
        val upper = (elbow - shoulder).len; val lower = (wrist - elbow).len; val d1 = (elbow - shoulder).unit(); val d2 = (wrist - elbow).unit(); val f1 = d2.off(d1); val f2 = (f1 - d2 * (f1 dot d2)).unit()
        private val knuckles = (1..4).map { rest[o + Bone.FINGER + it * 3] }; val middle = knuckles.reduce { a, b -> a + b } * .25f
        /** Along the fingers, towards the thumb, and out of the palm. */
        val along = (middle - wrist).unit(); val thumb = (knuckles[0] - knuckles[3]).off(along); val palm = (along cross thumb) * sign
        /** Where a bar lies in the closed hand, and where the flat hand touches the floor. */
        val grip = wrist + along * ((middle - wrist).len * .82f) + palm * (2.9f * unitScale); val press = wrist + along * ((middle - wrist).len * .55f) + palm * (2.1f * unitScale) }
    /** One leg, the same way. */
    inner class LegAt(s: Int) { val o = Bone.side(s); val sign = if (s == 0) 1f else -1f; val hip = rest[o + Bone.THIGH]; val knee = rest[o + Bone.SHIN]; val ankle = rest[o + Bone.FOOT]; val toe = rest[o + Bone.TOE]
        val upper = (knee - hip).len; val lower = (ankle - knee).len; val ahead = (toe - ankle).flat.unit(); val d1 = (knee - hip).unit(); val d2 = (ankle - knee).unit(); val f1 = (-ahead).off(d1); val f2 = (-ahead).off(d2)
        /** The ball of the foot on the floor, and the heel. */
        val ball = V3(toe.x, 0f, toe.z); val heel = V3(ankle.x, 0f, ankle.z) - ahead * (4.2f * unitScale) }
    /** How big this body is next to the man, for whom all the poses are written: overall, legs and arms. */
    val unitScale: Float get() = if (woman) .92f else 1f
    val arms = Array(2) { ArmAt(it) }; val legs = Array(2) { LegAt(it) }
    val legScale = (legs[0].upper + legs[0].lower) / 85.94f; val armScale = (arms[0].upper + arms[0].lower) / 52.67f
    /** The front of the chest between the nipples, the middle of the belly, and the back of the head: places hands go to. */
    val sternum: V3; val navel: V3
    init { fun front(y: Float) = (0 until points).map { point(it) }.filter { kotlin.math.abs(it.x) < 3 && kotlin.math.abs(it.y - y) < 2.5f && it.z > 0 }.maxOf { it.z }
        val y = rest[Bone.CHEST].y + .5f; sternum = V3(0f, y, front(y)); val w = rest[3].y - 1; navel = V3(0f, w, front(w)) }
    /** The weight of the parts of the body, as a share of the whole, and where each has its middle. */
    val masses: List<Triple<Int, V3, Float>> = buildList {
        add(Triple(Bone.HEAD, rest[Bone.HEAD] + V3(0f, 5f, 1f), .08f)); add(Triple(Bone.PELVIS, (legs[0].hip + legs[1].hip) * .5f + V3(0f, 3f, 0f), .14f)); add(Triple(3, rest[3] + V3(0f, 1f, 3f), .14f)); add(Triple(Bone.CHEST, rest[Bone.CHEST] + V3(0f, 5f, 4f), .216f))
        for (s in 0..1) { val a = arms[s]; val l = legs[s]; add(Triple(a.o + Bone.ARM2, a.shoulder.mix(a.elbow, .45f), .028f)); add(Triple(a.o + Bone.FORE2, a.elbow.mix(a.wrist, .45f), .016f)); add(Triple(a.o + Bone.HAND, a.middle, .006f)); add(Triple(l.o + Bone.THIGH2, l.hip.mix(l.knee, .43f), .1f)); add(Triple(l.o + Bone.SHIN2, l.knee.mix(l.ankle, .43f), .0465f)); add(Triple(l.o + Bone.FOOT, l.ankle.mix(l.toe, .4f), .0145f)) } }
    companion object { const val STRIDE = 32 }
}
