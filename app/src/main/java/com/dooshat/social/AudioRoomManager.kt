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
    private val onPing: (Int?) -> Unit = {}
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val peers = linkedMapOf<String, PeerState>()
    private var rosterListener: ListenerRegistration? = null
    private var localTrack: AudioTrack? = null
    private var source: AudioSource? = null
    private var factory: PeerConnectionFactory? = null
    private var muted = true
    private var speaker = true
    private var released = false
    private val speakingHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var speakingPollStarted = false
    private var lastSpeaking = false
    private var speakingSampleId = 0
    private var lastPingMs: Int? = null
    private var lastPingUpdateAt = 0L
    private val previousAudioEnergy = mutableMapOf<String, Pair<Double, Double>>()
    private val speakingPoll = object : Runnable {
        override fun run() {
            if (released) return
            if (muted || peers.isEmpty()) {
                previousAudioEnergy.clear()
                setSpeakingState(false)
                speakingHandler.postDelayed(this, 220)
                return
            }

            // Sample every active sender. audioLevel is preferred when the WebRTC
            // implementation exposes it; outbound totalAudioEnergy deltas are the
            // fallback because outbound-rtp commonly has no audioLevel field.
            val sample = ++speakingSampleId
            val activePeers = peers.values.toList()
            var pending = activePeers.size
            var peakLevel = 0.0
            activePeers.forEach { peer ->
                peer.pc.getStats { report ->
                    if (released || muted || sample != speakingSampleId) return@getStats
                    var peerLevel = 0.0
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastPingUpdateAt >= 900L) {
                        val rtts = report.statsMap.values
                            .filter { stat ->
                                stat.type == "candidate-pair" &&
                                    stat.members["state"] == "succeeded" &&
                                    (stat.members["selected"] == true || stat.members["nominated"] == true)
                            }
                            .mapNotNull { (it.members["currentRoundTripTime"] as? Number)?.toDouble() }
                            .filter { it >= 0.0 && it.isFinite() }
                        val ping = rtts.minOfOrNull { (it * 1000.0).toInt() }
                        if (ping != lastPingMs) {
                            lastPingMs = ping
                            onPing(ping)
                        }
                        lastPingUpdateAt = now
                    }
                    report.statsMap.values.forEach { stat ->
                        if (stat.type == "media-source" &&
                            (stat.members["kind"] == null || stat.members["kind"] == "audio")) {
                            val direct = (stat.members["audioLevel"] as? Number)?.toDouble()
                            if (direct != null) peerLevel = maxOf(peerLevel, direct)
                        }
                        if (stat.type == "outbound-rtp" &&
                            (stat.members["kind"] == "audio" || stat.members["mediaType"] == "audio")) {
                            val energy = (stat.members["totalAudioEnergy"] as? Number)?.toDouble()
                            val duration = (stat.members["totalSamplesDuration"] as? Number)?.toDouble()
                            if (energy != null && duration != null) {
                                val key = "${peer.remoteSession}:${stat.id}"
                                val previous = previousAudioEnergy.put(key, energy to duration)
                                if (previous != null) {
                                    val deltaEnergy = energy - previous.first
                                    val deltaDuration = duration - previous.second
                                    if (deltaEnergy >= 0.0 && deltaDuration > 0.0) {
                                        peerLevel = maxOf(peerLevel, kotlin.math.sqrt(deltaEnergy / deltaDuration))
                                    }
                                }
                            }
                        }
                    }
                    peakLevel = maxOf(peakLevel, peerLevel)
                    pending--
                    if (pending == 0 && sample == speakingSampleId && !released && !muted) {
                        setSpeakingState(peakLevel >= 0.025)
                    }
                }
            }
            speakingHandler.postDelayed(this, 220)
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
        @Volatile private var initialized = false
        @Synchronized private fun init(context: Context) {
            if (initialized) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
            )
            initialized = true
        }
    }

    fun start() {
        try {
            init(app)
            factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
            source = factory!!.createAudioSource(MediaConstraints())
            localTrack = factory!!.createAudioTrack("dooshat-room-audio-$sessionId", source)
            localTrack?.setEnabled(false)
            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            audio.isSpeakerphoneOn = speaker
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
                }
            onStatus("الميكروفون مكتوم — جاري ربط المشاركين")
            if (!speakingPollStarted) {
                speakingPollStarted = true
                speakingHandler.post(speakingPoll)
            }
        } catch (e: Exception) {
            onStatus("تعذر تشغيل WebRTC: ${e.localizedMessage ?: e.javaClass.simpleName}")
            release()
        }
    }

    private fun ensurePeer(remote: String, remoteUid: String) {
        if (released || peers.containsKey(remote)) return
        val pairId = listOf(sessionId, remote).sorted().joinToString("_")
        val ref = db.collection("studyRooms").document(roomId).collection("peers").document(pairId)
        val config = PeerConnection.RTCConfiguration(listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
        ))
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
            if (state == PeerConnection.IceConnectionState.FAILED) onStatus("تعذر الاتصال بأحد المشاركين؛ قد تحتاج الشبكة إلى TURN")
            else if (state == PeerConnection.IceConnectionState.CONNECTED || state == PeerConnection.IceConnectionState.COMPLETED) onStatus("اتصال صوتي نشط")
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
            (receiver?.track() as? AudioTrack)?.setEnabled(true)
            onStatus("تم استقبال صوت أحد المشاركين")
        }
        override fun onTrack(transceiver: RtpTransceiver?) {
            (transceiver?.receiver?.track() as? AudioTrack)?.setEnabled(true)
            onStatus("تم استقبال صوت أحد المشاركين")
        }
    }

    fun setMuted(value: Boolean) {
        muted = value
        localTrack?.setEnabled(!value)
        if (value && lastSpeaking) {
            lastSpeaking = false
            onSpeaking(false)
        }
    }
    fun isMuted() = muted
    fun setSpeakerEnabled(value: Boolean) { speaker = value; audio.isSpeakerphoneOn = value }

    private fun removePeer(remote: String) {
        peers.remove(remote)?.let { p ->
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
        onPing(null)
        rosterListener?.remove(); rosterListener = null
        peers.keys.toList().forEach { removePeer(it) }
        try { localTrack?.dispose(); source?.dispose(); factory?.dispose() } catch (_: Exception) {}
        localTrack = null; source = null; factory = null
        audio.mode = AudioManager.MODE_NORMAL
        audio.isSpeakerphoneOn = false
    }

}
