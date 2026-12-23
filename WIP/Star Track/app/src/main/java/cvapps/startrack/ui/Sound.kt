package cvapps.startrack.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTimestamp
import android.media.AudioTrack
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cvapps.startrack.data.Beat
import cvapps.startrack.data.Hub
import cvapps.startrack.data.Lang
import cvapps.startrack.data.Rhythm
import cvapps.startrack.data.Spoken
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tanh

/**
 * What a workout sounds like: the phone's own voice, the beat, a tanpura and chimes. Each can be switched off. Nothing here stops music that plays in another app:
 * it only gets quieter for the moment the voice speaks, and when some is playing already, the beat of a dance session stays silent.
 */
object Sound {
    var voice by mutableStateOf(true); private set
    var lang by mutableStateOf(Lang.En); private set
    var beat by mutableStateOf(true); private set
    var drone by mutableStateOf(false); private set
    var chimes by mutableStateOf(true); private set
    /** Music of another app was playing when the workout was opened. */
    var other by mutableStateOf(false); private set
    /** The languages this phone can speak, once the voice has woken up. Null before that. */
    var speaks by mutableStateOf<Set<Lang>?>(null); private set
    private var read = false
    private fun load() { if (read) return; read = true; val s = Hub.note("sound") ?: return; voice = 'v' in s; beat = 'b' in s; drone = 't' in s; chimes = 'c' in s; lang = Lang.entries.firstOrNull { it.name in s } ?: Lang.En }
    fun set(voice: Boolean = this.voice, lang: Lang = this.lang, beat: Boolean = this.beat, drone: Boolean = this.drone, chimes: Boolean = this.chimes) {
        this.voice = voice; this.lang = lang; this.beat = beat; this.drone = drone; this.chimes = chimes; if (beat) other = false; if (!voice) talk?.stop(); if (!beat && !drone) hush()
        Hub.note("sound", (if (voice) "v" else "") + (if (beat) "b" else "") + (if (drone) "t" else "") + (if (chimes) "c" else "") + lang.name) }

    private var band: Band? = null; private var talk: Talk? = null; private var users = 0
    /** Every screen that makes sound opens this and closes it again. The last one out switches the light off. */
    fun open(ctx: Context) { load(); if (users++ > 0) return; val am = ctx.applicationContext.getSystemService(AudioManager::class.java); other = am.isMusicActive; band = Band(); talk = Talk(ctx.applicationContext, am) { band?.duck = it } }
    fun close() { if (--users > 0) return; users = 0; band?.end(); band = null; talk?.end(); talk = null }

    /** Says [s]. With [now] it cuts off what is being said, otherwise it waits its turn. */
    fun say(s: Spoken?, now: Boolean = false) { if (voice && s != null) talk?.say(s, lang, now) }
    fun chime(c: Beat.Chime) { if (chimes) band?.once(c) }
    /** The beat of [r], [at] beats into the song. Below zero it counts in. If it is playing already, it just carries on. */
    fun play(r: Rhythm, bpm: Float, at: Float) { if (beat && !other) band?.play(Beat.of(r), bpm, at.toDouble(), 1f) else hush() }
    fun hum() { if (drone) band?.play(Beat.DRONE, 60f, -1.0, .5f, true) else hush() }
    fun hush() { band?.play(null, 60f, 0.0, 0f) }
    /** How many seconds what is heard is behind the clock: buffers, and more of it with wireless earphones. The figure waits that long, so it moves to what you hear. */
    fun lag() = band?.lag() ?: 0f
    internal fun known(l: Set<Lang>) { speaks = l }
    fun check() { talk?.check() }
}

/** Writes the sound, a few hundredths of a second at a time, on its own thread. Sleeps when there is nothing to play. */
private class Band {
    private class Deck(val tune: Beat.Tune, val bpm: Float, val from: Double, val asked: Long, val gain: Float) { var pos = 0L; var since = 0L; var frame = 0L; var t0 = 0L
        fun beat(now: Long) = from + (now - asked) / 1e9 * bpm / 60 }
    private class One(val s: FloatArray, val g: Float) { var at = 0 }
    private val lock = Object(); private var want: Deck? = null; private var fresh = false; private val ones = ArrayList<One>(); private var alive = true
    @Volatile var duck = false
    @Volatile private var deck: Deck? = null; @Volatile private var track: AudioTrack? = null; private var written = 0L

    init { thread(name = "band", priority = Thread.MAX_PRIORITY) { runCatching { run() }; runCatching { track?.release() }; track = null } }
    fun play(t: Beat.Tune?, bpm: Float, at: Double, gain: Float, any: Boolean = false) = synchronized(lock) { val w = want; val now = System.nanoTime()
        if (t == null) { if (w != null) { want = null; fresh = true; lock.notifyAll() }; return }
        if (w != null && w.tune === t && w.bpm == bpm) { if (any) return; val d = ((w.beat(now) - at) % t.loop + t.loop) % t.loop; if (d < .25 || d > t.loop - .25) return }
        want = Deck(t, bpm, at, now, gain); fresh = true; lock.notifyAll() }
    fun once(c: Beat.Chime) = synchronized(lock) { ones += One(c.sound, c.gain); lock.notifyAll() }
    fun end() = synchronized(lock) { alive = false; lock.notifyAll() }

