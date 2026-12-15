package com.chintanart.couch;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.util.Log;
import android.view.Surface;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/**
 * The phone's hardware video decoder, set up to hand each picture to the screen the moment it's
 * ready instead of keeping a few back for smooth playback.
 */
final class Decoder {
    interface Listener {
        void onSize(int width, int height);

        void onShown(Assembler.Frame f, double at);

        /** It can't go on without a key picture. */
        void onTrouble();

        /** Frames come faster than this phone decodes them. */
        void onSlow();
    }

    private static final String TAG = "couch";
    private static final String AVC = "video/avc";
    /** Frames not shown yet, waiting or inside the decoder. If it stays at SLOW_AT or more while fewer
     *  come out than go in, the PC sends a smaller picture. */
    private static final int SLOW_AT = 3;
    /** A frame still not shown after this means the decoder is stuck: start over from a fresh picture.
     *  Shorter stalls pass by themselves, and starting over costs a key picture, the slowest kind. */
    private static final double GIVE_UP_MS = 600;

    private final Listener listener;
    private final HandlerThread thread;
    private final Handler handler;
    private Surface surface;
    private MediaCodec codec;
    private String codecName;
    private boolean vendorKeys = true;
    private byte[] setup;
    private int width, height;
    private boolean needKey = true;
    private long pts;
    private double windowStart = -1, startedAt;
    private int inWindow, outWindow, strikes;
    private final ArrayDeque<Assembler.Frame> waiting = new ArrayDeque<>();
    private final ArrayDeque<Integer> free = new ArrayDeque<>();
    private final HashMap<Long, Assembler.Frame> inside = new HashMap<>();
    private final HashMap<Assembler.Frame, Integer> starts = new HashMap<>();

    Decoder(Listener listener) {
        this.listener = listener;
        thread = new HandlerThread("couch-video", Process.THREAD_PRIORITY_URGENT_DISPLAY);
        thread.start();
        handler = new Handler(thread.getLooper());
    }

    void setSurface(final Surface s) {
        handler.post(new Runnable() {
            public void run() {
                surface = s;
                stopCodec();
                needKey = true;
                if (s == null) return;
                listener.onTrouble();       // a fresh picture for the new surface
            }
        });
    }

    /** A complete frame from the network thread. */
    void frame(final Assembler.Frame f) {
        handler.post(new Runnable() {
            public void run() {
                accept(f);
            }
        });
    }

    /** Runs r once everything posted before it is done. */
    void whenIdle(Runnable r) {
        handler.post(r);
    }

    void release() {
        handler.post(new Runnable() {
            public void run() {
                stopCodec();
                thread.quitSafely();
            }
        });
    }

    private void accept(Assembler.Frame f) {
        int at = 0;
        if (f.key) {
            int n = Proto.u16(f.data, 0);
            if (2 + n > f.size) return;
            byte[] s = Arrays.copyOfRange(f.data, 2, 2 + n);
            at = 2 + n;
            if (codec == null || !Arrays.equals(s, setup)) {
                if (!start(s)) return;
            }
            needKey = false;
            waiting.clear();
        } else if (codec == null || needKey) {
            return;
        }
        if (!H264.toStartCodes(f.data, at, f.size)) {
            trouble("frame " + f.id + " is not H.264");
            return;
        }
        // How long the oldest frame has waited here, counting from when the decoder got going:
        // starting one takes a moment on some phones, and that's no reason to give up on it.
        double now = Connection.now(), oldest = now;
        if (!waiting.isEmpty()) oldest = waiting.peek().doneAt;
        for (Assembler.Frame x : inside.values()) oldest = Math.min(oldest, x.doneAt);
        oldest = Math.max(oldest, startedAt);
        if (now - oldest > GIVE_UP_MS) {
            try {
                codec.flush();          // what it holds is too old to show
                codec.start();
            } catch (IllegalStateException e) {
                restartLater();
                return;
            }
            free.clear();
            waiting.clear();
            inside.clear();
            starts.clear();
            freshStart();
            trouble("decoder " + Math.round(now - oldest) + " ms behind");
            return;
        }
        inWindow++;
        checkPace();
        starts.put(f, at);
        waiting.add(f);
        feed();
    }

