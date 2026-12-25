package cvapps.beam

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Process
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

/** What the phone is playing: videos, games and music, without the microphone and without the voices in Beam. */
object SoundSource {
    const val RATE = 48000
    private val lock = Any()
    private var rec: AudioRecord? = null
    private var owner = ""
    @Volatile private var want = 1f
    private var gain = 1f
    private var due = 0L

    @SuppressLint("MissingPermission") // checked before sharing starts
    fun open(id: String, p: MediaProjection): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val cfg = AudioPlaybackCaptureConfiguration.Builder(p)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .excludeUid(Process.myUid()).build()
            val fmt = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
            val least = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            val r = AudioRecord.Builder().setAudioPlaybackCaptureConfig(cfg).setAudioFormat(fmt).setBufferSizeInBytes(max(least, RATE / 1000 * 40 * 4)).build()
            r.startRecording()
            val old: AudioRecord?
            synchronized(lock) { old = rec; rec = r; owner = id }
            old?.release()
            true
        } catch (e: Exception) { android.util.Log.w("beam", "sound", e); false }
    }

    fun close(id: String) {
        val r = synchronized(lock) { if (owner != id) return; val r = rec; rec = null; owner = ""; r }
        try { r?.stop() } catch (_: Exception) {}
        r?.release()
    }

    fun volume(v: Float) { want = v.coerceIn(0f, 1f) }

    /** WebRTC asks for the next 10 ms. Waiting for the sound is what keeps the beat. */
    fun fill(buf: ByteBuffer, channels: Int): Long {
        val r = synchronized(lock) { rec }
        val size = buf.capacity()
        var got = 0
        if (r != null && channels == 2) {
            buf.position(0)
            got = try { r.read(buf, size, AudioRecord.READ_BLOCKING) } catch (_: Exception) { 0 }
        }
        if (got < size) { // nothing to capture: stay silent, on time
            val now = System.nanoTime()
            if (due < now - 50_000_000) due = now
            due += 10_000_000
            for (i in max(0, got) until size) buf.put(i, 0)
            val ms = (due - System.nanoTime()) / 1_000_000
            if (ms > 0) try { Thread.sleep(ms) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        } else if (gain != 1f || want != 1f) {
            // Turned down while someone talks: glide there, a jump would click
            val s = buf.order(ByteOrder.nativeOrder())
            val step = (want - gain).coerceIn(-0.05f, 0.05f) / (size / 4)
            var i = 0
            while (i < size) {
                gain += step
                s.putShort(i, (s.getShort(i) * gain).toInt().toShort())
                s.putShort(i + 2, (s.getShort(i + 2) * gain).toInt().toShort())
                i += 4
            }
            if (kotlin.math.abs(want - gain) < 0.002f) gain = want
        }
        buf.position(0)
        return System.nanoTime()
    }
}
