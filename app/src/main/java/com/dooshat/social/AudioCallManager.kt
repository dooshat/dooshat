package com.dooshat.social

import android.content.Context
import android.media.AudioManager
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.FieldValue
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.MediaStream
import org.webrtc.DataChannel
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

/**
 * Foreground, one-to-one audio calls.
 * Signaling is stored in Firestore; audio itself travels peer-to-peer through WebRTC.
 */
class AudioCallManager(
    context: Context,
    private val db: FirebaseFirestore,
    private val uid: String,
    private val onStatus: (String) -> Unit
) : PeerConnection.Observer {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode = AudioManager.MODE_NORMAL
    private var previousSpeakerState = false
    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var audioTrack: AudioTrack? = null
    private var peer: PeerConnection? = null
    private var callRef: com.google.firebase.firestore.DocumentReference? = null
    private var callId: String? = null
    private var callerSide = false
    private var callDocumentReady = false
    private var remoteDescriptionReady = false
    private var remoteDescriptionApplied = false
    private var remoteUid: String? = null
    private var callListener: ListenerRegistration? = null
    private var remoteCandidatesListener: ListenerRegistration? = null
    private val queuedLocalCandidates = mutableListOf<IceCandidate>()
    private val queuedRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenRemoteCandidates = mutableSetOf<String>()
    private var ended = false

    companion object {
        @Volatile private var webRtcInitialized = false

        @Synchronized
        private fun initializeWebRtc(context: Context) {
            if (webRtcInitialized) return
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                    .createInitializationOptions()
            )
            webRtcInitialized = true
        }
    }

    private fun ensurePeer(): Boolean {
        if (peer != null) return true
        return try {
            initializeWebRtc(appContext)
            factory = PeerConnectionFactory.builder().createPeerConnectionFactory()
            audioSource = factory?.createAudioSource(MediaConstraints())
            audioTrack = factory?.createAudioTrack("dooshat-audio", audioSource)
            val iceServers = listOf(
                PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
            )
            val configuration = PeerConnection.RTCConfiguration(iceServers)
            peer = factory?.createPeerConnection(configuration, this)
            val track = audioTrack
            if (peer == null || track == null) return false
            peer?.addTrack(track, listOf("dooshat-audio-stream"))
            previousAudioMode = audioManager.mode
            previousSpeakerState = audioManager.isSpeakerphoneOn
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            audioManager.isSpeakerphoneOn = true
            true
        } catch (e: Exception) {
            onStatus("تعذر تجهيز الصوت: ${e.localizedMessage ?: "خطأ"}")
            false
        }
    }

    fun startCall(targetUid: String, callback: (Boolean, String?) -> Unit) {
        if (targetUid == uid) {
            callback(false, "لا يمكنك الاتصال بنفسك")
            return
        }
        if (peer != null || callRef != null) {
            callback(false, "أنهِ المكالمة الحالية أولاً")
            return
        }
        callerSide = true
        remoteUid = targetUid
        callRef = db.collection("calls").document()
        callId = callRef?.id
        if (!ensurePeer()) {
            cleanup()
            callback(false, "تعذر تشغيل محرك المكالمات")
            return
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
        }
        peer?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(description: SessionDescription?) {
                if (description == null) {
                    callback(false, "تعذر إنشاء عرض الاتصال")
                    return
                }
                peer?.setLocalDescription(object : SdpObserver {
                    override fun onSetSuccess() {
                        val ref = callRef ?: return
                        val data = hashMapOf<String, Any>(
                            "callerUid" to uid,
                            "calleeUid" to targetUid,
                            "status" to "ringing",
                            "offerSdp" to description.description,
                            "offerType" to "offer",
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        ref.set(data).addOnSuccessListener {
                            callDocumentReady = true
                            flushLocalCandidates()
                            observeCallAnswer()
                            onStatus("جاري الاتصال...")
                            callback(true, ref.id)
                        }.addOnFailureListener { error ->
                            callback(false, "تعذر بدء المكالمة: ${error.localizedMessage ?: "راجع اتصال الإنترنت"}")
                            cleanup()
                        }
                    }
                    override fun onSetFailure(error: String?) {
                        callback(false, "تعذر تجهيز الاتصال: ${error ?: "خطأ"}")
                        cleanup()
                    }
                    override fun onCreateSuccess(description: SessionDescription?) {}
                    override fun onCreateFailure(error: String?) {}
                }, description)
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {
                callback(false, "تعذر إنشاء المكالمة: ${error ?: "خطأ"}")
                cleanup()
            }
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    fun acceptCall(incomingCallId: String, callback: (Boolean, String?) -> Unit) {
        if (peer != null || callRef != null) {
            callback(false, "يوجد اتصال آخر قيد الاستخدام")
            return
        }
        callerSide = false
        callId = incomingCallId
        callRef = db.collection("calls").document(incomingCallId)
        callRef?.get()?.addOnSuccessListener { snapshot ->
            if (!snapshot.exists() || snapshot.getString("calleeUid") != uid ||
                snapshot.getString("status") != "ringing") {
                callback(false, "المكالمة لم تعد متاحة")
                cleanup()
                return@addOnSuccessListener
            }
            remoteUid = snapshot.getString("callerUid")
            val offer = snapshot.getString("offerSdp")
            if (offer.isNullOrBlank() || !ensurePeer()) {
                callback(false, "تعذر استقبال المكالمة")
                cleanup()
                return@addOnSuccessListener
            }
            val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offer)
            peer?.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    remoteDescriptionReady = true
                    flushRemoteCandidates()
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    }
                    peer?.createAnswer(object : SdpObserver {
                        override fun onCreateSuccess(answer: SessionDescription?) {
                            if (answer == null) {
                                callback(false, "تعذر الرد على المكالمة")
                                cleanup()
                                return
                            }
                            peer?.setLocalDescription(object : SdpObserver {
                                override fun onSetSuccess() {
                                    callRef?.update(
                                        mapOf(
                                            "status" to "accepted",
                                            "acceptedAtMillis" to System.currentTimeMillis(),
                                            "answerSdp" to answer.description,
                                            "answerType" to "answer",
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    )?.addOnSuccessListener {
                                        callDocumentReady = true
                                        flushLocalCandidates()
                                        listenForRemoteCandidates("callerCandidates")
                                        observeCallEnd()
                                        onStatus("المكالمة متصلة")
                                        callback(true, incomingCallId)
                                    }?.addOnFailureListener { error ->
                                        callback(false, "تعذر قبول المكالمة: ${error.localizedMessage ?: "خطأ"}")
                                        cleanup()
                                    }
                                }
                                override fun onSetFailure(error: String?) {
                                    callback(false, "تعذر تشغيل الرد الصوتي")
                                    cleanup()
                                }
                                override fun onCreateSuccess(description: SessionDescription?) {}
                                override fun onCreateFailure(error: String?) {}
                            }, answer)
                        }
                        override fun onSetSuccess() {}
                        override fun onCreateFailure(error: String?) {
                            callback(false, "تعذر إنشاء الرد: ${error ?: "خطأ"}")
                            cleanup()
                        }
                        override fun onSetFailure(error: String?) {}
                    }, constraints)
                }
                override fun onSetFailure(error: String?) {
                    callback(false, "تعذر قراءة بيانات المكالمة")
                    cleanup()
                }
                override fun onCreateSuccess(description: SessionDescription?) {}
                override fun onCreateFailure(error: String?) {}
            }, remoteOffer)
        }?.addOnFailureListener { error ->
            callback(false, "تعذر تحميل المكالمة: ${error.localizedMessage ?: "خطأ"}")
            cleanup()
        }
    }

    private fun observeCallAnswer() {
        callListener?.remove()
        callListener = callRef?.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            when (snapshot.getString("status")) {
                "accepted" -> {
                    val answer = snapshot.getString("answerSdp")
                    if (!answer.isNullOrBlank() && !remoteDescriptionApplied) {
                        remoteDescriptionApplied = true
                        peer?.setRemoteDescription(object : SdpObserver {
                            override fun onSetSuccess() {
                                remoteDescriptionReady = true
                                flushRemoteCandidates()
                                listenForRemoteCandidates("calleeCandidates")
                                onStatus("المكالمة متصلة")
                            }
                            override fun onSetFailure(error: String?) {
                                onStatus("تعذر استقبال صوت الطرف الآخر")
                            }
                            override fun onCreateSuccess(description: SessionDescription?) {}
                            override fun onCreateFailure(error: String?) {}
                        }, SessionDescription(SessionDescription.Type.ANSWER, answer))
                    }
                }
                "rejected" -> {
                    onStatus("الطرف الآخر رفض المكالمة")
                    cleanup()
                }
                "ended", "missed" -> {
                    onStatus("انتهت المكالمة")
                    cleanup()
                }
            }
        }
    }

    private fun observeCallEnd() {
        callListener?.remove()
        callListener = callRef?.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            when (snapshot.getString("status")) {
                "ended", "missed", "rejected" -> {
                    onStatus("انتهت المكالمة")
                    cleanup()
                }
            }
        }
    }

    private fun listenForRemoteCandidates(collection: String) {
        remoteCandidatesListener?.remove()
        remoteCandidatesListener = callRef?.collection(collection)?.addSnapshotListener { snapshot, _ ->
            snapshot?.documentChanges?.forEach { change ->
                if (change.type.name != "ADDED" || !seenRemoteCandidates.add(change.document.id)) return@forEach
                val data = change.document
                val candidate = IceCandidate(
                    data.getString("sdpMid") ?: "0",
                    (data.getLong("sdpMLineIndex") ?: 0L).toInt(),
                    data.getString("candidate") ?: return@forEach
                )
                if (remoteDescriptionReady) peer?.addIceCandidate(candidate)
                else queuedRemoteCandidates.add(candidate)
            }
        }
    }

    private fun flushRemoteCandidates() {
        if (!remoteDescriptionReady) return
        queuedRemoteCandidates.forEach { peer?.addIceCandidate(it) }
        queuedRemoteCandidates.clear()
    }

    private fun flushLocalCandidates() {
        if (!callDocumentReady) return
        val collection = if (callerSide) "callerCandidates" else "calleeCandidates"
        val pending = queuedLocalCandidates.toList()
        queuedLocalCandidates.clear()
        pending.forEach { writeCandidate(collection, it) }
    }

    private fun writeCandidate(collection: String, candidate: IceCandidate) {
        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "candidate" to candidate.sdp,
            "sdpMid" to (candidate.sdpMid ?: "0"),
            "sdpMLineIndex" to candidate.sdpMLineIndex
        )
        callRef?.collection(collection)?.add(data)
    }

    fun rejectCall(incomingCallId: String) {
        db.collection("calls").document(incomingCallId).update(
            mapOf("status" to "rejected", "endedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp())
        )
    }

    fun setMuted(muted: Boolean) {
        audioTrack?.setEnabled(!muted)
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        audioManager.isSpeakerphoneOn = enabled
    }

    fun endCall() {
        val ref = callRef
        if (ref != null && !ended) {
            ended = true
            ref.update(mapOf("status" to "ended", "endedAtMillis" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()))
                .addOnCompleteListener { cleanup() }
        } else cleanup()
    }

    fun release() {
        cleanup()
    }

    private fun cleanup() {
        callListener?.remove()
        callListener = null
        remoteCandidatesListener?.remove()
        remoteCandidatesListener = null
        try { peer?.close() } catch (_: Exception) {}
        try { peer?.dispose() } catch (_: Exception) {}
        peer = null
        try { audioTrack?.dispose() } catch (_: Exception) {}
        audioTrack = null
        try { audioSource?.dispose() } catch (_: Exception) {}
        audioSource = null
        try { factory?.dispose() } catch (_: Exception) {}
        factory = null
        audioManager.isSpeakerphoneOn = previousSpeakerState
        audioManager.mode = previousAudioMode
        callRef = null
        callId = null
        remoteUid = null
        callDocumentReady = false
        remoteDescriptionReady = false
        remoteDescriptionApplied = false
        ended = false
        queuedLocalCandidates.clear()
        queuedRemoteCandidates.clear()
        seenRemoteCandidates.clear()
    }

    override fun onIceCandidate(candidate: IceCandidate?) {
        if (candidate == null) return
        if (!callDocumentReady) queuedLocalCandidates.add(candidate)
        else writeCandidate(if (callerSide) "callerCandidates" else "calleeCandidates", candidate)
    }
    override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
        when (state) {
            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> onStatus("المكالمة متصلة")
            PeerConnection.IceConnectionState.DISCONNECTED -> onStatus("الاتصال ضعيف، بنحاول نرجعه...")
            PeerConnection.IceConnectionState.FAILED -> onStatus("تعذر إنشاء اتصال مباشر بهذه الشبكة")
            PeerConnection.IceConnectionState.CLOSED -> onStatus("انتهت المكالمة")
            else -> {}
        }
    }
    override fun onIceConnectionReceivingChange(receiving: Boolean) {}
    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
    override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
    override fun onAddStream(stream: MediaStream?) {}
    override fun onRemoveStream(stream: MediaStream?) {}
    override fun onDataChannel(channel: DataChannel?) {}
    override fun onRenegotiationNeeded() {}
    override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {}
    override fun onTrack(transceiver: org.webrtc.RtpTransceiver?) {}
}