    private void feed() {
        while (codec != null && !free.isEmpty() && !waiting.isEmpty()) {
            int index = free.poll();
            ByteBuffer in;
            try {
                in = codec.getInputBuffer(index);
            } catch (IllegalStateException e) {
                continue;                   // a buffer from before a flush: no longer ours
            }
            Assembler.Frame f = waiting.poll();
            Integer at = starts.remove(f);
            int from = at == null ? 0 : at, n = f.size - from;
            if (in == null || in.capacity() < n) {
                free.addFirst(index);
                waiting.clear();
                starts.clear();
                trouble("frame of " + n + " bytes doesn't fit the decoder");
                return;
            }
            in.clear();
            in.put(f.data, from, n);
            long t = ++pts * 1000;
            inside.put(t, f);
            try {
                codec.queueInputBuffer(index, 0, n, t, f.key ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0);
            } catch (IllegalStateException e) {
                Log.w(TAG, "decoder input", e);
                restartLater();
                return;
            }
        }
    }

    private final MediaCodec.Callback callback = new MediaCodec.Callback() {
        @Override
        public void onInputBufferAvailable(MediaCodec mc, int index) {
            if (mc != codec) return;
            free.add(index);
            feed();
        }

        @Override
        public void onOutputBufferAvailable(MediaCodec mc, int index, MediaCodec.BufferInfo info) {
            if (mc != codec) return;
            try {
                mc.releaseOutputBuffer(index, true);       // onto the screen at the next refresh
            } catch (IllegalStateException e) {
                return;
            }
            double now = Connection.now();
            outWindow++;
            Assembler.Frame f = inside.remove(info.presentationTimeUs);
            if (f != null) listener.onShown(f, now);
        }

        @Override
        public void onError(MediaCodec mc, MediaCodec.CodecException e) {
            Log.w(TAG, "decoder", e);
            if (mc == codec) restartLater();
        }

        @Override
        public void onOutputFormatChanged(MediaCodec mc, MediaFormat format) {
            int w = format.getInteger(MediaFormat.KEY_WIDTH), h = format.getInteger(MediaFormat.KEY_HEIGHT);
            if (format.containsKey("crop-right") && format.containsKey("crop-left")) {
                w = format.getInteger("crop-right") - format.getInteger("crop-left") + 1;
            }
            if (format.containsKey("crop-bottom") && format.containsKey("crop-top")) {
                h = format.getInteger("crop-bottom") - format.getInteger("crop-top") + 1;
            }
            if (w > 0 && h > 0 && (w != width || h != height)) {
                width = w;
                height = h;
                listener.onSize(w, h);
            }
        }
    };

    /** Every half second: is the decoder keeping up? Slow only if it stays behind for a second:
     *  one heavy key picture is no reason for a smaller picture. */
    private void checkPace() {
        double now = Connection.now();
        if (windowStart < 0) windowStart = now;
        if (now - windowStart < 500) return;
        for (java.util.Iterator<Assembler.Frame> it = inside.values().iterator(); it.hasNext(); ) {
            if (now - it.next().doneAt > 1000) it.remove();       // ones the decoder skipped
        }
        boolean behind = waiting.size() + inside.size() >= SLOW_AT && outWindow < inWindow * 0.9;
        strikes = behind ? strikes + 1 : 0;
        if (strikes >= 2) {
            strikes = 0;
            Log.i(TAG, "decoder behind: " + outWindow + " of " + inWindow + " frames out");
            listener.onSlow();
        }
        inWindow = outWindow = 0;
        windowStart = now;
    }

    /** The decoder (re)started: time and pace count from now. */
    private void freshStart() {
        startedAt = Connection.now();
        windowStart = startedAt;
        inWindow = outWindow = strikes = 0;
    }

    private void restartLater() {
        stopCodec();
        trouble("decoder failed");
    }

    private void trouble(String why) {
        Log.i(TAG, "needs a key picture: " + why);
        needKey = true;
        listener.onTrouble();
    }

