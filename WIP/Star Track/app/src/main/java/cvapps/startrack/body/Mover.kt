package cvapps.startrack.body

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** Shows a body between two poses. Hands and feet that are planted in both stay planted, everything else swings the way joints do. */
class Mover(val b: Body) {
    val rig = Rig(b); private val skin = Skin(b); private val s = FloatArray(At.SIZE)
    private fun stay(a: Key, z: Key, i: Int) = a.on[i] != Key.LOOSE && a.on[i] == z.on[i]
    private var turn = Q.ID
    /** The side the elbow or the knee of limb [i] is on when it points along [way]; [on] is how the chest or the hips are turned. */
    private fun side(i: Int, a: Key, z: Key, on: Q, way: V3, u: Float) = on * Rig.side(a.pole[i], a.line[i], z.pole[i], z.line[i], on.back * way.unit(), u)

    private fun arm(k: Int, a: Key, z: Key, u: Float) { val i = At.arm(k); val m = b.arms[k]; rig.shoulder(k, s[i], s[i + 1]); val chest = rig.rot[Bone.CHEST]
        val up = if (a.plain[k] != 0 && a.plain[k] == z.plain[k]) { val x = a.ang[k]; val y = z.ang[k]; val (d, f) = Rig.aim(m.sign, mix(x[0], y[0], u), mix(x[1], y[1], u), mix(x[2], y[2], u), V3.FRONT); val q = if (a.plain[k] == 1) chest else turn; Q.frame(m.d1, m.f1, q * d, q * f) } else chest * s.q(i + At.UP)
        rig.arm(k, up, s[i + At.BEND], s.q(i + At.HAND))
        if (stay(a, z, k)) { val bone = a.on[k]; var to = s.v(i + At.PIN); var q = s.q(i + At.PINQ); if (bone >= 0) { to = rig.pos[bone] + rig.rot[bone] * to; q = rig.rot[bone] * q } else { val p = a.s.v(i + At.PIN); val e = z.s.v(i + At.PIN); val far = (e - p).flat.len; if (far > 3 && max(p.y, e.y) < 12) to += V3.UP * ((far * .2f).coerceIn(2f, 10f) * sin(u.coerceIn(0f, 1f) * PI.toFloat())); to = turn * to; q = turn * q }
            val hold = if (a.grip[k]) m.grip else m.press; val from = rig.at(m.o + Bone.SHOULDER, m.shoulder); val wrist = to - q * (hold - m.wrist); val r = Rig.reach(from, wrist, m.upper, m.lower, side(k, a, z, chest, wrist - from, u))
            val arm = Q.frame(m.d1, m.f1, r[0], r[2]); val bend = Rig.angle(r[0], r[1]); rig.arm(k, arm, bend, rig.fore(k, arm, bend).back * q); lack[k] = if (bone < 0) wrist - rig.pos[m.o + Bone.HAND] else V3.O } else lack[k] = V3.O }
    /** What a hand that stays in place is short of it. */
    private val lack = Array(2) { V3.O }
    private fun leg(k: Int, a: Key, z: Key, u: Float) { val i = At.leg(k); val m = b.legs[k]; val up = if (a.plain[k + 2] != 0 && a.plain[k + 2] == z.plain[k + 2]) { val x = a.ang[k + 2]; val y = z.ang[k + 2]; val (d, f) = Rig.aim(m.sign, mix(x[0], y[0], u), mix(x[1], y[1], u), mix(x[2], y[2], u), -V3.FRONT); val q = if (a.plain[k + 2] == 1) rig.rot[0] else turn; Q.frame(m.d1, m.f1, q * d, q * f) } else rig.rot[0] * s.q(i + At.THIGH)
        rig.leg(k, up, s[i + At.KNEE], s.q(i + At.FOOT), s[i + At.TOE]) }
    /** Puts the ankle somewhere, the knee staying on the side it is. */
    private fun step(k: Int, pole: V3, ankle: V3, foot: Q, toe: Float) { val m = b.legs[k]; val from = rig.hip(k); val r = Rig.reach(from, ankle, m.upper, m.lower, pole); val q = Q.frame(m.d1, m.f1, r[0], r[2]); val bend = Rig.angle(r[0], r[1]); rig.leg(k, q, bend, rig.shin(k, q, bend).back * foot, toe) }

