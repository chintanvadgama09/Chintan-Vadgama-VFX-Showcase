package cvapps.startrack.data

/** Draws the smallest QR code (21 x 21) for up to 20 capital letters, digits and " $%*+-./:". That is all a friend code needs. Error correction M: it still reads with a thumb over a corner. */
object Qr {
    const val SIZE = 21; private const val SET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ $%*+-./:"

    fun make(t: String): Array<BooleanArray> { require(t.length in 1..20 && t.all { it in SET })
        // the text as bits, padded to 16 bytes
        val bits = StringBuilder("0010"); fun put(v: Int, n: Int) { for (i in n - 1 downTo 0) bits.append(if (v shr i and 1 == 1) '1' else '0') }
        put(t.length, 9); t.chunked(2).forEach { if (it.length == 2) put(SET.indexOf(it[0]) * 45 + SET.indexOf(it[1]), 11) else put(SET.indexOf(it[0]), 6) }
        repeat(minOf(4, 128 - bits.length)) { bits.append('0') }; while (bits.length % 8 != 0) bits.append('0'); var pad = 0xEC; while (bits.length < 128) { put(pad, 8); pad = pad xor (0xEC xor 0x11) }
        val data = IntArray(16) { bits.substring(it * 8, it * 8 + 8).toInt(2) }

        // ten Reed-Solomon bytes, from which a reader repairs damage
        val exp = IntArray(512); val log = IntArray(256); var x = 1; for (i in 0 until 255) { exp[i] = x; log[x] = i; x = x shl 1; if (x > 255) x = x xor 0x11D }; for (i in 255 until 512) exp[i] = exp[i - 255]
        fun mul(a: Int, b: Int) = if (a == 0 || b == 0) 0 else exp[log[a] + log[b]]
        var gen = intArrayOf(1); for (i in 0 until 10) { val g = IntArray(gen.size + 1); gen.forEachIndexed { k, v -> g[k] = g[k] xor v; g[k + 1] = g[k + 1] xor mul(v, exp[i]) }; gen = g }
        val rem = data + IntArray(10); for (i in 0 until 16) { val f = rem[i]; if (f != 0) gen.forEachIndexed { k, v -> rem[i + k] = rem[i + k] xor mul(v, f) } }
        val all = data + rem.copyOfRange(16, 26)

        val m = Array(SIZE) { BooleanArray(SIZE) }; val taken = Array(SIZE) { BooleanArray(SIZE) }; fun set(r: Int, c: Int, on: Boolean) { m[r][c] = on; taken[r][c] = true }
        for ((r0, c0) in listOf(0 to 0, 0 to 14, 14 to 0)) for (r in -1..7) for (c in -1..7) { val a = r0 + r; val b = c0 + c; if (a in 0 until SIZE && b in 0 until SIZE) set(a, b, r in 0..6 && c in 0..6 && (r == 0 || r == 6 || c == 0 || c == 6 || r in 2..4 && c in 2..4)) }
        for (i in 8..12) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }; set(13, 8, true)
        val fmt = "101010000010010" // level M, mask 0
        for (i in 0..14) { val on = fmt[i] == '1'
            if (i < 6) set(8, i, on) else if (i == 6) set(8, 7, on) else if (i == 7) set(8, 8, on) else if (i == 8) set(7, 8, on) else set(14 - i, 8, on)
            if (i < 7) set(SIZE - 1 - i, 8, on) else set(8, SIZE - 15 + i, on) }
        // the bytes snake up and down in columns of two, with a checkerboard laid over them
        var n = 0; var c = SIZE - 1; var up = true
        while (c > 0) { if (c == 6) c--; for (s in 0 until SIZE) { val r = if (up) SIZE - 1 - s else s; for (k in 0..1) if (!taken[r][c - k]) { val bit = n < 208 && all[n / 8] shr (7 - n % 8) and 1 == 1; n++; m[r][c - k] = bit != ((r + c - k) % 2 == 0) } }; up = !up; c -= 2 }
        return m }
}