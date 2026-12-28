package cvapps.startrack.ui

import android.graphics.Bitmap
import android.opengl.GLES30.*
import cvapps.startrack.body.Body
import cvapps.startrack.body.Bone
import cvapps.startrack.body.Camera
import cvapps.startrack.body.Moment
import cvapps.startrack.body.Move
import cvapps.startrack.body.Paint
import cvapps.startrack.body.Q
import cvapps.startrack.body.Shapes
import cvapps.startrack.body.Take
import cvapps.startrack.body.Thing
import cvapps.startrack.body.V3
import cvapps.startrack.body.things
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min

/** What the picture has to go with: the light or the dark theme, and the accent of the app, which the figure wears too. */
class Dress(val dark: Boolean, val accent: Int) {
    override fun equals(other: Any?) = other is Dress && other.dark == dark && other.accent == accent
    override fun hashCode() = accent * 2 + if (dark) 1 else 0
}

/** One picture: where it goes, how the light falls, and what of it shows. */
internal class Frame(val w: Int, val h: Int, val dress: Dress, /** 0 while nothing shows yet. */ val fade: Float = 1f, /** How full the lungs are. */ val air: Float = 0f, /** Shares of the height kept free over and under the figure. */ val head: Float = 0f, val foot: Float = 0f, /** Upside down, the way pictures are read back. */ val flip: Boolean = false,
    /** Whether there is a floor, and the muscles that show when they are not the ones of the move. */ val floor: Boolean = true, val glow: FloatArray? = null)

/** Puts the figure and everything around it on the graphics chip. It belongs to the thread of the [Studio]; everything is given up when that loses its context. */
internal class Painter {
    private class Program(v: String, f: String) {
        val id = glCreateProgram(); private val places = HashMap<String, Int>()
        init { val a = shader(GL_VERTEX_SHADER, v); val b = shader(GL_FRAGMENT_SHADER, f); glAttachShader(id, a); glAttachShader(id, b); glLinkProgram(id); val ok = IntArray(1); glGetProgramiv(id, GL_LINK_STATUS, ok, 0); if (ok[0] == 0) throw IllegalStateException("link: " + glGetProgramInfoLog(id)); glDeleteShader(a); glDeleteShader(b); val k = glGetUniformBlockIndex(id, "Bones"); if (k != GL_INVALID_INDEX) glUniformBlockBinding(id, k, 0) }
        private fun shader(kind: Int, text: String): Int { val s = glCreateShader(kind); glShaderSource(s, "#version 300 es\nprecision highp float;\n$text"); glCompileShader(s); val ok = IntArray(1); glGetShaderiv(s, GL_COMPILE_STATUS, ok, 0); if (ok[0] == 0) throw IllegalStateException("shader: " + glGetShaderInfoLog(s)); return s }
        operator fun get(n: String) = places.getOrPut(n) { glGetUniformLocation(id, n) }
        fun set(n: String, x: Float) = glUniform1f(get(n), x)
        fun set(n: String, v: V3) = glUniform3f(get(n), v.x, v.y, v.z)
        fun set(n: String, a: FloatArray) = if (a.size == 16) glUniformMatrix4fv(get(n), 1, false, a, 0) else if (a.size == 4) glUniform4fv(get(n), 1, a, 0) else glUniform3fv(get(n), 1, a, 0)
        fun set(n: String, x: Float, y: Float, z: Float, w: Float) = glUniform4f(get(n), x, y, z, w)
    }

    private val person = Program(PERSON + BODY_V, LIGHT + BODY_F); private val personShade = Program(PERSON + SHADE_BODY_V, NOTHING); private val thing = Program(THING_V, LIGHT + THING_F); private val thingShade = Program(THING_V, NOTHING); private val floor = Program(FLOOR_V, LIGHT + FLOOR_F); private val wider = Program(WIDER_V, WIDER_F)
    private fun one(f: (Int, IntArray, Int) -> Unit) = IntArray(1).also { f(1, it, 0) }[0]
    private val bones = one(::glGenBuffers); private val rows = ByteBuffer.allocateDirect(Bone.COUNT * 48).order(ByteOrder.nativeOrder()); private val row = FloatArray(Bone.COUNT * 12)