    private boolean start(byte[] s) {
        stopCodec();
        List<byte[]> units = H264.setup(s, 0, s.length);
        if (units == null || surface == null || !surface.isValid()) return false;
        int[] wh = H264.size(units.get(0));
        int w = wh == null ? 1920 : wh[0], h = wh == null ? 1080 : wh[1];
        if (codecName == null) codecName = pickCodec();
        for (int attempt = 0; attempt < 2; attempt++) {
            MediaCodec mc = null;
            try {
                mc = codecName != null ? MediaCodec.createByCodecName(codecName) : MediaCodec.createDecoderByType(AVC);
                MediaFormat fmt = MediaFormat.createVideoFormat(AVC, w, h);
                fmt.setByteBuffer("csd-0", ByteBuffer.wrap(units.get(0)));
                fmt.setByteBuffer("csd-1", ByteBuffer.wrap(units.get(1)));
                fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, Math.max(w * h, 1 << 20));    // room for any key picture
                lowDelay(fmt, mc, vendorKeys);
                mc.setCallback(callback, handler);
                mc.configure(fmt, surface, null, 0);
                mc.start();
                codec = mc;
                setup = s;
                freshStart();
                if (w != width || h != height) {
                    width = w;
                    height = h;
                    listener.onSize(w, h);
                }
                Log.i(TAG, "decoder " + mc.getName() + " " + w + "x" + h + (vendorKeys ? "" : " (plain)"));
                return true;
            } catch (Exception e) {
                Log.w(TAG, "decoder start", e);
                if (mc != null) mc.release();
                vendorKeys = false;          // some decoders refuse the extra settings
            }
        }
        return false;
    }

    private void stopCodec() {
        if (codec != null) {
            try {
                codec.stop();
            } catch (IllegalStateException ignored) {
                // already stopped
            }
            codec.release();
            codec = null;
        }
        setup = null;
        free.clear();
        waiting.clear();
        inside.clear();
        starts.clear();
    }

    /** A hardware decoder, preferring one that says it has a low-delay mode. */
    private static String pickCodec() {
        String best = null;
        int bestScore = -1;
        for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (info.isEncoder()) continue;
            boolean avc = false;
            for (String t : info.getSupportedTypes()) avc |= t.equalsIgnoreCase(AVC);
            if (!avc) continue;
            String n = info.getName().toLowerCase();
            boolean software = n.startsWith("omx.google.") || n.startsWith("c2.android.") || n.contains(".sw.");
            if (Build.VERSION.SDK_INT >= 29) software = info.isSoftwareOnly();
            int score = software ? 0 : 2;
            if (Build.VERSION.SDK_INT >= 30) {
                try {
                    if (info.getCapabilitiesForType(AVC).isFeatureSupported(MediaCodecInfo.CodecCapabilities.FEATURE_LowLatency)) score++;
                } catch (IllegalArgumentException ignored) {
                    // no capabilities for this type
                }
            }
            if (score > bestScore) {
                bestScore = score;
                best = info.getName();
            }
        }
        return best;
    }

    private static void lowDelay(MediaFormat fmt, MediaCodec mc, boolean vendor) {
        if (Build.VERSION.SDK_INT >= 30) fmt.setInteger(MediaFormat.KEY_LOW_LATENCY, 1);
        fmt.setInteger(MediaFormat.KEY_PRIORITY, 0);              // real time
        if (!vendor) return;
        String n = mc.getName().toLowerCase();
        if (n.contains("qcom") || n.contains("qti")) {
            fmt.setInteger("vendor.qti-ext-dec-picture-order.enable", 1);
            fmt.setInteger("vendor.qti-ext-dec-low-latency.enable", 1);
        } else if (n.contains("exynos")) {
            fmt.setInteger("vendor.rtc-ext-dec-low-latency.enable", 1);
        } else if (n.contains("mtk") || n.contains("mediatek")) {
            fmt.setInteger("vendor.mtk.ext.dec.low-latency.enable", 1);
        } else if (n.contains("hisi") || n.contains("kirin")) {
            fmt.setInteger("vendor.hisi-ext-low-latency-video-dec.video-scene-for-low-latency-req", 1);
            fmt.setInteger("vendor.hisi-ext-low-latency-video-dec.video-scene-for-low-latency-rdy", -1);
        }
    }
}