    private fun run() { val n = 1024; val rate = Beat.RATE; val least = AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val out = AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(max(least, n * 4)).build(); track = out
        val mix = FloatArray(n); val tmp = FloatArray(n); val pcm = ShortArray(n); var loud = 1f; var quiet = 0; val going = ArrayList<One>()
        while (true) { var old: Deck? = null; var change = false
            synchronized(lock) { if (alive && deck == null && !fresh && ones.isEmpty() && going.isEmpty() && quiet > rate) { runCatching { out.pause() }; while (alive && !fresh && ones.isEmpty()) lock.wait(); quiet = 0 }
                if (!alive) return; if (fresh) { fresh = false; change = true; old = deck; deck = want }; going += ones; ones.clear() }
            if (out.playState != AudioTrack.PLAYSTATE_PLAYING) out.play()
            java.util.Arrays.fill(mix, 0f); val d = deck
            if (change && d != null) { d.t0 = System.nanoTime(); d.pos = ((d.from * Beat.per(d.bpm)) + (d.t0 - d.asked) / 1e9 * rate).toLong(); d.since = d.pos; d.frame = written }
            // The song before fades out while the new one begins, so there is no crack in between.
            old?.let { o -> java.util.Arrays.fill(tmp, 0f); Beat.mix(o.tune, o.bpm, o.pos, o.since, tmp, n, o.gain); for (i in 0 until n) mix[i] += tmp[i] * (1 - i / n.toFloat()) }
            if (d != null) { Beat.mix(d.tune, d.bpm, d.pos, d.since, mix, n, d.gain); d.pos += n }
            val aim = if (duck) .32f else 1f; for (i in 0 until n) { loud += (aim - loud) * .0006f; mix[i] *= loud }
            val it = going.iterator(); while (it.hasNext()) { val o = it.next(); val k = minOf(n, o.s.size - o.at); for (i in 0 until k) mix[i] += o.s[o.at + i] * o.g * 1.6f; o.at += k; if (o.at >= o.s.size) it.remove() }
            for (i in 0 until n) pcm[i] = (tanh(mix[i] * LEVEL) * 32000).toInt().toShort()
            quiet = if (d == null && going.isEmpty()) quiet + n else 0
            if (out.write(pcm, 0, n) < 0) return; written += n } }

    private val stamp = AudioTimestamp(); private var last = 0f; private var asked = 0L
    fun lag(): Float { val now = System.nanoTime(); if (now - asked < 400_000_000) return last; asked = now; val t = track; val d = deck; if (t == null || d == null || d.t0 == 0L) return last
        val heard = runCatching { if (t.getTimestamp(stamp) && stamp.framePosition > 0) stamp.framePosition + (now - stamp.nanoTime) / 1e9 * Beat.RATE else (t.playbackHeadPosition.toLong() and 0xffffffffL).toDouble() }.getOrNull() ?: return last
        val x = ((now - d.t0) / 1e9 - (heard - d.frame) / Beat.RATE).toFloat(); if (x in 0f..1.2f) last = if (last == 0f || abs(x - last) > .15f) x else last + (x - last) * .3f; return last }
    private companion object { const val LEVEL = .42f }
}

/** The voice that comes with the phone. Needs no network once a language is on it. */
private class Talk(ctx: Context, private val am: AudioManager, private val duck: (Boolean) -> Unit) : TextToSpeech.OnInitListener {
    private val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attr).setOnAudioFocusChangeListener { }.build()
    private var ok = false; private var wait: Pair<Spoken, Lang>? = null; private var has: Set<Lang> = emptySet(); private var now: Lang? = null; private val open = AtomicInteger(); private var n = 0
    private val tts = TextToSpeech(ctx, this)
    override fun onInit(status: Int) { if (status != TextToSpeech.SUCCESS) { Sound.known(emptySet()); return }
        runCatching { tts.setAudioAttributes(attr); tts.setSpeechRate(.95f)
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) { duck(true); am.requestAudioFocus(focus) }
                private fun over() { if (open.decrementAndGet() <= 0) { open.set(0); duck(false); am.abandonAudioFocusRequest(focus) } }
                override fun onDone(id: String?) = over()
                override fun onStop(id: String?, cut: Boolean) = over()
                @Deprecated("Deprecated in Java") override fun onError(id: String?) = over()
                override fun onError(id: String?, code: Int) = over() }) }
        ok = true; check(); wait?.let { say(it.first, it.second, true) }; wait = null }
    fun check() { if (!ok) return; has = Lang.entries.filter { runCatching { tts.isLanguageAvailable(Locale.forLanguageTag(it.tag)) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false) }.toSet(); Sound.known(has) }
    fun say(s: Spoken, want: Lang, cut: Boolean) { if (!ok) { wait = s to want; return }; val l = if (want in has) want else Lang.En
        runCatching { if (now != l) { tts.language = Locale.forLanguageTag(l.tag); now = l }; open.incrementAndGet(); if (tts.speak(s.of(l), if (cut) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), "s${n++}") != TextToSpeech.SUCCESS) open.decrementAndGet() } }
    fun stop() { wait = null; runCatching { tts.stop() }; duck(false) }
    fun end() { stop(); runCatching { tts.shutdown() }; am.abandonAudioFocusRequest(focus) }
}