    private fun free(a: Key, z: Key, u: Float) { rig.trunk(s); for (k in 0..1) leg(k, a, z, u); arms(a, z, u) }
    /** Both arms, the one that holds on to the other one last. */
    private fun arms(a: Key, z: Key, u: Float) { val last = if (stay(a, z, 0) && a.on[0] >= Bone.R && a.on[0] < Bone.R + Bone.THIGH) 0 else 1; for (k in intArrayOf(1 - last, last)) { arm(k, a, z, u); val i = At.arm(k); rig.fingers(k, s[i + At.CURL], s[i + At.CURL + 1], s[i + At.CURL + 2]) } }
    /** Turns the whole figure on the spot, for poses that say so. */
    private fun stage() { val g = s[At.STAGE]; turn = if (g == 0f) Q.ID else Q.y(g); if (g != 0f) { s.put(At.PLACE, turn * s.v(At.PLACE)); s.put(At.TURN, turn * s.q(At.TURN)) } }

    private fun part(i: Int) = if (i == 0) skin.trunk else skin.legs[i - 1]
    /** How high over the floor the trunk and the legs are in [a] and in [z]: the ones that lie on it in both carry the body in between. */
    fun floor(a: Key, z: Key): FloatArray { val f = FloatArray(6); System.arraycopy(a.s, 0, s, 0, s.size); stage(); free(a, z, 0f); for (i in 0..2) f[i * 2] = skin.low(rig, part(i)); System.arraycopy(z.s, 0, s, 0, s.size); stage(); free(a, z, 1f); for (i in 0..2) f[i * 2 + 1] = skin.low(rig, part(i)); return f }

    /** The body [u] of the way from [a] to [z]. [row] has the blended numbers when they do not go straight from one to the other. */
    fun show(a: Key, z: Key, u: Float, floor: FloatArray, row: FloatArray? = null, slide: Boolean = false) { if (row != null) System.arraycopy(row, 0, s, 0, s.size) else blend(a.s, z.s, u, s); stage()
        if (u > 0 && u < 1) swing(a, z, u); free(a, z, u); var d = 1e9f; if (a.rests && z.rests) for (i in 0..2) if ((i == 0 || !stay(a, z, i + 1)) && floor[i * 2] < 3 && floor[i * 2 + 1] < 3) d = min(d, skin.low(rig, part(i)) - mix(floor[i * 2], floor[i * 2 + 1], u))
        if (d > 1e8f) d = min(0f, skin.low(rig, skin.trunk) - min(0f, mix(floor[0], floor[1], u))); if (abs(d) > .005f) { s[1] -= d; free(a, z, u) }
        legs(a, z, u, floor, slide)
        // a knee that would go through the floor on the way takes the hips up with it
        for (n in 0..3) { var f = 0f; for (k in 0..1) if (stay(a, z, k + 2)) f = min(f, skin.low(rig, skin.shins[k]) - min(0f, mix(floor[2 + k * 2], floor[3 + k * 2], u))); if (f > -.2f) break; s[1] -= f * 1.7f; free(a, z, u); legs(a, z, u, floor, slide) }
        // hands that stay in place pull the body along when the arms get too short
        for (n in 0..3) { val d = if (lack[0].len > lack[1].len) lack[0] else lack[1]; if (d.len < .2f) break; s.put(At.PLACE, s.v(At.PLACE) + d); free(a, z, u); legs(a, z, u, floor, slide) }
        if ((0..1).any { stay(a, z, it) && a.on[it] >= Bone.L }) arms(a, z, u)
        for (k in 0..1) if (!stay(a, z, k)) for (n in 0..2) { val i = At.arm(k); val m = b.arms[k]; val o = m.o; val (p, bone) = skin.lowest(rig, skin.arms[k]); if (p.y > -.15f) break; val was = rig.rot[o + Bone.ARM2]
            if (bone >= o + Bone.FORE2) { val hand = rig.rot[o + Bone.HAND]; val r = Rig.reach(rig.pos[o + Bone.ARM], rig.pos[o + Bone.HAND] - V3.UP * p.y, m.upper, m.lower, was * m.d1 - was * m.f1); val q = Q.frame(m.d1, m.f1, r[0], r[2]); val bend = Rig.angle(r[0], r[1]); rig.arm(k, q, bend, rig.fore(k, q, bend).back * hand) } else rig.arm(k, over(rig.pos[o + Bone.ARM], p) * was, s[i + At.BEND], s.q(i + At.HAND)); rig.fingers(k, s[i + At.CURL], s[i + At.CURL + 1], s[i + At.CURL + 2]) } }
    /** Hips over feet that stay go in an arc, not in a straight line, so that straight legs stay straight on the way. */
    private fun swing(a: Key, z: Key, u: Float) { rig.trunk(s); var d = V3.O; var n = 0; for (k in 0..1) if (stay(a, z, k + 2)) { val i = At.leg(k); if ((a.s.v(i + At.SOLE) - z.s.v(i + At.SOLE)).len > 3) return; val m = b.legs[k]; val foot = turn * (s.v(i + At.SOLE) + s.q(i + At.SOLEQ) * (m.ankle - m.ball)); val l = rig.hip(k) - foot; d += l.unit() * (mix(a.far[k], z.far[k], u) - l.len); n++ }; if (n > 0) s.put(At.PLACE, s.v(At.PLACE) + d * (1f / n)) }
    private fun legs(a: Key, z: Key, u: Float, floor: FloatArray, slide: Boolean) { for (k in 0..1) { val i = At.leg(k); val m = b.legs[k]
            if (stay(a, z, k + 2)) { val p = a.s.v(i + At.SOLE); val e = z.s.v(i + At.SOLE); val far = (e - p).flat.len; var ball = s.v(i + At.SOLE); if (far > 3 && !slide && !z.slide) ball += V3.UP * ((far * .17f).coerceIn(1.5f, 11f) * sin(u.coerceIn(0f, 1f) * PI.toFloat())); val q = turn * s.q(i + At.SOLEQ); val ankle = turn * ball + q * (m.ankle - m.ball); val pole = side(k + 2, a, z, rig.rot[0], ankle - rig.hip(k), u); step(k, pole, ankle, q, s[i + At.SOLETOE]); val f = skin.low(rig, skin.feet[k]) - min(0f, mix(floor[2 + k * 2], floor[3 + k * 2], u)); if (f < -.1f) step(k, pole, ankle - V3.UP * f, q, s[i + At.SOLETOE]) }
            else for (n in 0..2) { val (p, bone) = skin.lowest(rig, skin.legs[k]); if (p.y > -.15f) break; if (bone >= m.o + Bone.FOOT) { val t = rig.rot[m.o + Bone.THIGH2]; step(k, t * m.d1 - t * m.f1, rig.pos[m.o + Bone.FOOT] - V3.UP * p.y, rig.rot[m.o + Bone.FOOT], s[i + At.TOE]) } else rig.leg(k, over(rig.hip(k), p) * rig.rot[m.o + Bone.THIGH2], s[i + At.KNEE], s.q(i + At.FOOT), s[i + At.TOE]) } } }
    /** The turn around [from] that brings [p] up to the floor. */
    private fun over(from: V3, p: V3): Q { val r = (p - from).flat; return Q.turn(r.unit(V3.FRONT) cross V3.UP, (-p.y / max(8f, r.len) / RAD).coerceAtMost(30f)) }

