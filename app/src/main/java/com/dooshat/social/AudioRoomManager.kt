package com.dooshat.social

import android.content.Context
import android.media.AudioManager
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import org.webrtc.*

/** Mesh audio room: one peer connection per other active room session. */
internal class AudioRoomManager(
    context: Context,
    private val db: FirebaseFirestore,
    private val roomId: String,
    private val sessionId: String,
    private val uid: String,
    private val onStatus: (String) -> Unit,
    private val onSpeaking: (Boolean) -> Unit = {},
    private val onPing: (Int?) -> Unit = {},
    private val onConnectionChanged: (Boolean) -> Unit = {}
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val peers = linkedMapOf<String, PeerState>()
    private val connectedPeers = mutableSetOf<String>()
    private var rosterListener: ListenerRegistration? = null
    private var localTrack: AudioTrack? = null
    private var source: AudioSource? = null
    private var factory: PeerConnectionFactory? = null
    private var muted = false
    private var speaker = true
    private var released = false
    private var meterConnection: PeerConnection? = null
    private val speakingHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var speakingPollStarted = false
    private var lastSpeaking = false
    private var speakingSampleId = 0
    private var speechAboveSince = 0L
    private var speechBelowSince = 0L
    private var smoothedSpeechLevel = 0.0
    private var lastPingMs: Int? = null
    private var lastPingUpdateAt = 0L
    private var serverPingInFlight = false
    private var iceServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
    )
    private val previousAudioEnergy = mutableMapOf<String, Pair<Double, Double>>()
    private val speakingPoll = object : Runnable {
        override fun run() {
            if (released) return
            val sample = ++speakingSampleId
            if (muted) {
                previousAudioEnergy.clear()
                speechAboveSince = 0L
                speechBelowSince = 0L
                setSpeakingState(false)
            } else {
                // A dedicated, unsignalled local PeerConnection keeps microphone-level
                // statistics available even when the user is the only person in the room.
                meterConnection?.getStats { report ->
                    if (released || muted || sample != speakingSampleId) return@getStats
                    var level = 0.0
                    report.statsMap.values.forEach { stat ->
                        if (stat.type == "media-source" &&
                            (stat.members["kind"] == null || stat.members["kind"] == "audio")) {
                            val direct = (stat.members["audioLevel"] as? Number)?.toDouble()
                            if (direct != null && direct.isFinite()) level = maxOf(level, direct)
                        }
                        if (stat.type == "outbound-rtp" &&
                            (stat.members["kind"] == "audio" || stat.members["mediaType"] == "audio")) {
                            val energy = (stat.members["totalAudioEnergy"] as? Number)?.toDouble()
                            val duration = (stat.members["totalSamplesDuration"] as? Number)?.toDouble()
                            if (energy != null && duration != null) {
                                val key = "local-meter:${stat.id}"
                                val previous = previousAudioEnergy.put(key, energy to duration)
                                if (previous != null) {
                                    val deltaEnergy = energy - previous.first
                                    val deltaDuration = duration - previous.second
                                    if (deltaEnergy >= 0.0 && deltaDuration > 0.0) {
                                        level = maxOf(level, kotlin.math.sqrt(deltaEnergy / deltaDuration))
                                    }
                                }
                            }
                        }
                    }
                    // Smooth WebRTC's microphone level and use separate on/off thresholds.
                    // The longer release hold bridges normal pauses between spoken words.
                    smoothedSpeechLevel = (smoothedSpeechLevel * 0.62) + (level * 0.38)
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (smoothedSpeechLevel >= 0.018) {
                        speechBelowSince = 0L
                        if (speechAboveSince == 0L) speechAboveSince = now
                        if (!lastSpeaking && now - speechAboveSince >= 150L) setSpeakingState(true)
                    } else if (smoothedSpeechLevel <= 0.008) {
                        speechAboveSince = 0L
                        if (speechBelowSince == 0L) speechBelowSince = now
                        if (lastSpeaking && now - speechBelowSince >= 650L) setSpeakingState(false)
                    } else {
                        speechAboveSince = 0L
                        speechBelowSince = 0L
                    }
                }
            }

            val connected = peers.values.firstOrNull { it.remoteSession in connectedPeers }
            val now = android.os.SystemClock.elapsedRealtime()
            if (connected == null) {
                // A solo participant still gets a personal network-latency reading:
                // measure a server-only Firestore round trip instead of waiting for a peer.
                if (!serverPingInFlight && now - lastPingUpdateAt >= 2500L) {
                    serverPingInFlight = true
                    val startedAt = android.os.SystemClock.elapsedRealtime()
                    db.collection(StudyRoomProtocol.ROOMS).document(roomId)
                        .get(com.google.firebase.firestore.Source.SERVER)
                        .addOnSuccessListener {
                            serverPingInFlight = false
                            if (!released) {
                                val measured = (android.os.SystemClock.elapsedRealtime() - startedAt).toInt().coerceAtLeast(1)
                                lastPingMs = measured
                                lastPingUpdateAt = android.os.SystemClock.elapsedRealtime()
                                onPing(measured)
                            }
                        }
                        .addOnFailureListener {
                            serverPingInFlight = false
                            if (!released) {
                                lastPingMs = null
                                lastPingUpdateAt = android.os.SystemClock.elapsedRealtime()
                                onPing(null)
                            }
                        }
                }
            } else if (now - lastPingUpdateAt >= 900L) {
                connected.pc.getStats { report ->
                    // Ping stats are asynchronous; do not discard them just because
                    // the next microphone sample has already been scheduled.
                    if (released) return@getStats
                    val stats = report.statsMap.values
                    val selectedPairIds = stats.filter { it.type == "transport" }
                        .mapNotNull { it.members["selectedCandidatePairId"] as? String }.toSet()
                    val pairs = stats.filter { it.type == "candidate-pair" && it.members["state"] == "succeeded" }
                    val preferred = pairs.filter { it.id in selectedPairIds }
                    val candidates = if (preferred.isNotEmpty()) preferred else pairs.filter {
                        it.members["selected"] == true || it.members["nominated"] == true ||
                            ((it.members["bytesSent"] as? Number)?.toLong() ?: 0L) > 0L
                    }
                    val rtts = candidates.mapNotNull { (it.members["currentRoundTripTime"] as? Number)?.toDouble() }
                        .filter { it >= 0.0 && it.isFinite() }
                    val ping = rtts.minOfOrNull { (it * 1000.0).toInt() }
                    if (ping != lastPingMs) {
                        lastPingMs = ping
                        onPing(ping)
                    }
                    lastPingUpdateAt = android.os.SystemClock.elapsedRealtime()
                }
            }
            speakingHandler.postDelayed(this, 120L)
        }
    }

    private fun setSpeakingState(value: Boolean) {
        if (value == lastSpeaking) return
        lastSpeaking = value
        onSpeaking(value)
    }

    private data class PeerState(
        val remoteSession: String,
        val remoteUid: String,
        val ref: com.google.firebase.firestore.DocumentReference,
        val pc: PeerConnection,
        var isOfferer: Boolean,
        var remoteDescriptionSet: Boolean = false,
        var offerApplied: Boolean = false,
        var answerApplied: Boolean = false,
        val pendingRemote: MutableList<IceCandidate> = mutableListOf(),
        val pendingLocal: MutableList<IceCandidate> = mutableListOf(),
        var docReady: Boolean = false,
        val seenCandidates: MutableSet<String> = mutableSetOf(),
        var docListener: ListenerRegistration? = null,
        var candidateListener: ListenerRegistration? = null
    )

    companion object {
        // Credential-scoped Metered key: it can retrieve only this TURN credential's ICE server array.
        private const val METERED_TURN_API_KEY = BuildConfig.METERED_TURN_API_KEY
        @Volatile private var initialized = false
        @Synchronized private fun init(context: Context) {
            if (initialized) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
            )
            initialized = true
        }
    }

    fun start(): Boolean {
        try {
            init(app)
            factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
            source = factory!!.createAudioSource(MediaConstraints())
            localTrack = factory!!.createAudioTrack("dooshat-room-audio-$sessionId", source)
            localTrack?.setEnabled(true)
            // Keep local mic metering alive even with zero remote participants.
            meterConnection = factory!!.createPeerConnection(
                PeerConnection.RTCConfiguration(emptyList()),
                PeerObserver("__local_meter__")
            )
            localTrack?.let { meterConnection?.addTrack(it, listOf("dooshat-room-meter-$sessionId")) }
            // Set a local-only offer so WebRTC starts exposing the microphone source level
            // before another participant arrives. No SDP or media is sent to Firestore.
            meterConnection?.createOffer(observer(
                onCreate = { offer ->
                    meterConnection?.setLocalDescription(
                        observer(onSet = {}, onFailure = { android.util.Log.w("DOOSHAT_VAD", it) }),
                        offer
                    )
                },
                onFailure = { android.util.Log.w("DOOSHAT_VAD", it) }
            ), MediaConstraints())
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            audio.isSpeakerphoneOn = speaker
            onStatus("جاري تجهيز اتصال الصوت الآمن…")
            Thread {
                val fetched = fetchMeteredIceServers()
                speakingHandler.post {
                    if (released) return@post
                    if (fetched.isNotEmpty()) {
                        iceServers = fetched
                        onStatus("تم تجهيز STUN وTURN — في انتظار المشاركين")
                    } else {
                        onStatus("تعذر جلب TURN؛ سنحاول الاتصال المباشر مؤقتًا")
                    }
                    attachRosterListener()
                }
            }.start()
            if (!speakingPollStarted) {
                speakingPollStarted = true
                speakingHandler.post(speakingPoll)
            }
            return true
        } catch (e: Exception) {
            onStatus("تعذر تشغيل WebRTC: ${e.localizedMessage ?: e.javaClass.simpleName}")
            release()
            return false
        }
    }

    private fun attachRosterListener() {
        if (released || rosterListener != null) return
        rosterListener = db.collection("studyRooms").document(roomId)
            .collection("participants").addSnapshotListener { snap, error ->
                if (error != null) { onStatus("مشكلة في تحديث المشاركين: ${error.localizedMessage}"); return@addSnapshotListener }
                val active = snap?.documents.orEmpty()
                    .filter { it.getString("uid") != uid && it.getString("state") != "left" }
                    .mapNotNull { doc ->
                        val remoteSession = doc.getString("sessionId") ?: return@mapNotNull null
                        val remoteUid = doc.getString("uid") ?: return@mapNotNull null
                        remoteSession to remoteUid
                    }.toMap()
                (peers.keys - active.keys).forEach { removePeer(it) }
                active.forEach { (remoteSession, remoteUid) -> ensurePeer(remoteSession, remoteUid) }
                if (active.isEmpty()) onStatus("الميكروفون شغال والمكالمة مفتوحة — في انتظار مشارك ينضم")
            }
    }

    private fun fetchMeteredIceServers(): List<PeerConnection.IceServer> {
        if (METERED_TURN_API_KEY.isBlank()) return emptyList()
        val connection = (java.net.URL(
            "https://dooshat-voice.metered.live/api/v1/turn/credentials?apiKey=$METERED_TURN_API_KEY"
        ).openConnection() as java.net.HttpURLConnection)
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 12000
            connection.readTimeout = 12000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) return emptyList()
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val array = org.json.JSONArray(body)
            val result = mutableListOf<PeerConnection.IceServer>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val username = item.optString("username", "")
                val credential = item.optString("credential", "")
                val urlsValue = item.opt("urls")
                val urls = when (urlsValue) {
                    is String -> listOf(urlsValue)
                    is org.json.JSONArray -> (0 until urlsValue.length()).mapNotNull { urlsValue.optString(it).takeIf(String::isNotBlank) }
                    else -> emptyList()
                }
                urls.filter(String::isNotBlank).forEach { url ->
                    val builder = PeerConnection.IceServer.builder(url)
                    if (username.isNotBlank()) builder.setUsername(username)
                    if (credential.isNotBlank()) builder.setPassword(credential)
                    result.add(builder.createIceServer())
                }
            }
            result
        } catch (e: Exception) {
            android.util.Log.w("DOOSHAT-TURN", "Could not load Metered ICE servers", e)
            emptyList()
        } finally {
            connection.disconnect()
        }
    }

    private fun ensurePeer(remote: String, remoteUid: String) {
        if (released || peers.containsKey(remote)) return
        val pairId = listOf(sessionId, remote).sorted().joinToString("_")
        val ref = db.collection("studyRooms").document(roomId).collection("peers").document(pairId)
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        val isOfferer = sessionId < remote
        val pc = factory?.createPeerConnection(config, PeerObserver(remote)) ?: run {
            onStatus("تعذر إنشاء اتصال صوتي مع أحد المشاركين"); return
        }
        localTrack?.let { pc.addTrack(it, listOf("dooshat-room-$sessionId")) }
        val state = PeerState(remote, remoteUid, ref, pc, isOfferer)
        peers[remote] = state
        state.docListener = ref.addSnapshotListener { snap, error ->
            if (error != null || snap == null) return@addSnapshotListener
            val data = snap.data ?: return@addSnapshotListener
            state.docReady = true
            attachCandidateListener(state)
            val offer = data["offerSdp"] as? String
            val answer = data["answerSdp"] as? String
            if (!state.isOfferer && !offer.isNullOrBlank() && !state.offerApplied) {
                state.offerApplied = true
                pc.setRemoteDescription(observer(
                    onSet = {
                        state.remoteDescriptionSet = true
                        flushCandidates(state)
                        createAnswer(state)
                    },
                    onFailure = { onStatus("تعذر استقبال عرض الاتصال: $it") }
                ), SessionDescription(SessionDescription.Type.OFFER, offer))
            } else if (state.isOfferer && !answer.isNullOrBlank() && !state.answerApplied) {
                state.answerApplied = true
                pc.setRemoteDescription(observer(
                    onSet = { state.remoteDescriptionSet = true; flushCandidates(state) },
                    onFailure = { onStatus("تعذر تفعيل رد الاتصال: $it") }
                ), SessionDescription(SessionDescription.Type.ANSWER, answer))
            }
        }
        if (state.isOfferer) createOffer(state)
    }

    private fun attachCandidateListener(state: PeerState) {
        if (state.candidateListener != null) return
        val collection = if (state.isOfferer) "calleeCandidates" else "callerCandidates"
        state.candidateListener = state.ref.collection(collection).addSnapshotListener { snap, error ->
            if (error != null || snap == null) return@addSnapshotListener
            snap.documentChanges.forEach { change ->
                if (change.type != com.google.firebase.firestore.DocumentChange.Type.ADDED ||
                    !state.seenCandidates.add(change.document.id)) return@forEach
                val d = change.document
                val candidate = IceCandidate(d.getString("sdpMid") ?: "0",
                    (d.getLong("sdpMLineIndex") ?: 0L).toInt(), d.getString("candidate") ?: return@forEach)
                if (state.remoteDescriptionSet) state.pc.addIceCandidate(candidate) else state.pendingRemote.add(candidate)
            }
        }
    }
 
    private fun createOffer(state: PeerState) {
        state.pc.createOffer(observer(
            onCreate = { offer ->
                state.pc.setLocalDescription(observer(onSet = {
                    state.ref.set(mapOf(
                        "offerSessionId" to sessionId,
                        "answerSessionId" to state.remoteSession,
                        "offerUid" to uid,
                        "answerUid" to state.remoteUid,
                        "offerSdp" to offer.description,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )).addOnSuccessListener {
                        state.docReady = true
                        flushLocalCandidates(state)
                    }.addOnFailureListener { onStatus("تعذر إرسال عرض الصوت: ${it.localizedMessage}") }
                }, onFailure = { onStatus("تعذر تجهيز عرض الصوت: $it") }), offer)
            },
            onFailure = { onStatus("تعذر إنشاء عرض الصوت: $it") }
        ), MediaConstraints())
    }

    private fun createAnswer(state: PeerState) {
        state.pc.createAnswer(observer(
            onCreate = { answer ->
                state.pc.setLocalDescription(observer(onSet = {
                    state.docReady = true
                    state.ref.update(mapOf(
                        "answerSdp" to answer.description,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )).addOnSuccessListener { flushLocalCandidates(state) }
                        .addOnFailureListener { onStatus("تعذر إرسال رد الصوت: ${it.localizedMessage}") }
                }, onFailure = { onStatus("تعذر تجهيز رد الصوت: $it") }), answer)
            },
            onFailure = { onStatus("تعذر إنشاء رد الصوت: $it") }
        ), MediaConstraints())
    }

    private fun observer(
        onCreate: (SessionDescription) -> Unit = {},
        onSet: () -> Unit = {},
        onFailure: (String) -> Unit
    ) = object : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) { if (desc != null) onCreate(desc) else onFailure("وصف فارغ") }
        override fun onSetSuccess() = onSet()
        override fun onCreateFailure(error: String?) = onFailure(error ?: "خطأ غير معروف")
        override fun onSetFailure(error: String?) = onFailure(error ?: "خطأ غير معروف")
    }

    private fun flushCandidates(state: PeerState) {
        if (!state.remoteDescriptionSet) return
        state.pendingRemote.forEach { state.pc.addIceCandidate(it) }
        state.pendingRemote.clear()
    }

    private fun writeLocalCandidate(remote: String, candidate: IceCandidate?) {
        if (candidate == null || released) return
        val state = peers[remote] ?: return
        if (!state.docReady) { state.pendingLocal.add(candidate); return }
        writeCandidate(state, candidate)
    }

    private fun flushLocalCandidates(state: PeerState) {
        if (!state.docReady) return
        state.pendingLocal.toList().forEach { writeCandidate(state, it) }
        state.pendingLocal.clear()
    }

    private fun writeCandidate(state: PeerState, candidate: IceCandidate) {
        val collection = if (state.isOfferer) "callerCandidates" else "calleeCandidates"
        state.ref.collection(collection).add(mapOf(
            "uid" to uid, "sessionId" to sessionId, "candidate" to candidate.sdp,
            "sdpMid" to (candidate.sdpMid ?: "0"), "sdpMLineIndex" to candidate.sdpMLineIndex
        )).addOnFailureListener { onStatus("تعذر إرسال بيانات الاتصال: ${it.localizedMessage}") }
    }

    private inner class PeerObserver(private val remote: String) : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate?) = writeLocalCandidate(remote, candidate)
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
            if (remote == "__local_meter__" || released) return
            val connected = state == PeerConnection.IceConnectionState.CONNECTED ||
                state == PeerConnection.IceConnectionState.COMPLETED
            if (connected) connectedPeers.add(remote) else connectedPeers.remove(remote)
            onConnectionChanged(connectedPeers.isNotEmpty())
            if (connected) onStatus("اتصال صوتي نشط مع مشارك")
            else if (state == PeerConnection.IceConnectionState.FAILED) onStatus("تعذر الاتصال بأحد المشاركين؛ راجع الشبكة أو بيانات TURN")
            else if (state == PeerConnection.IceConnectionState.DISCONNECTED) onStatus("الاتصال ضعيف، بنحاول نرجعه")
        }
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
        override fun onAddStream(stream: MediaStream?) {}
        override fun onRemoveStream(stream: MediaStream?) {}
        override fun onDataChannel(channel: DataChannel?) {}
        override fun onRenegotiationNeeded() {}
        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track() as? AudioTrack
            track?.setEnabled(true)
            if (track != null) onStatus("تم استقبال مسار صوت من مشارك")
        }
        override fun onTrack(transceiver: RtpTransceiver?) {
            val track = transceiver?.receiver?.track() as? AudioTrack
            track?.setEnabled(true)
            if (track != null) onStatus("تم استقبال مسار صوت من مشارك")
        }
    }

    fun setMuted(value: Boolean) {
        muted = value
        localTrack?.setEnabled(!value)
        if (value) {
            speechAboveSince = 0L
            speechBelowSince = 0L
            smoothedSpeechLevel = 0.0
            if (lastSpeaking) {
                lastSpeaking = false
                onSpeaking(false)
            }
        }
    }
    fun isMuted() = muted
    fun setSpeakerEnabled(value: Boolean) { speaker = value; audio.isSpeakerphoneOn = value }

    private fun removePeer(remote: String) {
        peers.remove(remote)?.let { p ->
            connectedPeers.remove(remote)
            onConnectionChanged(connectedPeers.isNotEmpty())
            p.docListener?.remove(); p.candidateListener?.remove()
            try { p.pc.close(); p.pc.dispose() } catch (_: Exception) {}
        }
    }

    fun release() {
        if (released) return
        released = true
        speakingHandler.removeCallbacks(speakingPoll)
        if (lastSpeaking) onSpeaking(false)
        lastSpeaking = false
        speechAboveSince = 0L
        speechBelowSince = 0L
        onPing(null)
        rosterListener?.remove(); rosterListener = null
        peers.keys.toList().forEach { removePeer(it) }
        connectedPeers.clear()
        onConnectionChanged(false)
        try { meterConnection?.close(); meterConnection?.dispose() } catch (_: Exception) {}
        meterConnection = null
        try { localTrack?.dispose(); source?.dispose(); factory?.dispose() } catch (_: Exception) {}
        localTrack = null; source = null; factory = null
        audio.mode = AudioManager.MODE_NORMAL
        audio.isSpeakerphoneOn = false
    }

}