    // ── the meshes ────────────────────────────────────────────────────────────────────────────────────
    private class Mesh(val vao: Int, val count: Int)
    private val meshes = arrayOfNulls<Mesh>(2)
    private fun mesh(b: Body) = meshes[if (b.woman) 1 else 0] ?: Mesh(one(::glGenVertexArrays), b.skin).also { m -> meshes[if (b.woman) 1 else 0] = m; glBindVertexArray(m.vao); val v = IntArray(2); glGenBuffers(2, v, 0); glBindBuffer(GL_ARRAY_BUFFER, v[0]); b.verts.rewind(); glBufferData(GL_ARRAY_BUFFER, b.verts.capacity(), b.verts, GL_STATIC_DRAW); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, v[1]); b.index.rewind(); glBufferData(GL_ELEMENT_ARRAY_BUFFER, b.index.capacity(), b.index, GL_STATIC_DRAW)
        fun real(i: Int, n: Int, kind: Int, unit: Boolean, o: Int) { glEnableVertexAttribArray(i); glVertexAttribPointer(i, n, kind, unit, Body.STRIDE, o) }
        fun whole(i: Int, o: Int) { glEnableVertexAttribArray(i); glVertexAttribIPointer(i, 4, GL_UNSIGNED_BYTE, Body.STRIDE, o) }
        real(0, 3, GL_UNSIGNED_SHORT, false, 0); real(1, 1, GL_UNSIGNED_BYTE, true, 6); real(2, 4, GL_BYTE, true, 8); whole(3, 12); real(4, 4, GL_UNSIGNED_BYTE, true, 16); whole(5, 20); real(6, 4, GL_UNSIGNED_BYTE, true, 24); real(7, 4, GL_UNSIGNED_BYTE, true, 28); glBindVertexArray(0) }
    private val shapes = Shapes.all.map { s -> Mesh(one(::glGenVertexArrays), s.index.size).also { m -> glBindVertexArray(m.vao); val v = IntArray(2); glGenBuffers(2, v, 0); val p = ByteBuffer.allocateDirect(s.points.size * 4).order(ByteOrder.nativeOrder()); p.asFloatBuffer().put(s.points); glBindBuffer(GL_ARRAY_BUFFER, v[0]); glBufferData(GL_ARRAY_BUFFER, p.capacity(), p, GL_STATIC_DRAW)
        val i = ByteBuffer.allocateDirect(s.index.size * 2).order(ByteOrder.nativeOrder()); i.asShortBuffer().put(s.index); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, v[1]); glBufferData(GL_ELEMENT_ARRAY_BUFFER, i.capacity(), i, GL_STATIC_DRAW); for (k in 0..1) { glEnableVertexAttribArray(k); glVertexAttribPointer(k, 3, GL_FLOAT, false, 24, k * 12) }; glBindVertexArray(0) } }
    private val plain = one(::glGenVertexArrays)

    // ── where it is drawn ─────────────────────────────────────────────────────────────────────────────
    /** The shadow: how far everything is from the sun. */
    private val shade = one(::glGenTextures); private val shadeTo = one(::glGenFramebuffers)
    init { glBindTexture(GL_TEXTURE_2D, shade); glTexStorage2D(GL_TEXTURE_2D, 1, GL_DEPTH_COMPONENT16, SHADE, SHADE); for ((k, v) in listOf(GL_TEXTURE_MIN_FILTER to GL_LINEAR, GL_TEXTURE_MAG_FILTER to GL_LINEAR, GL_TEXTURE_WRAP_S to GL_CLAMP_TO_EDGE, GL_TEXTURE_WRAP_T to GL_CLAMP_TO_EDGE, GL_TEXTURE_COMPARE_MODE to GL_COMPARE_REF_TO_TEXTURE, GL_TEXTURE_COMPARE_FUNC to GL_LEQUAL)) glTexParameteri(GL_TEXTURE_2D, k, v)
        glBindFramebuffer(GL_FRAMEBUFFER, shadeTo); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_DEPTH_ATTACHMENT, GL_TEXTURE_2D, shade, 0); glDrawBuffers(1, intArrayOf(GL_NONE), 0); glReadBuffer(GL_NONE); whole("shadow"); glBindFramebuffer(GL_FRAMEBUFFER, 0) }
    private fun whole(what: String) { val s = glCheckFramebufferStatus(GL_FRAMEBUFFER); if (s != GL_FRAMEBUFFER_COMPLETE) throw IllegalStateException("$what: 0x${s.toString(16)}") }
    /** A picture is drawn with four samples for each dot and then brought together, which keeps every edge smooth. */
    private val samples = IntArray(1).let { glGetIntegerv(GL_MAX_SAMPLES, it, 0); min(4, it[0]) }
    private inner class Sheet(val w: Int, val h: Int) { val to = one(::glGenFramebuffers); private val r = IntArray(2)
        init { glGenRenderbuffers(2, r, 0); glBindFramebuffer(GL_FRAMEBUFFER, to); for ((i, k) in intArrayOf(GL_RGBA8, GL_DEPTH_COMPONENT24).withIndex()) { glBindRenderbuffer(GL_RENDERBUFFER, r[i]); glRenderbufferStorageMultisample(GL_RENDERBUFFER, samples, k, w, h); glFramebufferRenderbuffer(GL_FRAMEBUFFER, if (i == 0) GL_COLOR_ATTACHMENT0 else GL_DEPTH_ATTACHMENT, GL_RENDERBUFFER, r[i]) }; whole("picture") }
        /** The same with one sample for each dot, for a picture that has to be stretched. */
        fun flat(): Int { if (second == 0) { second = one(::glGenFramebuffers); tex = one(::glGenTextures); glBindTexture(GL_TEXTURE_2D, tex); glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, w, h); for (k in intArrayOf(GL_TEXTURE_MIN_FILTER, GL_TEXTURE_MAG_FILTER)) glTexParameteri(GL_TEXTURE_2D, k, GL_LINEAR); for (k in intArrayOf(GL_TEXTURE_WRAP_S, GL_TEXTURE_WRAP_T)) glTexParameteri(GL_TEXTURE_2D, k, GL_CLAMP_TO_EDGE)
            glBindFramebuffer(GL_FRAMEBUFFER, second); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0); whole("flat") }; return second }
        private var second = 0; var tex = 0; private set
        fun drop() { glDeleteFramebuffers(1, intArrayOf(to), 0); glDeleteRenderbuffers(2, r, 0); if (second != 0) { glDeleteFramebuffers(1, intArrayOf(second), 0); glDeleteTextures(1, intArrayOf(tex), 0) } } }
    private val sheets = ArrayList<Sheet>()
    /** Sizes are rounded up, so that a view that grows does not need a new one for every frame. The last few are kept. */
    private fun sheet(w: Int, h: Int): Sheet { val a = (w + 63) / 64 * 64; val b = (h + 63) / 64 * 64; val s = sheets.firstOrNull { it.w == a && it.h == b }?.also { sheets.remove(it) } ?: Sheet(a, b); sheets.add(s); if (sheets.size > 3) sheets.removeAt(0).drop(); return s }

    // ── a picture ─────────────────────────────────────────────────────────────────────────────────────
    private val cam = FloatArray(16)
    /** From the room to the shadow: [sunCam] counts from 0 to 1, the way it is read, and [sunClip] from -1 to 1, the way it is drawn. */
    private val sunCam = FloatArray(16); private val sunClip = FloatArray(16)
    /** Where [c] looks, put in the part of the picture that is left between head and foot. */
    private fun lens(c: Camera, f: Frame) { val room = 1 - f.head - f.foot; val far = c.far + 900f; val near = max(8f, c.far - 420f); val sx = c.lens * room * f.h / f.w; val sy = c.lens * room; val mid = f.foot - f.head; val g = if (f.flip) -1f else 1f
        fun put(i: Int, n: V3, k: Float) { cam[i] = n.x * k; cam[i + 4] = n.y * k; cam[i + 8] = n.z * k; cam[i + 12] = -(n dot c.eye) * k }
        put(0, c.right, sx); val y = FloatArray(4); put(1, c.up, sy); for (i in 0..3) y[i] = cam[1 + i * 4]; put(3, c.ahead, 1f); for (i in 0..3) cam[1 + i * 4] = (y[i] + mid * cam[3 + i * 4]) * g
        val a = (far + near) / (far - near); for (i in 0..3) cam[2 + i * 4] = cam[3 + i * 4] * a; cam[14] -= 2 * far * near / (far - near) }
    /** The sun looks straight at a box around the figure; the shadow is measured from 0 to 1 in it. */
    private fun sun(sun: V3, at: V3, reach: Float) { val x = V3.UP.cross(sun).unit(V3.LEFT); val y = sun cross x; val c = at + V3.UP * 60f; fun put(i: Int, n: V3, k: Float, o: Float) { sunCam[i] = n.x * k; sunCam[i + 4] = n.y * k; sunCam[i + 8] = n.z * k; sunCam[i + 12] = o - (n dot c) * k }; put(0, x, .5f / reach, .5f); put(1, y, .5f / reach, .5f); put(2, -sun, .5f / DEEP, .5f); sunCam[15] = 1f; for (i in 0..3) { for (j in 0..2) sunClip[i * 4 + j] = sunCam[i * 4 + j] * 2 - if (i == 3) 1 else 0 }; sunClip[15] = 1f }

    /** Draws [m] of [t], as [c] sees it, onto the sheet for its size. */
    private fun paint(t: Take, m: Moment, c: Camera, f: Frame): Sheet { val b = t.b; t.show(m); val fade = f.fade * (1 - m.fade)
        val front = V3(-c.ahead.x, 0f, -c.ahead.z).unit(V3.FRONT); val sun = (c.right * -.45f + V3.UP * .85f + front * .55f).unit(); val reach = (c.wide * .8f + 70f).coerceIn(120f, 230f); lens(c, f); sun(sun, c.at, reach)
        rig(t); val mesh = mesh(b); val barefoot = t.move.bare; val seen = if (f.floor) t.things().filter { it.seen(c.eye) > .02f } else emptyList(); val (solid, clear) = seen.partition { it.seen(c.eye) > .985f }
        // the shadow first
        glBindFramebuffer(GL_FRAMEBUFFER, shadeTo); glViewport(0, 0, SHADE, SHADE); glDisable(GL_BLEND); glDisable(GL_SCISSOR_TEST); glEnable(GL_DEPTH_TEST); glDepthMask(true); glDepthFunc(GL_LEQUAL); glClear(GL_DEPTH_BUFFER_BIT); glEnable(GL_CULL_FACE); glFrontFace(GL_CCW); glCullFace(GL_FRONT)
        personShade.run { glUseProgram(id); set("cam", sunClip); body(this, b, f) }; glBindVertexArray(mesh.vao); parts(b, barefoot) { _, from, n -> glDrawElements(GL_TRIANGLES, n, GL_UNSIGNED_SHORT, from * 2) }
        if (seen.isNotEmpty()) { glUseProgram(thingShade.id); thingShade.set("cam", sunClip); for (x in seen) if (x.paint != Paint.Mat && x.paint != Paint.Room && x.seen(c.eye) > .5f) place(thingShade, x) }
        // then everything
        val s = sheet(f.w, f.h); glBindFramebuffer(GL_FRAMEBUFFER, s.to); glViewport(0, 0, f.w, f.h); glClearColor(0f, 0f, 0f, 0f); glClear(GL_COLOR_BUFFER_BIT or GL_DEPTH_BUFFER_BIT); glCullFace(GL_BACK); glFrontFace(if (f.flip) GL_CW else GL_CCW); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, shade); glBlendFunc(GL_ONE, GL_ONE_MINUS_SRC_ALPHA)
        fun light(p: Program, soft: Float) { glUseProgram(p.id); p.set("cam", cam); p.set("sunCam", sunCam); p.set("sun", sun); p.set("eye", c.eye); p.set("fade", fade); p.set("blur", soft / (2 * reach)); glUniform1i(p["shade"], 0) }
        val accent = rgb(f.dress.accent)
        if (f.floor && c.eye.y > 0) { light(floor, 4.2f); glEnable(GL_BLEND); glDepthMask(false); glDisable(GL_CULL_FACE); val r = c.wide + 62f; floor.set("disc", c.at.x, c.at.z, r * .55f, r); floor.set("tint", if (f.dress.dark) 1f else 0f, if (f.dress.dark) .075f else .06f, if (f.dress.dark) .62f else .3f, 0f); glBindVertexArray(plain); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4); glEnable(GL_CULL_FACE); glDepthMask(true); glDisable(GL_BLEND) }
        light(person, 1.7f); body(person, b, f); person.run { set("accent", accent); set("effort", .3f + .7f * m.effort); set("edge", if (f.dress.dark) .26f else .12f)
            val g = f.glow ?: t.move.glow; val g2 = if (m.mirrored && f.glow == null) FloatArray(48) { g[(it + 24) % 48] } else g; glUniform4fv(get("glow"), 12, g2, 0) }
        glBindVertexArray(mesh.vao); parts(b, barefoot) { shoe, from, n -> person.set("shoe", if (shoe) 1f else 0f); glDrawElements(GL_TRIANGLES, n, GL_UNSIGNED_SHORT, from * 2) }
        if (seen.isNotEmpty()) { light(thing, 2.6f); thing.set("edge", if (f.dress.dark) .2f else .08f)
            fun draw(x: Thing, a: Float) { val p = if (x.paint == Paint.Accent) accent else (if (f.dress.dark) NIGHT else DAY)[x.paint.ordinal]; thing.set("paint", p[0], p[1], p[2], a); thing.set("gloss", if (x.paint == Paint.Steel || x.paint == Paint.Clay || x.paint == Paint.Iron) .34f else .08f); place(thing, x) }
            for (x in solid) draw(x, 1f); if (clear.isNotEmpty()) { glEnable(GL_BLEND); for (x in clear.sortedByDescending { (it.at - c.eye) dot c.ahead }) draw(x, x.seen(c.eye)); glDisable(GL_BLEND) } }
        glBindVertexArray(0); return s }
    /** Where every bone is, as the rows the chip multiplies with. */
    private fun rig(t: Take) { val r = t.rig; for (i in 0 until Bone.COUNT) { val q = r.rot[i]; val p = r.pos[i]; val o = t.b.rest[i]; val k = i * 12; val x = q.x; val y = q.y; val z = q.z; val w = q.w
            val a = 1 - 2 * (y * y + z * z); val b = 2 * (x * y - w * z); val c = 2 * (x * z + w * y); val d = 2 * (x * y + w * z); val e = 1 - 2 * (x * x + z * z); val f = 2 * (y * z - w * x); val g = 2 * (x * z - w * y); val h = 2 * (y * z + w * x); val j = 1 - 2 * (x * x + y * y)
            row[k] = a; row[k + 1] = b; row[k + 2] = c; row[k + 3] = p.x - a * o.x - b * o.y - c * o.z; row[k + 4] = d; row[k + 5] = e; row[k + 6] = f; row[k + 7] = p.y - d * o.x - e * o.y - f * o.z; row[k + 8] = g; row[k + 9] = h; row[k + 10] = j; row[k + 11] = p.z - g * o.x - h * o.y - j * o.z }
        rows.asFloatBuffer().put(row); glBindBuffer(GL_UNIFORM_BUFFER, bones); glBufferData(GL_UNIFORM_BUFFER, rows.capacity(), rows, GL_STREAM_DRAW); glBindBufferBase(GL_UNIFORM_BUFFER, 0, bones) }
    private fun body(p: Program, b: Body, f: Frame) { p.set("low", b.low.x, b.low.y, b.low.z, b.unit); p.set("air", f.air * b.unitScale) }
    private inline fun parts(b: Body, bare: Boolean, draw: (Boolean, Int, Int) -> Unit) { draw(false, 0, b.skin); if (bare) draw(false, b.skin, b.bare) else draw(true, b.skin + b.bare, b.shoes) }
    private fun place(p: Program, t: Thing) { val s = shapes[t.shape]; p.set("at", t.at); p.set("turn", t.q.x, t.q.y, t.q.z, t.q.w); p.set("half4", max(0f, t.half.x - t.r), max(0f, t.half.y - t.r), max(0f, t.half.z - t.r), t.r); glBindVertexArray(s.vao); glDrawElements(GL_TRIANGLES, s.count, GL_UNSIGNED_SHORT, 0) }

    /** Draws into the window that is current, which is [wide] by [tall]. A picture with fewer dots than that is stretched. */
    fun show(t: Take, m: Moment, c: Camera, f: Frame, wide: Int, tall: Int) { val s = paint(t, m, c, f); if (f.w == wide && f.h == tall) { bring(s, 0, f.w, f.h); return }
        bring(s, s.flat(), f.w, f.h); clear(); glViewport(0, 0, wide, tall); glDisable(GL_BLEND); glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glUseProgram(wider.id); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, s.tex); glUniform1i(wider["picture"], 0); wider.set("part", f.w / s.w.toFloat(), f.h / s.h.toFloat(), (f.w - .5f) / s.w, (f.h - .5f) / s.h); glBindVertexArray(plain); glDrawArrays(GL_TRIANGLE_STRIP, 0, 4); glBindVertexArray(0) }
    /** Waits until the chip is done with everything it was given. */
    fun finish() { val s = glFenceSync(GL_SYNC_GPU_COMMANDS_COMPLETE, 0); glClientWaitSync(s, GL_SYNC_FLUSH_COMMANDS_BIT, 250_000_000L); glDeleteSync(s) }
    private fun bring(s: Sheet, to: Int, w: Int, h: Int) { glBindFramebuffer(GL_READ_FRAMEBUFFER, s.to); glBindFramebuffer(GL_DRAW_FRAMEBUFFER, to); glBlitFramebuffer(0, 0, w, h, 0, 0, w, h, GL_COLOR_BUFFER_BIT, GL_NEAREST); glInvalidateFramebuffer(GL_READ_FRAMEBUFFER, 2, intArrayOf(GL_COLOR_ATTACHMENT0, GL_DEPTH_ATTACHMENT), 0); glBindFramebuffer(GL_FRAMEBUFFER, to) }
    /** Says when the chip did not like something. Asked for the first pictures only, because it has to wait for the answer. */
    fun check() { val e = glGetError(); if (e != GL_NO_ERROR) throw IllegalStateException("gl 0x${e.toString(16)}") }
    fun clear() { glBindFramebuffer(GL_FRAMEBUFFER, 0); glClearColor(0f, 0f, 0f, 0f); glClear(GL_COLOR_BUFFER_BIT) }

    /** The same as a picture to keep. */
    fun still(t: Take, m: Moment, c: Camera, f: Frame): Bitmap { val s = paint(t, m, c, f); val to = one(::glGenFramebuffers); val tex = one(::glGenTextures); glBindTexture(GL_TEXTURE_2D, tex); glTexStorage2D(GL_TEXTURE_2D, 1, GL_RGBA8, f.w, f.h); glBindFramebuffer(GL_FRAMEBUFFER, to); glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, tex, 0); whole("still")
        bring(s, to, f.w, f.h); val p = ByteBuffer.allocateDirect(f.w * f.h * 4).order(ByteOrder.nativeOrder()); glReadBuffer(GL_COLOR_ATTACHMENT0); glPixelStorei(GL_PACK_ALIGNMENT, 1); glReadPixels(0, 0, f.w, f.h, GL_RGBA, GL_UNSIGNED_BYTE, p); p.rewind(); glBindFramebuffer(GL_FRAMEBUFFER, 0); glDeleteFramebuffers(1, intArrayOf(to), 0); glDeleteTextures(1, intArrayOf(tex), 0)
        return Bitmap.createBitmap(f.w, f.h, Bitmap.Config.ARGB_8888).also { it.copyPixelsFromBuffer(p) } }

    companion object {
        private const val SHADE = 512; private const val DEEP = 420f
        private fun rgb(c: Int) = floatArrayOf((c shr 16 and 255) / 255f, (c shr 8 and 255) / 255f, (c and 255) / 255f)
        private fun paints(vararg p: Pair<Paint, Int>) = Array(Paint.entries.size) { i -> rgb(p.first { it.first.ordinal == i }.second) }
        private val DAY = paints(Paint.Iron to 0x343638, Paint.Steel to 0xB9BDC2, Paint.Pad to 0x474B4D, Paint.Accent to 0xB8E64D, Paint.Wood to 0xB89975, Paint.Room to 0xC3C7BC, Paint.Band to 0xF2BF33, Paint.Mat to 0x7FA6A0, Paint.Soft to 0xE8E8E2, Paint.Water to 0x80C7DB, Paint.Clay to 0xC26E45)
        private val NIGHT = paints(Paint.Iron to 0x55595C, Paint.Steel to 0xC4C9CE, Paint.Pad to 0x5F6467, Paint.Accent to 0xC6F24E, Paint.Wood to 0xA8896A, Paint.Room to 0x474B44, Paint.Band to 0xF2BF33, Paint.Mat to 0x4E7A74, Paint.Soft to 0xD8D8D2, Paint.Water to 0x6FB9CE, Paint.Clay to 0xBE6C45)

        private const val NOTHING = "void main() {}"
        /** Bends the mesh with the bones. The chest and the belly rise a little when the lungs fill. */
        private const val PERSON = """
layout(location=0) in vec3 place; layout(location=1) in float open; layout(location=2) in vec4 normal; layout(location=3) in uvec4 bone; layout(location=4) in vec4 weight; layout(location=5) in uvec4 muscle; layout(location=6) in vec4 strength; layout(location=7) in vec4 clothes;
layout(std140) uniform Bones { vec4 rows[${Bone.COUNT * 3}]; }; uniform mat4 cam; uniform vec4 low; uniform float air;
vec3 pos, nor;
void bend() { vec3 p = low.xyz + place * low.w; vec3 n = normal.xyz; float breath = 0.; for (int i = 0; i < 4; i++) { uint b = bone[i]; breath += weight[i] * (b == 5u ? 1. : b == 4u ? .9 : b == 3u ? .75 : b == 2u ? .6 : 0.); }
  p += vec3(n.x * .5, n.y * .2 + .15, max(n.z, 0.) + .1) * breath * air; vec4 q = vec4(p, 1.); pos = vec3(0.); nor = vec3(0.);
  for (int i = 0; i < 4; i++) { float w = weight[i]; if (w > 0.) { int k = int(bone[i]) * 3; pos += w * vec3(dot(rows[k], q), dot(rows[k + 1], q), dot(rows[k + 2], q)); nor += w * vec3(dot(rows[k].xyz, n), dot(rows[k + 1].xyz, n), dot(rows[k + 2].xyz, n)); } } }
"""
        private const val SHADE_BODY_V = "void main() { bend(); gl_Position = cam * vec4(pos, 1.); }"
        private const val BODY_V = """
uniform vec4 glow[12]; out vec3 at, up, work; out vec4 cloth; out float gap;
void main() { bend(); at = pos; up = nor; gap = open; cloth = (clothes - .5) * 5.; work = vec3(0.);
  for (int i = 0; i < 4; i++) { int k = int(muscle[i]); float g = glow[k >> 2][k & 3]; float s = strength[i]; if (g > .9) work.x = max(work.x, s); else if (g > .01) work.y = max(work.y, s); else if (g < -.01) work.z = max(work.z, s); }
  gl_Position = cam * vec4(pos, 1.); }
"""
        /** The light: a sun over the left shoulder of whoever looks, the sky, and a bright edge. */
        private const val LIGHT = """
uniform highp sampler2DShadow shade; uniform mat4 sunCam; uniform vec3 sun, eye; uniform float fade, blur, edge; out vec4 dot_;
const vec2 RING[12] = vec2[12](vec2(-.326,-.406), vec2(-.840,-.074), vec2(-.696,.457), vec2(-.203,.621), vec2(.962,-.195), vec2(.473,-.480), vec2(.519,.767), vec2(.185,-.893), vec2(.507,.064), vec2(.896,.412), vec2(-.322,-.933), vec2(-.792,-.598));
float sunny(vec3 p) { vec3 q = (sunCam * vec4(p, 1.)).xyz; if (q.x < 0. || q.y < 0. || q.x > 1. || q.y > 1.) return 1.; float a = 6.2832 * fract(52.9829 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715)))); mat2 m = mat2(cos(a), sin(a), -sin(a), cos(a)) * blur; float s = 0.; for (int i = 0; i < 12; i++) s += texture(shade, vec3(q.xy + m * RING[i], q.z)); return s / 12.; }
vec3 lit(vec3 c, vec3 p, vec3 n, float open, float gloss) { vec3 e = normalize(eye - p); float s = sunny(p + n * 1.4); float l = max(0., dot(n, sun)) * s; float rim = pow(1. - max(0., dot(n, e)), 3.); float g = pow(max(0., dot(n, normalize(sun + e))), 40.) * gloss * s;
  return c * (.44 + .26 * (n.y * .5 + .5) + .62 * l) * (.5 + .5 * open) + rim * edge + g; }
"""
        private const val BODY_F = """
in vec3 at, up, work; in vec4 cloth; in float gap; uniform vec3 accent; uniform float effort, shoe;
float cut(float x) { float w = max(fwidth(x) * .75, .012); return smoothstep(-w, w, x); }
void main() { vec3 n = normalize(up); vec3 c = vec3(.83, .79, .75); float gloss = .06;
  if (shoe > .5) { float along = cloth.x * 4.; float high = cloth.z * 2.; c = mix(vec3(.24, .26, .25), vec3(.93, .93, .9), 1. - smoothstep(1.75, 1.9, high)); float lace = step(abs(cloth.y), 1.4) * step(-6.4, along) * step(along, -1.) * step(3.1, high) * step(.23, abs(fract(along * .8) - .5)); c = mix(c, accent, lace); }
  else { c = mix(c, vec3(.44, .48, .46), cut(cloth.x)); c = mix(c, vec3(.19, .21, .20), cut(cloth.y)); c = mix(c, accent, smoothstep(-.2, -.12, -abs(cloth.y - 1.05))); float hair = cut(cloth.z); c = mix(c, vec3(.16, .13, .12), hair); gloss = mix(gloss, .12, hair);
    c = mix(c, vec3(.16, .66, .74), smoothstep(.42, .58, work.z) * .85); c = mix(c, vec3(1., .62, .36), smoothstep(.42, .58, work.y) * (.52 + .2 * effort)); float hot = smoothstep(.42, .58, work.x); c = mix(c, mix(vec3(1., .40, .20), vec3(.97, .2, .11), smoothstep(.55, 1., work.x)), hot * (.66 + .28 * effort)); }
  dot_ = vec4(min(lit(c, at, n, gap, gloss), 1.) * fade, fade); }
"""
        /** Stretches a picture over the whole window. */
        private const val WIDER_V = """
uniform vec4 part; out vec2 at;
void main() { vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1); at = c * part.xy; gl_Position = vec4(c * 2. - 1., 0., 1.); }
"""
        private const val WIDER_F = """
uniform sampler2D picture; uniform vec4 part; in vec2 at; out vec4 dot_;
void main() { dot_ = texture(picture, min(at, part.zw)); }
"""
        private const val THING_V = """
layout(location=0) in vec3 corner; layout(location=1) in vec3 normal; uniform mat4 cam; uniform vec3 at; uniform vec4 turn, half4; out vec3 p, up;
vec3 spin(vec3 v) { return v + 2. * cross(turn.xyz, cross(turn.xyz, v) + turn.w * v); }
void main() { p = at + spin(corner * half4.xyz + normal * half4.w); up = spin(normal); gl_Position = cam * vec4(p, 1.); }
"""
        private const val THING_F = """
in vec3 p, up; uniform vec4 paint; uniform float gloss;
void main() { dot_ = vec4(min(lit(paint.rgb, p, normalize(up), 1., gloss), 1.), 1.) * paint.a * fade; }
"""
        private const val FLOOR_V = """
uniform mat4 cam; uniform vec4 disc; out vec2 p;
void main() { vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2. - 1.; p = disc.xy + c * disc.w * 1.9; gl_Position = cam * vec4(p.x, 0., p.y, 1.); }
"""
        /** A soft disc, and the shadow on it. */
        private const val FLOOR_F = """
in vec2 p; uniform vec4 disc, tint;
void main() { float f = length(p - disc.xy); float a = (1. - smoothstep(disc.z, disc.w, f)) * tint.y; float s = (1. - sunny(vec3(p.x, 0., p.y))) * tint.z * (1. - smoothstep(disc.w * .75, disc.w * 1.8, f)); dot_ = vec4(vec3(tint.x) * a * (1. - s), a + s - a * s) * fade; }
"""
    }
}
