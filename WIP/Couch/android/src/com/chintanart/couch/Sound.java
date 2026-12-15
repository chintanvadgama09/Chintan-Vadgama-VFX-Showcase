package com.chintanart.couch;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Game sound from the PC: Opus, 10 ms a piece, decoded by the phone's own decoder and played with
 * as little held back as the phone allows. Late sound is worse than a gap, so when more than a
 * little piles up, pieces are skipped until it's caught up.
 *
 * A SOUND packet: type, channels, number u32, u16 size + a piece, then u16 size + the piece before
 * it again (see native.py). With that, one lost packet costs nothing.
 */
final class Sound {
    private static final String TAG = "couch";
    private static final int RATE = 48000;
    private static final int PRE_SKIP = 312;            // samples an Opus encoder puts first
    /** Kept in hand to ride out uneven arrival, and the most before skipping ahead. */
    private static final int CUSHION_MS = 40, MOST_MS = 120;

    private final HandlerThread thread;
    private final Handler handler;
    private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    private MediaCodec codec;
    private AudioTrack track;
    private int channels;
    private long number = -1;           // the last piece decoded
    private long written;               // frames handed to the track
    private long pts;
    private boolean broken;             // this phone can't play it: don't keep trying
    private byte[] pcm = new byte[0];
    private volatile boolean on = true;

    Sound() {
        thread = new HandlerThread("couch-sound", Process.THREAD_PRIORITY_URGENT_AUDIO);
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    /** A SOUND packet, from the network thread. */
    void packet(byte[] b, int len) {
        if (!on || len < 8) return;
        final byte[] copy = Arrays.copyOf(b, len);
        handler.post(new Runnable() {
            public void run() {
                take(copy);
            }
        });
    }

    void setOn(final boolean yes) {
        on = yes;
        if (!yes) reset();
    }

    /** Stops playing. The next packet starts afresh. */
    void reset() {
        handler.post(new Runnable() {
            public void run() {
                stop();
            }
        });
    }

    void release() {
        handler.post(new Runnable() {
            public void run() {
                stop();
                thread.quitSafely();
            }
        });
    }

    private void take(byte[] b) {
        if (!on) return;
        int ch = b[1] & 0xff;
        long n = Proto.i32(b, 2) & 0xffffffffL;
        int size = Proto.u16(b, 6);
        if (ch < 1 || ch > 2 || 8 + size > b.length) return;
        if (codec == null || ch != channels) {
            if (broken || !start(ch)) return;
        }
        long gap = number < 0 ? 1 : (n - number) & 0xffffffffL;
        if (gap == 0 || gap > 0x80000000L) return;          // came twice, or too late
        int at = 8 + size;
        if (gap >= 2 && at + 2 <= b.length) {                // one went missing: it's in here again
            int size2 = Proto.u16(b, at);
            if (at + 2 + size2 <= b.length) decode(b, at + 2, size2);
        }
        number = n;
        decode(b, 8, size);
    }

    private void decode(byte[] b, int from, int size) {
        if (codec == null) return;
        try {
            int in = codec.dequeueInputBuffer(5000);
            if (in >= 0) {
                ByteBuffer buf = codec.getInputBuffer(in);
                if (buf == null || buf.capacity() < size) {
                    codec.queueInputBuffer(in, 0, 0, pts, 0);
                    return;
                }
                buf.clear();
                buf.put(b, from, size);
                codec.queueInputBuffer(in, 0, size, pts, 0);
                pts += 10000;
            }
            boolean first = true;
            for (;;) {
                int out = codec.dequeueOutputBuffer(info, first ? 3000 : 0);
                first = false;
                if (out == MediaCodec.INFO_TRY_AGAIN_LATER) break;
                if (out < 0) continue;                        // the format, said once
                ByteBuffer o = codec.getOutputBuffer(out);
                if (o != null && info.size > 0) {
                    if (pcm.length < info.size) pcm = new byte[info.size];
                    o.position(info.offset);
                    o.get(pcm, 0, info.size);
                    play(pcm, info.size);
                }
                codec.releaseOutputBuffer(out, false);
            }
        } catch (IllegalStateException e) {
            Log.w(TAG, "sound", e);
            stop();
        }
    }

    private void play(byte[] data, int size) {
        int frame = 2 * channels;
        long ahead = written - (track.getPlaybackHeadPosition() & 0xffffffffL);
        if (ahead * 1000 / RATE > MOST_MS) return;          // behind: skip this piece to catch up
        if (ahead <= 0) {
            // Ran dry (or just started): a little quiet first, so the next uneven gap doesn't click.
            byte[] quiet = new byte[CUSHION_MS * RATE / 1000 * frame];
            int w = track.write(quiet, 0, quiet.length, AudioTrack.WRITE_NON_BLOCKING);
            if (w > 0) written += w / frame;
        }
        int w = track.write(data, 0, size, AudioTrack.WRITE_NON_BLOCKING);
        if (w > 0) written += w / frame;
    }

    private boolean start(int ch) {
        stop();
        try {
            MediaFormat f = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, RATE, ch);
            byte[] head = new byte[19];                       // Opus's own setup record, "OpusHead"
            System.arraycopy(Proto.utf8("OpusHead"), 0, head, 0, 8);
            head[8] = 1;
            head[9] = (byte) ch;
            Proto.put16(head, 10, PRE_SKIP);
            Proto.put32(head, 12, RATE);
            f.setByteBuffer("csd-0", ByteBuffer.wrap(head));
            f.setByteBuffer("csd-1", nanos(PRE_SKIP * 1000000000L / RATE));
            f.setByteBuffer("csd-2", nanos(80000000L));     // seek pre-roll, as Android wants it
            MediaCodec mc = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS);
            mc.configure(f, null, null, 0);
            mc.start();
            codec = mc;
            int mask = ch == 1 ? AudioFormat.CHANNEL_OUT_MONO : AudioFormat.CHANNEL_OUT_STEREO;
            int least = AudioTrack.getMinBufferSize(RATE, mask, AudioFormat.ENCODING_PCM_16BIT);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(mask)
                            .build())
                    .setBufferSizeInBytes(Math.max(least, RATE / 4 * 2 * ch))     // room; little is kept in it
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    .build();
            track.play();
            channels = ch;
            number = -1;
            written = 0;
            pts = 0;
            Log.i(TAG, "sound: " + mc.getName() + ", " + ch + " channel" + (ch == 1 ? "" : "s"));
            return true;
        } catch (Exception e) {
            Log.w(TAG, "sound start", e);
            stop();
            broken = true;
            return false;
        }
    }

    private static ByteBuffer nanos(long v) {
        ByteBuffer b = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder());
        b.putLong(0, v);
        return b;
    }

    private void stop() {
        if (codec != null) {
            try {
                codec.stop();
            } catch (IllegalStateException ignored) {
                // already stopped
            }
            codec.release();
            codec = null;
        }
        if (track != null) {
            try {
                track.pause();
                track.flush();
            } catch (IllegalStateException ignored) {
                // never started
            }
            track.release();
            track = null;
        }
        number = -1;
    }
}
