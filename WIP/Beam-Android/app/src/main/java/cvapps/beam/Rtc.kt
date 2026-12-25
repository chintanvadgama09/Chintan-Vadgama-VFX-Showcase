package cvapps.beam

import android.content.Context
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioTrack
import org.webrtc.CandidatePairChangeEvent
import org.webrtc.DataChannel
import org.webrtc.EglBase
import org.webrtc.HardwareVideoEncoderFactory
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SoftwareVideoEncoderFactory
import org.webrtc.VideoCodecInfo
import org.webrtc.VideoEncoder
import org.webrtc.VideoEncoderFactory
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import java.util.concurrent.Executors

/** Google's WebRTC, driven by Beam's page. The page does the thinking (signalling, quality, numbers).
 *  This part sends what a web page can't get at on Android: the screen and the phone's sound. */
object Rtc {
    // These calls can wait on WebRTC's own threads, so none of them run on the main one
    private val work = Executors.newSingleThreadExecutor { Thread(it, "beam-rtc") }
    private val main = Handler(Looper.getMainLooper())
    private var factory: PeerConnectionFactory? = null
    private lateinit var egl: EglBase
    private val links = HashMap<String, Link>()
    private val caps = HashMap<String, Capture>()
    private var count = 0

    /** Tells the page something happened */
    var emit: (String, JSONObject) -> Unit = { _, _ -> }

    private class Link(val pc: PeerConnection) { val tx = ArrayList<RtpTransceiver>() }
    class Capture(val id: String, val screen: ScreenSource, val video: VideoTrack, val audio: AudioTrack?, private val free: () -> Unit) {
        fun stop() { screen.stop(); SoundSource.close(id); free() }
    }

