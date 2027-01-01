package cvapps.expense.data

import kotlin.math.abs

/**
 * QR codes for invitation links: bytes, medium error correction, up to 106 characters. True is a dark square, [row][column].
 * Written out here because this is all the app needs, and a library would be far larger.
 */
object Qr {
    /** Where the small square sits, how many blocks, and how many data and repair bytes each block has. Versions 1 to 6. */
    private class V(val align: Int, val blocks: Int, val data: Int, val ec: Int)
    private val VS = listOf(V(0, 1, 16, 10), V(18, 1, 28, 16), V(22, 1, 44, 26), V(26, 2, 32, 18), V(30, 2, 43, 24), V(34, 4, 27, 16))

    private val EXP = IntArray(512); private val LOG = IntArray(256)
    init { var x = 1; for (i in 0 until 255) { EXP[i] = x; LOG[x] = i; x = x shl 1; if (x > 255) x = x xor 0x11D }; for (i in 255 until 512) EXP[i] = EXP[i - 255] }
    private fun mul(a: Int, b: Int) = if (a == 0 || b == 0) 0 else EXP[LOG[a] + LOG[b]]

    /** The [n] repair bytes that go with [data] (Reed-Solomon). */
    fun repair(data: IntArray, n: Int): IntArray {
        var g = intArrayOf(1)
        for (i in 0 until n) { val next = IntArray(g.size + 1); for (k in g.indices) { next[k] = next[k] xor g[k]; next[k + 1] = next[k + 1] xor mul(g[k], EXP[i]) }; g = next }
        val r = data.copyOf(data.size + n)
        for (i in data.indices) { val f = r[i]; if (f != 0) for (k in g.indices) r[i + k] = r[i + k] xor mul(g[k], f) }
        return r.copyOfRange(data.size, r.size)
    }

    /** Null if the text is too long. */
    fun of(text: String): Array<BooleanArray>? {
        val b = text.toByteArray(); val at = VS.indexOfFirst { it.blocks * it.data - 2 >= b.size }; if (at < 0) return null
        val v = VS[at]; val n = 21 + 4 * at
        // "bytes follow", how many, the bytes, an end mark, then filler
        val all = IntArray(v.blocks * v.data); val bits = ArrayList<Int>()
        fun push(x: Int, len: Int) { for (i in len - 1 downTo 0) bits += x shr i and 1 }
        push(4, 4); push(b.size, 8); for (x in b) push(x.toInt() and 255, 8); push(0, 4)
        for (i in bits.indices) all[i / 8] = all[i / 8] or (bits[i] shl (7 - i % 8))
        for ((k, i) in (bits.size / 8 until all.size).withIndex()) all[i] = if (k % 2 == 0) 0xEC else 0x11
        val parts = (0 until v.blocks).map { all.copyOfRange(it * v.data, (it + 1) * v.data) }; val fixes = parts.map { repair(it, v.ec) }
        val words = (0 until v.data).flatMap { i -> parts.map { it[i] } } + (0 until v.ec).flatMap { i -> fixes.map { it[i] } }

        val dark = Array(n) { BooleanArray(n) }; val fixed = Array(n) { BooleanArray(n) }
        fun set(r: Int, c: Int, on: Boolean) { if (r in 0 until n && c in 0 until n) { dark[r][c] = on; fixed[r][c] = true } }
        for (i in 0 until n) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
        for ((r0, c0) in listOf(3 to 3, 3 to n - 4, n - 4 to 3)) for (r in -4..4) for (c in -4..4) { val d = maxOf(abs(r), abs(c)); set(r0 + r, c0 + c, d != 2 && d != 4) }
        if (v.align > 0) for (r in -2..2) for (c in -2..2) set(v.align + r, v.align + c, maxOf(abs(r), abs(c)) != 1)
        fun format(mask: Int) { // medium correction is 00, so only the mask is in it
            var rem = mask; repeat(10) { rem = (rem shl 1) xor ((rem shr 9) * 0x537) }
            val f = ((mask shl 10) or rem) xor 0x5412; fun bit(i: Int) = (f shr i and 1) == 1
            for (i in 0..5) set(i, 8, bit(i)); set(7, 8, bit(6)); set(8, 8, bit(7)); set(8, 7, bit(8)); for (i in 9..14) set(8, 14 - i, bit(i))
            for (i in 0..7) set(8, n - 1 - i, bit(i)); for (i in 8..14) set(n - 15 + i, 8, bit(i)); set(n - 8, 8, true)
        }
        format(0)
        // two columns at a time from the right, up and down in turn
        var i = 0; var c = n - 1; var up = true
        while (c > 0) {
            if (c == 6) c--
            for (k in 0 until n) { val r = if (up) n - 1 - k else k; for (x in c downTo c - 1) if (!fixed[r][x]) { dark[r][x] = i < words.size * 8 && (words[i / 8] shr (7 - i % 8) and 1) == 1; i++ } }
            c -= 2; up = !up
        }
        fun flip(m: Int) { for (r in 0 until n) for (x in 0 until n) if (!fixed[r][x] && masked(m, r, x)) dark[r][x] = !dark[r][x] }
        val best = (0..7).minBy { m -> flip(m); format(m); val s = score(dark); flip(m); s }
        flip(best); format(best)
        return dark
    }

    fun masked(m: Int, r: Int, c: Int) = when (m) {
        0 -> (r + c) % 2; 1 -> r % 2; 2 -> c % 3; 3 -> (r + c) % 3; 4 -> (r / 2 + c / 3) % 2
        5 -> r * c % 2 + r * c % 3; 6 -> (r * c % 2 + r * c % 3) % 2; else -> ((r + c) % 2 + r * c % 3) % 2
    } == 0

    /** How hard a pattern is to read: long runs, blocks, things that look like a corner, and too much of one colour. */
    private fun score(d: Array<BooleanArray>): Int {
        val n = d.size; var s = 0; val eye = booleanArrayOf(true, false, true, true, true, false, true)
        for (turn in 0..1) for (r in 0 until n) {
            fun at(c: Int) = if (turn == 0) d[r][c] else d[c][r]
            var run = 0
            for (c in 0 until n) {
                run = if (c > 0 && at(c) == at(c - 1)) run + 1 else 1
                if (run == 5) s += 3 else if (run > 5) s++
                if (c + 7 <= n && eye.indices.all { at(c + it) == eye[it] }) { val clear = { a: Int -> (a until a + 4).all { it !in 0 until n || !at(it) } }; if (clear(c - 4) || clear(c + 7)) s += 40 }
            }
        }
        for (r in 1 until n) for (c in 1 until n) if (d[r][c] == d[r - 1][c] && d[r][c] == d[r][c - 1] && d[r][c] == d[r - 1][c - 1]) s += 3
        return s + abs(d.sumOf { it.count { x -> x } } * 20 - n * n * 10) / (n * n) * 10
    }
}