    companion object {
        /** A straight blend of two rows of numbers, the turns the short way round. */
        fun blend(a: FloatArray, z: FloatArray, u: Float, to: FloatArray) { for (i in to.indices) to[i] = a[i] + (z[i] - a[i]) * u; to[At.STAGE] = mix(a[At.STAGE], near(z[At.STAGE], a[At.STAGE]), u); for (i in At.turns) { var d = 0f; for (j in 0..3) d += a[i + j] * z[i + j]; val g = if (d < 0) -1f else 1f; for (j in 0..3) to[i + j] = a[i + j] * (1 - u) + z[i + j] * g * u; unit(to, i) } }
        /** Through four rows in a smooth curve, from the second to the third: for moves that never stop. */
        fun flow(p: FloatArray, a: FloatArray, z: FloatArray, n: FloatArray, u: Float, to: FloatArray) { val u2 = u * u; val u3 = u2 * u; val w0 = -.5f * u3 + u2 - .5f * u; val w1 = 1.5f * u3 - 2.5f * u2 + 1; val w2 = -1.5f * u3 + 2 * u2 + .5f * u; val w3 = .5f * u3 - .5f * u2; for (i in to.indices) to[i] = p[i] * w0 + a[i] * w1 + z[i] * w2 + n[i] * w3; val s = At.STAGE; val c = near(z[s], a[s]); to[s] = near(p[s], a[s]) * w0 + a[s] * w1 + c * w2 + near(n[s], c) * w3
            for (i in At.turns) { fun sign(o: FloatArray, r: FloatArray, g: Float): Float { var d = 0f; for (j in 0..3) d += o[i + j] * r[i + j]; return if (d * g < 0) -1f else 1f }; val gp = sign(p, a, 1f); val gz = sign(z, a, 1f); val gn = sign(n, z, gz); for (j in 0..3) to[i + j] = p[i + j] * gp * w0 + a[i + j] * w1 + z[i + j] * gz * w2 + n[i + j] * gn * w3; unit(to, i) } }
        /** The same way to face as [x], as few turns from [from] as it can be: a spin goes on where it was. */
        private fun near(x: Float, from: Float) = x + 360 * round((from - x) / 360)
        private fun unit(r: FloatArray, i: Int) { val l = sqrt(r[i] * r[i] + r[i + 1] * r[i + 1] + r[i + 2] * r[i + 2] + r[i + 3] * r[i + 3]).coerceAtLeast(1e-6f); for (j in 0..3) r[i + j] /= l }
    }
}