    private fun ready(ctx: Context): PeerConnectionFactory = factory ?: run {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(ctx.applicationContext).createInitializationOptions())
        egl = EglBase.create()
        val adm = JavaAudioDeviceModule.builder(ctx.applicationContext)
            .setInputSampleRate(SoundSource.RATE).setUseStereoInput(true)
            .setUseHardwareAcousticEchoCanceler(false).setUseHardwareNoiseSuppressor(false)
            .setAudioBufferCallback { buf, _, channels, _, _, _ -> SoundSource.fill(buf, channels) }
            .createAudioDeviceModule()
        adm.setAudioRecordEnabled(false) // never the microphone: the phone's own sound comes in through the callback
        val f = PeerConnectionFactory.builder().setAudioDeviceModule(adm).setVideoEncoderFactory(Encoders(egl.eglBaseContext)).createPeerConnectionFactory()
        factory = f
        f
    }

    /** The phone's video chip does the work. The processor only steps in, with the lightest format, when there is no chip for it. */
    private class Encoders(ctx: EglBase.Context) : VideoEncoderFactory {
        private val chip = HardwareVideoEncoderFactory(ctx, true, true)
        private val soft = SoftwareVideoEncoderFactory()
        private val softList = soft.supportedCodecs.filter { it.name == "VP8" }
        override fun getSupportedCodecs(): Array<VideoCodecInfo> = LinkedHashSet(chip.supportedCodecs.toList() + softList).toTypedArray()
        override fun createEncoder(info: VideoCodecInfo): VideoEncoder? = chip.createEncoder(info) ?: soft.createEncoder(info)
    }

    // ---------------------------------------------------------------- capture
    fun capture(ctx: Context, p: MediaProjection, o: JSONObject, done: (Capture, JSONObject) -> Unit, failed: (String) -> Unit) = work.execute {
        try {
            val f = ready(ctx)
            val id = "c" + ++count
            val source = f.createVideoSource(!o.optBoolean("motion", true))
            val video = f.createVideoTrack("v$id", source)
            val screen = ScreenSource(ctx, p, egl.eglBaseContext, source, o.optInt("long"), o.optInt("short"), o.optInt("fps", 60)) { w, h ->
                send("track", JSONObject().put("id", id).put("ev", "size").put("w", w).put("h", h))
            }
            var audio: AudioTrack? = null
            var asrc: org.webrtc.AudioSource? = null
            if (o.optBoolean("audio") && SoundSource.open(id, p)) {
                val c = MediaConstraints() // it's a movie, not a voice: leave the sound alone
                listOf("googEchoCancellation", "googAutoGainControl", "googNoiseSuppression", "googHighpassFilter").forEach { c.mandatory.add(MediaConstraints.KeyValuePair(it, "false")) }
                asrc = f.createAudioSource(c)
                audio = f.createAudioTrack("a$id", asrc)
            }
            screen.start()
            val cap = Capture(id, screen, video, audio) { video.dispose(); audio?.dispose(); source.dispose(); asrc?.dispose() }
            caps[id] = cap
            val r = JSONObject().put("id", id).put("w", screen.width).put("h", screen.height).put("audio", audio != null)
            main.post { done(cap, r) }
        } catch (e: Throwable) {
            android.util.Log.e("beam", "capture", e)
            main.post { failed(e.message ?: "unknown") }
        }
    }

    fun drop(id: String) = work.execute {
        val c = caps.remove(id) ?: return@execute
        links.values.forEach { l -> l.tx.forEach { t -> val k = t.sender.track(); if (k != null && (k.id() == "v$id" || k.id() == "a$id")) t.sender.setTrack(null, false) } }
        c.stop()
    }

    fun track(a: JSONObject, reply: (Any?) -> Unit) = work.execute {
        val c = caps[a.optString("id")]
        when (a.optString("op")) {
            "enable" -> c?.video?.setEnabled(a.optBoolean("on"))
            "gain" -> SoundSource.volume(a.optDouble("v", 1.0).toFloat())
            "size" -> c?.screen?.limit(a.optInt("long"), a.optInt("short"), a.optInt("fps", 60))
        }
        reply(c?.let { JSONObject().put("w", it.screen.width).put("h", it.screen.height) })
    }

    // ---------------------------------------------------------------- connections
    private fun send(name: String, o: JSONObject) { main.post { emit(name, o) } }

    fun link(ctx: Context, a: JSONObject, reply: (Any?) -> Unit, fail: (String) -> Unit) = work.execute {
        try { step(ctx, a, reply, fail) } catch (e: Throwable) { android.util.Log.w("beam", "link " + a.optString("op"), e); fail(e.message ?: "error") }
    }

    private fun step(ctx: Context, a: JSONObject, reply: (Any?) -> Unit, fail: (String) -> Unit) {
        val id = a.getString("id")
        val op = a.getString("op")
        if (op == "new") { links[id] = Link(open(ctx, id, a.getJSONObject("cfg"))); reply(true); return }
        val l = links[id]
        if (l == null) { if (op == "close") reply(true) else fail("closed"); return }
        when (op) {
            "add" -> {
                val video = a.getString("kind") == "video"
                val e = RtpParameters.Encoding("", true, null).also { shape(it, a.optJSONObject("enc")) }
                val init = RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_ONLY, emptyList(), listOf(e))
                val t = l.pc.addTransceiver(if (video) MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO else MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO, init)
                l.tx.add(t)
                find(a.optString("track"))?.let { t.sender.setTrack(it, false) }
                reply(true)
            }
            "offer" -> {
                if (a.optBoolean("restart")) l.pc.restartIce()
                l.pc.createOffer(sdp({ d -> reply(d!!.description) }, fail), MediaConstraints())
            }
            "local" -> l.pc.setLocalDescription(sdp({ work.execute { reply(JSONArray(l.tx.map { if (links[id] === l) it.mid else null })) } }, fail), SessionDescription(SessionDescription.Type.OFFER, a.getString("sdp")))
            "remote" -> l.pc.setRemoteDescription(sdp({ reply(true) }, fail), SessionDescription(SessionDescription.Type.ANSWER, a.getString("sdp")))
            "ice" -> { val c = a.getJSONObject("c"); reply(l.pc.addIceCandidate(IceCandidate(c.optString("sdpMid"), c.optInt("sdpMLineIndex"), c.optString("candidate")))) }
            "params" -> {
                val s = l.tx[a.getInt("n")].sender
                val p = s.parameters
                p.encodings.firstOrNull()?.let { shape(it, a.optJSONObject("enc")) }
                when (a.optString("deg")) {
                    "maintain-resolution" -> p.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_RESOLUTION
                    "maintain-framerate" -> p.degradationPreference = RtpParameters.DegradationPreference.MAINTAIN_FRAMERATE
                    "balanced" -> p.degradationPreference = RtpParameters.DegradationPreference.BALANCED
                }
                reply(s.setParameters(p))
            }
            "track" -> reply(l.tx[a.getInt("n")].sender.setTrack(find(a.optString("track")), false))
            "stats" -> l.pc.getStats { r ->
                val out = JSONArray()
                r.statsMap.values.forEach { s -> if (s.type in STATS) out.put(JSONObject().put("id", s.id).put("type", s.type).also { o -> s.members.forEach { (k, v) -> value(v)?.let { o.put(k, it) } } }) }
                reply(out)
            }
            "close" -> { links.remove(id); l.pc.dispose(); reply(true) }
            else -> fail("unknown: $op")
        }
    }

    private val STATS = setOf("outbound-rtp", "remote-inbound-rtp", "transport", "candidate-pair", "local-candidate", "remote-candidate", "codec")
    private fun value(v: Any?): Any? = when (v) {
        is String, is Boolean, is Int, is Long -> v
        is Double -> if (v.isNaN() || v.isInfinite()) null else v
        is Number -> v.toLong() // big numbers come as BigInteger
        else -> null
    }

    private fun find(id: String): MediaStreamTrack? = caps.values.firstNotNullOfOrNull { c -> if (id == "v" + c.id) c.video else if (id == "a" + c.id) c.audio else null }

    private fun shape(e: RtpParameters.Encoding, o: JSONObject?) {
        if (o == null) return
        if (o.has("maxBitrate")) e.maxBitrateBps = o.getInt("maxBitrate")
        if (o.has("maxFramerate")) e.maxFramerate = o.getInt("maxFramerate")
        if (o.has("scaleResolutionDownBy")) e.scaleResolutionDownBy = o.getDouble("scaleResolutionDownBy").coerceAtLeast(1.0)
        if (o.optString("priority") == "high") { e.bitratePriority = 2.0; e.networkPriority = 3 }
    }

    private fun open(ctx: Context, id: String, cfg: JSONObject): PeerConnection {
        val servers = ArrayList<PeerConnection.IceServer>()
        val l = cfg.optJSONArray("iceServers") ?: JSONArray()
        for (i in 0 until l.length()) {
            val s = l.getJSONObject(i)
            val urls = when (val u = s.opt("urls")) { is JSONArray -> List(u.length()) { u.getString(it) }; is String -> listOf(u); else -> continue }
            servers += PeerConnection.IceServer.builder(urls).setUsername(s.optString("username")).setPassword(s.optString("credential")).createIceServer()
        }
        val c = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY // Wi-Fi to mobile data without a break
            if (cfg.optString("iceTransportPolicy") == "relay") iceTransportsType = PeerConnection.IceTransportsType.RELAY
        }
        return ready(ctx).createPeerConnection(c, object : PeerConnection.Observer {
            override fun onIceCandidate(k: IceCandidate) = send("pc", JSONObject().put("id", id).put("ev", "ice").put("c", JSONObject().put("candidate", k.sdp).put("sdpMid", k.sdpMid).put("sdpMLineIndex", k.sdpMLineIndex)))
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState) = send("pc", JSONObject().put("id", id).put("ev", "state").put("s", s.name.lowercase()))
            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onStandardizedIceConnectionChange(s: PeerConnection.IceConnectionState) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}
            override fun onIceCandidatesRemoved(l: Array<out IceCandidate>) {}
            override fun onSelectedCandidatePairChanged(e: CandidatePairChangeEvent) {}
            override fun onAddStream(s: MediaStream) {}
            override fun onRemoveStream(s: MediaStream) {}
            override fun onDataChannel(d: DataChannel) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver, s: Array<out MediaStream>) {}
        }) ?: error("no connection")
    }

    private fun sdp(ok: (SessionDescription?) -> Unit, bad: (String) -> Unit) = object : SdpObserver {
        override fun onCreateSuccess(d: SessionDescription) = ok(d)
        override fun onSetSuccess() = ok(null)
        override fun onCreateFailure(e: String?) = bad(e ?: "sdp")
        override fun onSetFailure(e: String?) = bad(e ?: "sdp")
    }

    /** The page went away: so did everything it was connected to */
    fun reset() = work.execute {
        links.values.forEach { it.pc.dispose() }
        links.clear()
    }
}
