package com.dooshat.social

import android.content.Context
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaRecorder
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import io.livekit.android.events.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import livekit.org.webrtc.RTCStatsCollectorCallback
import livekit.org.webrtc.RTCStatsReport
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.InetSocketAddress
import java.net.URI
import java.net.Socket

/**
 * LiveKit SFU audio transport for DOOSHAT study rooms.
 * Firebase remains the source of identity, room authorization and participant presence.
 */
internal class LiveKitAudioRoomManager(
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var released = false
    @Volatile private var muted = false
    private var speakerEnabled = true
    private var room: Room? = null
    private var eventJob: Job? = null
    private var pingJob: Job? = null
    @Volatile private var lastPingMs: Int? = null
    @Volatile private var micTestRunning = false
    private var micTestThread: Thread? = null
    private var micTestRecord: AudioRecord? = null
    private var micTestTrack: AudioTrack? = null
    private var speakingOffJob: Job? = null
    private var speakingMeterJob: Job? = null
    @Volatile private var lastSpeechAtMs = 0L
    @Volatile private var localSpeakingState = false

    private data class Credentials(val serverUrl: String, val token: String)

    fun start(): Boolean {
        if (released) return false
        scope.launch { connectAndPublish() }
        return true
    }

    private suspend fun connectAndPublish() {
        try {
            onStatus("جاري الاتصال…")
            val idToken = FirebaseAuth.getInstance().currentUser?.getIdToken(false)?.await()?.token
                ?: throw IllegalStateException("انتهت جلسة تسجيل الدخول. سجّل الدخول مرة أخرى.")
            val credentials = withContext(Dispatchers.IO) { requestCredentials(idToken) }
            if (released) return

            audio.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audio.isSpeakerphoneOn = speakerEnabled
            // Keep standard voice processing, but avoid extra filtering that can shave quiet syllables.
            val liveRoom = LiveKit.create(
                app,
                io.livekit.android.RoomOptions(
                    audioTrackCaptureDefaults = io.livekit.android.room.track.LocalAudioTrackOptions(
                        noiseSuppression = false,
                        echoCancellation = true,
                        autoGainControl = true,
                        highPassFilter = false,
                        typingNoiseDetection = false
                    )
                )
            )
            room = liveRoom
            eventJob = scope.launch {
                liveRoom.events.collect { event ->
                    if (released) return@collect
                    when (event) {
                        is RoomEvent.Connected -> {
                            onConnectionChanged(true)
                            onStatus("متصل بخادم الصوت — في انتظار المشاركين…")
                        }
                        is RoomEvent.ParticipantConnected -> {
                            onStatus("انضم مشارك — جاري تهيئة مسار الصوت…")
                        }
                        is RoomEvent.TrackSubscribed -> {
                            onConnectionChanged(true)
                            onStatus("🟢 تم استقبال مسار صوت مشارك — الاتصال الصوتي نشط.")
                        }
                        is RoomEvent.TrackUnsubscribed -> {
                            val hasRemoteAudio = liveRoom.remoteParticipants.values.any { participant ->
                                participant.audioTrackPublications.any { pair -> pair.second != null }
                            }
                            onConnectionChanged(true)
                            if (!hasRemoteAudio) onStatus("متصل بخادم الصوت — في انتظار وصول صوت المشاركين…")
                        }
                        is RoomEvent.ParticipantDisconnected -> {
                            onConnectionChanged(true)
                            val hasRemote = liveRoom.remoteParticipants.isNotEmpty()
                            onStatus(if (hasRemote) "الصوت متصل بالمشاركين." else "أنت وحدك في الغرفة — الاتصال جاهز.");
                        }
                        is RoomEvent.ActiveSpeakersChanged -> {
                            val local = liveRoom.localParticipant
                            val localIsSpeaking = local.isSpeaking ||
                                event.speakers.any { speaker ->
                                    speaker.sid == local.sid || speaker.identity?.value == uid
                                }
                            if (localIsSpeaking && !muted && !micTestRunning) {
                                lastSpeechAtMs = android.os.SystemClock.elapsedRealtime()
                                if (!localSpeakingState) {
                                    localSpeakingState = true
                                    onSpeaking(true)
                                }
                            }
                        }
                        is RoomEvent.Reconnecting -> {
                            onConnectionChanged(false)
                            onStatus("الاتصال غير مستقر — بنحاول نرجّعه تلقائيًا…")
                        }
                        is RoomEvent.Reconnected -> {
                            audio.mode = AudioManager.MODE_IN_COMMUNICATION
                            @Suppress("DEPRECATION")
                            audio.isSpeakerphoneOn = speakerEnabled
                            try {
                                val micRestored = liveRoom.localParticipant.setMicrophoneEnabled(!muted)
                                if (!micRestored) onStatus("رجع الاتصال، لكن الميكروفون محتاج إعادة تشغيل.")
                                else onStatus("متصل الآن — الميكروفون مفتوح.")
                            } catch (error: Exception) {
                                onStatus("رجع الاتصال، لكن تعذر تشغيل الميكروفون: ${error.localizedMessage ?: "خطأ"}")
                            }
                            onConnectionChanged(true)
                        }
                        is RoomEvent.Disconnected -> {
                            onConnectionChanged(false)
                            onSpeaking(false)
                            if (!released) onStatus("انقطع الاتصال — بنحاول نرجّعه.")
                        }
                        is RoomEvent.FailedToConnect -> {
                            onConnectionChanged(false)
                            onStatus("تعذر الاتصال: ${event.error.localizedMessage ?: "خطأ غير معروف"}")
                        }
                        else -> Unit
                    }
                }
            }

            liveRoom.connect(credentials.serverUrl, credentials.token)
            if (released) {
                liveRoom.disconnect()
                return
            }
            val micEnabled = liveRoom.localParticipant.setMicrophoneEnabled(!muted)
            if (!micEnabled) throw IllegalStateException("تعذر تشغيل الميكروفون داخل غرفة الصوت.")
            onStatus(if (muted) "متصل الآن — الميكروفون مكتوم." else "متصل الآن — الميكروفون مفتوح.")
            onConnectionChanged(liveRoom.remoteParticipants.isNotEmpty())
            startLocalSpeechMeter(liveRoom)
            startPersonalPing(credentials.serverUrl)
        } catch (error: Exception) {
            if (!released) {
                onSpeaking(false)
                onConnectionChanged(false)
                onStatus("تعذر بدء الاتصال: ${error.localizedMessage ?: error.javaClass.simpleName}")
            }
        }
    }

    private fun requestCredentials(idToken: String): Credentials {
        val connection = (URL("https://dooshat-voice-auth.nanadea00.workers.dev/")
            .openConnection() as HttpURLConnection)
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 15000
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.setRequestProperty("Authorization", "Bearer $idToken")
            val payload = JSONObject().put("roomId", roomId).toString().toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(payload) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            val json = JSONObject(body)
            if (code !in 200..299) {
                throw IllegalStateException(json.optString("error").ifBlank { "رفض خادم التصريح طلب دخول الغرفة ($code)." })
            }
            val token = json.optString("token")
            val serverUrl = json.optString("serverUrl")
            if (token.isBlank() || !(serverUrl.startsWith("wss://") || serverUrl.startsWith("ws://"))) {
                throw IllegalStateException("بيانات الاتصال غير مكتملة.")
            }
            Credentials(serverUrl, token)
        } finally {
            connection.disconnect()
        }
    }

    private fun startLocalSpeechMeter(liveRoom: Room) {
        speakingMeterJob?.cancel()
        speakingMeterJob = scope.launch {
            while (isActive && !released) {
                val level = try {
                    withTimeoutOrNull(900L) {
                        suspendCancellableCoroutine<Double?> { continuation ->
                            liveRoom.getPublisherRTCStats(object : RTCStatsCollectorCallback {
                                override fun onStatsDelivered(report: RTCStatsReport?) {
                                    if (!continuation.isActive) return
                                    val measured = report?.statsMap?.values.orEmpty()
                                        .asSequence()
                                        .filter { it.type == "media-source" || it.type == "track" }
                                        .mapNotNull { it.members["audioLevel"] as? Number }
                                        .map { it.toDouble() }
                                        .filter { it.isFinite() && it in 0.0..1.0 }
                                        .maxOrNull()
                                    continuation.resume(measured)
                                }
                            })
                        }
                    }
                } catch (_: Exception) { null }
                val now = android.os.SystemClock.elapsedRealtime()
                if (!muted && !micTestRunning && level != null && level >= 0.018) lastSpeechAtMs = now
                val shouldGlow = !muted && !micTestRunning && lastSpeechAtMs > 0L && now - lastSpeechAtMs <= 1250L
                if (shouldGlow != localSpeakingState) {
                    localSpeakingState = shouldGlow
                    onSpeaking(shouldGlow)
                }
                delay(180L)
            }
        }
    }

    private fun startPersonalPing(serverUrl: String) {
        pingJob?.cancel()
        pingJob = scope.launch {
            val samples = ArrayDeque<Int>()
            while (isActive && !released) {
                val currentRoom = room
                val sample = if (currentRoom == null) null else try {
                    // Read the selected ICE candidate-pair RTT from the active WebRTC
                    // connection. This is media-transport RTT, not a new TLS handshake.
                    withTimeoutOrNull(2200L) {
                        suspendCancellableCoroutine<Int?> { continuation ->
                            currentRoom.getPublisherRTCStats(object : RTCStatsCollectorCallback {
                                override fun onStatsDelivered(report: RTCStatsReport?) {
                                    if (!continuation.isActive) return
                                    try {
                                        val stats = report?.statsMap?.values.orEmpty()
                                        val byId = report?.statsMap.orEmpty()
                                        val selectedId = stats.firstOrNull { it.type == "transport" }
                                            ?.members?.get("selectedCandidatePairId") as? String
                                        val selectedPair = selectedId?.let { byId[it] }
                                        val selectedRtt = selectedPair?.members
                                            ?.get("currentRoundTripTime") as? Number
                                        val fallbackRtt = stats.asSequence()
                                            .filter { it.type == "candidate-pair" }
                                            .filter { it.members["state"] == "succeeded" }
                                            .filter { it.members["nominated"] == true }
                                            .mapNotNull { it.members["currentRoundTripTime"] as? Number }
                                            .minOfOrNull { it.toDouble() }
                                        val seconds = selectedRtt?.toDouble() ?: fallbackRtt?.toDouble()
                                        val millis = seconds?.takeIf { it.isFinite() && it >= 0.0 }
                                            ?.times(1000.0)?.toInt()?.coerceAtLeast(1)
                                        continuation.resume(millis)
                                    } catch (_: Exception) {
                                        continuation.resume(null)
                                    }
                                }
                            })
                        }
                    }
                } catch (_: Exception) { null }

                if (sample != null) {
                    samples.addLast(sample)
                    while (samples.size > 5) samples.removeFirst()
                    val sorted = samples.sorted()
                    val median = sorted[sorted.size / 2]
                    val previous = lastPingMs
                    lastPingMs = (if (previous == null) median
                        else ((previous * 0.65) + (median * 0.35)).toInt()).coerceAtLeast(1)
                    withContext(Dispatchers.Main) { if (!released) onPing(lastPingMs) }
                } else {
                    withContext(Dispatchers.Main) { if (!released) onPing(null) }
                }
                delay(2000L)
            }
        }
    }

    fun setMuted(value: Boolean) {
        muted = value
        scope.launch {
            val current = room ?: return@launch
            try {
                val enabled = current.localParticipant.setMicrophoneEnabled(!value)
                if (!enabled) { muted = !value; onStatus("تعذر تغيير حالة الميكروفون. حاول مرة أخرى.") }
                else { if (value) onSpeaking(false); onStatus(if (value) "الميكروفون مكتوم." else "الميكروفون مفتوح.") }
            } catch (error: Exception) {
                muted = !value
                if (!released) onStatus("تعذر تغيير حالة الميكروفون: ${error.localizedMessage ?: "خطأ"}")
            }
        }
    }
    fun isMuted() = muted

    /** Local microphone loopback; room uplink is muted during the test. */
    fun toggleMicrophoneTest(): Boolean {
        if (released) return false
        if (micTestRunning) { stopMicrophoneTest(); return true }
        val sampleRate = 16000
        val minBuffer = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuffer <= 0) return false
        val bufferSize = maxOf(minBuffer * 2, 4096)
        return try {
            val recorder = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize)
            val player = AudioTrack(AudioManager.STREAM_VOICE_CALL, sampleRate,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferSize, AudioTrack.MODE_STREAM)
            if (recorder.state != AudioRecord.STATE_INITIALIZED || player.state != AudioTrack.STATE_INITIALIZED) {
                recorder.release(); player.release(); return false
            }
            micTestRecord = recorder
            micTestTrack = player
            micTestRunning = true
            scope.launch {
                try {
                    room?.localParticipant?.setMicrophoneEnabled(false)
                    if (released || !micTestRunning) return@launch
                    recorder.startRecording()
                    player.play()
                    micTestThread = Thread {
                        val buffer = ShortArray(bufferSize / 2)
                        try {
                            while (micTestRunning && !released) {
                                val count = recorder.read(buffer, 0, buffer.size)
                                if (count > 0 && micTestRunning) player.write(buffer, 0, count)
                            }
                        } catch (_: Exception) {
                        } finally {
                            try { recorder.stop() } catch (_: Exception) {}
                            try { player.pause(); player.flush() } catch (_: Exception) {}
                        }
                    }.apply { name = "DOOSHAT-Mic-Monitor"; isDaemon = true; start() }
                } catch (error: Exception) {
                    stopMicrophoneTest()
                    if (!released) onStatus("تعذر تشغيل اختبار المايك: " + (error.localizedMessage ?: "خطأ"))
                }
            }
            onStatus("اختبار المايك شغال — اسمع صوتك من السماعة. اضغط الزر لإيقافه.")
            true
        } catch (error: Exception) {
            stopMicrophoneTest()
            onStatus("تعذر تشغيل اختبار المايك: " + (error.localizedMessage ?: "خطأ"))
            false
        }
    }

    fun stopMicrophoneTest() {
        if (!micTestRunning && micTestRecord == null && micTestTrack == null) return
        micTestRunning = false
        try { micTestRecord?.stop() } catch (_: Exception) {}
        try { micTestTrack?.pause(); micTestTrack?.flush() } catch (_: Exception) {}
        try { micTestRecord?.release() } catch (_: Exception) {}
        try { micTestTrack?.release() } catch (_: Exception) {}
        micTestRecord = null; micTestTrack = null; micTestThread = null
        if (!released) scope.launch {
            try {
                val restored = room?.localParticipant?.setMicrophoneEnabled(!muted) ?: false
                if (!restored) onStatus("انتهى اختبار المايك؛ راجع حالة الميكروفون.")
                else onStatus(if (muted) "انتهى الاختبار — الميكروفون مكتوم." else "انتهى الاختبار — الميكروفون رجع شغال.")
            } catch (_: Exception) {}
        }
    }

    fun setSpeakerEnabled(value: Boolean) {
        speakerEnabled = value
        @Suppress("DEPRECATION")
        audio.isSpeakerphoneOn = value
    }

    fun release() {
        if (released) return
        released = true
        pingJob?.cancel()
        eventJob?.cancel()
        speakingMeterJob?.cancel()
        speakingOffJob?.cancel()
        micTestRunning = false
        try { micTestRecord?.release() } catch (_: Exception) {}
        try { micTestTrack?.release() } catch (_: Exception) {}
        micTestRecord = null; micTestTrack = null
        onSpeaking(false)
        onConnectionChanged(false)
        val current = room
        scope.launch {
            try {
                current?.localParticipant?.setMicrophoneEnabled(false)
                current?.disconnect()
            } catch (_: Exception) {
            } finally {
                room = null
                audio.mode = AudioManager.MODE_NORMAL
                @Suppress("DEPRECATION")
                audio.isSpeakerphoneOn = false
                scope.cancel()
            }
        }
    }
}
