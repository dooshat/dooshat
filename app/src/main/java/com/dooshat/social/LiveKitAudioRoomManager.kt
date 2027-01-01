package com.dooshat.social

import android.content.Context
import android.media.AudioManager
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
            val liveRoom = LiveKit.create(app)
            room = liveRoom
            eventJob = scope.launch {
                liveRoom.events.collect { event ->
                    if (released) return@collect
                    when (event) {
                        is RoomEvent.Connected -> {
                            onStatus("جاري تشغيل الميكروفون…")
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
                            onConnectionChanged(hasRemoteAudio)
                            if (!hasRemoteAudio) onStatus("في انتظار وصول صوت المشاركين…")
                        }
                        is RoomEvent.ParticipantDisconnected -> {
                            val hasRemote = liveRoom.remoteParticipants.isNotEmpty()
                            onConnectionChanged(hasRemote)
                            onStatus(if (hasRemote) "الصوت متصل بالمشاركين." else "أنت وحدك في الغرفة — الاتصال جاهز.");
                        }
                        is RoomEvent.ActiveSpeakersChanged -> {
                            onSpeaking(event.speakers.any { it.identity?.value == uid })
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
                            onConnectionChanged(liveRoom.remoteParticipants.isNotEmpty())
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

    private fun startPersonalPing(serverUrl: String) {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.IO) {
            val host = try { URI(serverUrl).host } catch (_: Exception) { "" }
            if (host.isBlank()) { onPing(null); return@launch }
            val samples = ArrayDeque<Int>()
            while (isActive && !released) {
                val sample = try {
                    val started = android.os.SystemClock.elapsedRealtime()
                    // Measure a fresh secure handshake to the exact LiveKit host used by
                    // this participant, rather than pinging a fixed public endpoint.
                    (javax.net.ssl.SSLSocketFactory.getDefault()
                        .createSocket(host, 443) as javax.net.ssl.SSLSocket).use { socket ->
                        socket.soTimeout = 2500
                        socket.startHandshake()
                    }
                    (android.os.SystemClock.elapsedRealtime() - started).toInt().coerceAtLeast(1)
                } catch (_: Exception) { null }
                if (sample != null) {
                    samples.addLast(sample); while (samples.size > 5) samples.removeFirst()
                    val sorted = samples.sorted(); val median = sorted[sorted.size / 2]
                    val previous = lastPingMs
                    lastPingMs = (if (previous == null) median else ((previous * 0.65) + (median * 0.35)).toInt()).coerceAtLeast(1)
                    withContext(Dispatchers.Main) { if (!released) onPing(lastPingMs) }
                } else withContext(Dispatchers.Main) { if (!released) onPing(null) }
                delay(2500L)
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
