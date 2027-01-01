package com.dooshat.social

import android.animation.ValueAnimator
import android.app.PendingIntent
import android.app.Activity
import java.util.concurrent.Executors
import java.net.URL
import java.net.HttpURLConnection
import java.io.FileOutputStream
import java.io.File
import org.json.JSONObject
import androidx.core.content.FileProvider
import android.os.Environment
import android.net.Uri
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import android.util.Base64
import android.graphics.Typeface
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.text.Editable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.MotionEvent
import android.widget.FrameLayout
import android.view.animation.LinearInterpolator
import android.widget.*
import android.graphics.drawable.GradientDrawable
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.GoogleAuthProvider
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.firestore.FirebaseFirestore
import java.util.concurrent.TimeUnit
import kotlin.math.cos
import kotlin.math.sin
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private object C {
    var darkMode = false
    val bg: Int get() = if (darkMode) 0xFF101820.toInt() else 0xFFFFFFFF.toInt()
    val panel: Int get() = if (darkMode) 0xFF1B2936.toInt() else 0xFFF1F5F9.toInt()
    val blue: Int get() = 0xFF72BDFF.toInt()
    val silver: Int get() = if (darkMode) 0xFFB8D9F5.toInt() else 0xFF52718C.toInt()
    val muted: Int get() = if (darkMode) 0xFF9CBAD3.toInt() else 0xFF71879B.toInt()
    val white: Int get() = if (darkMode) 0xFFF3F7F5.toInt() else 0xFF172B42.toInt()
}

private class DooshatLogoLetterSpan(private val symbolTypeface: Typeface) : android.text.style.ReplacementSpan() {
    private fun symbolPaint(base: Paint) = Paint(base).apply {
        typeface = symbolTypeface
        textSize = base.textSize * 0.72f
    }
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        val symbolPaint = symbolPaint(paint)
        val metrics = symbolPaint.fontMetricsInt
        fm?.let {
            it.top = minOf(it.top, metrics.top)
            it.ascent = minOf(it.ascent, metrics.ascent)
            it.descent = maxOf(it.descent, metrics.descent)
            it.bottom = maxOf(it.bottom, metrics.bottom)
        }
        return kotlin.math.ceil(symbolPaint.measureText("\uE000").toDouble()).toInt().coerceAtLeast(1)
    }
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        val symbolPaint = symbolPaint(paint)
        val baseMetrics = paint.fontMetrics
        val symbolMetrics = symbolPaint.fontMetrics
        val baseline = y + ((baseMetrics.ascent + baseMetrics.descent) - (symbolMetrics.ascent + symbolMetrics.descent)) * 0.5f
        canvas.drawText("\uE000", x, baseline, symbolPaint)
    }
}

private class StorySkeletonView(context: android.content.Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2450L; repeatCount = ValueAnimator.INFINITE; interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    private fun d(v: Float) = v * density
    override fun onAttachedToWindow() { super.onAttachedToWindow(); animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val base = if (C.darkMode) 0xFF263747.toInt() else 0xFFE5E8EC.toInt()
        val shine = if (C.darkMode) 0xFF40566A.toInt() else Color.WHITE
        paint.shader = LinearGradient(-w + phase * w * 2f, 0f, -w + phase * w * 2f + w * .65f, 0f,
            intArrayOf(base, base, shine, base, base), floatArrayOf(0f, .28f, .5f, .72f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(0f, 0f, w, h, d(18f), d(18f), paint)
        paint.shader = null
        paint.color = if (C.darkMode) 0xFF35495A.toInt() else 0xFFD5D9DE.toInt()
        canvas.drawCircle(d(24f), d(26f), d(16f), paint)
        canvas.drawRoundRect(d(12f), h-d(39f), w-d(12f), h-d(30f), d(5f), d(5f), paint)
        canvas.drawRoundRect(d(12f), h-d(23f), w*.62f, h-d(16f), d(4f), d(4f), paint)
    }
}


private class PostSkeletonView(context: android.content.Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2650L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    private fun d(v: Float) = v * density
    override fun onAttachedToWindow() { super.onAttachedToWindow(); animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        val base = if (C.darkMode) 0xFF263747.toInt() else 0xFFE5E8EC.toInt()
        val shine = if (C.darkMode) 0xFF40566A.toInt() else Color.WHITE
        paint.shader = LinearGradient(-w + phase * w * 2.2f, 0f, -w + phase * w * 2.2f + w * .52f, 0f,
            intArrayOf(base, base, shine, base, base), floatArrayOf(0f, .3f, .5f, .7f, 1f), Shader.TileMode.CLAMP)
        val pad = d(14f)
        canvas.drawRoundRect(pad, d(8f), w-pad, h-d(8f), d(16f), d(16f), paint)
        canvas.drawCircle(pad+d(24f), d(43f), d(18f), paint)
        canvas.drawRoundRect(pad+d(54f), d(29f), w-d(90f), d(38f), d(6f), d(6f), paint)
        canvas.drawRoundRect(pad+d(54f), d(46f), w-d(150f), d(54f), d(6f), d(6f), paint)
        canvas.drawRoundRect(pad, d(82f), w-pad, d(104f), d(7f), d(7f), paint)
        canvas.drawRoundRect(pad, d(112f), w-pad-d(70f), d(126f), d(7f), d(7f), paint)
        canvas.drawRoundRect(pad, d(139f), w-pad, h-d(52f), d(12f), d(12f), paint)
        canvas.drawRoundRect(pad, h-d(39f), w-d(110f), h-d(30f), d(5f), d(5f), paint)
        canvas.drawRoundRect(w-d(90f), h-d(39f), w-pad, h-d(30f), d(5f), d(5f), paint)
        paint.shader = null
    }
}

private class DooshatSkeletonView(context: android.content.Context, private val loadingMessage: String) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase = 0f
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1450L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    private fun d(value: Float) = value * density
    override fun onAttachedToWindow() { super.onAttachedToWindow(); animator.start() }
    override fun onDetachedFromWindow() { animator.cancel(); super.onDetachedFromWindow() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat(); val h = height.toFloat()
        canvas.drawColor(if (C.darkMode) 0xFF101820.toInt() else 0xFFFAFBFC.toInt())
        val base = if (C.darkMode) 0xFF263747.toInt() else 0xFFE4E8ED.toInt()
        val shine = if (C.darkMode) 0xFF40566A.toInt() else 0xFFFFFFFF.toInt()
        val shader = LinearGradient(-w + phase * w * 2.4f, 0f, -w + phase * w * 2.4f + w * .58f, 0f,
            intArrayOf(base, base, shine, base, base), floatArrayOf(0f, .28f, .5f, .72f, 1f), Shader.TileMode.CLAMP)
        paint.shader = shader
        val pad = d(22f); val gap = d(18f); val cardW = w - pad * 2
        val top = d(76f)
        for (i in 0..2) {
            val y = top + i * (d(178f) + gap)
            paint.alpha = 255
            canvas.drawRoundRect(pad, y, pad + cardW, y + d(158f), d(19f), d(19f), paint)
            canvas.drawCircle(pad + d(25f), y + d(27f), d(17f), paint)
            canvas.drawRoundRect(pad + d(55f), y + d(15f), pad + cardW * .78f, y + d(25f), d(8f), d(8f), paint)
            canvas.drawRoundRect(pad + d(55f), y + d(34f), pad + cardW * .62f, y + d(43f), d(8f), d(8f), paint)
            canvas.drawRoundRect(pad + d(14f), y + d(62f), pad + cardW - d(14f), y + d(145f), d(12f), d(12f), paint)
        }
        paint.shader = null
        paint.color = if (C.darkMode) 0xFF9CBAD3.toInt() else 0xFF71879B.toInt()
        paint.textSize = d(13f); paint.textAlign = Paint.Align.CENTER
        canvas.drawText(loadingMessage, w / 2f, h - d(28f), paint)
    }
}

// Update retry and settings drawer layout fixes
class MainActivity : Activity() {
    companion object { @Volatile var isAppVisible: Boolean = false }
    private val logoStyledInputs = java.util.WeakHashMap<EditText, Boolean>()
    private val dooshatSymbolTypeface: Typeface by lazy { Typeface.createFromAsset(assets, "fonts/DOOSHAT-Symbol.ttf") }
    private val handler = Handler(Looper.getMainLooper())
    private fun playUiSound(kind: String) {
        if (!getSharedPreferences("dooshat_sound_settings", MODE_PRIVATE).getBoolean("enabled", true)) return
        val resourceName = when (kind) {
            "like" -> "like_pop"
            "comment" -> "notification"
            "send" -> "message_sent"
            "receive" -> "message_received"
            "voice_start" -> "voice_record_start"
            "voice_stop", "voice_sent", "voice" -> "voice_record_stop"
            "camera" -> "camera_shutter"
            "error" -> "error_soft"
            "note" -> "note_add"
            "success" -> "purchase_success"
            else -> "toggle_click"
        }
        val resourceId = resources.getIdentifier(resourceName, "raw", packageName)
        if (resourceId == 0) return
        try {
            android.media.MediaPlayer.create(this, resourceId)?.let { player ->
                val shortenSound = kind == "send" || kind == "like" || kind == "comment"
                var released = false
                val stopEarly = Runnable {
                    if (!released) {
                        released = true
                        try { if (player.isPlaying) player.stop() } catch (_: Exception) {}
                        try { player.release() } catch (_: Exception) {}
                    }
                }
                player.setOnCompletionListener {
                    if (!released) {
                        released = true
                        handler.removeCallbacks(stopEarly)
                        it.release()
                    }
                }
                player.setOnErrorListener { media, _, _ ->
                    if (!released) {
                        released = true
                        handler.removeCallbacks(stopEarly)
                        media.release()
                    }
                    true
                }
                player.start()
                if (shortenSound) {
                    val halfDuration = (player.duration / 2L).coerceAtLeast(1L)
                    handler.postDelayed(stopEarly, halfDuration)
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("DOOSHAT_SOUND", "Could not play $resourceName", e)
        }
    }
    private lateinit var auth: FirebaseAuth
    private lateinit var db: FirebaseFirestore
    private var verificationId: String? = null
    private var resendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var phoneNumber: String = ""
    private val updateExecutor = Executors.newSingleThreadExecutor()
    private val chatWallpaperCache = java.util.concurrent.ConcurrentHashMap<String, Bitmap>()
    private var pendingUpdateFile: File? = null
    private var updateProgressPanel: LinearLayout? = null
    private var updateProgressBar: ProgressBar? = null
    private var updateProgressLabel: TextView? = null
    private var updateInstallButton: TextView? = null
    private var updateRetryButton: TextView? = null
    private var updatePollRunnable: Runnable? = null
    private var updateProgressHost: LinearLayout? = null
    private var updatePermissionSettingsOpened = false
    private var updateInstallerLaunched = false
    private var updateEdgeIndicator: TextView? = null
    private var updateDrawerOpener: (() -> Unit)? = null
    private var presenceRunnable: Runnable? = null
    private var presenceUid: String? = null
    private val screenStack = java.util.ArrayDeque<View>()
    // Captures a real main-tab view while preparing the adjacent page for a finger swipe.
    private var buildingSwipeNeighbor = false
    private var preparedSwipeNeighbor: View? = null
    // Keep each main tab's live view attached to its own state between visits.
    private val mainPageCache = HashMap<Int, View>()
    private fun prepareSwipeNeighbor(index: Int): View? {
        if (index !in 0..5) return null
        mainPageCache[index]?.let { return it }
        buildingSwipeNeighbor = true
        preparedSwipeNeighbor = null
        try { openMainPage(index) } catch (e: Exception) {
            android.util.Log.w("DOOSHAT_SWIPE", "Could not prepare page $index", e)
        } finally { buildingSwipeNeighbor = false }
        return preparedSwipeNeighbor
    }

    private var exitWatchFullscreen: (() -> Boolean)? = null
    private val feedVideoPlayers = mutableListOf<Pair<View, androidx.media3.exoplayer.ExoPlayer>>()
    private var feedScrollView: ScrollView? = null
    private fun updateFeedVideoPlayback(scroll: ScrollView) {
        val viewport = android.graphics.Rect()
        if (!scroll.getGlobalVisibleRect(viewport)) return
        var best: Pair<View, androidx.media3.exoplayer.ExoPlayer>? = null
        var bestRatio = 0f
        feedVideoPlayers.forEach { entry ->
            val rect = android.graphics.Rect()
            if (entry.first.getGlobalVisibleRect(rect)) {
                val visible = android.graphics.Rect()
                if (visible.setIntersect(viewport, rect)) {
                    val total = (entry.first.width * entry.first.height).coerceAtLeast(1)
                    val ratio = visible.width() * visible.height().toFloat() / total
                    if (ratio > bestRatio) { bestRatio = ratio; best = entry }
                }
            }
        }
        feedVideoPlayers.forEach { entry ->
            val shouldPlay = entry === best && bestRatio >= 0.55f
            entry.second.playWhenReady = shouldPlay
            if (!shouldPlay) entry.second.pause()
        }
    }
    private fun releaseFeedVideoPlayers() {
        feedVideoPlayers.forEach { it.second.release() }
        feedVideoPlayers.clear()
    }
    private var pendingProfileImageField: String? = null
    private var pendingSignupPhotoData: String? = null
    private var pendingSignupFullPhotoData: String? = null
    private var pendingSignupCoverData: String? = null
    private var signupCoverPreview: ImageView? = null
    private var signupAvatarView: ImageView? = null
    private var signupAvatarPlaceholder: TextView? = null
    private var pendingPostImageData: String? = null
    private var pendingPostText: String = ""
    private val profileImageRequest = 4107
    private val postImageRequest = 4108
    private val googleSignInRequest = 4109
    private val chatImageRequest = 4110
    private val chatCameraRequest = 4117
    private val chatFileRequest = 4111
    private val chatContactRequest = 4112
    private val chatVoicePermissionRequest = 4113
    private val chatLocationPermissionRequest = 4114
    private var activeChatId: String? = null
    private var activeChatRecipient: String? = null
    private var activeChatIsGroup: Boolean = false
    private var pendingGoogleUsername: String? = null
    private var voiceRecorder: android.media.MediaRecorder? = null
    private var voiceRecordingFile: File? = null
    private var activeChatMicButton: TextView? = null
    private var activeChatRecordingBar: View? = null
    private var activeChatRecordingCancelView: View? = null
    private var activeChatRecordingTime: TextView? = null
    private var activeChatWaveform: VoiceWaveformView? = null
    private var voiceUiRunnable: Runnable? = null
    private var voiceRecordingStartedAt: Long = 0L
    private var voiceHoldRunnable: Runnable? = null
    private var voiceHoldTriggered = false
    private var voiceDeleteArmed = false
    private var voiceTouchDownX = 0f
    private var activeChatComposerRow: View? = null
    private var activeCallLogListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var callToneGenerator: android.media.ToneGenerator? = null
    private var callToneRunnable: Runnable? = null
    private val callPermissionRequest = 4115
    private var pendingCallTargetUid: String? = null
    private var pendingCallTargetName: String = "صديقك"
    private var incomingCallsListener: com.google.firebase.firestore.ListenerRegistration? = null
    private val shownIncomingCallIds = mutableSetOf<String>()
    private var activeCallManager: AudioCallManager? = null
    private var activeCallDialog: android.app.AlertDialog? = null
    private var activeCallStatusText: TextView? = null
    private var callMuted = false
    private var callSpeakerEnabled = true
    private var inAppMessageBanner: View? = null
    private var notificationCountListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var incomingMessageNotificationListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var incomingMessageListenerUid: String? = null
    private var lastInAppMessageKey: String = ""
    private var lastInAppMessageAt: Long = 0L
    private var unreadNotificationCount: Int = 0
    private var notificationBadgeView: TextView? = null
    @Suppress("DEPRECATION")
    private fun applySystemBarAppearance() {
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.statusBarColor = C.bg
        window.navigationBarColor = C.bg
        window.decorView.systemUiVisibility =
            if (C.darkMode) View.SYSTEM_UI_FLAG_VISIBLE
            else View.SYSTEM_UI_FLAG_VISIBLE or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
    }

    private fun showScreen(screen: View, rememberCurrent: Boolean = true) {
        applySystemBarAppearance()
        val content = findViewById<FrameLayout>(android.R.id.content)
        val current = content?.getChildAt(0)
        if (current == null || current === screen) {
            setContentView(screen)
            screen.post { applyBrandAccent(screen) }
            return
        }
        if (rememberCurrent) screenStack.addLast(current)
        animateScreenTransition(current, screen)
    }

    private fun animateScreenTransition(current: View, next: View) {
        val content = findViewById<FrameLayout>(android.R.id.content)
        if (content == null || current === next) {
            setContentView(next)
            next.post { applyBrandAccent(next) }
            return
        }
        // الشاشتان تظلان متلاصقتين أثناء الانتقال: الحالية إلى اليسار والجديدة تدخل من اليمين.
        (current.parent as? ViewGroup)?.removeView(current)
        (next.parent as? ViewGroup)?.removeView(next)
        val strip = FrameLayout(this).apply {
            clipChildren = false
            clipToPadding = false
            setBackgroundColor(C.bg)
            addView(current, FrameLayout.LayoutParams(-1, -1))
            addView(next, FrameLayout.LayoutParams(-1, -1))
        }
        next.translationX = 0f
        current.translationX = 0f
        setContentView(strip)
        strip.post {
            val width = strip.width.toFloat().coerceAtLeast(1f)
            next.translationX = width
            next.animate().translationX(0f).setDuration(380L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
            current.animate().translationX(-width).setDuration(380L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
                .withEndAction {
                    strip.removeView(current)
                    strip.removeView(next)
                    next.translationX = 0f
                    setContentView(next)
                    next.post { applyBrandAccent(next) }
                }.start()
        }
    }

    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (exitWatchFullscreen?.invoke() == true) return
        val visibleRoot = findViewById<FrameLayout>(android.R.id.content)?.getChildAt(0)
        if (visibleRoot?.tag == "dooshat_home_root") {
            showExitConfirmation()
            return
        }
        if (screenStack.isNotEmpty()) {
            val previous = screenStack.removeLast()
            val content = findViewById<FrameLayout>(android.R.id.content)
            val current = content?.getChildAt(0)
            if (current != null && current !== previous) animateScreenTransition(current, previous)
            else setContentView(previous)
            return
        }
        val currentUser = authOrNull()?.currentUser
        if (currentUser != null) {
            if (!hasRealSignIn(currentUser)) {
                authOrNull()?.signOut()
                screenStack.clear()
                loginScreen()
                return
            }
            db.collection("users").document(currentUser.uid).get()
                .addOnSuccessListener { profile ->
                    screenStack.clear()
                    if (profile.getBoolean("profileComplete") == true) home() else profileScreen()
                }
                .addOnFailureListener {
                    screenStack.clear()
                    loginScreen()
                    toast("تعذر التحقق من ملفك؛ سجّل الدخول مرة أخرى")
                }
            return
        }
        super.onBackPressed()
    }

    private fun showExitConfirmation() {
        val dialog = android.app.Dialog(this)
        val density = resources.displayMetrics.density
        fun d(value: Int) = (value * density).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(d(24), d(24), d(24), d(20))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF172638.toInt() else Color.WHITE)
                cornerRadius = d(28).toFloat()
                setStroke(d(1), if (C.darkMode) 0xFF38536C.toInt() else 0xFFE1EAF2.toInt())
            }
            elevation = d(18).toFloat()
        }
        val icon = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (C.darkMode) 0xFF243F58.toInt() else 0xFFEAF4FC.toInt())
            }
            addView(TextView(this@MainActivity).apply {
                text = "↗"
                textSize = 29f
                gravity = Gravity.CENTER
                setTextColor(0xFF65B9F2.toInt())
                typeface = Typeface.DEFAULT_BOLD
            }, FrameLayout.LayoutParams(-1, -1))
        }
        panel.addView(icon, LinearLayout.LayoutParams(d(68), d(68)).apply { bottomMargin = d(16) })
        panel.addView(TextView(this).apply {
            text = "مغادرة DOOSHAT؟"
            textSize = 21f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(C.white)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(8) })
        panel.addView(TextView(this).apply {
            text = "هل تريد الخروج من التطبيق الآن؟"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(C.muted)
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = d(22) })
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val no = TextView(this).apply {
            text = "لا، متابعة"
            textSize = 14f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(C.white)
            background = GradientDrawable().apply {
                setColor(0xFF2389C9.toInt())
                cornerRadius = d(16).toFloat()
            }
            setPadding(d(12), 0, d(12), 0)
            setOnClickListener { dialog.dismiss() }
        }
        val yes = TextView(this).apply {
            text = "نعم، خروج"
            textSize = 14f
            gravity = Gravity.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (C.darkMode) 0xFFFFD1C8.toInt() else 0xFFB7463B.toInt())
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF3A2930.toInt() else 0xFFFFEFED.toInt())
                cornerRadius = d(16).toFloat()
            }
            setPadding(d(12), 0, d(12), 0)
            setOnClickListener {
                dialog.dismiss()
                finishAffinity()
            }
        }
        buttons.addView(no, LinearLayout.LayoutParams(0, d(48), 1f).apply { rightMargin = d(7) })
        buttons.addView(yes, LinearLayout.LayoutParams(0, d(48), 1f).apply { leftMargin = d(7) })
        panel.addView(buttons, LinearLayout.LayoutParams(-1, -2))
        dialog.setContentView(panel)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels * 0.88f).toInt(), -2)
        dialog.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        dialog.window?.attributes = dialog.window?.attributes?.apply { dimAmount = 0.62f }
    }

    private fun hasRealSignIn(user: com.google.firebase.auth.FirebaseUser): Boolean {
        if (user.isAnonymous) return false
        val providers = user.providerData.map { it.providerId }
        return providers.any { it == "password" || it == "google.com" || it == "phone" } &&
            (!user.email.isNullOrBlank() || !user.phoneNumber.isNullOrBlank())
    }

    private fun authOrNull(): FirebaseAuth? = if (::auth.isInitialized) auth else null
    override fun onPause() {
        isAppVisible = false
        inAppMessageBanner?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        inAppMessageBanner = null
        stopPresence()
        incomingCallsListener?.remove()
        incomingCallsListener = null
        notificationCountListener?.remove()
        notificationCountListener = null
        incomingMessageNotificationListener?.remove()
        incomingMessageNotificationListener = null
        incomingMessageListenerUid = null
        super.onPause()
    }

    private fun handleNotificationIntent() {
        val incoming = intent ?: return
        val type = incoming.getStringExtra("notification_type") ?: return
        val senderUid = incoming.getStringExtra("notification_sender").orEmpty()
        incoming.removeExtra("notification_type")
        incoming.removeExtra("notification_sender")
        incoming.removeExtra("notification_target")
        if (type != "app_update" && authOrNull()?.currentUser == null) return
        handler.postDelayed({
            when (type) {
                "message" -> if (senderUid.isNotBlank()) openChat(senderUid) else notificationsScreen()
                "app_update" -> {
                    updateProgressHost?.visibility = View.VISIBLE
                    checkForAppUpdate(manualCheck = true)
                }
                "app_update_ready" -> {
                    updateProgressHost?.visibility = View.VISIBLE
                    val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
                    if (prefs.getString("download_state", "idle") == "completed") {
                        prefs.edit().putString("download_state", "verifying").apply()
                        verifyCompletedUpdate(prefs)
                    } else {
                        val ready = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
                        if (prefs.getBoolean("verified_ready", false) && ready.exists()) {
                            pendingUpdateFile = ready
                            showUpdateProgressPanel(100, true, ready.length(), ready.length())
                        } else {
                            checkForAppUpdate(manualCheck = true)
                        }
                    }
                }
                else -> notificationsScreen()
            }
        }, 350L)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent()
    }

    override fun onResume() {
        super.onResume()
        isAppVisible = true
        if (::auth.isInitialized && ::db.isInitialized) {
            val activeUid = auth.currentUser?.uid
            if (activeUid != null) {
                db.collection("users").document(activeUid).get().addOnSuccessListener { userDoc ->
                    if (userDoc.getString("accountStatus") == "suspended" && auth.currentUser?.uid == activeUid) {
                        auth.signOut()
                        screenStack.clear()
                        loginScreen()
                        android.app.AlertDialog.Builder(this)
                            .setTitle("تم إيقاف الحساب")
                            .setMessage("تم إيقاف حسابك مؤقتًا بواسطة إدارة DOOSHAT. تواصل مع الدعم إذا كنت تعتقد أن هذا القرار صدر بالخطأ.")
                            .setPositiveButton("موافق", null)
                            .show()
                    }
                }
                registerFcmDevice()
                listenForUnreadNotifications()
                listenForIncomingMessageNotifications(activeUid)
                requestNotificationPermissionIfNeeded()
                startPresence()
                startIncomingCallListener()
            }
        }
        val updatePrefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
        val pendingVersion = updatePrefs.getString("pending_update_version", null)
        val installedVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
        if (pendingVersion.isNullOrBlank() || compareVersions(installedVersion, pendingVersion) >= 0) {
            clearUpdateProgressPanel()
        } else {
            val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
            val savedUpdate = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
            val partialUpdate = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.part")
            val expected = prefs.getLong("expected_size", 0L)
            val downloaded = maxOf(prefs.getLong("downloaded_bytes", 0L), partialUpdate.takeIf { it.exists() }?.length() ?: 0L)
            when {
                prefs.getBoolean("verified_ready", false) && savedUpdate.exists() -> {
                    pendingUpdateFile = savedUpdate
                    showUpdateProgressPanel(100, true, savedUpdate.length(), expected.takeIf { it > 0L } ?: savedUpdate.length())
                    updateProgressLabel?.text = "التحديث اجتاز الفحص وجاهز للتثبيت"
                    updateProgressHost?.visibility = View.VISIBLE
                }
                prefs.getString("download_state", "idle") in setOf("completed", "verifying") ||
                    (expected > 0L && partialUpdate.exists() && partialUpdate.length() == expected) -> {
                    showUpdateProgressPanel(99, false, downloaded, expected)
                    updateProgressLabel?.text = "اكتمل التنزيل — جارٍ استعادة فحص الملف"
                    updateProgressHost?.visibility = View.VISIBLE
                    verifyCompletedUpdate(prefs)
                }
                prefs.getString("download_state", "idle") in setOf("starting", "running") -> {
                    showUpdateProgressPanel(if (expected > 0L) ((downloaded * 100L) / expected).toInt().coerceIn(0, 99) else 0, false, downloaded, expected)
                    updateProgressHost?.visibility = View.VISIBLE
                    startUpdateDownloadMonitor()
                }
                else -> {
                    showUpdateProgressPanel(if (expected > 0L) ((downloaded * 100L) / expected).toInt().coerceIn(0, 99) else 0, false, downloaded, expected)
                    updateProgressLabel?.text = if (downloaded > 0L) "التنزيل توقف عند ${formatUpdateSize(downloaded)} — اضغط استكمال" else "التحديث لم يكتمل — اضغط بدء التنزيل"
                    updateRetryButton?.visibility = View.VISIBLE
                    updateProgressHost?.visibility = View.VISIBLE
                }
            }
        }
    }

    private fun showUpdateEdgeIndicator(show: Boolean) {
        val decor = window.decorView as? ViewGroup ?: return
        if (!show) {
            updateEdgeIndicator?.let { indicator -> (indicator.parent as? ViewGroup)?.removeView(indicator) }
            updateEdgeIndicator = null
            return
        }
        var indicator = updateEdgeIndicator
        if (indicator == null) {
            indicator = TextView(this).apply {
                text = "↓"
                textSize = 23f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                background = GradientDrawable().apply {
                    setColor(0xFF1678C8.toInt())
                    cornerRadii = floatArrayOf(dp(16).toFloat(), dp(16).toFloat(), 0f, 0f, 0f, 0f, dp(16).toFloat(), dp(16).toFloat())
                    setStroke(dp(1), 0xFF8CCBFF.toInt())
                }
                elevation = dp(10).toFloat()
                contentDescription = "فتح قائمة تحميل التحديث"
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    updateDrawerOpener?.invoke()
                    updateProgressHost?.visibility = View.VISIBLE
                }
            }
            updateEdgeIndicator = indicator
        }
        if (indicator.parent == null) {
            decor.addView(indicator, FrameLayout.LayoutParams(dp(38), dp(58), Gravity.RIGHT or Gravity.CENTER_VERTICAL))
        }
        indicator.visibility = View.VISIBLE
        indicator.alpha = 0.96f
    }

    private fun formatUpdateSize(bytes: Long): String {
        val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    private fun clearUpdateProgressPanel() {
        File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk").delete()
        pendingUpdateFile = null
        updateProgressPanel?.let { panel -> (panel.parent as? ViewGroup)?.removeView(panel) }
        updateProgressPanel = null
        updateProgressBar = null
        updateProgressLabel = null
        updateInstallButton = null
        updateRetryButton = null
        updatePollRunnable?.let { handler.removeCallbacks(it) }; updatePollRunnable = null
        updateProgressHost?.removeAllViews()
        updateProgressHost?.visibility = View.GONE
        getSharedPreferences("dooshat_update", MODE_PRIVATE).edit().clear().apply()
        showUpdateEdgeIndicator(false)
    }

    private fun clearUpdatePanelIfInstalled(): Boolean {
        val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
        val targetVersion = prefs.getString("pending_update_version", null) ?: return false
        val installedVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.0"
        if (compareVersions(installedVersion, targetVersion) < 0) return false
        clearUpdateProgressPanel()
        return true
    }

    private fun showInAppMessageBanner(title: String, body: String, senderUid: String, eventKey: String) {
        val dedupeKey = eventKey
        val now = android.os.SystemClock.elapsedRealtime()
        if (dedupeKey == lastInAppMessageKey && now - lastInAppMessageAt < 4500L) return
        lastInAppMessageKey = dedupeKey
        lastInAppMessageAt = now
        val decor = window.decorView as? android.view.ViewGroup ?: return
        inAppMessageBanner?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF26343B.toInt() else 0xFFFFFFFF.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF49645A.toInt() else 0xFFD7E2DB.toInt())
            }
            elevation = dp(14).toFloat()
            isClickable = true
            isFocusable = true
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val avatarFrame = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel); setStroke(dp(1), C.blue) }
            clipToOutline = true
        }
        val avatar = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        avatarFrame.addView(avatar, FrameLayout.LayoutParams(-1, -1))
        val fallback = txt(title.take(1).ifBlank { "D" }, 18f, C.blue, true).apply { gravity = Gravity.CENTER }
        avatarFrame.addView(fallback, FrameLayout.LayoutParams(-1, -1))
        banner.addView(avatarFrame, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) })
        val textColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        textColumn.addView(txt(title, 14f, if (C.darkMode) 0xFFFFFFFF.toInt() else 0xFF173B2C.toInt(), true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
        textColumn.addView(txt(body, 13f, if (C.darkMode) 0xFFE2E8E5.toInt() else 0xFF53635A.toInt()).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        banner.addView(textColumn, LinearLayout.LayoutParams(0, -2, 1f))
        db.collection("users").document(senderUid).get().addOnSuccessListener { profile ->
            if (banner.parent != null) {
                val bitmap = decodeProfileImage(profile.getString("photoData"))
                if (bitmap != null) { avatar.setImageBitmap(bitmap); fallback.visibility = View.GONE }
                else { fallback.text = (profile.getString("displayName") ?: title).take(1).uppercase(); fallback.visibility = View.VISIBLE }
            }
        }
        banner.setOnClickListener { decor.removeView(banner); inAppMessageBanner = null; openChat(senderUid) }
        val params = FrameLayout.LayoutParams(-1, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
            leftMargin = dp(12); rightMargin = dp(12); topMargin = dp(12)
        }
        decor.addView(banner, params)
        inAppMessageBanner = banner
        banner.translationY = -dp(110).toFloat()
        banner.animate().translationY(0f).setDuration(280).start()
        handler.postDelayed({
            if (inAppMessageBanner === banner) banner.animate().translationY(-dp(115).toFloat()).alpha(0f)
                .setDuration(220).withEndAction {
                    (banner.parent as? android.view.ViewGroup)?.removeView(banner)
                    if (inAppMessageBanner === banner) inAppMessageBanner = null
                }.start()
        }, 5000)
    }

    private fun listenForIncomingMessageNotifications(uid: String) {
        if (incomingMessageNotificationListener != null && incomingMessageListenerUid == uid) return
        incomingMessageNotificationListener?.remove()
        incomingMessageListenerUid = uid
        val history = getSharedPreferences("dooshat_in_app_messages", MODE_PRIVATE)
        incomingMessageNotificationListener = db.collection("chats")
            .whereArrayContains("participantUids", uid)
            .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    android.util.Log.w("DOOSHAT_MESSAGES", "Chat notification listener failed", error)
                    return@addSnapshotListener
                }
                if (snapshot == null || snapshot.metadata.isFromCache || incomingMessageListenerUid != uid) return@addSnapshotListener
                val visibleRoot = findViewById<FrameLayout>(android.R.id.content)?.getChildAt(0)
                val visibleChat = visibleRoot?.tag as? String
                val firstRun = !history.getBoolean(uid + ":ready", false)
                val changes = history.edit()
                var newest: com.google.firebase.firestore.DocumentSnapshot? = null
                var newestTime: com.google.firebase.Timestamp? = null
                var count = 0
                for (chat in snapshot.documents) {
                    val time = chat.get("lastMessageAt") as? com.google.firebase.Timestamp ?: continue
                    val version = time.seconds.toString() + ":" + time.nanoseconds
                    val key = uid + ":" + chat.id
                    val previous = history.getString(key, null)
                    if (previous == version) continue
                    changes.putString(key, version)
                    val sender = chat.getString("lastSenderUid").orEmpty()
                    if (firstRun || sender.isBlank() || sender == uid || visibleChat == "dooshat_private_chat:" + chat.id) continue
                    count++
                    val latest = newestTime
                    if (latest == null || time.seconds > latest.seconds ||
                        time.seconds == latest.seconds && time.nanoseconds > latest.nanoseconds) {
                        newest = chat
                        newestTime = time
                    }
                }
                changes.putBoolean(uid + ":ready", true).apply()
                val chat = newest ?: return@addSnapshotListener
                val time = newestTime ?: return@addSnapshotListener
                val sender = chat.getString("lastSenderUid").orEmpty()
                val body = chat.getString("lastMessage")?.takeIf { it.isNotBlank() } ?: "وصلك رسالة جديدة"
                showInAppMessageBanner(
                    if (count > 1) "رسائل جديدة" else "رسالة جديدة",
                    body, sender, chat.id + "|" + time.seconds + ":" + time.nanoseconds
                )
            }
    }

    private fun listenForUnreadNotifications() {
        val uid = authOrNull()?.currentUser?.uid ?: return
        notificationCountListener?.remove()
        notificationCountListener = db.collection("users").document(uid).collection("notifications")
            .whereEqualTo("read", false).addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.w("DOOSHAT_NOTIFICATIONS", "Unread notification count listener failed", error)
                    return@addSnapshotListener
                }
                // Never count notifications generated by the signed-in user.
                unreadNotificationCount = snapshot?.documents?.count { it.getString("senderUid") != uid } ?: 0
                notificationBadgeView?.let { badge ->
                    badge.text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString()
                    badge.visibility = if (unreadNotificationCount > 0) View.VISIBLE else View.GONE
                }
            }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            val prefs = getSharedPreferences("dooshat_settings", MODE_PRIVATE)
            val requested = prefs.getBoolean("notification_permission_requested", false)
            if (!requested || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
                prefs.edit().putBoolean("notification_permission_requested", true).apply()
                requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 4117)
            }
        }
    }

    private fun registerFcmDevice() {
        val user = auth.currentUser ?: return
        val messaging = com.google.firebase.messaging.FirebaseMessaging.getInstance()
        messaging.token.addOnSuccessListener { token ->
            if (token.isNullOrBlank() || auth.currentUser?.uid != user.uid) {
                android.util.Log.w("DOOSHAT_FCM", "FCM token is empty or account changed before registration")
                return@addOnSuccessListener
            }
            db.collection("userDevices").document(user.uid).collection("tokens").document(token)
                .set(mapOf(
                    "uid" to user.uid,
                    "token" to token,
                    "platform" to "android",
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ), com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener { android.util.Log.i("DOOSHAT_FCM", "FCM token registered for current user") }
                .addOnFailureListener { android.util.Log.e("DOOSHAT_FCM", "Could not register FCM token in Firestore", it) }
        }.addOnFailureListener {
            android.util.Log.e("DOOSHAT_FCM", "Could not retrieve FCM token", it)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        C.darkMode = getSharedPreferences("dooshat_settings", MODE_PRIVATE).getBoolean("dark_mode", false)
        window.statusBarColor = C.bg
        window.navigationBarColor = C.bg
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        try { FirebaseApp.initializeApp(this) } catch (_: Exception) {}
        com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("dooshat_updates")
            .addOnSuccessListener { android.util.Log.i("DOOSHAT_FCM", "Device subscribed to app update topic") }
            .addOnFailureListener { android.util.Log.e("DOOSHAT_FCM", "App update topic subscription failed", it) }
        auth = FirebaseAuth.getInstance()
        db = FirebaseFirestore.getInstance()
        val keepSignedIn = getSharedPreferences("dooshat_settings", MODE_PRIVATE).getBoolean("remember_me", true)
        if (!keepSignedIn) auth.signOut()
        splash()
        handler.postDelayed({ checkForAppUpdate() }, 3200)
    }

    private fun checkForAppUpdate(manualCheck: Boolean = false) {
        if (manualCheck) toast("جاري التحقق من وجود تحديث...")
        updateExecutor.execute {
            try {
                val connection = (URL("https://api.github.com/repos/dooshat/dooshat/releases/latest").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 12000
                    readTimeout = 12000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "DOOSHAT-Android")
                }
                val response = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val release = JSONObject(response)
                val tag = release.optString("tag_name").removePrefix("v")
                val assetList = release.optJSONArray("assets") ?: return@execute
                var apkUrl: String? = null
                var apkSize = 0L
                var apkDigest = ""
                for (i in 0 until assetList.length()) {
                    val asset = assetList.getJSONObject(i)
                    if (asset.optString("name").endsWith(".apk", true)) {
                        apkUrl = asset.optString("browser_download_url")
                        apkSize = asset.optLong("size", 0L)
                        apkDigest = asset.optString("digest").removePrefix("sha256:")
                        break
                    }
                }
                val installedInfo = packageManager.getPackageInfo(packageName, 0)
                val current = installedInfo.versionName ?: "1.0.0"
                val currentCode = if (android.os.Build.VERSION.SDK_INT >= 28) installedInfo.longVersionCode else installedInfo.versionCode.toLong()
                val publishedCode = Regex("(?m)^DOOSHAT_VERSION_CODE=(\\d+)\\s*$")
                    .find(release.optString("body").orEmpty())?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                // Keep versionCode monotonic when restarting the visible versionName series.
                val isNewer = if (publishedCode > 0L) publishedCode > currentCode else compareVersions(tag, current) > 0
                if (apkUrl.isNullOrBlank() || !isNewer) {
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed) {
                            clearUpdateProgressPanel()
                            if (manualCheck) toast("أنت تستخدم أحدث إصدار حاليًا")
                        }
                    }
                    return@execute
                }
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    val target = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
                    val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
                    val alreadyDownloaded = prefs.getString("pending_update_version", null) == tag &&
                        prefs.getBoolean("verified_ready", false) && target.exists() && target.length() == apkSize
                    if (alreadyDownloaded) {
                        pendingUpdateFile = target
                        showUpdateProgressPanel(100, true, target.length(), target.length())
                        updateProgressLabel?.text = "التحديث جاهز — اضغط تثبيت عندما تكون مستعدًا"
                        showUpdateReadyNotification(tag)
                    } else if (manualCheck) {
                        // Automatic checks stay silent while the app is open.
                        showModernUpdateDialog(current, tag, apkUrl!!, apkSize, apkDigest)
                    }
                }
            } catch (_: Exception) {
                if (manualCheck) runOnUiThread { if (!isFinishing && !isDestroyed) toast("تعذر التحقق من التحديث. حاول مرة أخرى") }
            }
        }
    }

    private fun showUpdateAvailableNotification(targetVersion: String) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val channelId = "dooshat_update_available_v1"
        val manager = getSystemService(android.app.NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(android.app.NotificationChannel(
                channelId, "تحديثات DOOSHAT", android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "تنبيه عند توفر إصدار جديد من DOOSHAT" })
        }
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", "app_update")
        }
        val pending = PendingIntent.getActivity(
            this, 91091, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = androidx.core.app.NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تحديث جديد من DOOSHAT")
            .setContentText("الإصدار $targetVersion متاح — اضغط لفتح التطبيق")
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle()
                .bigText("الإصدار $targetVersion متاح. افتح DOOSHAT واضغط «تحديث الآن» لبدء التنزيل عندما تكون مستعدًا."))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try { androidx.core.app.NotificationManagerCompat.from(this).notify(91091, notification) }
        catch (error: SecurityException) { android.util.Log.e("DOOSHAT_UPDATE", "Could not show update-available notification", error) }
    }

    private fun showUpdateReadyNotification(targetVersion: String) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val channelId = "dooshat_update_ready_v1"
        val manager = getSystemService(android.app.NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(android.app.NotificationChannel(
                channelId, "تحديثات DOOSHAT", android.app.NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "تنبيه عند اكتمال تنزيل تحديث التطبيق"
                enableVibration(true)
                setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION),
                    android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION).build())
            })
        }
        val open = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("notification_type", "app_update")
        }
        val id = 91090
        val pending = PendingIntent.getActivity(
            this, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = androidx.core.app.NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("تحديث DOOSHAT جاهز")
            .setContentText("الإصدار $targetVersion تم تنزيله. افتح التطبيق واضغط تثبيت.")
            .setStyle(androidx.core.app.NotificationCompat.BigTextStyle()
                .bigText("الإصدار $targetVersion تم تنزيله. افتح التطبيق واضغط تثبيت لإكمال التحديث."))
            .setPriority(androidx.core.app.NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()
        try { androidx.core.app.NotificationManagerCompat.from(this).notify(id, notification) }
        catch (error: SecurityException) { android.util.Log.e("DOOSHAT_UPDATE", "Could not show update-ready notification", error) }
    }

    private fun showModernUpdateDialog(current: String, latest: String, apkUrl: String, expectedSize: Long, expectedSha256: String) {
        val dialog = android.app.Dialog(this)
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(22), dp(22), dp(20))
            background = GradientDrawable().apply {
                setColor(C.panel)
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF344B40.toInt() else 0xFFD7E8DE.toInt())
            }
        }
        val icon = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF263D32.toInt() else 0xFFE1F1E7.toInt())
                cornerRadius = dp(30).toFloat()
            }
        }
        icon.addView(ImageView(this).apply {
            setImageResource(brandLogoResource())
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(9), dp(8), dp(9), dp(8))
        }, FrameLayout.LayoutParams(dp(86), dp(86), Gravity.CENTER))
        card.addView(icon, LinearLayout.LayoutParams(dp(96), dp(96)).apply { bottomMargin = dp(14) })
        card.addView(txt("في تحديث جديد!", 22f, C.white, true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(38)))
        card.addView(txt("نسخة أحدث من DOOSHAT جاهزة ليك", 13f, C.silver).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(28)))
        val versions = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(C.bg)
                cornerRadius = dp(18).toFloat()
            }
        }
        versions.addView(txt("الإصدار المثبت: $current", 13f, C.silver).apply { gravity = Gravity.CENTER })
        versions.addView(txt("الإصدار الجديد: $latest", 16f, C.blue, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        })
        card.addView(versions, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(16)
            bottomMargin = dp(18)
        })
        val updateButton = TextView(this).apply {
            text = "تحديث الآن  ↓"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(0xFF10251B.toInt())
            background = GradientDrawable().apply {
                setColor(C.blue)
                cornerRadius = dp(18).toFloat()
            }
            setOnClickListener {
                dialog.dismiss()
                downloadAndInstallUpdate(apkUrl, latest, expectedSize, expectedSha256)
            }
        }
        card.addView(updateButton, LinearLayout.LayoutParams(-1, dp(52)))
        val laterButton = TextView(this).apply {
            text = "لاحقًا"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(C.silver)
            background = GradientDrawable().apply {
                setColor(C.bg)
                cornerRadius = dp(18).toFloat()
            }
            setOnClickListener { dialog.dismiss() }
        }
        card.addView(laterButton, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        dialog.setContentView(card)
        dialog.setCancelable(true)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(36)).coerceAtMost(dp(420)), -2)
    }

    private fun compareVersions(first: String, second: String): Int {
        val a = first.split(".").map { it.toIntOrNull() ?: 0 }
        val b = second.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun showUpdateProgressPanel(percent: Int, complete: Boolean, downloadedBytes: Long = 0L, totalBytes: Long = 0L) {
        var panel = updateProgressPanel
        if (panel == null) {
            panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    setColor(if (C.darkMode) 0xFF1B2936.toInt() else Color.WHITE)
                    cornerRadius = dp(16).toFloat()
                }
            }
            val title = TextView(this).apply {
                text = "تحديث DOOSHAT"; textSize = 13f; setTextColor(C.white)
                typeface = Typeface.DEFAULT_BOLD
            }
            panel.addView(title, LinearLayout.LayoutParams(-1, dp(24)))
            updateProgressLabel = TextView(this).apply {
                textSize = 11f; setTextColor(C.silver); gravity = Gravity.CENTER_VERTICAL
            }
            panel.addView(updateProgressLabel, LinearLayout.LayoutParams(-1, dp(22)))
            updateProgressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100; progress = 0
                progressTintList = android.content.res.ColorStateList.valueOf(C.blue)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(if (C.darkMode) 0xFF34443D.toInt() else 0xFFE4EEE8.toInt())
            }
            panel.addView(updateProgressBar, LinearLayout.LayoutParams(-1, dp(7)).apply { topMargin = dp(4); bottomMargin = dp(7) })
            updateInstallButton = TextView(this).apply {
                text = "تثبيت التحديث"; textSize = 12f; gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD; setTextColor(0xFF10251B.toInt())
                background = GradientDrawable().apply { setColor(C.blue); cornerRadius = dp(13).toFloat() }
                this.visibility = View.GONE
                setOnClickListener { continueInstallUpdate() }
            }
            panel.addView(updateInstallButton, LinearLayout.LayoutParams(-1, dp(36)))
            updateRetryButton = TextView(this).apply {
                text = "استكمال / إعادة المحاولة"; textSize = 12f; gravity = Gravity.CENTER
                typeface = Typeface.DEFAULT_BOLD; setTextColor(C.white)
                background = GradientDrawable().apply { setColor(if (C.darkMode) 0xFF34495E.toInt() else 0xFF52718C.toInt()); cornerRadius = dp(13).toFloat() }
                visibility = View.GONE
                setOnClickListener { retryUpdateDownload() }
            }
            panel.addView(updateRetryButton, LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(6) })
            updateProgressPanel = panel
        }
        updateProgressBar?.isIndeterminate = false
        updateProgressBar?.progress = percent.coerceIn(0, 100)
        updateProgressLabel?.text = when {
            complete -> "تم التحميل — 100% (${formatUpdateSize(downloadedBytes)})"
            totalBytes > 0L -> "جاري التحميل — ${formatUpdateSize(downloadedBytes)} / ${formatUpdateSize(totalBytes)} • ${percent.coerceIn(1, 99)}%"
            else -> "جاري التحميل — ${percent.coerceIn(1, 99)}%"
        }
        showUpdateEdgeIndicator(true)
        updateInstallButton?.visibility = if (complete) View.VISIBLE else View.GONE
        if (complete) updateRetryButton?.visibility = View.GONE
        val host = updateProgressHost
        if (host != null) {
            (panel.parent as? ViewGroup)?.removeView(panel)
            if (panel.parent == null) host.addView(panel, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
            host.visibility = View.VISIBLE
        }
    }

    private fun downloadAndInstallUpdate(apkUrl: String, targetVersion: String, expectedSize: Long, expectedSha256: String) {
        val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
        val part = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.part")
        val ready = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
        val sameUpdate = prefs.getString("pending_update_version", null) == targetVersion &&
            prefs.getString("download_url", null) == apkUrl &&
            prefs.getLong("expected_size", 0L) == expectedSize
        // Keep a partial file for the same release. Only discard it when the release identity changes.
        if (!sameUpdate) {
            part.delete()
            ready.delete()
        }
        val offset = if (sameUpdate && part.exists()) part.length() else 0L
        prefs.edit()
            .putString("pending_update_version", targetVersion)
            .putString("download_url", apkUrl)
            .putLong("expected_size", expectedSize)
            .putString("expected_sha256", expectedSha256)
            .putString("download_state", "starting")
            .putBoolean("verified_ready", false)
            .putLong("downloaded_bytes", offset)
            .remove("download_id")
            .apply()
        enqueueUpdateDownload(apkUrl, targetVersion, expectedSize, expectedSha256)
    }

    private fun enqueueUpdateDownload(apkUrl: String, targetVersion: String, expectedSize: Long, expectedSha256: String) {
        try {
            val intent = Intent(this, DooshatUpdateDownloadService::class.java).apply {
                action = DooshatUpdateDownloadService.ACTION_START
                putExtra(DooshatUpdateDownloadService.EXTRA_URL, apkUrl)
                putExtra(DooshatUpdateDownloadService.EXTRA_VERSION, targetVersion)
                putExtra(DooshatUpdateDownloadService.EXTRA_SIZE, expectedSize)
            }
            androidx.core.content.ContextCompat.startForegroundService(this, intent)
            pendingUpdateFile = null
            updateInstallButton?.visibility = View.GONE
            updateRetryButton?.visibility = View.GONE
            showUpdateProgressPanel(0, false, 0L, expectedSize)
            updateProgressLabel?.text = "جاري بدء تنزيل تحديث DOOSHAT..."
            updateProgressHost?.visibility = View.VISIBLE
            startUpdateDownloadMonitor()
        } catch (e: Exception) {
            updateProgressLabel?.text = "تعذر بدء التحميل: ${e.message ?: "خطأ غير معروف"}"
            updateRetryButton?.visibility = View.VISIBLE
            updateProgressHost?.visibility = View.VISIBLE
        }
    }

    private fun startUpdateDownloadMonitor() {
        updatePollRunnable?.let { handler.removeCallbacks(it) }
        val task = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
                val state = prefs.getString("download_state", "idle")
                val downloaded = prefs.getLong("downloaded_bytes", 0L)
                val total = prefs.getLong("expected_size", 0L)
                val percent = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
                when (state) {
                    "starting" -> handler.postDelayed(this, 500L)
                    "running" -> {
                        showUpdateProgressPanel(percent.coerceAtMost(99), false, downloaded, total)
                        updateProgressLabel?.text = "جاري التحميل — ${formatUpdateSize(downloaded)} / ${formatUpdateSize(total)} • ${percent.coerceAtMost(99)}%"
                        handler.postDelayed(this, 700L)
                    }
                    "completed" -> {
                        prefs.edit().putString("download_state", "verifying").apply()
                        verifyCompletedUpdate(prefs)
                    }
                    "verifying" -> handler.postDelayed(this, 700L)
                    "failed" -> {
                        val partial = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.part")
                        val actualDownloaded = maxOf(downloaded, partial.takeIf { it.exists() }?.length() ?: 0L)
                        if (total > 0L && actualDownloaded >= total) {
                            prefs.edit().putString("download_state", "verifying").commit()
                            verifyCompletedUpdate(prefs)
                        } else {
                            val failedPercent = if (total > 0L) ((actualDownloaded * 100L) / total).toInt().coerceIn(0, 99) else 0
                            showUpdateProgressPanel(failedPercent, false, actualDownloaded, total)
                            updateProgressLabel?.text = "توقف التنزيل عند ${formatUpdateSize(actualDownloaded)} — اضغط استكمال"
                            updateRetryButton?.visibility = View.VISIBLE
                            updateInstallButton?.visibility = View.GONE
                        }
                    }
                    else -> {
                        updateProgressLabel?.text = "لم يبدأ التحميل — اضغط إعادة المحاولة"
                        updateRetryButton?.visibility = View.VISIBLE
                    }
                }
            }
        }
        updatePollRunnable = task
        handler.post(task)
    }

    private fun verifyCompletedUpdate(prefs: android.content.SharedPreferences) {
        val file = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.part")
        val expectedSize = prefs.getLong("expected_size", 0L)
        val expectedHash = prefs.getString("expected_sha256", "").orEmpty()
        val version = prefs.getString("pending_update_version", "").orEmpty()
        try {
            if (!file.exists() || expectedSize <= 0L || file.length() != expectedSize)
                throw IllegalStateException("الحجم لا يطابق حجم ملف الإصدار المنشور")
            if (expectedHash.isNotBlank()) {
                val digest = java.security.MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
                }
                val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
                if (!actual.equals(expectedHash, ignoreCase = true)) throw IllegalStateException("فشل فحص SHA-256")
            }
            val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0)
                ?: throw IllegalStateException("ملف APK تالف أو غير قابل للقراءة")
            if (info.packageName != packageName || info.versionName != version)
                throw IllegalStateException("هوية التطبيق أو رقم الإصدار لا يطابق التحديث المطلوب")
            val ready = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
            if (ready.exists()) ready.delete()
            if (!file.renameTo(ready)) throw IllegalStateException("تعذر تجهيز ملف التثبيت")
            pendingUpdateFile = ready
            prefs.edit().putBoolean("verified_ready", true).apply()
            showUpdateProgressPanel(100, true, ready.length(), expectedSize)
            updateProgressLabel?.text = "تم التحقق من الحجم والتوقيع البنيوي وSHA-256 — التحديث جاهز للتثبيت"
            updateRetryButton?.visibility = View.GONE
            updateInstallButton?.visibility = View.VISIBLE
            updatePermissionSettingsOpened = false
            updateInstallerLaunched = false
            try { androidx.core.app.NotificationManagerCompat.from(this).cancel(91089) } catch (_: Exception) {}
            showUpdateReadyNotification(version)
        } catch (e: Exception) {
            // A complete but invalid APK must not be verified forever on every retry.
            // Remove the rejected bytes so the next retry fetches a clean copy of the same release.
            try { file.delete() } catch (_: Exception) {}
            val ready = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
            try { ready.delete() } catch (_: Exception) {}
            pendingUpdateFile = null
            prefs.edit()
                .putString("download_state", "failed")
                .putBoolean("verified_ready", false)
                .putLong("downloaded_bytes", 0L)
                .commit()
            updateProgressLabel?.text = "فشل فحص ملف التحديث: ${e.message} — اضغط إعادة المحاولة لتنزيل نسخة سليمة"
            updateProgressBar?.progress = 0
            updateInstallButton?.visibility = View.GONE
            updateRetryButton?.visibility = View.VISIBLE
        }
    }

    private fun retryUpdateDownload() {
        val prefs = getSharedPreferences("dooshat_update", MODE_PRIVATE)
        val url = prefs.getString("download_url", null) ?: run { checkForAppUpdate(manualCheck = true); return }
        val version = prefs.getString("pending_update_version", "").orEmpty()
        val size = prefs.getLong("expected_size", 0L)
        val hash = prefs.getString("expected_sha256", "").orEmpty()
        val partial = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.part")
        if (prefs.getBoolean("verified_ready", false)) {
            continueInstallUpdate()
            return
        }
        if (size > 0L && partial.exists() && partial.length() >= size) {
            verifyCompletedUpdate(prefs)
            return
        }
        when (prefs.getString("download_state", "idle")) {
            "running", "starting" -> {
                updateRetryButton?.visibility = View.GONE
                startUpdateDownloadMonitor()
            }
            "completed" -> verifyCompletedUpdate(prefs)
            else -> downloadAndInstallUpdate(url, version, size, hash)
        }
    }

    private fun launchUpdateInstallWhenReady() {
        val file = pendingUpdateFile ?: File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
        if (!file.exists() || file.length() < 100000 || isFinishing || isDestroyed) return
        pendingUpdateFile = file
        if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            updateProgressLabel?.text = "اسمح بتثبيت التطبيقات من DOOSHAT ثم ارجع"
            if (!updatePermissionSettingsOpened) {
                updatePermissionSettingsOpened = true
                try {
                    startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                } catch (_: Exception) {
                    updateProgressLabel?.text = "اسمح بالتثبيت من إعدادات الهاتف ثم ارجع إلى DOOSHAT"
                }
            }
            return
        }
        updatePermissionSettingsOpened = false
        if (!updateInstallerLaunched) {
            updateInstallerLaunched = true
            installUpdateFile(file)
        }
    }

    private fun continueInstallUpdate() {
        val file = pendingUpdateFile ?: File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "dooshat-update.apk")
        if (!file.exists() || file.length() < 100000) {
            updateProgressLabel?.text = "ملف التحديث غير موجود — أعد التحميل"
            toast("ملف التحديث غير موجود. أعد تنزيله")
            return
        }
        pendingUpdateFile = file
        if (android.os.Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            updateProgressLabel?.text = "اسمح بالتثبيت من هذا المصدر ثم اضغط تثبيت"
            val settings = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            startActivity(settings)
            toast("اسمح بتثبيت التطبيقات من هذا المصدر ثم ارجع واضغط تثبيت")
            return
        }
        installUpdateFile(file)
    }

    private fun installUpdateFile(file: File) {
        try {
            if (!file.exists() || file.length() != getSharedPreferences("dooshat_update", MODE_PRIVATE).getLong("expected_size", -1L) || !getSharedPreferences("dooshat_update", MODE_PRIVATE).getBoolean("verified_ready", false)) throw IllegalStateException("ملف التحديث غير مكتمل أو لم يجتز الفحص")
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
            updateProgressHost?.visibility = View.GONE
        } catch (e: Exception) {
            updateProgressLabel?.text = "تعذر فتح التثبيت — اضغط إعادة المحاولة"
            updateInstallButton?.text = "إعادة فتح التثبيت"
            updateInstallButton?.visibility = View.VISIBLE
            toast("تعذر فتح مثبت التحديث. اضغط إعادة فتح التثبيت")
        }
    }


    private fun brandLogoResource(): Int =
        if (C.darkMode) R.drawable.dooshat_logo_white else R.drawable.dooshat_logo_black

    private fun splash() {
        applySystemBarAppearance()
        val cinematic = DooshatCinematicSplashView(this)
        showScreen(cinematic, false)
        cinematic.play {
            if (!isFinishing && !isDestroyed) routeAfterSplash()
        }
    }

    private fun showWelcomeScreen() {
        val sky = 0xFF72BDFF.toInt()
        val root = FrameLayout(this).apply { setBackgroundColor(sky) }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(28))
        }
        content.addView(txt("أهلاً بك في مجتمع", 24f, 0xFF101820.toInt(), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(4))
        })
        val stampArea = FrameLayout(this)
        val word = txt("دوشات", 43f, 0xFF101820.toInt(), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(62), 0, 0)
        }
        stampArea.addView(word, FrameLayout.LayoutParams(-1, -1))
        val stamp = OrbitLogoView(this).apply {
            scaleX = 0.25f
            scaleY = 0.25f
            rotation = -32f
            translationY = -dp(135).toFloat()
            elevation = dp(12).toFloat()
        }
        stampArea.addView(stamp, FrameLayout.LayoutParams(dp(112), dp(112), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        content.addView(stampArea, LinearLayout.LayoutParams(-1, dp(178)).apply {
            topMargin = dp(2)
            bottomMargin = dp(16)
        })
        content.addView(txt("مكانك بين أصحابك.. شارك لحظاتك وابدأ حكايتك.", 14f, 0xCC101820.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(28))
        })
        val start = action("ابدأ") {
            getSharedPreferences("dooshat_welcome", MODE_PRIVATE).edit()
                .putString("welcome_shown_uid", auth.currentUser?.uid.orEmpty()).apply()
            screenStack.clear()
            home()
        }
        content.addView(start, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        showScreen(root, false)
        stamp.animate().translationY(0f).rotation(0f).scaleX(1f).scaleY(1f)
            .setStartDelay(260).setDuration(620)
            .setInterpolator(android.view.animation.OvershootInterpolator(1.35f)).start()
    }

    private fun isEmailVerificationExempt(user: com.google.firebase.auth.FirebaseUser, callback: (Boolean) -> Unit) {
        val exemptPhones = setOf("201000000000", "201234567890", "201234567800")
        fun matches(phone: String?): Boolean =
            !phone.isNullOrBlank() && phone.filter { it.isDigit() } in exemptPhones

        if (matches(user.phoneNumber)) {
            callback(true)
            return
        }
        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { profile -> callback(matches(profile.getString("phoneNumber"))) }
            .addOnFailureListener { callback(false) }
    }

    private fun routeAfterSplash() {
        applySystemBarAppearance()
        screenStack.clear()
        val current = auth.currentUser
        if (current != null && hasRealSignIn(current)) checkProfile()
        else {
            if (current != null) auth.signOut()
            loginScreen()
        }
    }

    private fun checkProfile() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        if (!hasRealSignIn(user)) {
            auth.signOut()
            screenStack.clear()
            loginScreen()
            toast("لازم تسجل الدخول ببريد أو Google أو رقم هاتف موثّق")
            return
        }
        registerFcmDevice()
        requestNotificationPermissionIfNeeded()
        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                if (auth.currentUser?.uid != user.uid) return@addOnSuccessListener
                val isGoogle = user.providerData.any { it.providerId == "google.com" }
                val hasPassword = user.providerData.any { it.providerId == "password" }
                val savedUsername = doc.getString("username").orEmpty()
                if (isGoogle && (savedUsername.isBlank() || !hasPassword)) {
                    if (doc.getBoolean("profileComplete") == true) {
                        getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit()
                            .putString("google_setup_required_uid", user.uid).apply()
                        home()
                    } else googleCredentialsSetupScreen(savedUsername)
                    return@addOnSuccessListener
                }
                getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit()
                    .remove("google_setup_required_uid").remove("google_setup_banner_hidden_uid").apply()
                if (doc.exists() && doc.getBoolean("profileComplete") == true) home() else profileScreen()
            }
            .addOnFailureListener {
                screenStack.clear()
                loginScreen()
                toast("تعذر التحقق من ملف الحساب؛ حاول تسجيل الدخول مرة أخرى")
            }
    }

    private fun savedAccountsPrefs() = getSharedPreferences("dooshat_saved_accounts", MODE_PRIVATE)
    private fun savedAccounts(): org.json.JSONArray = try {
        org.json.JSONArray(savedAccountsPrefs().getString("accounts", "[]") ?: "[]")
    } catch (_: Exception) { org.json.JSONArray() }

    private fun accountEncryptionKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "dooshat_saved_accounts_aes"
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance("AES", "AndroidKeyStore")
        generator.init(android.security.keystore.KeyGenParameterSpec.Builder(
            alias, android.security.keystore.KeyProperties.PURPOSE_ENCRYPT or android.security.keystore.KeyProperties.PURPOSE_DECRYPT
        ).setBlockModes(android.security.keystore.KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(android.security.keystore.KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }

    private fun encryptSavedPassword(password: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, accountEncryptionKey())
        val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        return android.util.Base64.encodeToString(cipher.iv + encrypted, android.util.Base64.NO_WRAP)
    }

    private fun decryptSavedPassword(value: String): String {
        val raw = android.util.Base64.decode(value, android.util.Base64.NO_WRAP)
        val iv = raw.copyOfRange(0, 12)
        val data = raw.copyOfRange(12, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, accountEncryptionKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private fun storeSavedAccount(email: String, password: String, name: String, photoData: String, photoUrl: String) {
        val accounts = savedAccounts()
        val updated = org.json.JSONArray()
        for (i in 0 until accounts.length()) {
            val item = accounts.optJSONObject(i) ?: continue
            if (!item.optString("email").equals(email, true)) updated.put(item)
        }
        updated.put(org.json.JSONObject().apply {
            put("email", email); put("password", encryptSavedPassword(password))
            put("name", name); put("photoData", photoData); put("photoUrl", photoUrl)
            put("savedAt", System.currentTimeMillis())
        })
        savedAccountsPrefs().edit().putString("accounts", updated.toString()).apply()
    }

    private fun askToSaveAccount(email: String, password: String) {
        db.collection("users").document(auth.currentUser?.uid ?: return).get()
            .addOnSuccessListener { profile ->
                val name = profile.getString("displayName") ?: auth.currentUser?.displayName ?: email.substringBefore("@")
                val photoData = profile.getString("photoData") ?: ""
                val photoUrl = profile.getString("photoUrl") ?: auth.currentUser?.photoUrl?.toString().orEmpty()
                android.app.AlertDialog.Builder(this)
                    .setTitle("حفظ الحساب على هذا الجهاز؟")
                    .setMessage("سيتم حفظ بيانات الدخول بشكل مشفّر على هذا الجهاز لتتمكن من الدخول لاحقًا بلمسة واحدة.")
                    .setNegativeButton("ليس الآن", null)
                    .setPositiveButton("حفظ الحساب") { _, _ ->
                        try {
                            storeSavedAccount(email, password, name, photoData, photoUrl)
                            toast("تم حفظ الحساب على هذا الجهاز")
                        } catch (e: Exception) { toast("تعذر حفظ الحساب بأمان: ${e.localizedMessage ?: "خطأ غير معروف"}") }
                    }.show()
            }
            .addOnFailureListener { toast("تعذر تحميل بيانات الحساب لحفظه") }
    }

    private fun savedAccountsScreen() {
        val accounts = savedAccounts()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(16), dp(20), dp(20)); setBackgroundColor(C.bg)
        }
        root.addView(homeShortcut())
        root.addView(txt("اختيار حساب", 25f, C.white, true))
        root.addView(txt("اختر حسابًا محفوظًا للدخول مباشرة", 14f, C.muted).apply { setPadding(0, dp(5), 0, dp(18)) })
        if (accounts.length() == 0) root.addView(txt("لا توجد حسابات محفوظة على هذا الجهاز", 15f, C.muted).apply { gravity = Gravity.CENTER; setPadding(0, dp(30), 0, dp(30)) })
        for (i in 0 until accounts.length()) {
            val item = accounts.optJSONObject(i) ?: continue
            val email = item.optString("email")
            val name = item.optString("name", email.substringBefore("@"))
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10))
                background = shape(C.panel, 0x223F83B5, 1)
            }
            val avatar = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; background = shape(C.blue, 0x00000000, 0); clipToOutline = true }
            val bitmap = decodeProfileImage(item.optString("photoData"))
            if (bitmap != null) avatar.setImageBitmap(bitmap) else avatar.setImageDrawable(android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(C.blue)
            })
            row.addView(avatar, LinearLayout.LayoutParams(dp(54), dp(54)))
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
            info.addView(txt(name, 16f, C.white, true))
            info.addView(txt(email, 12f, C.muted))
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(txt("⋮", 25f, C.silver).apply {
                setPadding(dp(12), dp(4), dp(12), dp(4))
                setOnClickListener {
                    android.app.AlertDialog.Builder(this@MainActivity).setTitle("إدارة الحساب")
                        .setItems(arrayOf("تسجيل الدخول", "حذف الحساب المحفوظ")) { _, which ->
                            if (which == 0) confirmSavedAccount(item)
                            else android.app.AlertDialog.Builder(this@MainActivity).setTitle("حذف الحساب المحفوظ؟")
                                .setMessage("سيتم حذف بيانات الدخول من هذا الجهاز فقط، ولن يتم حذف حساب DOOSHAT.")
                                .setNegativeButton("إلغاء", null)
                                .setPositiveButton("حذف") { _, _ -> removeSavedAccount(email); savedAccountsScreen() }.show()
                        }.show()
                }
            })
            row.setOnClickListener { confirmSavedAccount(item) }
            root.addView(row, LinearLayout.LayoutParams(-1, dp(78)).apply { bottomMargin = dp(10) })
        }
        root.addView(action("إضافة حساب آخر") { loginScreen() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(12) })
        root.addView(action("رجوع لتسجيل الدخول") { loginScreen() }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        showScreen(root, false)
    }

    private fun removeSavedAccount(email: String) {
        val current = savedAccounts(); val filtered = org.json.JSONArray()
        for (i in 0 until current.length()) {
            val item = current.optJSONObject(i) ?: continue
            if (!item.optString("email").equals(email, true)) filtered.put(item)
        }
        savedAccountsPrefs().edit().putString("accounts", filtered.toString()).apply()
        toast("تم حذف الحساب المحفوظ من هذا الجهاز")
    }

    private fun confirmSavedAccount(item: org.json.JSONObject) {
        val email = item.optString("email")
        val name = item.optString("name", email.substringBefore("@"))
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(30), dp(24), dp(24)); setBackgroundColor(C.bg)
        }
        val avatar = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; clipToOutline = true }
        decodeProfileImage(item.optString("photoData"))?.let { avatar.setImageBitmap(it) }
        root.addView(avatar, LinearLayout.LayoutParams(dp(172), dp(172)))
        root.addView(txt(name, 27f, C.white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(6)) })
        root.addView(txt(email, 14f, C.muted).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(26)) })
        root.addView(action("تأكيد تسجيل الدخول") {
            try {
                val password = decryptSavedPassword(item.optString("password"))
                showAuthLoading("جاري تسجيل الدخول...")
                auth.signInWithEmailAndPassword(email, password).addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) checkProfile()
                    else { loginScreen(); toast("تعذر الدخول بهذا الحساب؛ قد تكون كلمة المرور تغيّرت. سجّل الدخول يدويًا ثم احفظه من جديد.") }
                }
            } catch (e: Exception) { loginScreen(); toast("تعذر فتح بيانات الحساب المحفوظة؛ سجّل الدخول من جديد") }
        }, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(action("اختيار حساب آخر") { savedAccountsScreen() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        showScreen(root, false)
    }

    private fun loginScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(24), dp(28), dp(24), dp(24)); setBackgroundColor(C.bg) }
        root.addView(OrbitLogoView(this), LinearLayout.LayoutParams(dp(116), dp(116)))
        root.addView(txt("أهلاً بيك في DOOSHAT", 23f, C.white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)) })
        root.addView(txt("سجّل دخولك للمتابعة", 14f, C.silver).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(14)) })
        if (savedAccounts().length() > 0) root.addView(action("اختيار حساب محفوظ") { savedAccountsScreen() }, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(12) })
        val identity = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); hint = "اسم المستخدم أو البريد الإلكتروني"; textSize = 14f; setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_TEXT; setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(14), 0, dp(14), 0) }
        val password = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); hint = "كلمة المرور"; textSize = 14f; setSingleLine(true); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD; setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(14), 0, dp(14), 0) }
        root.addView(identity, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(password, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(10) })
        val rememberMe = CheckBox(this).apply {
            text = "اسألني عن حفظ الحساب بعد تسجيل الدخول"
            isChecked = getSharedPreferences("dooshat_settings", MODE_PRIVATE).getBoolean("remember_me", true)
            setTextColor(C.silver)
            buttonTintList = android.content.res.ColorStateList.valueOf(C.blue)
            textSize = 13f
        }
        root.addView(rememberMe, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(4) })
        root.addView(action("تسجيل الدخول") {
            val id = identity.text.toString().trim(); val pass = password.text.toString()
            if (id.isBlank() || pass.isBlank()) toast("اكتب اسم المستخدم أو البريد وكلمة المرور")
            else signInWithIdentity(id, pass, rememberMe.isChecked)
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(8) })
        root.addView(googleButton { beginGoogleSignIn() }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        root.addView(txt("إنشاء حساب جديد", 14f, C.blue, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(20), 0, dp(12)); setOnClickListener { createAccountChoiceScreen() } })
        root.addView(action("الدخول بالحساب القديم عن طريق الهاتف") { phoneLoginScreen() }, LinearLayout.LayoutParams(-1, dp(46)))
        showScreen(root, false)
    }

    private fun showAuthLoading(message: String) {
        showScreen(DooshatSkeletonView(this, message), false)
    }

    private fun signInWithIdentity(identity: String, password: String, remember: Boolean) {
        showAuthLoading("جاري تسجيل الدخول...")
        fun attempt(email: String) {
            auth.signInWithEmailAndPassword(email, password).addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit().putBoolean("remember_me", remember).apply()
                    val user = auth.currentUser
                    if (user != null) {
                        handler.postDelayed({ checkProfile() }, 500)
                    } else handler.postDelayed({ checkProfile() }, 500)
                } else {
                    val error = task.exception
                    val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
                        ?: error?.javaClass?.simpleName ?: "UNKNOWN"
                    loginScreen()
                    toast("فشل تسجيل الدخول ($code): ${error?.localizedMessage ?: "راجع البريد وكلمة المرور وإعدادات Firebase"}")
                }
            }
        }
        if (identity.contains("@")) attempt(identity)
        else {
            val handle = identity.removePrefix("@").lowercase()
            db.collection("usernames").document(handle).get().addOnSuccessListener { doc ->
                val uid = doc.getString("uid")
                if (uid.isNullOrBlank()) { loginScreen(); toast("اسم المستخدم غير موجود"); return@addOnSuccessListener }
                db.collection("users").document(uid).get().addOnSuccessListener { profile ->
                    val email = profile.getString("email")
                    if (email.isNullOrBlank()) { loginScreen(); toast("هذا حساب قديم برقم الهاتف؛ استخدم الدخول بالهاتف") } else attempt(email)
                }.addOnFailureListener { loginScreen(); toast("تعذر قراءة الحساب") }
            }.addOnFailureListener { loginScreen(); toast("تعذر البحث عن اسم المستخدم") }
        }
    }

    private fun createAccountChoiceScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(24), dp(32), dp(24), dp(24)); setBackgroundColor(C.bg) }
        root.addView(txt("إنشاء حساب DOOSHAT", 24f, C.white, true).apply { gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(24)) })
        root.addView(action("إنشاء حساب برقم الهاتف") { phoneLoginScreen() }, LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(12) })
        root.addView(action("إنشاء حساب بالبريد الإلكتروني") { emailRegistrationScreen() }, LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(12) })
        root.addView(googleButton { beginGoogleSignIn() }, LinearLayout.LayoutParams(-1, dp(54)))
        root.addView(txt("رجوع لتسجيل الدخول", 14f, C.blue).apply { gravity = Gravity.CENTER; setPadding(0, dp(24), 0, 0); setOnClickListener { loginScreen() } })
        showScreen(root)
    }

    private fun emailRegistrationScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(22), dp(28), dp(22), dp(22)); setBackgroundColor(C.bg) }
        root.addView(txt("إنشاء حساب بالبريد", 23f, C.white, true))
        fun field(h: String, type: Int) = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); hint = h; inputType = type; setSingleLine(true); textSize = 14f; setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(12), 0, dp(12), 0) }
        val email = field("البريد الإلكتروني", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val pass = field("كلمة المرور (6 أحرف على الأقل)", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val confirm = field("تأكيد كلمة المرور", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        listOf(email, pass, confirm).forEach { root.addView(it, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) }) }

        val termsAccepted = android.widget.CheckBox(this@MainActivity).apply {
            text = "أوافق على الشروط والأحكام وسياسة الاستخدام"
            textSize = 13f
            setTextColor(C.white)
            buttonTintList = android.content.res.ColorStateList.valueOf(C.blue)
            isChecked = false
            setOnClickListener {
                isChecked = false
                val termsText = """
مرحبًا بك في DOOSHAT. باستخدامك للمنصة وإنشائك حسابًا، يرجى قراءة القواعد التالية والموافقة عليها:

1- صحة البيانات والحساب: يجب إدخال بيانات صحيحة، والمحافظة على سرية كلمة المرور، وعدم انتحال شخصية أي شخص أو إنشاء حسابات بغرض التضليل أو الإضرار بالآخرين.

2- السلوك والاحترام: يُمنع الإساءة أو التهديد أو التنمر أو التحرش أو نشر خطاب الكراهية أو التشهير أو التحريض على العنف، كما يُمنع إزعاج المستخدمين أو انتهاك خصوصيتهم.

3- المحتوى المنشور: أنت مسؤول عن المنشورات والصور والفيديوهات والرسائل التي تنشرها. يُمنع نشر محتوى غير قانوني أو احتيالي أو مضلل بقصد الضرر، أو محتوى ينتهك حقوق الملكية الفكرية أو خصوصية الآخرين.

4- الأمان والاستخدام المسموح: يُمنع اختراق المنصة أو محاولة تعطيلها أو استغلال الثغرات أو إرسال الرسائل المزعجة أو استخدام أدوات آلية تضر بالخدمة أو بالمستخدمين.

5- الخصوصية والظهور: استخدم إعدادات الخصوصية المتاحة للتحكم في ظهور محتواك. لا تنشر بياناتك الشخصية أو بيانات الآخرين دون ضرورة أو إذن مناسب. وقد تتم معالجة بيانات الحساب والمحتوى اللازم لتشغيل المنصة وحمايتها وفق سياسة الخصوصية.

6- البلاغات والإشراف: يمكنك الإبلاغ عن المحتوى أو الحسابات المخالفة. تحتفظ إدارة DOOSHAT بحق مراجعة البلاغات واتخاذ إجراءات مناسبة، مثل إزالة المحتوى المخالف أو تقييد الحساب أو إيقافه عند مخالفة هذه القواعد.

7- حقوق المحتوى: تظل حقوقك في المحتوى الذي تملكه محفوظة لك. وبنشره على المنصة، تسمح لـ DOOSHAT بعرضه وتخزينه وتوزيعه بالقدر اللازم لتقديم ميزات الخدمة، مع مراعاة إعدادات الخصوصية.

8- توفر الخدمة والتحديثات: قد تتغير ميزات المنصة أو تتوقف مؤقتًا لأعمال الصيانة أو التطوير أو لأسباب أمنية أو تقنية. نعمل على تحسين الخدمة باستمرار ولا نضمن خلوها من الانقطاع أو الأخطاء.

9- الإبلاغ عن المشكلات: عند مواجهة مشكلة أو ملاحظة مخالفة، استخدم وسائل الإبلاغ أو التواصل المتاحة داخل المنصة.

10- الموافقة: بالضغط على «موافق» ثم إنشاء الحساب، تؤكد أنك قرأت هذه الشروط وفهمتها وتوافق على الالتزام بها. إذا لم توافق، يمكنك الرجوع دون إنشاء الحساب.
                """.trimIndent()
                android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("شروط وأحكام استخدام DOOSHAT")
                    .setMessage(termsText)
                    .setPositiveButton("موافق") { _, _ -> isChecked = true }
                    .setNegativeButton("رجوع") { _, _ -> isChecked = false }
                    .setOnCancelListener { isChecked = false }
                    .show()
            }
        }
        root.addView(termsAccepted, LinearLayout.LayoutParams(-1, dp(56)).apply { topMargin = dp(10) })

        root.addView(action("متابعة") {
            val mail = email.text.toString().trim(); val p = pass.text.toString()
            if (!termsAccepted.isChecked) toast("يجب قراءة الشروط والأحكام والموافقة عليها أولًا")
            else if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) toast("اكتب بريدًا صحيحًا")
            else if (p.length < 6) toast("كلمة المرور لازم تكون 6 أحرف على الأقل")
            else if (p != confirm.text.toString()) toast("كلمتا المرور غير متطابقتين")
            else {
                showAuthLoading("جاري إنشاء الحساب...")
                auth.createUserWithEmailAndPassword(mail, p).addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        val user = auth.currentUser!!
                        requestNotificationPermissionIfNeeded()
                        auth.setLanguageCode("ar")
                        user.sendEmailVerification().addOnCompleteListener(this) { verifyTask ->
                            db.collection("users").document(user.uid).set(hashMapOf("uid" to user.uid, "email" to mail, "emailVerified" to false, "profileComplete" to false, "termsAccepted" to true, "termsVersion" to "2026-12-25"))
                                .addOnCompleteListener {
                                    if (verifyTask.isSuccessful) emailVerificationScreen(mail)
                                    else {
                                        emailVerificationScreen(mail)
                                        val error = verifyTask.exception
                                        val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
                                            ?: error?.javaClass?.simpleName ?: "UNKNOWN"
                                        toast("الحساب اتعمل لكن رسالة التأكيد فشلت ($code): ${error?.localizedMessage ?: "راجع إعدادات Firebase"}")
                                    }
                                }
                        }
                    } else { loginScreen(); toast("تعذر إنشاء الحساب؛ فعّل Email/Password في Firebase") }
                }
            }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(16) })
        root.addView(action("رجوع") { createAccountChoiceScreen() }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
        showScreen(root)
    }


    private fun googleButton(onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = shape(0xFFFFFFFF.toInt(), 0xFFD6EEE0.toInt(), 1)
            setOnClickListener { onClick() }
        }
        row.addView(TextView(this).apply {
            text = "G"; textSize = 25f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(0xFF4285F4.toInt()); gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(dp(34), -1))
        row.addView(TextView(this).apply {
            text = "المتابعة باستخدام Google"; textSize = 15f
            setTextColor(0xFF202124.toInt()); gravity = Gravity.CENTER
        })
        return row
    }

    private fun beginGoogleSignIn() {
        val webClientId = try { getString(R.string.default_web_client_id) } catch (_: Exception) { "" }
        if (webClientId.isBlank() || webClientId.contains("YOUR_WEB_CLIENT_ID")) {
            toast("يلزم تفعيل Google في Firebase وإضافة Web client ID أولًا")
            return
        }
        try {
            val options = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(webClientId)
                .requestEmail()
                .build()
            val googleClient = GoogleSignIn.getClient(this, options)
            // Clear the previously selected Google account so the account chooser is shown again.
            googleClient.signOut().addOnCompleteListener(this) {
                try {
                    startActivityForResult(googleClient.signInIntent, googleSignInRequest)
                } catch (_: Exception) {
                    toast("تعذر فتح اختيار حساب Google")
                }
            }
        } catch (_: Exception) { toast("تعذر فتح تسجيل الدخول باستخدام Google") }
    }

    private fun handleGoogleSignIn(data: Intent?) {
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(data)
                .getResult(ApiException::class.java)
            val idToken = account.idToken ?: throw IllegalStateException("لم يصل رمز Google")
            showAuthLoading("جاري تسجيل الدخول باستخدام Google...")
            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .addOnCompleteListener(this) { task ->
                    if (task.isSuccessful) {
                        val user = auth.currentUser
                        if (user == null) {
                            screenStack.clear()
                            loginScreen()
                            toast("تم الاتصال بـ Google لكن تعذر استكمال تسجيل الدخول")
                            return@addOnCompleteListener
                        }
                        val userRef = db.collection("users").document(user.uid)
                        userRef.get()
                            .addOnSuccessListener { doc ->
                                if (auth.currentUser?.uid != user.uid) return@addOnSuccessListener
                                if (doc.exists()) {
                                    checkProfile()
                                } else {
                                    userRef.set(hashMapOf(
                                        "uid" to user.uid,
                                        "email" to (user.email ?: account.email.orEmpty()),
                                        "displayName" to (user.displayName ?: account.displayName.orEmpty()),
                                        "photoUrl" to (user.photoUrl?.toString() ?: account.photoUrl?.toString().orEmpty()),
                                        "emailVerified" to true,
                                        "profileComplete" to false
                                    )).addOnSuccessListener {
                                        if (auth.currentUser?.uid == user.uid) checkProfile()
                                    }.addOnFailureListener { error ->
                                        screenStack.clear()
                                        loginScreen()
                                        val detail = error.localizedMessage ?: "خطأ غير معروف"
                                        toast("تم تسجيل الدخول لكن تعذر إنشاء ملف الحساب: $detail")
                                    }
                                }
                            }
                            .addOnFailureListener { error ->
                                screenStack.clear()
                                loginScreen()
                                val detail = error.localizedMessage ?: "خطأ غير معروف"
                                toast("تم تسجيل الدخول لكن تعذر تحميل بيانات الحساب: $detail")
                            }
                    } else {
                        val error = task.exception
                        val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
                            ?: error?.javaClass?.simpleName ?: "UNKNOWN"
                        screenStack.clear()
                        loginScreen()
                        toast("فشل دخول Google ($code): ${error?.localizedMessage ?: "راجع إعدادات Firebase وSHA-1"}")
                    }
                }
        } catch (_: ApiException) {
            screenStack.clear()
            loginScreen()
            toast("تم إلغاء تسجيل الدخول أو تعذر اختيار حساب Google")
        } catch (e: Exception) {
            screenStack.clear()
            loginScreen()
            toast(e.localizedMessage ?: "تعذر تسجيل الدخول باستخدام Google")
        }
    }

    private fun googleCredentialsSetupScreen(existingUsername: String = "") {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val alreadyHasPassword = user.providerData.any { it.providerId == "password" }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(26), dp(22), dp(22))
            setBackgroundColor(C.bg)
        }
        root.addView(OrbitLogoView(this), LinearLayout.LayoutParams(dp(94), dp(94)))
        root.addView(txt("أمّن حسابك في DOOSHAT", 22f, C.white, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(8))
        })
        root.addView(txt("حساب Google جاهز. اختار اسم مستخدم وكلمة مرور عشان تقدر تدخل بيهم بدل Google كمان.", 13f, C.silver).apply {
            gravity = Gravity.CENTER
            setPadding(dp(4), 0, dp(4), dp(14))
        })
        val warning = TextView(this).apply {
            text = "⚠ مهم: أضف اسم مستخدم وكلمة مرور لحماية إمكانية الدخول إلى حسابك."
            textSize = 12f
            setTextColor(0xFF9B1C1C.toInt())
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = GradientDrawable().apply {
                setColor(0xFFFFE7E7.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), 0xFFE9A0A0.toInt())
            }
        }
        root.addView(warning, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        fun field(hintText: String, inputType: Int) = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = hintText
            setSingleLine(true)
            textSize = 14f
            setTextColor(C.white)
            setHintTextColor(C.muted)
            this.inputType = inputType
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            setPadding(dp(14), 0, dp(14), 0)
        }
        val username = field("اسم المستخدم بالإنجليزية", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        username.setText(existingUsername)
        val password = field("كلمة المرور الجديدة (6 أحرف على الأقل)", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val confirm = field("تأكيد كلمة المرور", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        root.addView(username, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
        if (!alreadyHasPassword) {
            root.addView(password, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
            root.addView(confirm, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
        } else {
            root.addView(txt("كلمة المرور مفعّلة بالفعل. سيكفي اختيار اسم مستخدم للدخول به.", 12f, C.muted)
                .apply { setPadding(dp(4), 0, dp(4), dp(10)) })
        }
        root.addView(action("حفظ وتفعيل الدخول باسم المستخدم") {
            val handle = username.text.toString().trim().removePrefix("@").lowercase()
            val pass = password.text.toString()
            if (!handle.matches(Regex("^[a-z0-9_]{3,20}$"))) {
                toast("اسم المستخدم من 3 إلى 20 حرفًا أو رقمًا أو _")
                return@action
            }
            if (!alreadyHasPassword && pass.length < 6) { toast("كلمة المرور لازم تكون 6 أحرف على الأقل"); return@action }
            if (!alreadyHasPassword && pass != confirm.text.toString()) { toast("كلمتا المرور غير متطابقتين"); return@action }
            val email = user.email
            if (email.isNullOrBlank()) { toast("حساب Google لا يحتوي على بريد متاح"); return@action }
            showAuthLoading("جاري تأمين حسابك...")
            val handleRef = db.collection("usernames").document(handle)
            val userRef = db.collection("users").document(user.uid)
            fun saveUsernameAndContinue() {
                db.runTransaction { tx ->
                    val existing = tx.get(handleRef)
                    val ownerUid = existing.getString("uid")
                    if (existing.exists() && ownerUid != user.uid) throw IllegalStateException("USERNAME_TAKEN")
                    tx.set(handleRef, hashMapOf("uid" to user.uid, "username" to handle,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                    tx.set(userRef, mapOf("uid" to user.uid, "email" to email, "username" to handle,
                        "googlePasswordEnabled" to true, "emailVerified" to true,
                        "profileComplete" to false,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()), com.google.firebase.firestore.SetOptions.merge())
                    null
                }.addOnSuccessListener {
                    pendingGoogleUsername = handle
                    toast("تم تفعيل الدخول بالبريد واسم المستخدم")
                    db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
                        if (profile.getBoolean("profileComplete") == true) home() else profileScreen()
                    }.addOnFailureListener { profileScreen() }
                }.addOnFailureListener { error ->
                    loginScreen()
                    if (error.message?.contains("USERNAME_TAKEN") == true) toast("اسم المستخدم محجوز، اختار اسمًا آخر")
                    else toast("تعذر حفظ اسم المستخدم: ${error.localizedMessage ?: "حاول مرة أخرى"}")
                }
            }
            if (alreadyHasPassword) {
                saveUsernameAndContinue()
            } else {
                val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(email, pass)
                user.linkWithCredential(credential).addOnSuccessListener { saveUsernameAndContinue() }
                    .addOnFailureListener { error ->
                        loginScreen()
                        val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode.orEmpty()
                        if (code.contains("credential-already-in-use") || code.contains("email-already-in-use"))
                            toast("هذا البريد مرتبط بحساب آخر بالفعل. سجّل الدخول للحساب الأصلي واربط Google من إعداداته.")
                        else toast("تعذر ربط كلمة المرور بحساب Google: ${error.localizedMessage ?: "راجع إعدادات Firebase"}")
                    }
            }
        }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(4) })
        root.addView(txt("تسجيل الخروج", 13f, C.blue).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
            setOnClickListener { auth.signOut(); screenStack.clear(); loginScreen() }
        })
        showScreen(root, false)
    }

    private fun emailVerificationScreen(email: String) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(dp(24), dp(28), dp(24), dp(24)); setBackgroundColor(C.bg)
        }
        root.addView(OrbitLogoView(this), LinearLayout.LayoutParams(dp(108), dp(108)))
        root.addView(txt("تأكيد البريد الإلكتروني", 23f, C.white, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(10))
        })
        root.addView(txt("أرسلنا رابط تأكيد إلى:", 14f, C.silver).apply { gravity = Gravity.CENTER })
        root.addView(txt(email, 15f, C.blue, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(18))
        })
        root.addView(txt("افتح رسالة DOOSHAT واضغط على رابط التأكيد، ثم ارجع واضغط تم التأكيد.", 14f, C.white).apply {
            gravity = Gravity.CENTER; setPadding(0, 0, 0, dp(18))
        })
        root.addView(action("تم التأكيد — متابعة") {
            val user = auth.currentUser
            if (user == null) { loginScreen(); return@action }
            user.reload().addOnCompleteListener(this) {
                val refreshed = auth.currentUser
                if (refreshed?.isEmailVerified == true) {
                    db.collection("users").document(refreshed.uid).update("emailVerified", true)
                        .addOnCompleteListener { checkProfile() }
                } else toast("لسه البريد مش متأكد. افتح رسالة Gmail واضغط رابط التأكيد.")
            }
        }, LinearLayout.LayoutParams(-1, dp(52)))
        root.addView(action("لاحقًا — الدخول إلى DOOSHAT") {
            val user = auth.currentUser
            if (user != null) getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit()
                .putString("verification_banner_hidden_uid", user.uid).apply()
            checkProfile()
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        root.addView(action("إعادة إرسال رسالة التأكيد") {
            val user = auth.currentUser
            if (user == null) { loginScreen(); return@action }
            auth.setLanguageCode("ar")
            user.sendEmailVerification().addOnSuccessListener {
                toast("تم إرسال رسالة تأكيد جديدة. راجع الوارد والرسائل غير المرغوب فيها")
            }.addOnFailureListener { error ->
                val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
                    ?: error.javaClass.simpleName
                val detail = error.localizedMessage ?: "خطأ غير معروف"
                toast("فشل إرسال التأكيد ($code): $detail")
            }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(10) })
        root.addView(txt("تسجيل الخروج والعودة", 14f, C.blue).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(18), 0, 0)
            setOnClickListener { auth.signOut(); loginScreen() }
        })
        showScreen(root, false)
    }

    private fun phoneLoginScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(24), dp(28), dp(24), dp(24)); setBackgroundColor(C.bg) }
        root.addView(OrbitLogoView(this), LinearLayout.LayoutParams(dp(116), dp(116)))
        root.addView(txt("الدخول أو التسجيل برقم الهاتف", 21f, C.white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(20)) })

        val countryCode = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            setText("+20"); hint = "+20"; textSize = 16f; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(12), 0, dp(12), 0)
        }
        countryCode.isFocusable = false
        countryCode.isClickable = true
        val phone = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "رقم الهاتف بدون كود الدولة"; textSize = 16f; setSingleLine(true)
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(14), 0, dp(14), 0)
        }
        val countryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        countryRow.addView(countryCode, LinearLayout.LayoutParams(dp(88), dp(54)).apply { marginEnd = dp(8) })
        countryRow.addView(phone, LinearLayout.LayoutParams(0, dp(54), 1f))
        root.addView(countryRow)

        val inferredCountry = try { java.util.Locale.getDefault().country.uppercase() } catch (_: Exception) { "EG" }
        val initialCode = if (inferredCountry == "EG" || inferredCountry.isBlank()) "+20" else countryDialCode(inferredCountry) ?: "+20"
        countryCode.setText(initialCode)
        var detectedRegion = inferredCountry.ifBlank { "EG" }
        fun updateCountryFromNumber(raw: String) {
            val digits = raw.filter { it.isDigit() }
            if (raw.startsWith("+")) {
                val match = listOf("971" to "AE", "966" to "SA", "965" to "KW", "974" to "QA", "973" to "BH", "968" to "OM", "962" to "JO", "961" to "LB", "20" to "EG", "1" to "US")
                    .firstOrNull { digits.startsWith(it.first) }
                if (match != null) { detectedRegion = match.second; countryCode.setText("+${match.first}") }
            } else if (digits.startsWith("010") || digits.startsWith("011") || digits.startsWith("012") || digits.startsWith("015")) {
                detectedRegion = "EG"; countryCode.setText("+20")
            }
        }
        phone.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { updateCountryFromNumber(s?.toString().orEmpty()) }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        countryCode.setOnClickListener {
            val choices = arrayOf("مصر +20", "السعودية +966", "الإمارات +971", "الكويت +965", "قطر +974", "الأردن +962", "الولايات المتحدة +1")
            val codes = arrayOf("+20", "+966", "+971", "+965", "+974", "+962", "+1")
            android.app.AlertDialog.Builder(this).setTitle("اختر كود الدولة")
                .setItems(choices) { _, which -> countryCode.setText(codes[which]) }.show()
        }
        root.addView(txt("سيتم اختيار كود الدولة تلقائيًا حسب إعدادات الجهاز أو بادئة الرقم، ويمكنك تغييره بالضغط على الكود.", 12f, C.muted).apply { setPadding(0, dp(8), 0, dp(4)) })
        root.addView(action("إرسال كود التحقق") {
            val rawPhone = phone.text.toString().trim().replace(" ", "").replace("-", "").replace("(", "").replace(")", "")
            val national = rawPhone.filter { it.isDigit() }
            val code = countryCode.text.toString().trim()
            val normalized = when {
                rawPhone.startsWith("+") -> "+" + national
                rawPhone.startsWith("00") -> "+" + national.drop(2)
                national.isBlank() -> ""
                code == "+20" && national.startsWith("0") -> code + national.drop(1)
                else -> code + national
            }
            if (!normalized.matches(Regex("^\\+[1-9][0-9]{7,14}$"))) {
                toast("اكتب رقمك بشكل صحيح. مثال مصر: 01012345678 مع كود +20")
            } else { phoneNumber = normalized; showAuthLoading("جاري إرسال كود التحقق إلى $normalized..."); sendPhoneCode(normalized, null) }
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(14) })
        root.addView(txt("رجوع", 14f, C.blue).apply { gravity = Gravity.CENTER; setPadding(0, dp(20), 0, 0); setOnClickListener { loginScreen() } })
        showScreen(root)
    }

    private fun countryDialCode(region: String): String? = when (region) {
        "EG" -> "+20"; "SA" -> "+966"; "AE" -> "+971"; "KW" -> "+965"; "QA" -> "+974"
        "BH" -> "+973"; "OM" -> "+968"; "JO" -> "+962"; "LB" -> "+961"; "US", "CA" -> "+1"
        "GB" -> "+44"; "DE" -> "+49"; "FR" -> "+33"; "IT" -> "+39"; "ES" -> "+34"
        "TR" -> "+90"; "MA" -> "+212"; "DZ" -> "+213"; "TN" -> "+216"; "SD" -> "+249"
        else -> null
    }

    private fun sendPhoneCode(number: String, token: PhoneAuthProvider.ForceResendingToken?) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                signInWithPhoneCredential(credential)
            }
            override fun onVerificationFailed(e: com.google.firebase.FirebaseException) {
                val code = (e as? com.google.firebase.auth.FirebaseAuthException)?.errorCode ?: "AUTH_ERROR"
                val detail = when (code) {
                    "ERROR_INVALID_PHONE_NUMBER", "ERROR_INVALID_PHONE_NUMBER" -> "رقم الهاتف غير مقبول. تأكد من كود الدولة والرقم."
                    "ERROR_OPERATION_NOT_ALLOWED" -> "تسجيل الهاتف غير مفعّل في Firebase Authentication."
                    "ERROR_TOO_MANY_REQUESTS" -> "تم طلب رسائل كثيرة. انتظر قليلًا ثم حاول مرة أخرى."
                    "ERROR_QUOTA_EXCEEDED" -> "تم تجاوز حد رسائل SMS المسموح به في Firebase."
                    "ERROR_APP_NOT_AUTHORIZED" -> "نسخة التطبيق غير معتمدة في Firebase. يلزم إضافة بصمة SHA-1 وSHA-256."
                    "ERROR_CAPTCHA_CHECK_FAILED" -> "فشل التحقق من التطبيق. حدّث Google Play services وتأكد من بصمات التطبيق."
                    "ERROR_MISSING_CLIENT_IDENTIFIER" -> "تعذر التحقق من هوية التطبيق. راجع SHA-256 وإعدادات Firebase."
                    "ERROR_BILLING_NOT_ENABLED" -> "إرسال SMS الفعلي غير متاح قبل تفعيل الفوترة في مشروع Firebase."
                    else -> e.localizedMessage ?: "راجع إعدادات Phone Authentication وسياسة SMS."
                }
                runOnUiThread {
                    phoneLoginScreen()
                    toast("فشل إرسال SMS ($code): $detail")
                }
            }
            override fun onCodeSent(id: String, newToken: PhoneAuthProvider.ForceResendingToken) {
                verificationId = id
                resendToken = newToken
                otpScreen()
            }
        }
        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(number)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(this)
            .setCallbacks(callbacks)
        if (token != null) builder.setForceResendingToken(token)
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
        toast("جاري طلب كود التحقق")
    }

    private fun otpScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(36), dp(24), dp(24))
            setBackgroundColor(C.bg)
        }
        root.addView(txt("تأكيد رقم الهاتف", 24f, C.white, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(12))
        })
        root.addView(txt("أدخل الكود اللي وصلك على $phoneNumber", 14f, C.silver).apply {
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(24))
        })
        val code = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "كود التحقق"
            textSize = 20f
            gravity = Gravity.CENTER
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(C.white)
            setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
        }
        root.addView(code, LinearLayout.LayoutParams(-1, dp(56)))
        root.addView(action("تأكيد ودخول") {
            val id = verificationId
            val value = code.text.toString().trim()
            if (id.isNullOrBlank() || value.length < 6) toast("اكتب كود التحقق المكوّن من 6 أرقام")
            else signInWithPhoneCredential(PhoneAuthProvider.getCredential(id, value))
        }, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(14) })
        root.addView(action("إعادة إرسال الكود") {
            sendPhoneCode(phoneNumber, resendToken)
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(txt("تغيير رقم الهاتف", 13f, C.blue).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, 0)
            setOnClickListener { loginScreen() }
        })
        showScreen(root)
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == googleSignInRequest) {
            if (resultCode == RESULT_OK) handleGoogleSignIn(data) else loginScreen()
            return
        }
        if (requestCode == 9405) {
            if (resultCode == RESULT_OK) home()
            return
        }
        if (resultCode != RESULT_OK) return
        if (requestCode == chatCameraRequest) {
            try {
                val photo = data?.extras?.get("data") as? Bitmap ?: throw IllegalStateException("الكاميرا لم تُرجع صورة")
                val scaled = Bitmap.createScaledBitmap(photo, minOf(1000, photo.width), (photo.height.toFloat() * minOf(1000f / photo.width, 1000f / photo.height)).toInt().coerceAtLeast(1), true)
                val output = ByteArrayOutputStream()
                var quality = 82
                do { output.reset(); scaled.compress(Bitmap.CompressFormat.JPEG, quality, output); quality -= 5 } while (output.size() > 210_000 && quality >= 38)
                if (output.size() > 220_000) throw IllegalStateException("الصورة أكبر من الحد المسموح")
                sendActiveChatPayload("صورة من الكاميرا", mapOf("mediaType" to "image", "imageData" to Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)))
                if (scaled !== photo) scaled.recycle()
                photo.recycle()
            } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر التقاط الصورة") }
            return
        }
        val uri = data?.data ?: return
        if (requestCode == chatImageRequest) {
            try {
                val original = contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
                    ?: throw IllegalStateException("الصورة غير صالحة")
                val scaled = Bitmap.createScaledBitmap(original,
                    minOf(1000, original.width),
                    (original.height.toFloat() * minOf(1000f / original.width, 1000f / original.height)).toInt().coerceAtLeast(1), true)
                val output = ByteArrayOutputStream()
                var quality = 78
                do {
                    output.reset()
                    scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                    quality -= 5
                } while (output.size() > 210_000 && quality >= 38)
                if (output.size() > 220_000) throw IllegalStateException("الصورة كبيرة؛ اختار صورة أصغر")
                val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                sendActiveChatPayload("صورة", mapOf("mediaType" to "image", "imageData" to encoded))
                if (scaled !== original) scaled.recycle()
                original.recycle()
            } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر إرسال الصورة") }
            return
        }
        if (requestCode == chatFileRequest) {
            try {
                val bytes = contentResolver.openInputStream(uri).use { it?.readBytes() }
                    ?: throw IllegalStateException("تعذر قراءة الملف")
                if (bytes.size > 150_000) throw IllegalStateException("حجم الملف أكبر من الحد المسموح (150 كيلوبايت)")
                val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                val name = uri.lastPathSegment?.substringAfterLast('/')?.take(80) ?: "ملف"
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                sendActiveChatPayload("ملف: $name",
                    mapOf("mediaType" to "file", "fileData" to encoded, "fileName" to name, "mimeType" to mime))
            } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر إرسال الملف") }
            return
        }
        if (requestCode == chatContactRequest) {
            try {
                val cursor = contentResolver.query(uri, null, null, null, null)
                cursor?.use {
                    if (it.moveToFirst()) {
                        val nameIndex = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                        val phoneIndex = it.getColumnIndex(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                        val name = if (nameIndex >= 0) it.getString(nameIndex) ?: "جهة اتصال" else "جهة اتصال"
                        val phone = if (phoneIndex >= 0) it.getString(phoneIndex) ?: "" else ""
                        sendActiveChatPayload("جهة اتصال: $name",
                            mapOf("mediaType" to "contact", "contactName" to name.take(100), "contactPhone" to phone.take(40)))
                    }
                }
            } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر قراءة جهة الاتصال") }
            return
        }
        if (requestCode == postImageRequest) {
            try {
                val bitmap = contentResolver.openInputStream(uri).use { stream ->
                    BitmapFactory.decodeStream(stream) ?: throw IllegalStateException("الصورة غير صالحة")
                }
                openPostCropper(bitmap)
            } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر قراءة الصورة") }
            return
        }
        if (requestCode != profileImageRequest) return
        val field = pendingProfileImageField ?: return
        try {
            val original = decodeOrientedProfileBitmap(uri)
            openProfileCropper(original, field)
        } catch (e: Exception) {
            toast(e.localizedMessage ?: "تعذر قراءة الصورة")
            pendingProfileImageField = null
        }
    }

    private fun decodeOrientedProfileBitmap(uri: Uri): Bitmap {
        val source = contentResolver.openInputStream(uri).use { stream ->
            BitmapFactory.decodeStream(stream) ?: throw IllegalStateException("الصورة غير صالحة")
        }
        return try {
            val orientation = contentResolver.openInputStream(uri).use { stream ->
                if (stream == null) androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                else androidx.exifinterface.media.ExifInterface(stream).getAttributeInt(
                    androidx.exifinterface.media.ExifInterface.TAG_ORIENTATION,
                    androidx.exifinterface.media.ExifInterface.ORIENTATION_NORMAL
                )
            }
            val matrix = android.graphics.Matrix()
            when (orientation) {
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                androidx.exifinterface.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
                androidx.exifinterface.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
                androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
                androidx.exifinterface.media.ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            }
            if (matrix.isIdentity) source
            else Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).also { if (it !== source) source.recycle() }
        } catch (_: Exception) { source }
    }

    private fun encodeFullProfilePhoto(source: Bitmap): String {
        val scale = minOf(1f, 900f / maxOf(source.width, source.height))
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        val resized = if (w == source.width && h == source.height) source else Bitmap.createScaledBitmap(source, w, h, true)
        try {
            val output = ByteArrayOutputStream()
            var quality = 82
            do {
                output.reset()
                resized.compress(Bitmap.CompressFormat.JPEG, quality, output)
                quality -= 6
            } while (output.size() > 220_000 && quality >= 40)
            if (output.size() > 240_000) throw IllegalStateException("الصورة كبيرة؛ اختار صورة أصغر")
            return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        } finally {
            if (resized !== source) resized.recycle()
        }
    }

    private fun chooseProfileImage(field: String) {
        pendingProfileImageField = field
        startActivityForResult(Intent(this, DooshatMediaPickerActivity::class.java).putExtra("kind", "image"), profileImageRequest)
    }

    private fun openProfileCropper(original: Bitmap, field: String) {
        val circular = field == "photoData" || field == "signupPhotoData"
        val cropView = ProfileCropView(this, original, circular)
        var addLogo = false
        lateinit var dialog: android.app.AlertDialog
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
            background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(26).toFloat() }
            addView(txt(if (circular) "ظبط الصورة الشخصية" else "ظبط صورة الغلاف", 19f, C.white, true))
            addView(txt("اسحب الصورة للتعديل واستخدم إصبعين للتكبير والتصغير", 12f, C.silver).apply { setPadding(0, dp(6), 0, dp(12)) })
            addView(cropView, LinearLayout.LayoutParams(-1, dp(260)))
            val logoChip = TextView(this@MainActivity).apply {
                text = "＋ إضافة شعار DOOSHAT"; textSize = 12f; gravity = Gravity.CENTER
                setTextColor(C.white); setPadding(dp(14), dp(9), dp(14), dp(9))
                background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(22).toFloat() }
                setOnClickListener { addLogo = !addLogo; text = if (addLogo) "✓ الشعار مضاف" else "＋ إضافة شعار DOOSHAT" }
            }
            addView(logoChip, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(4) })
            addView(action("حفظ الصورة") {
                try {
                    val fullPhoto = if (field == "photoData" || field == "signupPhotoData") encodeFullProfilePhoto(original) else null
                    val cropped = cropView.getCroppedBitmap()
                    val decorated = if (addLogo) addBrandLogo(cropped) else cropped
                    // Keep the crop's exact aspect ratio; never scale width and height independently.
                    val scale = minOf(1f, 900f / maxOf(decorated.width, decorated.height).toFloat())
                    val scaled = Bitmap.createScaledBitmap(
                        decorated,
                        (decorated.width * scale).toInt().coerceAtLeast(1),
                        (decorated.height * scale).toInt().coerceAtLeast(1),
                        true
                    )
                    val output = ByteArrayOutputStream()
                    var quality = 82
                    do {
                        output.reset()
                        scaled.compress(Bitmap.CompressFormat.JPEG, quality, output)
                        quality -= 6
                    } while (output.size() > 220_000 && quality >= 40)
                    if (output.size() > 240_000) throw IllegalStateException("الصورة كبيرة؛ اختار صورة أصغر")
                    val encoded = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    if (field == "signupPhotoData") {
                        pendingSignupPhotoData = encoded
                        pendingSignupFullPhotoData = fullPhoto
                        signupAvatarView?.setImageBitmap(decodeProfileImage(encoded))
                        signupAvatarPlaceholder?.visibility = View.GONE
                        toast("تم تجهيز صورتك الشخصية")
                    } else if (field == "signupCoverData") {
                        pendingSignupCoverData = encoded
                        signupCoverPreview?.setImageBitmap(decodeProfileImage(encoded))
                        toast("تم تجهيز صورة الغلاف")
                    } else {
                        val user = auth.currentUser ?: return@action
                        val updates = hashMapOf<String, Any>(
                            field to encoded,
                            "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        )
                        if (field == "photoData" && fullPhoto != null) updates["photoFullData"] = fullPhoto
                        db.collection("users").document(user.uid).update(updates)
                            .addOnSuccessListener { toast("تم حفظ الصورة بعد تعديلها"); profileScreen(user.uid) }
                            .addOnFailureListener { toast("تعذر حفظ الصورة. راجع قواعد Firestore") }
                    }
                    if (scaled !== decorated) scaled.recycle()
                    if (decorated !== cropped) decorated.recycle()
                    cropped.recycle()
                    original.recycle()
                    dialog.dismiss()
                } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر تجهيز الصورة") }
            }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })
        }
        dialog = android.app.AlertDialog.Builder(this)
            .setView(wrapper)
            .setNegativeButton("إلغاء") { _, _ -> original.recycle() }
            .create()
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(28)), -2)
    }

    private fun choosePostImage() {
        startActivityForResult(Intent(this, PostStudioActivity::class.java).putExtra("openPicker", true), 9405)
    }

    private fun openPostCropper(original: Bitmap) {
        val cropView = ProfileCropView(this, original, false, 1f)
        var addLogo = false
        var sticker = ""
        lateinit var dialog: android.app.AlertDialog
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(8))
            background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(26).toFloat() }
            addView(txt("تعديل صورة المنشور", 19f, C.white, true))
            addView(txt("حرّك الصورة وكبّرها أو صغّرها بإصبعين، وبعدها اضغط اعتماد الصورة.", 12f, C.silver).apply { setPadding(0, dp(6), 0, dp(10)) })
            addView(cropView, LinearLayout.LayoutParams(-1, dp(250)))
            val ratioRow = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER }
            fun addChip(title: String, action: () -> Unit) {
                val chip = TextView(this@MainActivity).apply {
                    text = title; textSize = 11f; gravity = Gravity.CENTER
                    setTextColor(C.white); setPadding(dp(10), dp(9), dp(10), dp(9))
                    background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(20).toFloat() }
                    setOnClickListener { action() }
                }
                ratioRow.addView(chip, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(3); marginEnd = dp(3) })
            }
            addChip("مربع") { cropView.setCropAspectRatio(1f) }
            addChip("طولي") { cropView.setCropAspectRatio(0.8f) }
            addChip("عريض") { cropView.setCropAspectRatio(1.78f) }
            addChip("أصلي") { cropView.setCropAspectRatio(original.width.toFloat() / original.height.coerceAtLeast(1)) }
            addView(ratioRow, LinearLayout.LayoutParams(-1, dp(46)))
            val stickerRow = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER }
            val logo = TextView(this@MainActivity).apply {
                text = "＋ شعار DOOSHAT"; textSize = 11f; gravity = Gravity.CENTER
                setTextColor(C.white); setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(20).toFloat() }
                setOnClickListener { addLogo = !addLogo; text = if (addLogo) "✓ الشعار مضاف" else "＋ شعار DOOSHAT" }
            }
            val stickers = TextView(this@MainActivity).apply {
                text = "ملصق ✨"; textSize = 11f; gravity = Gravity.CENTER
                setTextColor(C.white); setPadding(dp(12), dp(9), dp(12), dp(9))
                background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(20).toFloat() }
                setOnClickListener {
                    val options = arrayOf("✨", "❤️", "🔥", "⭐", "💙", "🎉")
                    android.app.AlertDialog.Builder(this@MainActivity).setTitle("اختار ملصق").setItems(options) { _, index ->
                        sticker = options[index]; text = sticker + " ملصق"
                    }.show()
                }
            }
            stickerRow.addView(logo, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(4) })
            stickerRow.addView(stickers, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginStart = dp(4) })
            addView(stickerRow, LinearLayout.LayoutParams(-1, dp(46)))
            addView(action("اعتماد الصورة") {
                try {
                    val cropped = cropView.getCroppedBitmap()
                    val decorated = if (addLogo || sticker.isNotBlank()) addBrandLogo(cropped, sticker, addLogo) else cropped
                    val scale = minOf(1f, 900f / maxOf(decorated.width, decorated.height))
                    val resized = Bitmap.createScaledBitmap(decorated, (decorated.width * scale).toInt().coerceAtLeast(1), (decorated.height * scale).toInt().coerceAtLeast(1), true)
                    val output = ByteArrayOutputStream()
                    var quality = 82
                    do {
                        output.reset()
                        resized.compress(Bitmap.CompressFormat.JPEG, quality, output)
                        quality -= 6
                    } while (output.size() > 220_000 && quality >= 40)
                    if (output.size() > 240_000) throw IllegalStateException("الصورة كبيرة؛ اختار صورة أصغر")
                    pendingPostImageData = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
                    if (resized !== decorated) resized.recycle()
                    if (decorated !== cropped) decorated.recycle()
                    cropped.recycle()
                    original.recycle()
                    dialog.dismiss()
                    toast("تم اعتماد الصورة. تقدر تكتب المنشور وتنشره.")
                    createPostScreen()
                } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر تجهيز الصورة") }
            }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        }
        dialog = android.app.AlertDialog.Builder(this)
            .setView(wrapper)
            .setNegativeButton("إلغاء") { _, _ -> original.recycle() }
            .create()
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(28)), -2)
    }

    private fun addBrandLogo(source: Bitmap, sticker: String = "", includeLogo: Boolean = true): Bitmap {
        val output = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(output)
        val padding = (minOf(output.width, output.height) * 0.035f).coerceAtLeast(8f)
        if (includeLogo) {
            val drawable = getDrawable(brandLogoResource())
            val size = (minOf(output.width, output.height) * 0.19f).coerceAtLeast(36f).toInt()
            drawable?.setBounds((output.width - size - padding).toInt(), (output.height - size - padding).toInt(), (output.width - padding).toInt(), (output.height - padding).toInt())
            drawable?.setAlpha(235)
            drawable?.draw(canvas)
        }
        if (sticker.isNotBlank()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (minOf(output.width, output.height) * 0.12f).coerceAtLeast(32f)
                setShadowLayer(5f, 1f, 2f, Color.BLACK)
            }
            canvas.drawText(sticker, padding, output.height - padding, paint)
        }
        return output
    }

    private fun decodeProfileImage(value: String?): android.graphics.Bitmap? {
        return try {
            if (value.isNullOrBlank()) null
            else {
                val bytes = Base64.decode(value, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } catch (_: Exception) { null }
    }

    private fun signInWithPhoneCredential(credential: PhoneAuthCredential) {
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                if (task.isSuccessful) {
                    toast("تم تأكيد رقم الهاتف بنجاح")
                    checkProfile()
                } else {
                    toast("الكود غير صحيح أو انتهت صلاحيته")
                }
            }
    }

    private fun profileScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(24), dp(28), dp(24), dp(24)); setBackgroundColor(C.bg) }
        val avatarFrame = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel); setStroke(dp(2), C.blue) }
            clipToOutline = true
            isClickable = true
            setOnClickListener { chooseProfileImage("signupPhotoData") }
        }
        signupAvatarView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setOnClickListener { chooseProfileImage("signupPhotoData") }
        }
        avatarFrame.addView(signupAvatarView, FrameLayout.LayoutParams(-1, -1))
        val avatarLetter = txt("D", 54f, C.blue, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { chooseProfileImage("signupPhotoData") }
        }
        signupAvatarPlaceholder = avatarLetter
        avatarFrame.addView(avatarLetter, FrameLayout.LayoutParams(-1, -1))
        root.addView(avatarFrame, LinearLayout.LayoutParams(dp(112), dp(112)).apply { bottomMargin = dp(7) })
        root.addView(txt("اضغط على حرف D لإضافة صورتك الشخصية (اختياري)", 13f, C.silver).apply {
            gravity = Gravity.CENTER
            setOnClickListener { chooseProfileImage("signupPhotoData") }
        })
        root.addView(txt("صورة الغلاف (اختيارية)", 13f, C.silver, true).apply { setPadding(0, dp(12), 0, dp(5)) })
        signupCoverPreview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { setColor(C.panel); cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0x553F83B5) }
            clipToOutline = true
            setOnClickListener { chooseProfileImage("signupCoverData") }
        }
        root.addView(signupCoverPreview, LinearLayout.LayoutParams(-1, dp(92)))
        root.addView(action("اختيار صورة الغلاف (اختياري)") { chooseProfileImage("signupCoverData") },
            LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(5) })
        root.addView(txt("إنشاء ملفك الشخصي", 23f, C.white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(16), 0, dp(18)) })
        fun field(label: String): EditText = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); hint = label; setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(12), 0, dp(12), 0); textSize = 14f
        }
        val name = field("اسمك الظاهر (مطلوب)")
        val handle = field("اسم المستخدم بالإنجليزية (مطلوب)")
        pendingGoogleUsername?.let { saved -> handle.setText(saved); handle.isEnabled = false }
        val birthday = field("تاريخ الميلاد اختياري YYYY-MM-DD")
        val bio = field("نبذة عنك اختيارية")
        fun clearFieldError(input: EditText) {
            input.background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            input.error = null
        }
        fun markFieldError(input: EditText, message: String) {
            input.background = shape(C.panel, 0xFFE05252.toInt(), 2)
            input.error = message
            input.requestFocus()
            toast(message)
        }
        listOf(name, handle, birthday, bio).forEach { input ->
            root.addView(input, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(9) })
            input.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { clearFieldError(input) }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        val privateAccount = CheckBox(this).apply {
            text = "إنشاء حساب خاص 🔒"
            setTextColor(C.white)
            textSize = 14f
            buttonTintList = android.content.res.ColorStateList.valueOf(C.blue)
        }
        root.addView(privateAccount, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(8) })
        root.addView(txt("في الحساب الخاص، لن يظهر ملفك في البحث إلا عند كتابة اسمك الكامل بالضبط، ولن يرى منشوراتك وصورك إلا أصدقاؤك.", 12f, C.muted), LinearLayout.LayoutParams(-1, -2))
        root.addView(action("إنشاء حسابي والدخول إلى DOOSHAT") {
            val n = name.text.toString().trim()
            val h = handle.text.toString().trim().removePrefix("@").lowercase()
            val birth = birthday.text.toString().trim()
            when {
                n.length < 2 -> markFieldError(name, "اسمك الظاهر لازم يكون حرفين على الأقل")
                h.any { it.code in 0x0600..0x06FF } -> markFieldError(handle, "اسم المستخدم لازم يكون بحروف إنجليزية فقط، وليس حروفًا عربية")
                !h.matches(Regex("^[a-z0-9_]{3,20}$")) -> markFieldError(handle, "اكتب 3 إلى 20 حرفًا إنجليزيًا أو رقمًا أو _ بدون مسافات")
                birth.isNotEmpty() && !birth.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) -> markFieldError(birthday, "صيغة التاريخ غير صحيحة. استخدم YYYY-MM-DD أو اتركه فارغًا")
                birth.isNotEmpty() && runCatching { java.time.LocalDate.parse(birth) }.isFailure -> markFieldError(birthday, "تاريخ الميلاد غير صحيح")
                else -> saveProfile(n, h, birth, bio.text.toString().trim(), privateAccount.isChecked)
            }
        }, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(16) })
        showScreen(root)
    }

    private fun saveProfile(name: String, handle: String, birthday: String, about: String, privateAccount: Boolean = false) {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val userRef = db.collection("users").document(user.uid)
        val handleRef = db.collection("usernames").document(handle)
        db.runTransaction { tx ->
            val existingHandle = tx.get(handleRef)
            if (existingHandle.exists() && existingHandle.getString("uid") != user.uid)
                throw IllegalStateException("USERNAME_TAKEN")
            tx.set(handleRef, hashMapOf("uid" to user.uid, "username" to handle, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
            val profileData = hashMapOf<String, Any>(
                "uid" to user.uid, "phoneNumber" to (user.phoneNumber ?: ""),
                "email" to (user.email ?: ""), "displayName" to name, "username" to handle,
                "birthDate" to birthday, "bio" to about, "photoUrl" to "",
                "photoData" to (pendingSignupPhotoData ?: ""),
                "photoFullData" to (pendingSignupFullPhotoData ?: pendingSignupPhotoData ?: ""),
                "coverData" to (pendingSignupCoverData ?: ""),
                "profileComplete" to true,
                "privateAccount" to privateAccount,
                "defaultPostVisibility" to if (privateAccount) "friends" else "public",
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
            tx.set(userRef, profileData)
            null
        }.addOnSuccessListener {
            pendingSignupPhotoData = null
            pendingSignupFullPhotoData = null
            pendingSignupCoverData = null
            signupAvatarView = null
            signupAvatarPlaceholder = null
            signupCoverPreview = null
            toast("تم إنشاء حسابك بنجاح")
            showWelcomeScreen()
        }
         .addOnFailureListener { e ->
             val firestoreCode = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code
             when {
                 e.message?.contains("USERNAME_TAKEN") == true -> toast("اسم المستخدم محجوز؛ اختار اسمًا آخر")
                 firestoreCode == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                     toast("Firebase رفض حفظ الملف الشخصي. راجع صلاحيات إنشاء users و usernames لهذا الحساب.")
                 firestoreCode == com.google.firebase.firestore.FirebaseFirestoreException.Code.ALREADY_EXISTS ->
                     toast("اسم المستخدم مستخدم بالفعل؛ اختار اسمًا آخر")
                 firestoreCode == com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE ->
                     toast("الاتصال ضعيف أو مقطوع. بياناتك لم تُحفظ؛ حاول مرة أخرى.")
                 else -> toast("تعذر حفظ الحساب: " + (e.localizedMessage ?: e.javaClass.simpleName))
             }
         }
    }

    private fun pullToRefresh(scroll: ScrollView, onRefresh: () -> Unit): View {
        return PullRefreshContainer(this, scroll, dp(24), C.blue, onRefresh)
    }

    private fun openMainPage(index: Int) {
        val targetIndex = index.coerceIn(0, 5)
        if (activeAudioRoomId != null) {
            isInsideActiveVoiceRoom = targetIndex == 3 && activeAudioRoomView != null
            updateActiveRoomBanners()
        }
        mainPageCache[targetIndex]?.let { cached ->
            (cached.parent as? ViewGroup)?.removeView(cached)
            cached.findViewWithTag<View>("dooshat_bottom_navigation")?.visibility = View.VISIBLE
            cached.findViewWithTag<View>("dooshat_bottom_navigation")?.translationX = 0f
            setContentView(cached)
            cached.post { applyBrandAccent(cached) }
            return
        }
        when (targetIndex) {
            0 -> { screenStack.clear(); home() }
            1 -> privateMessagesScreen()
            2 -> friendsScreen()
            3 -> voiceRoomsScreen()
            4 -> auth.currentUser?.uid?.let { profileScreen(it) } ?: loginScreen()
            5 -> watchDiscoverScreen()
                        6 -> voiceRoomsScreen()
        }
    }

    private fun showMainSection(screen: View, index: Int) {
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
            clipChildren = false
            clipToPadding = false
        }
        val roomShortcutRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, dp(1))
            addView(activeRoomBanner(), LinearLayout.LayoutParams(dp(32), dp(32)))
            visibility = if (activeAudioRoomId == null) View.GONE else View.VISIBLE
        }
        shell.addView(roomShortcutRow, LinearLayout.LayoutParams(-1, if (activeAudioRoomId == null) 0 else dp(34)))
        shell.addView(screen, LinearLayout.LayoutParams(-1, 0, 1f))
        if (index != 5) shell.addView(bottomBar(index), LinearLayout.LayoutParams(-1, dp(57)))
        lateinit var drawer: View
        lateinit var shade: View
        var drawerOpen = false
        val frame = SwipeFrameLayout(this, index, { open ->
            if (open && !drawerOpen) {
                drawerOpen = true
                shade.visibility = View.VISIBLE
                shade.animate().alpha(1f).setDuration(160).start()
                drawer.animate().translationX(0f).setDuration(190).start()
            } else if (!open && drawerOpen) {
                drawerOpen = false
                drawer.animate().translationX(-dp(310).toFloat()).setDuration(190).withEndAction { shade.visibility = View.GONE }.start()
                shade.animate().alpha(0f).setDuration(160).start()
            }
        }, { direction -> prepareSwipeNeighbor((index + direction).coerceIn(0, 5)) }) { direction ->
            openMainPage((index + direction).coerceIn(0, 5))
        }
        frame.addView(shell, FrameLayout.LayoutParams(-1, -1))
        shade = View(this).apply {
            setBackgroundColor(0x66000000)
            alpha = 0f
            visibility = View.GONE
            setOnClickListener { frame.performDrawerSwipe(false) }
        }
        frame.addView(shade, FrameLayout.LayoutParams(-1, -1))
        drawer = settingsDrawer().apply { translationX = -dp(310).toFloat() }
        frame.addView(drawer, FrameLayout.LayoutParams(dp(300), -1, Gravity.LEFT))
        // Main-section navigation is immediate; only a finger swipe animates the page.
        if (buildingSwipeNeighbor) {
            preparedSwipeNeighbor = frame
            mainPageCache[index] = frame
            return
        }
        mainPageCache[index] = frame
        setContentView(frame)
        frame.post { applyBrandAccent(frame) }
    }

    private fun home() {
        if (isAppVisible && ::db.isInitialized) authOrNull()?.currentUser?.uid?.let { listenForIncomingMessageNotifications(it) }
        lateinit var drawer: View
        lateinit var shade: View
        var drawerOpen = false
        var mainPageIndex = 0
        val root = SwipeFrameLayout(this, 0, { open ->
            if (open && !drawerOpen) {
                drawerOpen = true
                shade.visibility = View.VISIBLE
                shade.animate().alpha(1f).setDuration(180).start()
                drawer.animate().translationX(0f).setDuration(220).start()
            } else if (!open && drawerOpen) {
                drawerOpen = false
                drawer.animate().translationX(-dp(310).toFloat()).setDuration(220).withEndAction {
                    shade.visibility = View.GONE
                }.start()
                shade.animate().alpha(0f).setDuration(180).start()
            }
        }, { direction ->
            prepareSwipeNeighbor((mainPageIndex + direction).coerceIn(0, 5))
        }) { direction ->
            if (!drawerOpen) openMainPage((mainPageIndex + direction).coerceIn(0, 5))
        }.apply {
            setBackgroundColor(C.bg)
            tag = "dooshat_home_root"
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setBackgroundColor(if (C.darkMode) C.bg else Color.WHITE)
        }
        top.addView(topIcon("☰") { root.performDrawerSwipe(true) }, LinearLayout.LayoutParams(dp(42), dp(44)))
        top.addView(txt("DOOSHAT", 27f, if (C.darkMode) C.blue else 0xFF1877F2.toInt(), true).apply { letterSpacing = -0.035f },
            LinearLayout.LayoutParams(0, dp(44), 1f).apply { marginStart = dp(4) })
        top.addView(activeRoomBanner(), LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(3) })
        top.addView(topIcon("+") { createPostScreen() }, LinearLayout.LayoutParams(dp(42), dp(44)))
        top.addView(topIcon("⌕") { friendsScreen() }, LinearLayout.LayoutParams(dp(42), dp(44)))
        top.addView(topIcon("♧") { notificationsScreen() }, LinearLayout.LayoutParams(dp(42), dp(44)))
        content.addView(top, LinearLayout.LayoutParams(-1, dp(54)))
        val signedInUser = auth.currentUser
        if (signedInUser?.email != null && !signedInUser.isEmailVerified &&
            getSharedPreferences("dooshat_settings", MODE_PRIVATE)
                .getString("verification_banner_hidden_uid", "") != signedInUser.uid) {
            val verificationBanner = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = GradientDrawable().apply {
                    setColor(0xFFFFF2C6.toInt())
                    cornerRadius = dp(12).toFloat()
                    setStroke(dp(1), 0xFFE5C35B.toInt())
                }
            }
            val bannerText = TextView(this).apply {
                text = "⚠ أكّد بريدك الإلكتروني لزيادة أمان حسابك (اختياري)"
                textSize = 12f; setTextColor(0xFF624B12.toInt())
            }
            verificationBanner.addView(bannerText, LinearLayout.LayoutParams(0, -2, 1f))
            val verifyNow = TextView(this).apply {
                text = "تأكيد"; textSize = 12f; setTypeface(null, Typeface.BOLD)
                setTextColor(0xFF624B12.toInt()); setPadding(dp(8), dp(8), dp(8), dp(8))
                setOnClickListener { emailVerificationScreen(signedInUser.email!!) }
            }
            verificationBanner.addView(verifyNow)
            val later = TextView(this).apply {
                text = "لاحقًا"; textSize = 12f; setTextColor(0xFF806B36.toInt())
                setPadding(dp(8), dp(8), dp(4), dp(8))
                setOnClickListener {
                    getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit()
                        .putString("verification_banner_hidden_uid", signedInUser.uid).apply()
                    verificationBanner.animate().alpha(0f).setDuration(160).withEndAction {
                        content.removeView(verificationBanner)
                    }.start()
                }
            }
            verificationBanner.addView(later)
            content.addView(verificationBanner, LinearLayout.LayoutParams(-1, -2).apply {
                leftMargin = dp(10); rightMargin = dp(10); bottomMargin = dp(6)
            })
        }

        val googleSetupUid = getSharedPreferences("dooshat_settings", MODE_PRIVATE)
            .getString("google_setup_required_uid", "")
        if (signedInUser != null && googleSetupUid == signedInUser.uid &&
            getSharedPreferences("dooshat_settings", MODE_PRIVATE)
                .getString("google_setup_banner_hidden_uid", "") != signedInUser.uid) {
            val setupBanner = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply {
                    setColor(0xFFFFE7E7.toInt())
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), 0xFFE5A0A0.toInt())
                }
                elevation = dp(2).toFloat()
            }
            setupBanner.addView(TextView(this).apply {
                text = "⚠ أمّن حسابك: أضف اسم مستخدم وكلمة مرور للدخول بدون Google."
                textSize = 12f
                setTextColor(0xFF8F2020.toInt())
            }, LinearLayout.LayoutParams(0, -2, 1f))
            setupBanner.addView(TextView(this).apply {
                text = "إعداد"
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(0xFF8F2020.toInt())
                setPadding(dp(10), dp(8), dp(4), dp(8))
                setOnClickListener {
                    db.collection("users").document(signedInUser.uid).get()
                        .addOnSuccessListener { profile -> googleCredentialsSetupScreen(profile.getString("username").orEmpty()) }
                        .addOnFailureListener { googleCredentialsSetupScreen() }
                }
            })
            setupBanner.addView(TextView(this).apply {
                text = "×"
                textSize = 19f
                setTextColor(0xFF8F2020.toInt())
                setPadding(dp(8), dp(4), dp(4), dp(4))
                setOnClickListener {
                    getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit()
                        .putString("google_setup_banner_hidden_uid", signedInUser.uid).apply()
                    content.removeView(setupBanner)
                }
            })
            content.addView(setupBanner, LinearLayout.LayoutParams(-1, -2).apply {
                leftMargin = dp(10); rightMargin = dp(10); bottomMargin = dp(6)
            })
        }

        val scroll = ScrollView(this).apply {
            clipChildren = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        feedScrollView = scroll
        scroll.setOnScrollChangeListener { view: View, _, _, _, _ -> updateFeedVideoPlayback(view as ScrollView) }
        scroll.viewTreeObserver.addOnGlobalLayoutListener {
            if (!isFinishing && feedScrollView === scroll) updateFeedVideoPlayback(scroll)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(20))
            clipChildren = false
            clipToPadding = false
        }
        body.addView(composer())
        body.addView(stories())
        body.addView(View(this).apply { setBackgroundColor(if (C.darkMode) 0xFF34414D.toInt() else 0xFFD7DADF.toInt()) },
            LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(2); bottomMargin = dp(2) })
        val feed = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        body.addView(feed, LinearLayout.LayoutParams(-1, -2))
        loadFeed(feed)
        scroll.addView(body)
        content.addView(pullToRefresh(scroll) { loadFeed(feed) }, LinearLayout.LayoutParams(-1, 0, 1f))
        content.addView(bottomBar(0))
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        shade = View(this).apply {
            setBackgroundColor(0x66000000)
            alpha = 0f
            visibility = View.GONE
            setOnClickListener { root.performDrawerSwipe(false) }
        }
        root.addView(shade, FrameLayout.LayoutParams(-1, -1))
        drawer = settingsDrawer()
        drawer.translationX = -dp(310).toFloat()
        root.addView(drawer, FrameLayout.LayoutParams(dp(300), -1, Gravity.LEFT))
        if (!buildingSwipeNeighbor) updateDrawerOpener = { root.performDrawerSwipe(true) }
        // A swipe neighbor is a fully built live page, not a placeholder.
        if (buildingSwipeNeighbor) {
            preparedSwipeNeighbor = root
            mainPageCache[0] = root
            return
        }
        mainPageCache[0] = root
        // Avoid the old automatic right-to-left transition when the Home tab is tapped.
        setContentView(root)
        root.post { applyBrandAccent(root) }
        startPresence()
    }

    private fun shareDooshatApp() {
        try {
            // استخدم شعار DOOSHAT الأصلي في صورة المشاركة، وليس أيقونة زر المشاركة.
            val logo = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(logo)
            canvas.drawColor(if (C.darkMode) Color.WHITE else 0xFF102A46.toInt())
            val originalLogo = BitmapFactory.decodeResource(resources, brandLogoResource())
            if (originalLogo != null) {
                val scale = minOf(380f / originalLogo.width, 380f / originalLogo.height)
                val width = originalLogo.width * scale
                val height = originalLogo.height * scale
                val destination = android.graphics.RectF(
                    (512f - width) / 2f, (512f - height) / 2f,
                    (512f + width) / 2f, (512f + height) / 2f
                )
                canvas.drawBitmap(originalLogo, null, destination, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                originalLogo.recycle()
            }

            val shareDir = File(getExternalFilesDir(null), "shared")
            if (!shareDir.exists()) shareDir.mkdirs()
            val logoFile = File(shareDir, "dooshat-share-logo.png")
            FileOutputStream(logoFile).use { output ->
                logo.compress(Bitmap.CompressFormat.PNG, 100, output)
                output.flush()
            }
            val logoUri = FileProvider.getUriForFile(this, "$packageName.fileprovider", logoFile)
            val websiteUrl = "https://dooshat.github.io/dooshat/"
            val message = "✨ جرّب DOOSHAT!\n\nتطبيق يجمعك بأصحابك ويخلّي التواصل والمحادثات ومشاركة اللحظات أسهل وأمتع ❤️\n\n🌐 ادخل على موقع DOOSHAT:\n$websiteUrl"
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_SUBJECT, "جرّب تطبيق DOOSHAT")
                putExtra(Intent.EXTRA_TEXT, message)
                putExtra(Intent.EXTRA_STREAM, logoUri)
                clipData = android.content.ClipData.newUri(contentResolver, "DOOSHAT", logoUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "شارك DOOSHAT مع أصحابك"))
        } catch (e: Exception) {
            toast("تعذرت مشاركة التطبيق: ${e.localizedMessage ?: "حاول مرة أخرى"}")
        }
    }

    private fun settingsDrawer(): View {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
            elevation = dp(12).toFloat()
            setPadding(dp(16), dp(26), dp(16), dp(14))
        }
        panel.addView(txt("الإعدادات والخصوصية", 21f, C.white, true).apply {
            setPadding(0, 0, 0, dp(18))
        })
        val scroll = ScrollView(this)
        val items = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val labels = listOf("حسابي", "تعديل الملف الشخصي", "الخصوصية", "الأمان وتسجيل الدخول", "اللغة / Language", "الإشعارات", "حظر المستخدمين", "مشاركة التطبيق", "المساعدة والإبلاغ", "حول DOOSHAT")
        labels.forEach { label ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(14), 0)
                background = shape(C.panel, 0xFFDDEFE4.toInt(), 1)
                if (label == "مشاركة التطبيق") {
                    addView(iconImage("ic_share_network", 23, C.blue), LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(12) })
                }
                addView(txt(label, 15f, C.white, label == "مشاركة التطبيق"), LinearLayout.LayoutParams(0, -1, 1f))
                setOnClickListener {
                    when (label) {
                        "حسابي" -> accountScreen()
                        "تعديل الملف الشخصي" -> auth.currentUser?.uid?.let { editProfileScreen(it) }
                        "الخصوصية" -> privacySettingsScreen()
                        "الأمان وتسجيل الدخول" -> securitySettingsScreen()
                        "اللغة / Language" -> languageSettingsScreen()
                        "الإشعارات" -> notificationsScreen()
                        "حظر المستخدمين" -> blockedUsersScreen()
                        "مشاركة التطبيق" -> shareDooshatApp()
                        "المساعدة والإبلاغ" -> helpSettingsScreen()
                        "حول DOOSHAT" -> aboutSettingsScreen()
                    }
                }
            }
            items.addView(item, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(8) })
        }
        val themeItem = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            background = shape(C.panel, if (C.darkMode) 0xFF344B48.toInt() else 0xFFDDEFE4.toInt(), 1)
            val label = txt("الوضع الداكن", 15f, C.white, true)
            addView(label, LinearLayout.LayoutParams(0, -1, 1f))
            val switch = Switch(this@MainActivity).apply {
                isChecked = C.darkMode
                text = if (C.darkMode) "مفعّل" else "متوقف"
                setOnCheckedChangeListener { _, checked ->
                    C.darkMode = checked
                    getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit().putBoolean("dark_mode", checked).apply()
                    window.statusBarColor = C.bg
                    window.navigationBarColor = C.bg
                    home()
                }
            }
            addView(switch)
        }
        items.addView(themeItem, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
        updateProgressHost = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        updateProgressPanel?.let { existing ->
            (existing.parent as? ViewGroup)?.removeView(existing)
            updateProgressHost?.addView(existing, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
            updateProgressHost?.visibility = View.VISIBLE
        }
        // Keep the update panel inside the drawer's scroll area so it cannot cover settings rows.
        items.addView(updateProgressHost, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        scroll.addView(items)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "1.0.1"
        } catch (_: Exception) { "1.0.1" }
        panel.addView(View(this).apply { setBackgroundColor(0xFFDDEFE4.toInt()) },
            LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(10); bottomMargin = dp(12) })
        panel.addView(txt("DOOSHAT", 13f, C.blue, true).apply { gravity = Gravity.CENTER })
        panel.addView(txt("الإصدار $versionName  •  اضغط للتحقق من التحديث", 12f, C.muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(4))
            isClickable = true
            setOnClickListener { checkForAppUpdate(manualCheck = true) }
        })
        return panel
    }

    private fun stories(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
        }
        val strip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val horizontal = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            addView(strip)
        }
        var ownPlaceholder: FrameLayout? = null

        fun storyBubble(title: String, storyId: String?, own: Boolean, coverUrl: String? = null, isVideo: Boolean = false, ownerUid: String? = null) {
            val hasStory = !storyId.isNullOrBlank()
            val tile = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    setColor(if (!hasStory && own) Color.BLACK else 0xFF172330.toInt())
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), if (!hasStory && own) 0xFF444444.toInt() else 0x33445566)
                }
                clipToOutline = true
                setOnClickListener {
                    val intent = Intent(this@MainActivity, StoryActivity::class.java)
                    // Every active story opens directly in the viewer; the add button remains the composer shortcut.
                    if (hasStory) intent.putExtra("openStoryId", storyId)
                    startActivity(intent)
                    overridePendingTransition(0, 0)
                }
            }
            if (own && !hasStory) ownPlaceholder = tile

            if (hasStory) {
                val cover = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(0xFF172330.toInt())
                }
                tile.addView(cover, FrameLayout.LayoutParams(-1, -1))
                if (!coverUrl.isNullOrBlank()) Thread {
                    var bitmap: Bitmap? = null
                    try {
                        val pointsToVideoFile = isVideo && coverUrl.contains("/video/upload/")
                        if (pointsToVideoFile) {
                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(coverUrl, HashMap())
                                bitmap = retriever.getFrameAtTime(0, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            } finally { retriever.release() }
                        } else {
                            val connection = URL(coverUrl).openConnection() as java.net.HttpURLConnection
                            try {
                                connection.connectTimeout = 15000
                                connection.readTimeout = 20000
                                connection.instanceFollowRedirects = true
                                connection.connect()
                                val options = BitmapFactory.Options().apply { inSampleSize = 2 }
                                connection.inputStream.use { bitmap = BitmapFactory.decodeStream(it, null, options) }
                            } finally { connection.disconnect() }
                        }
                    } catch (_: Exception) { }
                    val loaded = bitmap
                    if (loaded != null) runOnUiThread {
                        if (!isFinishing && cover.parent != null) cover.setImageBitmap(loaded)
                    }
                }.start()

                tile.addView(View(this).apply {
                    background = android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(0xAA000000.toInt(), 0x00000000, 0x88000000.toInt())
                    )
                }, FrameLayout.LayoutParams(-1, -1))
            }

            if (!hasStory && own) {
                tile.setBackgroundColor(Color.WHITE)
                val ownPhoto = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setBackgroundColor(0xFFE6E9ED.toInt()) }
                tile.addView(ownPhoto, FrameLayout.LayoutParams(-1, dp(158), Gravity.TOP))
                auth.currentUser?.uid?.let { uid ->
                    db.collection("users").document(uid).get().addOnSuccessListener { profile ->
                        decodeProfileImage(profile.getString("photoData"))?.let { ownPhoto.setImageBitmap(it) }
                    }
                }
                tile.addView(View(this).apply { setBackgroundColor(if (C.darkMode) 0xFF1B2936.toInt() else 0xFFF7F8FA.toInt()) },
                    FrameLayout.LayoutParams(-1, dp(48), Gravity.BOTTOM))
                tile.addView(TextView(this).apply {
                    text = "+"; textSize = 29f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF1877F2.toInt()); setStroke(dp(3), Color.WHITE) }
                    elevation = dp(4).toFloat()
                }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(134) })
                tile.addView(TextView(this).apply {
                    text = "إنشاء قصة"; textSize = 12f; gravity = Gravity.CENTER
                    setTextColor(if (C.darkMode) Color.WHITE else 0xFF1C1E21.toInt()); typeface = Typeface.DEFAULT_BOLD
                }, FrameLayout.LayoutParams(-1, dp(42), Gravity.BOTTOM))
            } else {
                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(9), dp(7), dp(6))
                    layoutDirection = View.LAYOUT_DIRECTION_LTR
                }
                val avatar = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF263545.toInt()); setStroke(dp(1), Color.WHITE) }
                    clipToOutline = true
                    setImageResource(brandLogoResource())
                }
                header.addView(avatar, LinearLayout.LayoutParams(dp(30), dp(30)))
                header.addView(TextView(this).apply {
                    text = if (own) "قصتك" else title
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    setShadowLayer(3f, 1f, 1f, Color.BLACK)
                    setPadding(dp(6), 0, 0, 0)
                }, LinearLayout.LayoutParams(0, -2, 1f))
                tile.addView(header, FrameLayout.LayoutParams(-1, dp(52), Gravity.TOP))
                if (!ownerUid.isNullOrBlank()) {
                    db.collection("users").document(ownerUid).get().addOnSuccessListener { profile ->
                        decodeProfileImage(profile.getString("photoData"))?.let { avatar.setImageBitmap(it) }
                    }
                }
                if (own && hasStory) {
                    val add = TextView(this).apply {
                        text = "+"
                        textSize = 24f
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF2386CF.toInt()); setStroke(dp(2), Color.WHITE) }
                        elevation = dp(4).toFloat()
                        contentDescription = "إضافة ستوري"
                        setOnClickListener { startActivity(Intent(this@MainActivity, StoryActivity::class.java)) }
                    }
                    tile.addView(add, FrameLayout.LayoutParams(dp(38), dp(38), Gravity.BOTTOM or Gravity.START).apply { marginStart = dp(9); bottomMargin = dp(9) })
                }
            }
            val params = LinearLayout.LayoutParams(dp(112), dp(204)).apply { marginStart = dp(5); marginEnd = dp(5) }
            if (own && hasStory) strip.addView(tile, 0, params) else strip.addView(tile, params)
        }

        storyBubble("قصتك", null, true)
        val storySkeletons = mutableListOf<View>()
        repeat(3) {
            val skeleton = StorySkeletonView(this)
            storySkeletons.add(skeleton)
            strip.addView(skeleton, LinearLayout.LayoutParams(dp(112), dp(204)).apply { marginStart = dp(5); marginEnd = dp(5) })
        }
        card.addView(horizontal)
        val uid = auth.currentUser?.uid
        if (uid != null) {
            val seenStoryIds = mutableSetOf<String>()
            val seenOwners = mutableSetOf<String>()
            fun addStories(snapshot: com.google.firebase.firestore.QuerySnapshot) {
                // Keep one home tile per author; the viewer loads and plays all active stories for that author.
                snapshot.documents.sortedBy { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }.forEach { doc ->
                    val expiry = doc.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                    val owner = doc.getString("ownerUid") ?: return@forEach
                    if (expiry <= System.currentTimeMillis()) {
                        // Opportunistically purge expired stories owned by the signed-in account.
                        if (owner == uid) doc.reference.delete()
                        return@forEach
                    }
                    if (!seenStoryIds.add(doc.id) || !seenOwners.add(owner)) return@forEach
                    val media = doc.getString("mediaUrl")
                    val cover = doc.getString("thumbnailUrl")
                        ?: doc.getString("coverUrl")
                        ?: doc.getString("coverImageUrl")
                        ?: doc.getString("cover")
                        ?: media
                    val video = doc.getString("mediaType")?.contains("video", true) == true
                    if (owner == uid) {
                        ownPlaceholder?.let { strip.removeView(it) }
                        ownPlaceholder = null
                        storyBubble("قصتك", doc.id, true, cover, video, owner)
                    } else {
                        if (storySkeletons.isNotEmpty()) {
                            storySkeletons.forEach { strip.removeView(it) }
                            storySkeletons.clear()
                        }
                        storyBubble(doc.getString("authorName") ?: "صديق", doc.id, false, cover, video, owner)
                    }
                }
            }
            db.collection("stories").whereEqualTo("ownerUid", uid).get().addOnSuccessListener { addStories(it) }
            db.collection("stories").whereEqualTo("visibility", "public").get().addOnSuccessListener { addStories(it) }
            fun addAcceptedFriends(snapshot: com.google.firebase.firestore.QuerySnapshot, sentByMe: Boolean) {
                snapshot.documents.forEach { request ->
                    if (request.getString("status") == "accepted") {
                        val friendUid = if (sentByMe) request.getString("recipientUid") else request.getString("senderUid")
                        if (!friendUid.isNullOrBlank() && friendUid != uid) {
                            db.collection("stories").whereEqualTo("ownerUid", friendUid)
                                .whereEqualTo("visibility", "friends").get()
                                .addOnSuccessListener { addStories(it) }
                        }
                    }
                }
            }
            db.collection("friendRequests").whereEqualTo("senderUid", uid).whereEqualTo("status", "accepted").get()
                .addOnSuccessListener { addAcceptedFriends(it, true) }
            db.collection("friendRequests").whereEqualTo("recipientUid", uid).whereEqualTo("status", "accepted").get()
                .addOnSuccessListener { addAcceptedFriends(it, false) }
        }
        return card
    }

    private fun composer(): View {
        val card = panel()
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(12), dp(12), dp(12), dp(10))
        val mainRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        val avatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(C.panel)
                setStroke(dp(2), C.blue)
            }
            clipToOutline = true
            setImageResource(brandLogoResource())
            setOnClickListener { auth.currentUser?.uid?.let { profileScreen(it) } }
        }
        mainRow.addView(avatar, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(10) })
        val input = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "بماذا تفكر؟"
            textSize = 15f
            setTextColor(C.white)
            setHintTextColor(C.muted)
            background = GradientDrawable().apply {
                setColor(C.bg)
                cornerRadius = dp(28).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF40564C.toInt() else 0xFFD6E3DB.toInt())
            }
            setPadding(dp(18), dp(8), dp(18), dp(8))
            isSingleLine = true
            maxLines = 1
            gravity = Gravity.CENTER_VERTICAL
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { view, actionId, event ->
                val enterPressed = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                    event.action == android.view.KeyEvent.ACTION_UP
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_GO ||
                    actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE || enterPressed) {
                    pendingPostText = view.text.toString()
                    startActivityForResult(Intent(this@MainActivity, PostStudioActivity::class.java).putExtra("initialText", view.text.toString()), 9405)
                    true
                } else false
            }
        }
        mainRow.addView(input, LinearLayout.LayoutParams(0, dp(50), 1f))
        val photoShortcut = ImageView(this).apply {
            setImageResource(R.drawable.ic_photo)
            imageTintList = android.content.res.ColorStateList.valueOf(if (C.darkMode) Color.WHITE else 0xFF65676B.toInt())
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(10), dp(10), dp(4), dp(10))
            setOnClickListener { createPostScreen() }
        }
        mainRow.addView(photoShortcut, LinearLayout.LayoutParams(dp(44), dp(48)))
        card.addView(mainRow)
        auth.currentUser?.uid?.let { uid ->
            db.collection("users").document(uid).get().addOnSuccessListener { profile ->
                decodeProfileImage(profile.getString("photoData"))?.let { avatar.setImageBitmap(it) }
            }
        }
        return card
    }

    private fun publishPost(message: String, imageData: String? = null, visibility: String = "public", onPublished: () -> Unit) {
        val user = auth.currentUser ?: run { loginScreen(); return }
        db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
            val author = profile.getString("displayName") ?: "مستخدم DOOSHAT"
            val safeVisibility = if (profile.getBoolean("privateAccount") == true && visibility == "public") "friends" else visibility
            val data = hashMapOf<String, Any>("ownerUid" to user.uid, "authorName" to author, "content" to message, "visibility" to safeVisibility, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
            if (!imageData.isNullOrBlank()) data["imageData"] = imageData
            db.collection("posts").add(data).addOnSuccessListener { playUiSound("send"); toast("تم نشر منشورك"); onPublished() }
                .addOnFailureListener { toast("تعذر نشر المنشور. راجع قواعد Firestore وحجم الصورة") }
        }.addOnFailureListener { toast("تعذر قراءة بيانات حسابك") }
    }

    private fun loadFeed(feed: LinearLayout) {
        releaseFeedVideoPlayers()
        feed.removeAllViews()
        feed.addView(txt(tr("آخر المنشورات"), 17f, C.white, true).apply {
            setPadding(dp(2), dp(14), dp(2), dp(10))
        })
        repeat(3) {
            feed.addView(PostSkeletonView(this), LinearLayout.LayoutParams(-1, dp(350)).apply {
                bottomMargin = dp(10)
            })
        }
        db.collection("posts")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(100)
            .get()
            .addOnSuccessListener { snapshot ->
                val currentUid = auth.currentUser?.uid ?: ""
                loadFriendUids(currentUid) { friends ->
                    db.collection("adminAnnouncements")
                        .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                        .limit(20)
                        .get()
                        .addOnSuccessListener { announcements ->
                            if (feed.childCount > 1) feed.removeViews(1, feed.childCount - 1)
                            val feedItems = mutableListOf<Pair<Long, View>>()
                            val visiblePosts = snapshot.documents.filter { canViewPost(it, currentUid, friends) }
                            for (doc in visiblePosts) {
                                val author = doc.getString("authorName") ?: "مستخدم DOOSHAT"
                                val content = doc.getString("content") ?: ""
                                val item = post(doc.id, author, content, doc.getString("ownerUid"),
                                    doc.getString("imageData"), doc.getString("visibility") ?: "public", doc.getString("mediaUrl") ?: doc.getString("imageUrl"), doc.getString("mediaType"), doc.getString("thumbnailUrl") ?: doc.getString("coverUrl"))
                                val created = doc.getTimestamp("createdAt")?.toDate()?.time ?: Long.MIN_VALUE
                                feedItems.add(created to item)
                            }
                            val announcement = announcements.documents.firstOrNull {
                                it.getBoolean("active") == true
                            }
                            if (announcement != null) {
                                val ad = adminAnnouncementPost(
                                    announcement.getString("title") ?: "إعلان جديد",
                                    announcement.getString("message") ?: ""
                                )
                                val created = announcement.getTimestamp("createdAt")?.toDate()?.time ?: Long.MAX_VALUE
                                feedItems.add(created to ad)
                            }
                            if (feedItems.isEmpty()) {
                                feed.addView(panel().apply {
                                    setPadding(dp(14), dp(18), dp(14), dp(18))
                                    addView(txt("مفيش منشورات متاحة ليك حاليًا.", 14f, C.silver))
                                })
                            } else {
                                feedItems.sortByDescending { it.first }
                                feedItems.forEach { feed.addView(it.second) }
                                feed.addView(View(this).apply {
                                    setBackgroundColor(if (C.darkMode) 0xFF34414D.toInt() else 0xFFD7DADF.toInt())
                                }, LinearLayout.LayoutParams(-1, dp(2)).apply { topMargin = dp(12) })
                                feed.addView(txt("وصلت لنهاية المنشورات", 12f, C.muted).apply {
                                    gravity = Gravity.CENTER
                                    setPadding(0, dp(14), 0, dp(20))
                                }, LinearLayout.LayoutParams(-1, -2))
                            }
                        }
                        .addOnFailureListener {
                            if (feed.childCount > 1) feed.removeViews(1, feed.childCount - 1)
                            feed.addView(txt("تعذر تحميل إعلان الإدارة. تأكد من قواعد Firestore.", 12f, C.muted))
                            val visiblePosts = snapshot.documents.filter { canViewPost(it, currentUid, friends) }
                            visiblePosts.forEach { doc ->
                                feed.addView(post(doc.id, doc.getString("authorName") ?: "مستخدم DOOSHAT",
                                    doc.getString("content") ?: "", doc.getString("ownerUid"),
                                    doc.getString("imageData"), doc.getString("visibility") ?: "public", doc.getString("mediaUrl") ?: doc.getString("imageUrl"), doc.getString("mediaType"), doc.getString("thumbnailUrl") ?: doc.getString("coverUrl")))
                            }
                        }
                }
            }
            .addOnFailureListener {
                if (feed.childCount > 1) feed.removeViews(1, feed.childCount - 1)
                feed.addView(txt("تعذر تحميل المنشورات. تأكد من قواعد Firestore واتصال الإنترنت.", 13f, C.muted))
            }
    }

    private fun adminAnnouncementPost(title: String, message: String): View {
        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF153B56.toInt() else 0xFFEAF6FF.toInt())
                cornerRadius = dp(13).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF34799A.toInt() else 0xFFB8DDF6.toInt())
            }
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val logoWrap = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (C.darkMode) 0xFF102A46.toInt() else Color.WHITE)
                setStroke(dp(1), if (C.darkMode) 0xFF34799A.toInt() else 0xFFB8DDF6.toInt())
            }
            clipToOutline = true
        }
        val logo = ImageView(this).apply {
            setImageResource(brandLogoResource())
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        logoWrap.addView(logo, FrameLayout.LayoutParams(-1, -1))
        heading.addView(logoWrap, LinearLayout.LayoutParams(dp(42), dp(42)))
        heading.addView(txt("إدارة DOOSHAT", 14f, C.white, true).apply {
            setPadding(dp(9), 0, dp(5), 0)
        })
        heading.addView(verificationMark(19), LinearLayout.LayoutParams(dp(19), dp(19)).apply {
            marginStart = dp(5)
        })
        banner.addView(heading)
        banner.addView(txt("إعلان الإدارة", 11f, C.blue, true).apply {
            setPadding(0, dp(9), 0, dp(4))
        })
        banner.addView(txt(title, 16f, C.white, true).apply {
            setPadding(0, dp(1), 0, dp(4))
        })
        banner.addView(txt(message, 13f, C.silver))
        return banner
    }

    private fun post(postId: String, author: String, message: String, ownerUid: String? = null, imageData: String? = null, visibility: String = "public", mediaUrl: String? = null, mediaType: String? = null, thumbnailUrl: String? = null): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
            layoutParams = LinearLayout.LayoutParams(-1, -2)
            setPadding(dp(14), dp(10), dp(14), dp(8))
            // Allow the image child to extend beyond the padded text area to the screen edges.
            clipChildren = false
            clipToPadding = false
        }
        card.addView(View(this).apply {
            setBackgroundColor(if (C.darkMode) 0xFF344B48.toInt() else 0xFFDCE6E0.toInt())
        }, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(9) })
        card.clipChildren = false
        card.clipToPadding = false
        val openProfile = { if (!ownerUid.isNullOrBlank()) profileScreen(ownerUid) }
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val avatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFE5F7EC.toInt()); setStroke(dp(2), C.blue) }
            clipToOutline = true
            setOnClickListener { openProfile() }
        }
        val avatarWrap = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        avatarWrap.addView(avatar, FrameLayout.LayoutParams(-1, -1))
        head.addView(avatarWrap, LinearLayout.LayoutParams(dp(44), dp(44)))
        val names = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, 0, 0)
            setOnClickListener { openProfile() }
        }
        names.addView(verifiedNameView(author, ownerUid, 14f, C.white).apply { gravity = Gravity.RIGHT })
        names.addView(txt(when (visibility) { "friends" -> "الأصدقاء فقط"; "private" -> "خاص"; else -> "عام" }, 11f, C.muted).apply { gravity = Gravity.RIGHT })
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f))
        val more = txt("⋮", 25f, C.muted, true).apply {
            gravity = Gravity.CENTER
            setOnClickListener { showPostMenu(postId, ownerUid, author, message, imageData) }
        }
        head.addView(more, LinearLayout.LayoutParams(dp(34), dp(44)))
        card.addView(head)
        if (!ownerUid.isNullOrBlank()) db.collection("users").document(ownerUid).get().addOnSuccessListener { profile ->
            decodeProfileImage(profile.getString("photoData"))?.let { avatar.setImageBitmap(it) }
        }
        if (message.isNotBlank()) card.addView(txt(message, 14f, C.silver).apply { setPadding(0, dp(14), 0, dp(8)) })
        if (mediaType == "video" && !mediaUrl.isNullOrBlank()) {
            val videoFrame = FrameLayout(this).apply {
                setBackgroundColor(Color.BLACK); clipToOutline = true
                background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(14).toFloat() }
            }
            val mediaSkeleton = PostSkeletonView(this)
            videoFrame.addView(mediaSkeleton, FrameLayout.LayoutParams(-1, -1))
            val playerView = androidx.media3.ui.PlayerView(this).apply {
                useController = false
                resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(Color.BLACK)
            }
            val videoPlayer = androidx.media3.exoplayer.ExoPlayer.Builder(this).build().apply {
                repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
                volume = 0f
                setMediaItem(androidx.media3.common.MediaItem.fromUri(Uri.parse(mediaUrl)))
                addListener(object : androidx.media3.common.Player.Listener {
                    override fun onRenderedFirstFrame() {
                        videoFrame.post { (mediaSkeleton.parent as? ViewGroup)?.removeView(mediaSkeleton) }
                    }
                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        val ratio = if (videoSize.height > 0) videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height else 16f / 9f
                        videoFrame.post {
                            val width = videoFrame.width.coerceAtLeast(dp(280))
                            videoFrame.layoutParams = videoFrame.layoutParams.apply {
                                height = (width / ratio.coerceIn(0.45f, 2.4f)).toInt().coerceIn(dp(210), dp(620))
                            }
                        }
                    }
                })
                prepare()
            }
            playerView.player = videoPlayer
            videoFrame.addView(playerView, FrameLayout.LayoutParams(-1, -1))
            videoFrame.setOnClickListener {
                startActivity(Intent(this, PostVideoPlayerActivity::class.java)
                    .putExtra("video_url", mediaUrl).putExtra("video_title", author))
            }
            if (!thumbnailUrl.isNullOrBlank()) {
                val cover = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; setBackgroundColor(Color.BLACK) }
                videoFrame.addView(cover, 0, FrameLayout.LayoutParams(-1, -1))
                Thread {
                    try {
                        val connection = URL(thumbnailUrl).openConnection() as java.net.HttpURLConnection
                        connection.connectTimeout = 8000; connection.readTimeout = 10000
                        val bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                        connection.disconnect()
                        runOnUiThread { if (cover.parent != null && bitmap != null) cover.setImageBitmap(bitmap) }
                    } catch (_: Exception) {}
                }.start()
                videoPlayer.addListener(object : androidx.media3.common.Player.Listener {
                    override fun onRenderedFirstFrame() {
                        runOnUiThread { cover.animate().alpha(0f).setDuration(180).withEndAction { cover.visibility = View.GONE }.start() }
                    }
                })
            }
            val muteButton = TextView(this).apply {
                text = "🔇"
                textSize = 18f
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0xCC101820.toInt())
                    setStroke(dp(1), 0xFFB9D8F0.toInt())
                }
                contentDescription = "تشغيل صوت الفيديو"
                setOnClickListener {
                    val muted = videoPlayer.volume <= 0f
                    videoPlayer.volume = if (muted) 1f else 0f
                    text = if (muted) "🔊" else "🔇"
                    contentDescription = if (muted) "كتم صوت الفيديو" else "تشغيل صوت الفيديو"
                }
            }
            videoFrame.addView(muteButton, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(10); marginEnd = dp(10)
            })
            feedVideoPlayers.add(videoFrame to videoPlayer)
            card.addView(videoFrame, LinearLayout.LayoutParams(-1, dp(300)).apply {
                topMargin = dp(8); bottomMargin = dp(8)
                marginStart = -dp(14); marginEnd = -dp(14)
            })
            videoFrame.post { feedScrollView?.let { updateFeedVideoPlayback(it) } }
        }
        if (mediaType == "image" && !mediaUrl.isNullOrBlank()) {
            val imageFrame = FrameLayout(this).apply { setBackgroundColor(C.panel) }
            val imageSkeleton = PostSkeletonView(this)
            imageFrame.addView(imageSkeleton, FrameLayout.LayoutParams(-1, dp(250)))
            val remoteImage = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
                setBackgroundColor(C.panel)
                setOnClickListener { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mediaUrl))) } catch (_: Exception) {} }
            }
            imageFrame.addView(remoteImage, FrameLayout.LayoutParams(-1, -2))
            card.addView(imageFrame, LinearLayout.LayoutParams(-1, dp(250)).apply {
                topMargin = dp(8); bottomMargin = dp(8)
                marginStart = -dp(14); marginEnd = -dp(14)
            })
            Thread {
                try {
                    val bitmap = URL(mediaUrl).openStream().use { BitmapFactory.decodeStream(it) }
                    runOnUiThread {
                        if (remoteImage.parent != null && bitmap != null) {
                            remoteImage.setImageBitmap(bitmap)
                            imageFrame.layoutParams = imageFrame.layoutParams.apply { height = -2 }
                            (imageSkeleton.parent as? ViewGroup)?.removeView(imageSkeleton)
                        }
                    }
                } catch (_: Exception) {}
            }.start()
        }
        decodeProfileImage(imageData)?.let { bitmap ->
            // Match the card's real measured width; let Android derive height from bitmap ratio.
            // This avoids screen-width/DP mismatches and keeps the complete image visible.
            val image = ImageView(this).apply {
                setImageBitmap(bitmap)
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = true
                setBackgroundColor(C.panel)
                setOnClickListener { showImageViewer(bitmap, postId, message, ownerUid) }
            }
            // تمتد الصورة من حافة الشاشة إلى الحافة المقابلة مع بقاء بيانات المنشور بهوامشها.
            card.addView(image, LinearLayout.LayoutParams(-1, -2).apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                marginStart = -dp(14)
                marginEnd = -dp(14)
                topMargin = dp(8)
                bottomMargin = dp(8)
            })
        }
        card.addView(View(this).apply { setBackgroundColor(C.panel) }, LinearLayout.LayoutParams(-1, dp(1)))
        // Facebook-style summary: show the leading reaction emojis together, then one total.
        val reactionSummary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            clipChildren = false
            clipToPadding = false
        }
        val reactionTypes = arrayOf("like", "love", "haha", "wow", "sad", "angry")
        val reactionCounts = reactionTypes.associateWith { 0 }.toMutableMap()
        val reactionIcons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
        }
        val totalReactionLabel = TextView(this).apply {
            text = "0"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(C.silver); gravity = Gravity.CENTER_VERTICAL; includeFontPadding = false
            setPadding(dp(6), 0, 0, 0); contentDescription = "إجمالي التفاعلات"
        }
        reactionSummary.addView(reactionIcons, LinearLayout.LayoutParams(-2, dp(28)))
        reactionSummary.addView(totalReactionLabel, LinearLayout.LayoutParams(-2, dp(28)))
        card.addView(reactionSummary, LinearLayout.LayoutParams(-1, dp(40)))
        db.collection("posts").document(postId).collection("likes").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) {
                android.util.Log.w("DOOSHAT_REACTIONS", "Could not update post reaction totals", error)
            } else {
                reactionTypes.forEach { reactionCounts[it] = 0 }
                snapshot.documents.forEach { doc ->
                    val reaction = doc.getString("reaction") ?: "love"
                    if (reactionCounts.containsKey(reaction)) reactionCounts[reaction] = (reactionCounts[reaction] ?: 0) + 1
                }
                reactionIcons.removeAllViews()
                reactionCounts.entries
                    .filter { it.value > 0 }
                    .sortedByDescending { it.value }
                    .take(3)
                    .forEachIndexed { index, entry ->
                        val emoji = TextView(this).apply {
                            text = reactionEmoji(entry.key)
                            textSize = 17f
                            gravity = Gravity.CENTER
                            includeFontPadding = false
                            elevation = dp(2).toFloat()
                        }
                        reactionIcons.addView(emoji, LinearLayout.LayoutParams(dp(23), dp(25)).apply {
                            if (index > 0) marginStart = -dp(5)
                        })
                    }
                totalReactionLabel.text = snapshot.size().toString()
                totalReactionLabel.visibility = if (snapshot.isEmpty) View.GONE else View.VISIBLE
            }
        }

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(42)
            setPadding(dp(4), 0, dp(4), 0)
            setBackgroundColor(C.bg)
        }
        val likeButton = TextView(this).apply {
            text = "♡"; textSize = 29f; gravity = Gravity.CENTER
            setTextColor(C.muted)
            contentDescription = "إعجاب"
        }
        val likeRef = db.collection("posts").document(postId).collection("likes").document(auth.currentUser?.uid ?: "_")
        likeRef.get().addOnSuccessListener { liked ->
            val reaction = liked.getString("reaction") ?: "love"
            likeButton.text = if (liked.exists()) (reactionEmoji(reaction)) else "♡"
            likeButton.textSize = 29f
            likeButton.setTextColor(if (liked.exists()) reactionColor(reaction) else C.muted)
        }
        var reactionPopup: android.widget.PopupWindow? = null
        var reactionViews: List<TextView> = emptyList()
        var reactionValues = arrayOf("like", "love", "haha", "wow", "sad", "angry")
        var longPressStarted = false
        var selectedReactionIndex = -1
        val reactionHandler = android.os.Handler(mainLooper)
        val openReactionPicker = Runnable {
            longPressStarted = true
            showReactionPicker(postId, likeButton) { popup, views, values ->
                reactionPopup = popup
                reactionViews = views
                reactionValues = values
            }
        }
        likeButton.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    longPressStarted = false
                    selectedReactionIndex = -1
                    reactionHandler.postDelayed(openReactionPicker, 430L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    if (longPressStarted && reactionViews.isNotEmpty()) {
                        // Track the finger against the popup's screen-space horizontal bounds.
                        // The picker is intentionally non-touchable so the original press target
                        // receives the entire DOWN -> MOVE -> UP gesture without interruption.
                        val pickerView = reactionPopup?.contentView
                        val location = IntArray(2)
                        pickerView?.getLocationOnScreen(location)
                        val pickerWidth = pickerView?.width ?: 0
                        val fingerX = event.rawX.toInt()
                        val index = if (pickerView != null && pickerWidth > 0 &&
                            fingerX >= location[0] && fingerX < location[0] + pickerWidth) {
                            reactionViews.lastIndex - (((fingerX - location[0]).toFloat() / pickerWidth) * reactionViews.size)
                                .toInt().coerceIn(0, reactionViews.lastIndex)
                        } else -1
                        if (index != selectedReactionIndex) {
                            selectedReactionIndex = index
                            reactionViews.forEachIndexed { i, emojiView ->
                                emojiView.animate().cancel()
                                val active = i == index
                                emojiView.animate()
                                    .scaleX(if (active) 1.34f else 1f)
                                    .scaleY(if (active) 1.34f else 1f)
                                    .translationY(if (active) -dp(15).toFloat() else 0f)
                                    .setDuration(120L)
                                    .start()
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    reactionHandler.removeCallbacks(openReactionPicker)
                    if (longPressStarted) {
                        // If the finger is released without moving, default to the Like reaction.
                        val chosen = if (selectedReactionIndex in reactionValues.indices) selectedReactionIndex else 0
                        reactionPopup?.dismiss()
                        reactionPopup = null
                        applyPostReaction(postId, likeButton, reactionValues[chosen])
                    } else {
                        toggleLike(postId, likeButton)
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.parent?.requestDisallowInterceptTouchEvent(false)
                    reactionHandler.removeCallbacks(openReactionPicker)
                    reactionPopup?.dismiss()
                    reactionPopup = null
                    true
                }
                else -> true
            }
        }
        actions.addView(likeButton, LinearLayout.LayoutParams(0, dp(42), 1f))
        val commentLabel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(iconImage("ic_comment", 16, C.muted))
            addView(txt("تعليق", 13f, C.muted).apply { setPadding(dp(5), 0, 0, 0) })
        }
        actions.addView(commentLabel, LinearLayout.LayoutParams(0, dp(42), 1f))
        val shareLabel = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            isClickable = true
            setOnClickListener { sharePost(author, message, postId) }
            addView(iconImage("ic_share", 16, C.muted))
            addView(txt("مشاركة", 12f, C.muted).apply { setPadding(dp(5), 0, 0, 0) })
        }
        actions.addView(shareLabel, LinearLayout.LayoutParams(0, dp(42), 1f))
        card.addView(actions, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(3) })

        // التعليقات ظاهرة داخل المنشور مثل فيسبوك، وحقل الكتابة ثابت أسفلها.
        val commentsPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, 0)
        }
        val commentList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val commentScroll = ScrollView(this).apply { isFillViewport = false; addView(commentList) }
        commentScroll.setOnTouchListener { view, event ->
            val scrollView = view as ScrollView
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    scrollView.setTag(event.y)
                    scrollView.parent?.requestDisallowInterceptTouchEvent(false)
                }
                MotionEvent.ACTION_MOVE -> {
                    val previousY = (scrollView.tag as? Float) ?: event.y
                    val deltaY = previousY - event.y
                    scrollView.setTag(event.y)
                    val canScrollInGestureDirection =
                        if (deltaY > 0) scrollView.canScrollVertically(1)
                        else if (deltaY < 0) scrollView.canScrollVertically(-1)
                        else false
                    scrollView.parent?.requestDisallowInterceptTouchEvent(canScrollInGestureDirection)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    scrollView.parent?.requestDisallowInterceptTouchEvent(false)
                }
            }
            false
        }
        commentsPanel.addView(commentScroll, LinearLayout.LayoutParams(-1, 0))
        val commentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val commentInput = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اكتب تعليقك..."
            setTextColor(C.white); setHintTextColor(C.muted)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(C.bg)
                cornerRadius = dp(26).toFloat()
                setStroke(dp(2), if (C.darkMode) 0xFF8AA9C5.toInt() else 0xFF91A9BF.toInt())
            }
            setPadding(dp(16), dp(8), dp(16), dp(8))
            textSize = 14f
            maxLines = 3
            minHeight = dp(46)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = true
        }
        commentRow.addView(commentInput, LinearLayout.LayoutParams(0, dp(46), 1f))
        val sendComment = action("إرسال") {
            val user = auth.currentUser ?: run { loginScreen(); return@action }
            val value = commentInput.text.toString().trim()
            if (value.isBlank()) { toast("اكتب التعليق الأول"); return@action }
            db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
                val data = hashMapOf<String, Any>(
                    "uid" to user.uid,
                    "authorName" to (profile.getString("displayName") ?: "مستخدم DOOSHAT"),
                    "photoData" to (profile.getString("photoData") ?: ""),
                    "content" to value,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
                db.collection("posts").document(postId).collection("comments").add(data)
                    .addOnSuccessListener { commentRef -> sendPostPushNotificationViaAppsScript(user, postId, "post_comment", commentRef.id); playUiSound("comment"); commentInput.setText(""); loadImagePostComments(postId, commentList); toast("تم إضافة تعليقك") }
                    .addOnFailureListener { e -> toast(e.localizedMessage ?: "تعذر إضافة التعليق") }
            }.addOnFailureListener { toast("تعذر قراءة ملفك الشخصي") }
        }
        sendComment.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(15).toFloat()
            setColor(if (C.darkMode) 0xFF28669A.toInt() else 0xFF287FC0.toInt())
            setStroke(dp(1), if (C.darkMode) 0xFF5795C5.toInt() else 0xFF1D6EA8.toInt())
        }
        (sendComment as TextView).setTextColor(Color.WHITE)
        sendComment.setPadding(dp(12), 0, dp(12), 0)
        commentRow.addView(sendComment, LinearLayout.LayoutParams(dp(82), dp(44)).apply { marginStart = dp(8) })
        commentsPanel.addView(commentRow, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(4) })
        card.addView(commentsPanel)
        card.addView(View(this).apply {
            setBackgroundColor(if (C.darkMode) 0xFF344B48.toInt() else 0xFFDCE6E0.toInt())
        }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(8) })
        commentLabel.setOnClickListener {
            commentInput.requestFocus()
            val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            imm.showSoftInput(commentInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
        }
        loadImagePostComments(postId, commentList, showEmptyMessage = false) { count ->
            val desiredHeight = when {
                count <= 0 -> 0
                count <= 2 -> LinearLayout.LayoutParams.WRAP_CONTENT
                else -> {
                    val width = (commentScroll.parent as View).width.takeIf { it > 0 }
                        ?: (resources.displayMetrics.widthPixels - dp(48))
                    var twoCommentsHeight = 0
                    for (index in 0 until minOf(2, commentList.childCount)) {
                        val child = commentList.getChildAt(index)
                        child.measure(
                            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                        )
                        val lp = child.layoutParams as? LinearLayout.LayoutParams
                        twoCommentsHeight += child.measuredHeight + (lp?.topMargin ?: 0) + (lp?.bottomMargin ?: 0)
                    }
                    twoCommentsHeight.coerceAtLeast(dp(1))
                }
            }
            commentScroll.layoutParams = (commentScroll.layoutParams as LinearLayout.LayoutParams).apply {
                height = desiredHeight
            }
            commentsPanel.requestLayout()
        }
        return card
    }


    private fun showPostMenu(postId: String, ownerUid: String?, author: String, message: String, imageData: String?) {
        val own = ownerUid == auth.currentUser?.uid
        val options = if (own) arrayOf("مشاركة المنشور في ستوري", "حذف المنشور") else arrayOf("الإبلاغ عن المنشور")
        android.app.AlertDialog.Builder(this).setTitle("خيارات المنشور").setItems(options) { _, choice ->
            if (own && choice == 0) {
                startActivity(Intent(this, StoryActivity::class.java)
                    .putExtra("sourcePostCaption", message)
                    .putExtra("sourcePostImageData", imageData ?: "")
                    .putExtra("sourcePostAuthor", author))
            } else if (own && choice == 1) {
                android.app.AlertDialog.Builder(this).setMessage("متأكد إنك عايز تحذف المنشور؟")
                    .setNegativeButton("إلغاء", null).setPositiveButton("حذف") { _, _ ->
                        db.collection("posts").document(postId).delete()
                            .addOnSuccessListener { toast("تم حذف المنشور"); home() }
                            .addOnFailureListener { toast("تعذر حذف المنشور") }
                    }.show()
            } else if (!own) {
                val reasons = arrayOf("محتوى غير لائق", "تنمر أو مضايقة", "انتحال شخصية", "مخالفة أخرى")
                android.app.AlertDialog.Builder(this).setTitle("الإبلاغ عن المنشور").setItems(reasons) { _, index ->
                    db.collection("postReports").add(mapOf(
                        "postId" to postId, "reporterUid" to (auth.currentUser?.uid ?: ""),
                        "reason" to reasons[index], "status" to "new",
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    )).addOnSuccessListener { toast("تم إرسال البلاغ") }
                        .addOnFailureListener { toast("تعذر إرسال البلاغ") }
                }.show()
            }
        }.show()
    }

    private fun reactionEmoji(reaction: String): String = when (reaction) {
        "love" -> "❤️"; "haha" -> "😂"; "wow" -> "😮"; "sad" -> "😢"; "angry" -> "😡"; else -> "👍"
    }

    private fun reactionColor(reaction: String): Int = when (reaction) {
        "love" -> 0xFFFF304F.toInt(); "haha" -> 0xFFF5B942.toInt()
        "wow" -> 0xFFF5B942.toInt(); "sad" -> 0xFF4D9DE0.toInt()
        "angry" -> 0xFFE85D45.toInt(); else -> 0xFF3B82F6.toInt()
    }

    private fun applyPostReaction(postId: String, button: TextView, reaction: String) {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val ref = db.collection("posts").document(postId).collection("likes").document(user.uid)
        db.runTransaction { transaction ->
            val existing = transaction.get(ref)
            if (existing.exists()) {
                transaction.update(ref, "reaction", reaction)
            } else {
                transaction.set(ref, hashMapOf(
                    "uid" to user.uid,
                    "reaction" to reaction,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                ))
            }
            null
        }.addOnSuccessListener {
            sendPostPushNotificationViaAppsScript(user, postId, "post_reaction", user.uid)
            button.text = reactionEmoji(reaction)
            button.textSize = 29f
            button.setTextColor(reactionColor(reaction))
            playUiSound("like")
            button.animate().scaleX(1.28f).scaleY(1.28f).setDuration(120).withEndAction {
                button.animate().scaleX(1f).scaleY(1f).setDuration(150).start()
            }.start()
        }.addOnFailureListener { error ->
            toast("تعذر تغيير التفاعل: ${error.localizedMessage ?: "حاول مرة أخرى"}")
        }
    }

    private fun showReactionPicker(
        postId: String,
        button: TextView,
        onReady: (android.widget.PopupWindow, List<TextView>, Array<String>) -> Unit
    ) {
        val values = arrayOf("like", "love", "haha", "wow", "sad", "angry")
        val emojis = arrayOf("👍", "❤️", "😂", "😮", "😢", "😡")
        val root = FrameLayout(this).apply { clipChildren = false; clipToPadding = false; setBackgroundColor(Color.TRANSPARENT) }
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(3), dp(7), dp(3))
            clipChildren = false
            clipToPadding = false
            background = GradientDrawable().apply {
                setColor(0xEEF4F6FA.toInt()); cornerRadius = dp(30).toFloat()
                setStroke(dp(1), 0x667B8794)
            }
            elevation = dp(16).toFloat()
        }
        root.addView(bubble, FrameLayout.LayoutParams(-1, dp(58), Gravity.BOTTOM))
        val popup = android.widget.PopupWindow(root, dp(330), dp(82), false).apply {
            isFocusable = false; isTouchable = false; isOutsideTouchable = false
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            elevation = dp(16).toFloat(); animationStyle = android.R.style.Animation_Dialog
        }
        val emojiViews = mutableListOf<TextView>()
        emojis.forEachIndexed { emojiIndex, emoji ->
            val emojiView = TextView(this).apply {
                text = emoji; textSize = 30f; gravity = Gravity.CENTER
                includeFontPadding = false; alpha = 1f; background = null
                setPadding(0, 0, 0, 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                contentDescription = "$emoji " + values[emojiIndex]
                setOnClickListener { applyPostReaction(postId, button, values[emojiIndex]); popup.dismiss() }
            }
            emojiViews.add(emojiView)
            bubble.addView(emojiView, LinearLayout.LayoutParams(0, dp(50), 1f))
        }
        button.post {
            if (button.isAttachedToWindow) {
                popup.showAsDropDown(button, 0, -dp(92), Gravity.CENTER_HORIZONTAL)
                onReady(popup, emojiViews, values)
            }
        }
    }

    private fun toggleLike(postId: String, button: TextView) {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val ref = db.collection("posts").document(postId).collection("likes").document(user.uid)
        ref.get().addOnSuccessListener { doc ->
            if (doc.exists()) {
                ref.delete().addOnSuccessListener {
                    button.text = "♡"
                    button.setTextColor(C.muted)
                    playUiSound("like")
                    button.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90).withEndAction {
                        button.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
                    }.start()
                }.addOnFailureListener { toast("تعذر إلغاء الإعجاب: ${it.localizedMessage ?: "خطأ غير معروف"}") }
            } else {
                applyPostReaction(postId, button, "love")
            }
        }.addOnFailureListener { toast("تعذر التحقق من التفاعل: ${it.localizedMessage ?: "خطأ غير معروف"}") }
    }

    private fun commentsDialog(postId: String) {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(8), dp(18), dp(8)) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this); scroll.addView(list)
        content.addView(scroll, LinearLayout.LayoutParams(-1, dp(220)))
        val input = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); hint = "اكتب تعليقك..."; setTextColor(C.white); setHintTextColor(C.muted)
            background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(C.panel); cornerRadius = dp(26).toFloat(); setStroke(dp(1), 0xFFCBD5E1.toInt()) }
            setPadding(dp(16), dp(8), dp(16), dp(8)) }
        val commentComposer = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        commentComposer.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        content.addView(commentComposer, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        applyBrandAccent(content)
        val dialog = android.app.AlertDialog.Builder(this).setTitle("التعليقات").setView(content).setNegativeButton("إغلاق", null).setPositiveButton("إرسال", null).create()
        fun loadComments() {
            list.removeAllViews()
            db.collection("posts").document(postId).collection("comments").orderBy("createdAt", com.google.firebase.firestore.Query.Direction.ASCENDING).limit(100).get()
                .addOnSuccessListener { result ->
                    if (result.isEmpty) list.addView(txt("لسه مفيش تعليقات. كن أول واحد يعلّق.", 13f, C.muted))
                    result.documents.forEach { item -> list.addView(verifiedNameView(item.getString("authorName") ?: "مستخدم DOOSHAT", item.getString("uid"), 13f, C.white)); list.addView(txt(item.getString("content") ?: "", 13f, C.silver).apply { setPadding(0, 0, 0, dp(10)) }) }
                }.addOnFailureListener { toast("تعذر تحميل التعليقات. راجع قواعد Firestore") }
        }
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val message = input.text.toString().trim()
                if (message.isBlank()) { toast("اكتب التعليق الأول"); return@setOnClickListener }
                db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
                    val data = hashMapOf<String, Any>("uid" to user.uid, "authorName" to (profile.getString("displayName") ?: "مستخدم DOOSHAT"), "photoData" to (profile.getString("photoData") ?: ""), "content" to message, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
                    db.collection("posts").document(postId).collection("comments").add(data).addOnSuccessListener { commentRef -> sendPostPushNotificationViaAppsScript(user, postId, "post_comment", commentRef.id); playUiSound("comment"); input.setText(""); loadComments(); toast("تم إضافة تعليقك") }.addOnFailureListener { toast("تعذر إضافة التعليق. راجع قواعد Firestore") }
                }.addOnFailureListener { toast("تعذر قراءة ملفك الشخصي") }
            }
        }
        loadComments(); dialog.show()
    }
    // Search-first friends screen with a flat three-tab strip matching the web client.
    private fun friendsScreen() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(18))
            setBackgroundColor(C.bg)
        }
        root.addView(homeShortcut())
        root.addView(txt("الأصدقاء", 24f, C.white, true))
        val friendCount = txt("عدد أصدقائك: ...", 13f, C.silver)
        root.addView(friendCount.apply { setPadding(0, dp(5), 0, dp(8)) })
        loadFriendUids(user.uid) { ids -> friendCount.text = "عدد أصدقائك: ${ids.size}" }
        val results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val search = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "ابحث باسم المستخدم"
            setSingleLine(true)
            textSize = 14f
            setTextColor(C.white)
            setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            setPadding(dp(12), 0, dp(12), 0)
        }
        searchRow.addView(search, LinearLayout.LayoutParams(0, dp(48), 1f))
        searchRow.addView(action("بحث") { searchFriends(search.text.toString(), results) },
            LinearLayout.LayoutParams(dp(76), dp(48)).apply { marginStart = dp(8) })
        root.addView(searchRow, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(14) })
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val scroll = ScrollView(this).apply { addView(results) }
        var activeFriendTab: TextView? = null
        fun tab(label: String, selected: Boolean = false, load: () -> Unit) {
            val chip = action(label, load) as TextView
            chip.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            chip.setTextColor(C.silver)
            chip.setPadding(dp(5), 0, dp(5), 0)
            chip.setOnClickListener {
                activeFriendTab?.apply {
                    background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                    setTextColor(C.silver)
                    paintFlags = paintFlags and Paint.UNDERLINE_TEXT_FLAG.inv()
                }
                activeFriendTab = chip
                chip.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                chip.setTextColor(C.blue)
                chip.paintFlags = chip.paintFlags or Paint.UNDERLINE_TEXT_FLAG
                load()
            }
            tabs.addView(chip, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3); topMargin = dp(10); bottomMargin = dp(10)
            })
            if (selected) {
                activeFriendTab = chip
                chip.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                chip.setTextColor(C.blue)
                chip.paintFlags = chip.paintFlags or Paint.UNDERLINE_TEXT_FLAG
            }
        }
        tab("الأصدقاء", true) {
            results.removeAllViews()
            results.addView(txt("ابحث عن أصدقائك باستخدام اسم المستخدم.", 13f, C.muted).apply {
                setPadding(dp(8), dp(12), dp(8), dp(12))
            })
            search.requestFocus()
        }
        tab("طلبات الصداقة") { loadFriendRequests(user.uid, results, "incoming") }
        tab("قائمة الأصدقاء") { loadFriendRequests(user.uid, results, "friends") }
        root.addView(tabs)
        root.addView(pullToRefresh(scroll) {
            loadFriendRequests(user.uid, results, "friends")
            loadFriendUids(user.uid) { ids -> friendCount.text = "عدد أصدقائك: ${ids.size}" }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        showMainSection(root, 2)
    }

    private fun openGroupChat(groupId: String, groupName: String, rememberCurrent: Boolean = true) {
        val current = auth.currentUser ?: run { loginScreen(); return }
        val theme = chatTheme(groupId)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(theme.background)
        }
        root.addView(homeShortcut())
        val groupHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(5), dp(8), dp(5))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF1B2936.toInt() else 0xFFF1F5F9.toInt())
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF38536B.toInt() else 0xFFD8E4EF.toInt())
            }
            elevation = dp(2).toFloat()
        }
        val groupTitle = txt("👥  $groupName", 18f, C.white, true)
        groupHeader.addView(groupTitle, LinearLayout.LayoutParams(0, dp(46), 1f))
        groupHeader.addView(action("⚙") { groupSettingsDialog(groupId) }, LinearLayout.LayoutParams(dp(46), dp(42)))
        root.addView(groupHeader, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        val messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setPadding(0, dp(2), 0, dp(2))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF14212D.toInt() else 0xFFEAF0F6.toInt())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF31485D.toInt() else 0xFFD4E0EB.toInt())
            }
            addView(messages)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(9) })

        val ribbonScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF1B2936.toInt() else 0xFFF1F5F9.toInt())
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF38536B.toInt() else 0xFFD8E4EF.toInt())
            }
            elevation = dp(2).toFloat()
        }
        val ribbon = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
        }
        fun ribbonItem(label: String, onClick: () -> Unit) {
            val chip = TextView(this).apply {
                text = label
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(if (C.darkMode) C.white else 0xFF24415D.toInt())
                background = GradientDrawable().apply {
                    setColor(if (C.darkMode) 0xFF263B4E.toInt() else 0xFFE2EBF4.toInt())
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), if (C.darkMode) 0xFF49647B.toInt() else 0xFFCBD9E7.toInt())
                }
                setPadding(dp(14), 0, dp(14), 0)
                setOnClickListener { onClick() }
            }
            ribbon.addView(chip, LinearLayout.LayoutParams(-2, dp(40)).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
        ribbonItem("💬 الشات") { scroll.post { scroll.fullScroll(View.FOCUS_DOWN) } }
        ribbonItem("👥 الأعضاء") {
            db.collection("groups").document(groupId).get().addOnSuccessListener { doc ->
                val members = (doc.get("memberUids") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                showGroupMembers(members)
            }.addOnFailureListener { toast("تعذر تحميل أعضاء المجموعة") }
        }
        ribbonItem("☁ السحابة") { showGroupCloudFiles(groupId) }
        ribbonItem("⚙ الإعدادات") { groupSettingsDialog(groupId) }
        ribbonScroll.addView(ribbon)
        root.addView(ribbonScroll, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) })

        activeChatId = groupId
        activeChatRecipient = null
        activeChatIsGroup = true
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(5))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF1B2936.toInt() else 0xFFF7FAFD.toInt())
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF38536B.toInt() else 0xFFD8E4EF.toInt())
            }
            elevation = dp(2).toFloat()
        }
        composer.addView(action("+") { showChatAttachmentMenu(groupId, "") },
            LinearLayout.LayoutParams(dp(42), dp(44)).apply { marginEnd = dp(4) })
        val input = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اكتب رسالة للمجموعة"
            setTextColor(theme.text)
            setHintTextColor(C.muted)
            textSize = 15f
            background = null
            setPadding(dp(9), 0, dp(9), 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setSingleLine(true)
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(44), 1f))
        composer.addView(action("إرسال") {
            val value = input.text.toString().trim()
            if (value.isNotEmpty()) db.collection("groups").document(groupId).collection("messages").add(hashMapOf(
                "senderUid" to current.uid, "text" to value,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )).addOnSuccessListener { input.setText("") }
                .addOnFailureListener { e -> toast("تعذر إرسال رسالة المجموعة: ${e.localizedMessage ?: "راجع قواعد Firestore"}") }
        }, LinearLayout.LayoutParams(dp(66), dp(42)).apply { marginStart = dp(3) })
        lateinit var groupMicButton: View
        groupMicButton = action("🎙") {
            val label = groupMicButton as TextView
            if (voiceRecorder == null) startChatVoiceRecording(groupId, "", label)
            else stopChatVoiceRecording(groupId, "", label)
        }
        activeChatMicButton = groupMicButton as TextView
        composer.addView(groupMicButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginStart = dp(3) })
        root.addView(createVoiceRecordingBar(), LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(7) })
        root.addView(composer, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(7) })
        showScreen(root, rememberCurrent)

        db.collection("groups").document(groupId).collection("messages")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.ASCENDING).limit(200)
            .addSnapshotListener { snapshot, error ->
                messages.removeAllViews()
                if (error != null) {
                    messages.addView(txt("تعذر تحميل رسائل المجموعة؛ راجع قواعد Firestore.", 13f, C.muted))
                    return@addSnapshotListener
                }
                if (snapshot == null || snapshot.isEmpty) {
                    val empty = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(18), dp(30), dp(18), dp(30))
                    }
                    empty.addView(txt("💬", 38f, C.blue, true).apply { gravity = Gravity.CENTER })
                    empty.addView(txt("مساحة محادثة المجموعة", 16f, C.white, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(5)) })
                    empty.addView(txt("ابدأوا برسالة، صورة أو ملف. أدوات المجموعة موجودة في الشريط أعلاه.", 12f, C.muted).apply { gravity = Gravity.CENTER })
                    messages.addView(empty, LinearLayout.LayoutParams(-1, -2))
                } else snapshot.documents.forEach { item ->
                    val mine = item.getString("senderUid") == current.uid
                    val bubbleTheme = chatTheme(groupId)
                    val bubbleColor = if (mine) bubbleTheme.mine else bubbleTheme.theirs
                    val bubble = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), dp(9), dp(12), dp(9))
                        background = GradientDrawable().apply {
                            setColor(bubbleColor)
                            cornerRadii = floatArrayOf(dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat(), dp(22).toFloat())
                        }
                        when (item.getString("mediaType")) {
                            "image" -> decodeProfileImage(item.getString("imageData"))?.let { bitmap ->
                                addView(ImageView(this@MainActivity).apply { setImageBitmap(bitmap); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER },
                                    LinearLayout.LayoutParams(dp(220), dp(220)))
                            }
                            "audio" -> addChatAudioBubble(this, item.getString("audioData"), bubbleTheme.text)
                            "file" -> addView(action("📎 ${item.getString("fileName") ?: "ملف مرفق"}") {
                                openChatFile(item.getString("fileData"), item.getString("fileName"), item.getString("mimeType"))
                            })
                            "contact" -> addView(txt("👤 ${item.getString("contactName") ?: "جهة اتصال"}\n${item.getString("contactPhone") ?: ""}", 14f, bubbleTheme.text))
                            "location" -> addView(action("📍 عرض الموقع على الخريطة") {
                                val lat = item.getDouble("latitude"); val lon = item.getDouble("longitude")
                                if (lat != null && lon != null) try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))) } catch (_: Exception) { toast("لا يوجد تطبيق خرائط") }
                            })
                            else -> addView(txt(item.getString("text") ?: "", 16f, bubbleTheme.text).apply { maxWidth = (resources.displayMetrics.widthPixels * 0.76f).toInt() })
                        }
                    }
                    val messageRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = if (mine) Gravity.END else Gravity.START
                    }
                    messageRow.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply {
                        bottomMargin = dp(2)
                        marginStart = if (mine) dp(34) else 0
                        marginEnd = if (mine) 0 else dp(34)
                    })
                    messages.addView(messageRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                }
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
    }

    private fun showGroupCloudFiles(groupId: String) {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10)) }
        val scroll = ScrollView(this).apply { addView(list) }
        val dialog = android.app.AlertDialog.Builder(this).setTitle("ملفات المجموعة").setView(scroll)
            .setPositiveButton("إغلاق", null).create()
        list.addView(txt("جاري تحميل الملفات...", 13f, C.muted))
        dialog.show()
        db.collection("groups").document(groupId).collection("messages")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(200)
            .get().addOnSuccessListener { snapshot ->
                list.removeAllViews()
                val files = snapshot.documents.filter { it.getString("mediaType") == "file" }
                if (files.isEmpty()) list.addView(txt("لا توجد ملفات مرفقة في المجموعة حتى الآن.", 13f, C.muted))
                files.forEach { item ->
                    list.addView(action("📎 ${item.getString("fileName") ?: "ملف مرفق"}") {
                        openChatFile(item.getString("fileData"), item.getString("fileName"), item.getString("mimeType"))
                    }, LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(6) })
                }
            }.addOnFailureListener {
                list.removeAllViews()
                list.addView(txt("تعذر تحميل ملفات المجموعة.", 13f, C.muted))
            }
    }

    private fun chatWallpaperUrl(index: Int): String? = when (index) {
        1 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046406939.jpg"
        2 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046420835.jpg"
        3 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046425000.jpg"
        4 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046478167.jpg"
        5 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046481112.jpg"
        6 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046483535.jpg"
        7 -> "https://raw.githubusercontent.com/dooshat/dooshat/main/assets/uploads/1798046486520.jpg"
        else -> null
    }

    private fun loadChatWallpaper(target: ImageView, url: String) {
        target.tag = url
        val cached = chatWallpaperCache[url]
        if (cached != null) { target.setImageBitmap(cached); return }
        Thread {
            val bitmap = try {
                val connection = URL(url).openConnection().apply { connectTimeout = 8000; readTimeout = 12000 }
                connection.getInputStream().use { BitmapFactory.decodeStream(it) }
            } catch (_: Exception) { null }
            if (bitmap != null) {
                chatWallpaperCache[url] = bitmap
                handler.post { if (target.tag == url) target.setImageBitmap(bitmap) }
            }
        }.start()
    }

    private fun chatWallpaperDialog(chatId: String) {
        lateinit var dialog: android.app.AlertDialog
        val current = getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).getInt(chatId, 0)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(26).toFloat()
                setColor(C.panel)
            }
        }
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        titleRow.addView(txt("خلفية المحادثة", 19f, C.white, true), LinearLayout.LayoutParams(0, dp(34), 1f))
        titleRow.addView(txt("DOOSHAT", 10f, C.muted, true))
        root.addView(titleRow)
        root.addView(txt("اختار الصورة اللي تحب تظهر خلف رسائلك", 12f, C.muted), LinearLayout.LayoutParams(-1, dp(30)))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isFillViewport = true; overScrollMode = View.OVER_SCROLL_NEVER; addView(grid) }
        for (start in 1..7 step 2) {
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            for (number in start..minOf(start + 1, 7)) {
                val url = chatWallpaperUrl(number) ?: continue
                val card = FrameLayout(this).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = dp(22).toFloat()
                        setColor(0xFF263449.toInt())
                    }
                    clipToOutline = true
                    isClickable = true
                    isFocusable = true
                }
                val preview = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = "الخلفية رقم $number"
                    clipToOutline = true
                }
                card.addView(preview, FrameLayout.LayoutParams(-1, -1))
                val shade = View(this).apply {
                    background = GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        intArrayOf(0x00000000, 0x66000000)
                    ).apply { cornerRadius = dp(22).toFloat() }
                }
                card.addView(shade, FrameLayout.LayoutParams(-1, -1))
                val numberLabel = TextView(this).apply {
                    text = number.toString()
                    textSize = 12f
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        cornerRadius = dp(18).toFloat()
                        setColor(0xB8000000.toInt())
                    }
                }
                card.addView(numberLabel, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.BOTTOM or Gravity.END).apply {
                    rightMargin = dp(9); bottomMargin = dp(9)
                })
                if (current == number) {
                    val selected = TextView(this).apply {
                        text = "✓"
                        textSize = 15f
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                        setTextColor(Color.WHITE)
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(C.blue)
                        }
                    }
                    card.addView(selected, FrameLayout.LayoutParams(dp(30), dp(30), Gravity.TOP or Gravity.END).apply {
                        rightMargin = dp(9); topMargin = dp(9)
                    })
                }
                loadChatWallpaper(preview, url)
                card.setOnClickListener {
                    getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).edit().putInt(chatId, number).apply()
                    toast("تم تطبيق الخلفية رقم $number")
                    dialog.dismiss()
                    reopenPrivateChat(chatId)
                }
                row.addView(card, LinearLayout.LayoutParams(0, dp(116), 1f).apply {
                    if (number % 2 == 1) marginEnd = dp(7) else marginStart = dp(7)
                    bottomMargin = dp(14)
                })
            }
            if (start == 7) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(116), 1f).apply { marginStart = dp(7) })
            }
            grid.addView(row)
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, dp(390)))
        val close = TextView(this).apply {
            text = "إغلاق"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(C.white)
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(C.bg)
            }
        }
        root.addView(close, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(4) })
        dialog = android.app.AlertDialog.Builder(this).setView(root).create()
        close.setOnClickListener { dialog.dismiss() }
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(34)), -2)
    }

    private fun reopenPrivateChat(chatId: String) {
        val other = chatId.split("_").firstOrNull { it != auth.currentUser?.uid }
        if (other != null) openChat(other, rememberCurrent = false)
    }
    private fun chatTheme(chatId: String): ChatTheme {
        val index = getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).getInt(chatId, 0)
        return when (index) {
            1 -> ChatTheme(0xFF18243A.toInt(), 0xFF355C7D.toInt(), 0xFF263449.toInt(), 0xFFFFFFFF.toInt())
            2 -> ChatTheme(0xFF241B2F.toInt(), 0xFF754B8D.toInt(), 0xFF3A2A45.toInt(), 0xFFFFFFFF.toInt())
            3 -> ChatTheme(0xFF1D2925.toInt(), 0xFF397A5B.toInt(), 0xFF2C4037.toInt(), 0xFFFFFFFF.toInt())
            else -> ChatTheme(C.bg, if (C.darkMode) 0xFF355C7D.toInt() else 0xFFD9FDD3.toInt(),
                if (C.darkMode) 0xFF263449.toInt() else 0xFFFFFFFF.toInt(),
                if (C.darkMode) 0xFFFFFFFF.toInt() else 0xFF172B42.toInt())
        }
    }

    private data class ChatTheme(val background: Int, val mine: Int, val theirs: Int, val text: Int)

    private fun chatSettingsDialog(chatId: String, isGroup: Boolean) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF182A3A.toInt() else 0xFFF7FAFF.toInt())
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF38536B.toInt() else 0xFFD9E7F5.toInt())
            }
            elevation = dp(18).toFloat()
        }
        val popup = android.widget.PopupWindow(panel, dp(300), -2, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            elevation = dp(18).toFloat()
        }
        panel.addView(txt(if (isGroup) "إعدادات المجموعة" else "إعدادات المحادثة الخاصة", 17f, C.blue, true)
            .apply { setPadding(dp(6), dp(2), dp(6), dp(10)) })
        fun option(icon: String, title: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), 0, dp(12), 0)
                background = GradientDrawable().apply {
                    setColor(if (C.darkMode) 0xFF263B4E.toInt() else 0xFFEAF3FC.toInt())
                    cornerRadius = dp(16).toFloat()
                }
                setOnClickListener { popup.dismiss(); action() }
            }
            row.addView(txt(icon, 21f, C.blue), LinearLayout.LayoutParams(dp(38), dp(46)))
            row.addView(txt(title, 13f, if (C.darkMode) C.white else 0xFF18365F.toInt(), true),
                LinearLayout.LayoutParams(0, dp(46), 1f))
            panel.addView(row, LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(7) })
        }
        option("🎨", "تغيير مظهر المحادثة") {
            if (isGroup) {
                val themes = arrayOf("الافتراضي", "أزرق ليلي", "بنفسجي", "أخضر")
                val current = getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).getInt(chatId, 0)
                android.app.AlertDialog.Builder(this).setTitle("اختار مظهر المجموعة")
                    .setSingleChoiceItems(themes, current) { dialog, which ->
                        getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).edit().putInt(chatId, which).apply()
                        dialog.dismiss()
                        toast("تم تغيير مظهر المجموعة")
                        db.collection("groups").document(chatId).get().addOnSuccessListener { doc ->
                            openGroupChat(chatId, doc.getString("name") ?: "مجموعة", rememberCurrent = false)
                        }
                    }.setNegativeButton("إلغاء", null).show()
            } else chatWallpaperDialog(chatId)
        }
        option("🗑", "إدارة الرسائل") {
            android.app.AlertDialog.Builder(this)
                .setTitle("إدارة الرسائل")
                .setMessage("لحذف رسالة أرسلتها لدى الطرفين، اضغط ضغطة مطولة على الرسالة ثم اختر «حذف لدى الجميع».")
                .setPositiveButton("حسنًا", null).show()
        }
        option("🔒", "الخصوصية والوسائط") {
            android.app.AlertDialog.Builder(this)
                .setTitle("الخصوصية والوسائط")
                .setMessage("الرسائل داخل هذه المحادثة تظهر للمشاركين فيها فقط.")
                .setPositiveButton("حسنًا", null).show()
        }
        popup.showAtLocation(window.decorView, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, dp(92))
    }

    private fun showChatEmojiBar(input: EditText): android.widget.PopupWindow {
        val emojis = arrayOf("😀","😂","🥰","😍","😘","😊","😭","😎","👍","❤️","🔥","🙏","🎉","😅","🤔","👏","💙","🤣","🙌","✨")
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF182A3A.toInt() else 0xFFF5F9FF.toInt())
                cornerRadius = dp(22).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF38536B.toInt() else 0xFFD9E7F5.toInt())
            }
            elevation = dp(16).toFloat()
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(5), dp(6), dp(5), dp(6))
        }
        emojis.forEach { emoji ->
            column.addView(TextView(this).apply {
                text = emoji
                textSize = 25f
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener {
                    val position = input.selectionStart.coerceAtLeast(0)
                    input.text.insert(position, emoji)
                    input.setSelection((position + emoji.length).coerceAtMost(input.text.length))
                    input.requestFocus()
                }
            }, LinearLayout.LayoutParams(dp(52), dp(44)))
        }
        scroll.addView(column)
        return android.widget.PopupWindow(scroll, dp(64), dp(360), false).apply {
            isOutsideTouchable = false
            isFocusable = false
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            elevation = dp(16).toFloat()
            showAtLocation(window.decorView, Gravity.BOTTOM or Gravity.END, dp(12), dp(145))
        }
    }

    private fun groupSettingsDialog(groupId: String) {
        val user = auth.currentUser ?: return
        val ref = db.collection("groups").document(groupId)
        ref.get().addOnSuccessListener { group ->
            if (!group.exists()) { toast("المجموعة غير موجودة"); return@addOnSuccessListener }
            val owner = group.getString("createdBy") == user.uid
            val members = (group.get("memberUids") as? List<*>)?.filterIsInstance<String>()?.toMutableList() ?: mutableListOf()
            val items = mutableListOf("تغيير سكن المجموعة", "عرض الأعضاء")
            if (owner) { items.add("تغيير اسم المجموعة"); items.add("إضافة أعضاء"); items.add("إزالة أعضاء") }
            items.add("مغادرة المجموعة")
            android.app.AlertDialog.Builder(this).setTitle("إعدادات المجموعة")
                .setItems(items.toTypedArray()) { _, which ->
                    when (items[which]) {
                        "تغيير سكن المجموعة" -> chatSettingsDialog(groupId, true)
                        "عرض الأعضاء" -> showGroupMembers(members)
                        "تغيير اسم المجموعة" -> renameGroup(groupId, group.getString("name") ?: "")
                        "إضافة أعضاء" -> editGroupMembers(groupId, members, true)
                        "إزالة أعضاء" -> editGroupMembers(groupId, members, false)
                        "مغادرة المجموعة" -> {
                            if (members.size <= 2) { toast("لا يمكن مغادرة المجموعة قبل إضافة عضو آخر"); return@setItems }
                            ref.update("memberUids", members.filter { it != user.uid })
                                .addOnSuccessListener { toast("غادرت المجموعة"); friendsScreen() }
                                .addOnFailureListener { toast("تعذر مغادرة المجموعة؛ تحقق من قواعد Firestore") }
                        }
                    }
                }.show()
        }.addOnFailureListener { toast("تعذر تحميل إعدادات المجموعة") }
    }

    private fun showGroupMembers(memberUids: List<String>) {
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
        memberUids.forEach { uid ->
            db.collection("users").document(uid).get().addOnSuccessListener { p ->
                names.addView(txt((p.getString("displayName") ?: "عضو") + if (uid == auth.currentUser?.uid) " (أنت)" else "",
                    14f, C.white).apply { setPadding(0, dp(7), 0, dp(7)) })
            }
        }
        android.app.AlertDialog.Builder(this).setTitle("أعضاء المجموعة").setView(ScrollView(this).apply { addView(names) })
            .setPositiveButton("إغلاق", null).show()
    }

    private fun renameGroup(groupId: String, oldName: String) {
        val input = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); setText(oldName); setSingleLine(true); setTextColor(C.white); setHintTextColor(C.muted) }
        android.app.AlertDialog.Builder(this).setTitle("اسم المجموعة").setView(input)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                val name = input.text.toString().trim()
                if (name.length !in 2..60) toast("الاسم لازم يكون من حرفين إلى 60 حرفًا")
                else db.collection("groups").document(groupId).update("name", name)
                    .addOnSuccessListener { toast("تم تغيير اسم المجموعة"); openGroupChat(groupId, name) }
                    .addOnFailureListener { toast("فشل تغيير الاسم؛ تحقق من قواعد Firestore") }
            }.show()
    }

    private fun editGroupMembers(groupId: String, currentMembers: List<String>, adding: Boolean) {
        val user = auth.currentUser ?: return
        loadFriendUids(user.uid) { friends ->
            val candidates = if (adding) friends.filter { it !in currentMembers } else currentMembers.filter { it != user.uid }
            if (candidates.isEmpty()) { toast(if (adding) "لا يوجد أصدقاء جدد لإضافتهم" else "لا يوجد أعضاء لإزالتهم"); return@loadFriendUids }
            val labels = mutableListOf<String>()
            val ids = mutableListOf<String>()
            var done = 0
            candidates.forEach { uid ->
                db.collection("users").document(uid).get().addOnSuccessListener { p ->
                    ids.add(uid); labels.add(p.getString("displayName") ?: "عضو")
                    done++
                    if (done == candidates.size) {
                        val checked = BooleanArray(ids.size)
                        android.app.AlertDialog.Builder(this)
                            .setTitle(if (adding) "اختار الأصدقاء للإضافة" else "اختار الأعضاء للإزالة")
                            .setMultiChoiceItems(labels.toTypedArray(), checked) { _, which, value -> checked[which] = value }
                            .setNegativeButton("إلغاء", null)
                            .setPositiveButton("تنفيذ") { _, _ ->
                                val chosen = ids.filterIndexed { index, _ -> checked[index] }
                                if (chosen.isEmpty()) return@setPositiveButton
                                val updated = if (adding) (currentMembers + chosen).distinct() else currentMembers - chosen.toSet()
                                if (updated.size < 2 || updated.size > 50) { toast("المجموعة يجب أن تضم من 2 إلى 50 عضوًا"); return@setPositiveButton }
                                db.collection("groups").document(groupId).update("memberUids", updated)
                                    .addOnSuccessListener { toast(if (adding) "تمت إضافة الأعضاء" else "تمت إزالة الأعضاء") }
                                    .addOnFailureListener { toast("تعذر تحديث الأعضاء؛ انشر قواعد Firestore الجديدة") }
                            }.show()
                    }
                }.addOnFailureListener { done++ }
            }
        }
    }

    private var activeLiveKitAudioRoomManager: LiveKitAudioRoomManager? = null
    private var activeAudioRoomId: String? = null
    private var isInsideActiveVoiceRoom: Boolean = false
    // One shared lifecycle owner for the currently open audio room.
    private var activeAudioRoomStatus: TextView? = null
    private var activeAudioRoomView: View? = null
    private var activeRoomTimer: TextView? = null
    private var activeRoomStartedAt: Long = 0L
    private var activeRoomTimerRunnable: Runnable? = null
    private var activeRoomPresenceRunnable: Runnable? = null
    private val roomCardParticipantListeners = mutableListOf<com.google.firebase.firestore.ListenerRegistration>()
    private var activeRoomRosterListener: com.google.firebase.firestore.ListenerRegistration? = null
    private var activeRoomSpeakingRunnable: Runnable? = null
    private var activeRoomParticipantCount: Int = 0
    private fun notificationPhotoData(bitmap: Bitmap?): String {
        if (bitmap == null) return ""
        return try {
            val scaled = Bitmap.createScaledBitmap(bitmap, 96, 96, true)
            val bytes = java.io.ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 72, bytes)
            android.util.Base64.encodeToString(bytes.toByteArray(), android.util.Base64.NO_WRAP)
        } catch (_: Exception) { "" }
    }
    private val activeRoomBannerViews = mutableListOf<View>()
    private val activeRoomBannerCountViews = mutableListOf<TextView>()

    private fun updateActiveRoomBanners() {
        val visible = activeAudioRoomId != null
        activeRoomBannerViews.forEach { it.visibility = if (visible) View.VISIBLE else View.GONE }
        activeRoomBannerCountViews.forEach { it.text = activeRoomParticipantCount.toString() }
    }

    private fun activeRoomBanner(): View {
        val banner = FrameLayout(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(C.panel)
                setStroke(dp(1), if (C.darkMode) 0xFF8ABFEA.toInt() else 0xFF72BDFF.toInt())
            }
            isClickable = true
            isFocusable = true
            visibility = if (activeAudioRoomId != null) View.VISIBLE else View.GONE
            contentDescription = "العودة إلى الغرفة الصوتية"
        }
        banner.addView(iconImage("ic_room_phone", 19, if (C.darkMode) Color.WHITE else 0xFF172B42.toInt()),
            FrameLayout.LayoutParams(dp(25), dp(25), Gravity.CENTER))
        activeRoomBannerViews.add(banner)
        banner.setOnClickListener {
            val roomView = activeAudioRoomView
            if (activeAudioRoomId != null && roomView != null) {
                (roomView.parent as? ViewGroup)?.removeView(roomView)
                isInsideActiveVoiceRoom = true
                updateActiveRoomBanners()
                setContentView(roomView)
                roomView.post { applyBrandAccent(roomView) }
            }
        }
        return banner
    }

    private fun groupAvatar(memberUids: List<String>, sizeDp: Int): View {
        val avatar = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel) }
            clipToOutline = true
            clipChildren = true
            clipToPadding = true
        }
        val uids = memberUids.distinct().take(4)
        if (uids.isEmpty()) return avatar
        uids.forEachIndexed { index, uid ->
            db.collection("users").document(uid).get().addOnSuccessListener { profile ->
                if (!profile.exists()) return@addOnSuccessListener
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setImageResource(R.drawable.default_profile_avatar)
                    decodeProfileImage(profile.getString("photoData"))?.let { setImageBitmap(it) }
                }
                val full = uids.size == 1
                val width = if (full) -1 else dp(sizeDp / 2)
                val height = if (full || uids.size == 2) -1 else dp(sizeDp / 2)
                val gravity = when (uids.size) {
                    1 -> Gravity.TOP or Gravity.START
                    2 -> if (index == 0) Gravity.TOP or Gravity.START else Gravity.TOP or Gravity.END
                    else -> when (index) {
                        0 -> Gravity.TOP or Gravity.START
                        1 -> Gravity.TOP or Gravity.END
                        2 -> Gravity.BOTTOM or Gravity.START
                        else -> Gravity.BOTTOM or Gravity.END
                    }
                }
                avatar.addView(image, FrameLayout.LayoutParams(width, height, gravity))
            }
        }
        avatar.layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        return avatar
    }

    private fun voiceRoomsScreen() {
        if (auth.currentUser == null) { loginScreen(); return }
        // Keep an active room alive while the user browses other sections.
        val user = auth.currentUser ?: return
        ensureDefaultVoiceRooms(user.uid)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(2), dp(10), dp(6))
            setBackgroundColor(C.bg)
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(txt("الغرف الصوتية", 19f, C.white, true), LinearLayout.LayoutParams(0, dp(38), 1f))
        header.addView(topIcon("⋮") {
            android.app.AlertDialog.Builder(this).setTitle("إعدادات الصوت")
                .setItems(arrayOf("تشغيل الميكروفون", "السماعة ومكبر الصوت", "مساعدة الاتصال")) { _, which ->
                    toast(when(which) { 0 -> "افتح الميكروفون من شريط التحكم أسفل الروم"; 1 -> "تقدر تبدل السماعة من شريط التحكم"; else -> "لو الصوت وقف، جرّب إغلاق الميكروفون وفتحه مرة أخرى." })
                }.show()
        })
        root.addView(header)

        val createPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(9), dp(8), dp(9), dp(8))
            background = shape(C.panel, 0xFFD6E8F5.toInt(), 1)
        }
        val name = EditText(this).apply {
            hint = "اسم الروم"; setSingleLine(true)
            setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.bg, 0xFFD6E8F5.toInt(), 1)
            setPadding(dp(12), 0, dp(12), 0)
        }
        var selectedCap = 5
        var isPrivateRoom = false
        val settingsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        lateinit var capButton: TextView
        lateinit var privateButton: TextView
        fun styleChoice(view: TextView, active: Boolean) {
            view.background = shape(if (active) 0xFF246B55.toInt() else C.bg, 0xFF547D91.toInt(), 1)
        }
        capButton = TextView(this).apply {
            text = "✓ العدد: 5 أشخاص"; gravity = Gravity.CENTER; textSize = 12f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(C.white)
            setPadding(dp(8), dp(7), dp(8), dp(7)); styleChoice(this, true)
            isClickable = true; isFocusable = true
            setOnClickListener {
                val labels = arrayOf("شخصان", "5 أشخاص", "10 أشخاص")
                val values = intArrayOf(2, 5, 10)
                val dialog = android.app.AlertDialog.Builder(this@MainActivity)
                    .setTitle("عدد المشاركين")
                    .setItems(labels) { _, which ->
                        selectedCap = values[which]
                        capButton.text = "✓ العدد: ${labels[which]}"
                        styleChoice(capButton, true)
                    }.create()
                dialog.setOnShowListener { dialog.window?.setBackgroundDrawable(shape(C.panel, 0xFF547D91.toInt(), 2)) }
                dialog.show()
            }
        }
        privateButton = TextView(this).apply {
            text = "غرفة خاصة"; gravity = Gravity.CENTER; textSize = 12f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(C.white)
            setPadding(dp(8), dp(7), dp(8), dp(7)); styleChoice(this, false)
            isClickable = true; isFocusable = true
            setOnClickListener {
                isPrivateRoom = !isPrivateRoom
                text = if (isPrivateRoom) "✓ غرفة خاصة" else "غرفة خاصة"
                styleChoice(this, isPrivateRoom)
            }
        }
        settingsRow.addView(capButton, LinearLayout.LayoutParams(-2, dp(30)).apply { marginEnd = dp(6) })
        settingsRow.addView(privateButton, LinearLayout.LayoutParams(-2, dp(30)))
        createPanel.addView(settingsRow, LinearLayout.LayoutParams(-1, dp(30)))
        val entryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        entryRow.addView(name, LinearLayout.LayoutParams(0, dp(42), 1f))
        entryRow.addView(action("إنشاء") {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 4170)
                toast("اسمح باستخدام الميكروفون ثم اضغط إنشاء مرة أخرى")
                return@action
            }
            val roomName = name.text.toString().trim()
            if (roomName.length < 2) { toast("اكتب اسم الروم"); return@action }
            val cap = selectedCap
            val code = if (isPrivateRoom) (100000..999999).random().toString() else ""
            val data = hashMapOf<String, Any>(
                "schemaVersion" to 1, "ownerUid" to user.uid, "name" to roomName,
                "visibility" to if (isPrivateRoom) "private" else "public",
                "status" to "open", "invitedUids" to listOf(user.uid), "maxParticipants" to cap,
                "inviteCode" to code,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
            db.collection(StudyRoomProtocol.ROOMS).add(data)
                .addOnSuccessListener { ref -> enterVoiceRoom(ref.id, roomName, cap, root) }
                .addOnFailureListener { toast("تعذر إنشاء الغرفة. افحص الإنترنت وحاول مرة أخرى.") }
        }, LinearLayout.LayoutParams(dp(88), dp(42)).apply { marginStart = dp(6) })
        createPanel.addView(entryRow, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(5) })
        root.addView(createPanel)

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(list) }
        root.addView(pullToRefresh(scroll) {
            list.removeAllViews()
            list.addView(txt("جاري تحديث الرومات…", 12f, C.muted))
            db.collection(StudyRoomProtocol.ROOMS).whereEqualTo("visibility", "public").whereEqualTo("status", StudyRoomProtocol.ROOM_OPEN).get()
                .addOnSuccessListener { publicSnap ->
                    db.collection(StudyRoomProtocol.ROOMS).whereEqualTo("ownerUid", user.uid).whereEqualTo("status", StudyRoomProtocol.ROOM_OPEN).get()
                        .addOnSuccessListener { ownSnap ->
                            renderVoiceRoomCards((publicSnap.documents + ownSnap.documents).distinctBy { it.id }, user.uid, list, root)
                        }.addOnFailureListener {
                            renderVoiceRoomCards(publicSnap.documents, user.uid, list, root)
                        }
                }.addOnFailureListener {
                    list.removeAllViews()
                    list.addView(txt("تعذر تحميل الرومات. افحص الإنترنت وحاول مرة أخرى.", 12f, C.muted))
                }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        var publicRooms: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
        var ownRooms: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()
        fun refreshRoomCards() {
            renderVoiceRoomCards((publicRooms + ownRooms).distinctBy { it.id }, user.uid, list, root)
        }
        db.collection(StudyRoomProtocol.ROOMS).whereEqualTo("visibility", "public").whereEqualTo("status", StudyRoomProtocol.ROOM_OPEN)
            .addSnapshotListener(this) { snap, error ->
                if (error != null) {
                    list.removeAllViews()
                    list.addView(txt("تعذر تحميل الرومات. افحص الإنترنت وحاول مرة أخرى.", 12f, C.muted))
                    return@addSnapshotListener
                }
                publicRooms = snap?.documents.orEmpty()
                refreshRoomCards()
            }
        db.collection(StudyRoomProtocol.ROOMS).whereEqualTo("ownerUid", user.uid).whereEqualTo("status", StudyRoomProtocol.ROOM_OPEN)
            .addSnapshotListener(this) { snap, error ->
                if (error != null) return@addSnapshotListener
                ownRooms = snap?.documents.orEmpty()
                refreshRoomCards()
            }
        showMainSection(root, 3)
    }

    private fun ensureDefaultVoiceRooms(uid: String) {
        // One shared public set for everyone. Per-account copies caused duplicate room names.
        val defaults = listOf(
            Triple("default_five_1", "Room 1 Five Max", 5),
            Triple("default_five_2", "Room 2 Five Max", 5),
            Triple("default_five_3", "Room 3 Five Max", 5),
            Triple("default_ten_1", "Room 1 Ten Max", 10),
            Triple("default_ten_2", "Room 2 Ten Max", 10),
            Triple("default_ten_3", "Room 3 Ten Max", 10),
            Triple("default_two_1", "Room 1 Two Max", 2),
            Triple("default_two_2", "Room 2 Two Max", 2),
            Triple("default_everyone", "Everyone", 10)
        )
        defaults.forEach { (roomId, roomName, capacity) ->
            val roomRef = db.collection(StudyRoomProtocol.ROOMS).document(roomId)
            roomRef.get().addOnSuccessListener { existing ->
                if (existing.exists()) return@addOnSuccessListener
                val data = hashMapOf<String, Any>(
                    "schemaVersion" to 1, "ownerUid" to uid, "name" to roomName,
                    "visibility" to "public", "status" to StudyRoomProtocol.ROOM_OPEN,
                    "invitedUids" to listOf(uid), "maxParticipants" to capacity,
                    "inviteCode" to "",
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
                roomRef.set(data).addOnFailureListener { error ->
                    android.util.Log.w("DOOSHAT_VOICE", "Default room $roomName: ${error.localizedMessage}")
                }
            }.addOnFailureListener { error ->
                android.util.Log.w("DOOSHAT_VOICE", "Default room lookup $roomName: ${error.localizedMessage}")
            }
        }
    }

        private fun renderVoiceRoomCards(
        documents: List<com.google.firebase.firestore.DocumentSnapshot>,
        uid: String,
        list: LinearLayout,
        host: LinearLayout
    ) {
        roomCardParticipantListeners.forEach { it.remove() }
        roomCardParticipantListeners.clear()
        list.removeAllViews()
        val canonicalDefaultIds = setOf(
            "default_five_1","default_five_2","default_five_3",
            "default_ten_1","default_ten_2","default_ten_3",
            "default_two_1","default_two_2","default_everyone"
        )
        val visible = documents.filter {
            val obsoletePerAccountDefault = it.id.startsWith("default_") && it.id !in canonicalDefaultIds
            !obsoletePerAccountDefault && (
                it.getString("visibility") == StudyRoomProtocol.VISIBILITY_PUBLIC ||
                    it.getString("ownerUid") == uid ||
                    (it.get("invitedUids") as? List<*>)?.contains(uid) == true
            )
        }.sortedWith(compareBy<com.google.firebase.firestore.DocumentSnapshot> { val n = it.getString("name").orEmpty(); val c = (it.getLong("maxParticipants") ?: 5L).toInt(); when { n == "Everyone" -> 3; c == 5 -> 0; c == 10 -> 1; c == 2 -> 2; else -> 4 } }.thenByDescending { it.getTimestamp("createdAt")?.seconds ?: 0L })
        if (visible.isEmpty()) {
            list.addView(txt("مفيش رومات متاحة حاليًا. أنشئ أول روم ليك.", 13f, C.muted))
            return
        }
        var previousGroup: String? = null
        visible.forEachIndexed { index, doc ->
            val roomId = doc.id
            val roomName = doc.getString("name") ?: "روم صوتي"
            val cap = (doc.getLong("maxParticipants") ?: 5L).toInt()
            val ownerUid = doc.getString("ownerUid").orEmpty()
            val isMine = ownerUid == uid
            val group = if (roomName == "Everyone") "everyone" else cap.toString()
            if (previousGroup != null && previousGroup != group) {
                list.addView(View(this).apply { setBackgroundColor(if (C.darkMode) 0xFF718096.toInt() else 0xFF9AA8B8.toInt()) },
                    LinearLayout.LayoutParams(-1, dp(3)).apply { topMargin = dp(9); bottomMargin = dp(9) })
            }
            previousGroup = group
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(5), dp(8), dp(5))
                minimumHeight = dp(50)
                background = shape(C.panel, if (isMine) 0xFF2796FF.toInt() else 0xFFD6E8F5.toInt(), if (isMine) 2 else 1)
                isClickable = true; isFocusable = true
                setOnClickListener { enterVoiceRoom(roomId, roomName, cap, host) }
            }
            val mark = FrameLayout(this).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFFFFE7A0.toInt(), 0xFFB87916.toInt(), 0xFFFFD45C.toInt(), 0xFF70420A.toInt())).apply {
                    shape = GradientDrawable.OVAL
                    setStroke(dp(2), 0xFFFFD36A.toInt())
                }
                addView(TextView(this@MainActivity).apply {
                    text = "D"; gravity = Gravity.CENTER; textSize = 18f
                    typeface = Typeface.create("serif", Typeface.BOLD); setTextColor(0xFF3A2105.toInt())
                    setShadowLayer(dp(2).toFloat(), dp(1).toFloat(), dp(2).toFloat(), 0xFFFFE9A8.toInt())
                }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
            }
            card.addView(mark, LinearLayout.LayoutParams(dp(34), dp(34)).apply { marginEnd = dp(8) })
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; minimumWidth = dp(96); visibility = View.VISIBLE }
            details.addView(txt(roomName, 13f, if (C.darkMode) Color.WHITE else 0xFF172B42.toInt(), true).apply { maxLines = 1; visibility = View.VISIBLE })
            details.addView(txt(if (roomName == "Everyone") "غرفة عامة • مفتوحة للجميع" else "غرفة عامة • الحد الأقصى $cap أشخاص", 10f, if (C.darkMode) C.muted else 0xFF647789.toInt()).apply { maxLines = 1; visibility = View.VISIBLE })
            val memberAvatars = FrameLayout(this).apply {
                visibility = View.GONE
                clipChildren = false
                clipToPadding = false
            }
            
            val countLabel = txt(if (roomName == "Everyone") "0 / ∞" else "0 / $cap", 10f, 0xFFB87916.toInt(), true).apply {
                maxLines = 1
                gravity = Gravity.CENTER
                layoutDirection = View.LAYOUT_DIRECTION_LTR
                textDirection = View.TEXT_DIRECTION_LTR
            }
            val cardListener = db.collection(StudyRoomProtocol.ROOMS).document(roomId)
                .collection(StudyRoomProtocol.PARTICIPANTS).addSnapshotListener(this) { members, _ ->
                    val now = System.currentTimeMillis()
                    val allActiveMembers = members?.documents.orEmpty().filter { member ->
                        val lastSeen = member.getTimestamp("lastSeenAt")?.toDate()?.time
                            ?: member.getTimestamp("joinedAt")?.toDate()?.time ?: 0L
                        val stale = now - lastSeen > 90000L
                        member.getString("state") == StudyRoomProtocol.STATE_CONNECTED && !stale
                    }
                    val activeMembers = allActiveMembers.sortedBy { it.getTimestamp("joinedAt")?.seconds ?: Long.MAX_VALUE }.take(2)
                    countLabel.text = if (roomName == "Everyone") "${allActiveMembers.size} / ∞" else "${allActiveMembers.size} / $cap"
                    memberAvatars.removeAllViews()
                    memberAvatars.visibility = if (activeMembers.isEmpty()) View.GONE else View.VISIBLE
                    activeMembers.forEachIndexed { avatarIndex, member ->
                        val memberName = member.getString("displayName")?.takeIf { it.isNotBlank() } ?: "عضو"
                        val avatar = FrameLayout(this).apply {
                            background = GradientDrawable().apply {
                                shape = GradientDrawable.OVAL
                                setColor(if (C.darkMode) 0xFF454851.toInt() else 0xFFD9E3EC.toInt())
                                setStroke(dp(1), if (C.darkMode) 0xFF8B929D.toInt() else 0xFF9EADBA.toInt())
                            }
                            clipChildren = true
                            clipToPadding = true
                        }
                        val initial = TextView(this).apply {
                            text = memberName.take(1).uppercase()
                            gravity = Gravity.CENTER
                            textSize = 9f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(if (C.darkMode) Color.WHITE else 0xFF26384A.toInt())
                        }
                        avatar.addView(initial, FrameLayout.LayoutParams(-1, -1))
                        memberAvatars.addView(avatar, FrameLayout.LayoutParams(dp(25), dp(25), Gravity.TOP or Gravity.START).apply {
                            topMargin = dp(avatarIndex * 8)
                            leftMargin = dp(avatarIndex * 5)
                        })
                        val remoteUid = member.getString("uid").orEmpty()
                        val photoUrl = member.getString("photoUrl").orEmpty()
                        if (remoteUid.isNotBlank()) {
                            db.collection("users").document(remoteUid).get().addOnSuccessListener { profile ->
                                if (avatar.parent != null) {
                                    val bitmap = decodeProfileImage(profile.getString("photoData"))
                                    if (bitmap != null) {
                                        avatar.removeAllViews()
                                        avatar.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(bitmap) }, FrameLayout.LayoutParams(-1, -1))
                                    } else if (photoUrl.isNotBlank()) {
                                        Thread {
                                            val loaded = try { java.net.URL(photoUrl).openStream().use { android.graphics.BitmapFactory.decodeStream(it) } } catch (_: Exception) { null }
                                            if (loaded != null) runOnUiThread {
                                                if (avatar.parent != null) {
                                                    avatar.removeAllViews()
                                                    avatar.addView(ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; setImageBitmap(loaded) }, FrameLayout.LayoutParams(-1, -1))
                                                }
                                            }
                                        }.start()
                                    }
                                }
                            }
                        }
                    }
                }
            roomCardParticipantListeners.add(cardListener)
            card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(countLabel, LinearLayout.LayoutParams(dp(42), -2).apply { marginStart = dp(5) })
            card.addView(memberAvatars, LinearLayout.LayoutParams(dp(34), dp(32)).apply { marginStart = dp(4) })
            // Room cards show only currently active participants; the room owner is not a participant badge.
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
        }
    }

    private fun startSharedRoomTimer(roomId: String, startedAtMillis: Long) {
        if (activeAudioRoomId != roomId) return
        activeRoomStartedAt = startedAtMillis
        activeRoomTimerRunnable?.let { handler.removeCallbacks(it) }
        activeRoomTimerRunnable = object : Runnable {
            override fun run() {
                if (activeAudioRoomId != roomId) return
                val seconds = ((System.currentTimeMillis() - activeRoomStartedAt) / 1000L).coerceAtLeast(0L)
                activeRoomTimer?.apply {
                    text = if (seconds < 3600L) {
                        String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
                    } else {
                        String.format(java.util.Locale.US, "%02d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60)
                    }
                    textSize = if (seconds < 3600L) 11f else 17f
                }
                handler.postDelayed(this, 1000L)
            }
        }.also { handler.post(it) }
    }

    private fun enterVoiceRoom(roomId: String, roomName: String, cap: Int, host: LinearLayout) {
        // Voice rooms always start with the microphone enabled.
        val initiallyMuted = false // Intentionally fixed: every room entry starts with the microphone open.
        val user = auth.currentUser ?: return
        if (activeAudioRoomId == roomId && activeAudioRoomView != null && activeLiveKitAudioRoomManager != null) {
            val existingRoom = activeAudioRoomView!!
            (existingRoom.parent as? ViewGroup)?.removeView(existingRoom)
            isInsideActiveVoiceRoom = true
            updateActiveRoomBanners()
            setContentView(existingRoom)
            existingRoom.post { applyBrandAccent(existingRoom) }
            return
        }
        if (activeAudioRoomId != null && activeAudioRoomId != roomId) {
            toast("غادر الغرفة الحالية أولاً قبل دخول غرفة أخرى")
            return
        }
        var ownPhotoBitmap: Bitmap? = null
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 4170)
            toast("اسمح بالميكروفون ثم اضغط على الروم مرة أخرى")
            return
        }
        activeLiveKitAudioRoomManager?.release()
        activeRoomRosterListener?.remove()
        val sessionId = java.util.UUID.randomUUID().toString()
        val room = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(8))
            setBackgroundColor(if (C.darkMode) 0xFF202127.toInt() else Color.WHITE)
        }
        val originalRoomBrightness = window.attributes.screenBrightness
        lateinit var brightnessRow: LinearLayout
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.setPadding(dp(4), dp(2), dp(4), dp(2))
        top.background = shape(C.panel, C.panel, 0)
        val pingBadge = TextView(this).apply {
            text = "قياس الاتصال"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(C.muted)
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = shape(C.bg, C.silver, 1)
            contentDescription = "زمن استجابة الاتصال"
        }
        val pingSpinner = android.widget.ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(C.blue)
            contentDescription = "جاري قياس الاتصال"
        }
        top.addView(pingSpinner, LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(4) })
        top.addView(pingBadge, LinearLayout.LayoutParams(-2, dp(30)).apply { marginEnd = dp(5) })
        val connectionBadge = TextView(this).apply {
            text = "● جاري الاتصال"
            textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(C.muted)
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = shape(C.bg, C.silver, 1)
            contentDescription = "حالة الاتصال"
        }
        top.addView(connectionBadge, LinearLayout.LayoutParams(0, dp(30), 1f).apply { marginEnd = dp(5) })
        var micTestActive = false
        lateinit var micTestButton: View
        micTestButton = topIcon("◖))") {
            val manager = activeLiveKitAudioRoomManager
            if (manager == null) {
                toast("استنى لحد ما اتصال الغرفة يجهز")
            } else if (manager.toggleMicrophoneTest()) {
                micTestActive = !micTestActive
                micTestButton.alpha = if (micTestActive) 0.55f else 1f
            } else {
                toast("تعذر بدء اختبار المايك. راجع إذن الميكروفون.")
            }
        }
        micTestButton.contentDescription = "اختبار الميكروفون — اضغط لسماع صوتك"
        top.addView(micTestButton)
        top.addView(topIcon("☀") { brightnessRow.visibility = if (brightnessRow.visibility == View.VISIBLE) View.GONE else View.VISIBLE })
        top.addView(activeRoomBanner(), LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginStart = dp(5); marginEnd = dp(5) })
        top.addView(topIcon("✕") {
            window.attributes = window.attributes.apply { screenBrightness = originalRoomBrightness }
            isInsideActiveVoiceRoom = false
            updateActiveRoomBanners()
            voiceRoomsScreen()
        })
        room.addView(top)
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(3), dp(4), dp(3), dp(2)) }
        val titleColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        titleColumn.addView(txt(roomName, 20f, C.white, true).apply { maxLines = 1 })
        titleColumn.addView(txt(if (roomName == "Everyone") "غرفة عامة • مفتوحة للجميع" else "غرفة عامة • الحد الأقصى $cap أشخاص", 11f, C.muted))
        header.addView(titleColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val timer = txt("00:00", 12f, C.white, true).apply {
            gravity = Gravity.CENTER
            minWidth = dp(42)
            maxLines = 1
            setPadding(dp(2), dp(3), dp(2), dp(3))
        }
        header.addView(timer, LinearLayout.LayoutParams(-2, dp(34)))
        room.addView(header)
        brightnessRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(4), dp(8), dp(4))
            background = shape(C.panel, C.silver, 1)
        }
        brightnessRow.addView(txt("إضاءة الغرفة", 11f, C.white, true))
        val brightness = SeekBar(this).apply { max = 35; progress = 25; contentDescription = "إضاءة الغرفة" }
        brightnessRow.addView(brightness, LinearLayout.LayoutParams(0, dp(30), 1f))
        brightness.setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) window.attributes = window.attributes.apply { screenBrightness = (0.65f + progress / 100f).coerceIn(0.65f, 1f) }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        room.addView(brightnessRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        val status = txt("الميكروفون قيد التشغيل…", 11f, C.muted, true)
        activeAudioRoomStatus = status
        room.addView(status)
        activeRoomTimer = timer
        timer.text = "00:00"
        activeRoomTimerRunnable?.let { handler.removeCallbacks(it) }
        activeRoomTimerRunnable = null
        val inviteRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = shape(C.panel, C.silver, 1)
        }
        val inviteCodeText = txt("", 12f, C.white, true)
        inviteRow.addView(inviteCodeText, LinearLayout.LayoutParams(0, dp(38), 1f))
        val copyInvite = TextView(this).apply {
            text = "نسخ"; gravity = Gravity.CENTER; setTextColor(C.white); textSize = 12f
            background = shape(0xFF3A3D44.toInt(), 0xFF555963.toInt(), 1)
            setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        val shareInvite = TextView(this).apply {
            text = "مشاركة"; gravity = Gravity.CENTER; setTextColor(C.white); textSize = 12f
            background = shape(0xFF246B55.toInt(), 0xFF547D91.toInt(), 1)
            setPadding(dp(12), dp(7), dp(12), dp(7))
        }
        var currentInviteCode = ""
        copyInvite.setOnClickListener {
            if (currentInviteCode.isNotBlank()) {
                val clipboard = getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DOOSHAT room code", currentInviteCode))
                toast("تم نسخ كود الغرفة")
            }
        }
        shareInvite.setOnClickListener {
            if (currentInviteCode.isNotBlank()) {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "انضم إلى غرفتي على DOOSHAT. كود الدعوة: $currentInviteCode")
                }
                startActivity(android.content.Intent.createChooser(send, "مشاركة كود الغرفة"))
            }
        }
        inviteRow.addView(copyInvite, LinearLayout.LayoutParams(-2, dp(34)).apply { marginEnd = dp(5) })
        inviteRow.addView(shareInvite, LinearLayout.LayoutParams(-2, dp(34)))
        room.addView(inviteRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5) })
        db.collection(StudyRoomProtocol.ROOMS).document(roomId).get().addOnSuccessListener { roomDoc ->
            currentInviteCode = roomDoc.getString("inviteCode").orEmpty()
            if (roomDoc.getString("visibility") == "private" && currentInviteCode.isNotBlank()) {
                inviteCodeText.text = "كود الدعوة: $currentInviteCode"
                inviteRow.visibility = View.VISIBLE
            }
        }
        val grid = android.widget.GridLayout(this).apply {
            columnCount = 2; useDefaultMargins = false
            setPadding(dp(2), dp(5), dp(2), dp(5))
        }
        val gridScroll = ScrollView(this).apply { addView(grid); isFillViewport = true }
        room.addView(gridScroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(10); bottomMargin = dp(8) })
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = shape(C.panel, C.silver, 1)
        }
        fun control(label: String, iconName: String, onClick: (TextView) -> Unit): TextView {
            val v = TextView(this).apply {
                text = label; gravity = Gravity.CENTER; textSize = 10f
                setTextColor(if (C.darkMode) Color.WHITE else 0xFF172B42.toInt()); typeface = Typeface.DEFAULT_BOLD
                background = shape(if (C.darkMode) C.bg else Color.WHITE, 0xFF8293A3.toInt(), 1)
                isClickable = true; isFocusable = true
                setPadding(dp(3), dp(5), dp(3), dp(5))
                val drawableId = resources.getIdentifier(iconName, "drawable", packageName)
                if (drawableId != 0) setCompoundDrawablesWithIntrinsicBounds(null, getDrawable(drawableId)?.mutate()?.apply { setTint(if (C.darkMode) Color.WHITE else 0xFF172B42.toInt()) }, null, null)
                compoundDrawablePadding = dp(3)
            }
            v.setOnClickListener { onClick(v) }
            controls.addView(v, LinearLayout.LayoutParams(0, dp(64), 1f).apply { marginStart = dp(2); marginEnd = dp(2) })
            return v
        }
        val mic = control("مفتوح", "ic_room_mic") {}
        val speaker = control("السماعة", "ic_room_volume") {}
        val camera = control("فيديو", "ic_room_video") { toast("تشغيل كاميرا الفيديو غير مفعّل حاليًا") }
        val screen = control("الشاشة", "ic_room_screen") { toast("مشاركة الشاشة غير مفعّلة حاليًا") }
        val leave = control("خروج", "ic_room_exit") {
            VoiceRoomNotificationService.stop(this)
            VoiceRoomNotificationService.setActionHandler(null)
            isInsideActiveVoiceRoom = false
            window.attributes = window.attributes.apply { screenBrightness = originalRoomBrightness }
            activeLiveKitAudioRoomManager?.release(); activeLiveKitAudioRoomManager = null
            activeRoomRosterListener?.remove(); activeRoomRosterListener = null
            activeRoomTimerRunnable?.let { handler.removeCallbacks(it) }; activeRoomTimerRunnable = null
            activeRoomPresenceRunnable?.let { handler.removeCallbacks(it) }; activeRoomPresenceRunnable = null
            activeAudioRoomId = null
            activeRoomParticipantCount = 0
            updateActiveRoomBanners()
            val roomRef = db.collection(StudyRoomProtocol.ROOMS).document(roomId)
            roomRef.collection(StudyRoomProtocol.PARTICIPANTS).document(user.uid)
                .update(mapOf("state" to StudyRoomProtocol.STATE_LEFT, "micEnabled" to false,
                    "speaking" to false, "lastSeenAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                .addOnSuccessListener {
                    roomRef.collection(StudyRoomProtocol.PARTICIPANTS).get().addOnSuccessListener { remaining ->
                        val now = System.currentTimeMillis()
                        val anyoneStillHere = remaining.documents.any { member ->
                            val lastSeen = member.getTimestamp("lastSeenAt")?.toDate()?.time ?: 0L
                            member.id != user.uid && member.getString("state") == StudyRoomProtocol.STATE_CONNECTED && now - lastSeen <= 90000L
                        }
                        if (!anyoneStillHere) roomRef.update("voiceStartedAt", null)
                    }
                }
            voiceRoomsScreen()
        }
        room.addView(controls, LinearLayout.LayoutParams(-1, -2))
        host.removeAllViews(); host.addView(room, LinearLayout.LayoutParams(-1, -1))
        activeAudioRoomView = room
        isInsideActiveVoiceRoom = true
        updateActiveRoomBanners()
        val participant = hashMapOf<String, Any>(
            "uid" to user.uid, "sessionId" to sessionId, "platform" to StudyRoomProtocol.PLATFORM_ANDROID,
            "displayName" to "عضو DOOSHAT",
            "photoUrl" to (user.photoUrl?.toString() ?: ""),
            "micEnabled" to !initiallyMuted, "cameraEnabled" to false, "screenSharing" to false, "speaking" to false,
            "pingMs" to 0, "joinedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "lastSeenAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(), "state" to StudyRoomProtocol.STATE_JOINING
        )
        val participantRef = db.collection(StudyRoomProtocol.ROOMS).document(roomId)
            .collection(StudyRoomProtocol.PARTICIPANTS).document(user.uid)
        fun createFreshParticipant() {
            participantRef.set(participant).addOnSuccessListener {
                activeAudioRoomId = roomId
                activeRoomPresenceRunnable?.let { handler.removeCallbacks(it) }
                activeRoomPresenceRunnable = object : Runnable {
                    override fun run() {
                        if (activeAudioRoomId != roomId) return
                        participantRef.update("lastSeenAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                        handler.postDelayed(this, 20000L)
                    }
                }.also { handler.postDelayed(it, 20000L) }
                status.text = "الميكروفون مفتوح — متصل الآن"
                connectionBadge.text = "● متصل الآن"
                connectionBadge.setTextColor(0xFF31D878.toInt())
                connectionBadge.background = shape(0xFF313338.toInt(), 0xFF31D878.toInt(), 1)
                activeRoomTimerRunnable?.let { handler.removeCallbacks(it) }
                activeRoomTimerRunnable = null
                timer.text = "00:00"
                updateActiveRoomBanners()
                val manager = LiveKitAudioRoomManager(this, db, roomId, sessionId, user.uid, { message ->
                    if (message.startsWith("متصل الآن")) {
                        participantRef.update(mapOf(
                            "state" to StudyRoomProtocol.STATE_CONNECTED,
                            "lastSeenAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        ))
                    }
                    runOnUiThread { activeAudioRoomStatus?.text = message }
                }, { speakingNow ->
                    participantRef.update("speaking", speakingNow)
                }, { pingMs ->
                    runOnUiThread {
                        if (activeAudioRoomId == roomId) {
                            pingSpinner.visibility = View.GONE
                            pingBadge.text = if (pingMs == null) "بانتظار اتصال" else "▂▄▆█  $pingMs ms"
                            val tint = when {
                                pingMs == null -> 0xFFB9C0C9.toInt()
                                pingMs < 80 -> 0xFF31D878.toInt()
                                pingMs < 160 -> 0xFFFFC247.toInt()
                                else -> 0xFFFF6262.toInt()
                            }
                            pingBadge.setTextColor(tint)
                        }
                    }
                }, { connected ->
                    runOnUiThread {
                        if (activeAudioRoomId == roomId) {
                            status.text = if (connected) "الصوت متصل الآن" else "الميكروفون مفتوح — في انتظار المشاركين"
                            connectionBadge.text = if (connected) "● متصل الآن" else "● جاري الاتصال"
                            val badgeColor = if (connected) 0xFF31D878.toInt() else 0xFF9AA3AD.toInt()
                            connectionBadge.setTextColor(badgeColor)
                            connectionBadge.background = shape(C.panel, badgeColor, 1)
                        }
                    }
                })
                activeLiveKitAudioRoomManager = manager
                val localAudioReady = manager.start()
                if (!localAudioReady) {
                    status.text = "تعذر تشغيل الميكروفون. راجع إذن الميكروفون وحاول مرة أخرى."
                    connectionBadge.text = "● تعذر تشغيل الصوت"
                    connectionBadge.setTextColor(0xFFFF6262.toInt())
                } else {
                    status.text = "جاري الاتصال…"
                }
                var muted = initiallyMuted
                var speakerOn = true
                var previousRosterCount = 0
                var timerWritePending = false
                activeRoomRosterListener = db.collection(StudyRoomProtocol.ROOMS).document(roomId)
                    .collection(StudyRoomProtocol.PARTICIPANTS).addSnapshotListener(this) { snap, error ->
                        if (error != null) { status.text = "تعذر تحديث المشاركين: ${error.localizedMessage}"; return@addSnapshotListener }
                        grid.removeAllViews()
                        val now = System.currentTimeMillis()
                        val activeMembers = snap?.documents.orEmpty().filter { member ->
                            val lastSeen = member.getTimestamp("lastSeenAt")?.toDate()?.time
                                ?: member.getTimestamp("joinedAt")?.toDate()?.time ?: 0L
                            val stale = now - lastSeen > 90000L
                            member.getString("state") == StudyRoomProtocol.STATE_CONNECTED && !stale
                        }
                        activeRoomParticipantCount = activeMembers.size
                        val roomRef = db.collection(StudyRoomProtocol.ROOMS).document(roomId)
                        if (activeMembers.isEmpty()) {
                            activeRoomTimerRunnable?.let { handler.removeCallbacks(it) }
                            activeRoomTimerRunnable = null
                            activeRoomStartedAt = 0L
                            timer.text = "00:00"
                            timer.textSize = 11f
                            timerWritePending = false
                            roomRef.update("voiceStartedAt", null)
                        } else if (!timerWritePending && activeRoomTimerRunnable == null) {
                            timerWritePending = true
                            db.runTransaction { transaction ->
                                val roomSnapshot = transaction.get(roomRef)
                                if (roomSnapshot.getTimestamp("voiceStartedAt") == null) {
                                    transaction.update(roomRef, "voiceStartedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                }
                                true
                            }.addOnSuccessListener {
                                roomRef.get().addOnSuccessListener { fresh ->
                                    timerWritePending = false
                                    if (activeAudioRoomId == roomId && activeRoomTimerRunnable == null) {
                                        val started = fresh.getTimestamp("voiceStartedAt")?.toDate()?.time ?: System.currentTimeMillis()
                                        startSharedRoomTimer(roomId, started)
                                    }
                                }.addOnFailureListener { timerWritePending = false }
                            }.addOnFailureListener { timerWritePending = false }
                        }
                        previousRosterCount = activeMembers.size
                        VoiceRoomNotificationService.update(
                            this, roomName, activeRoomParticipantCount, muted, speakerOn,
                            activeMembers.take(4).map { it.getString("displayName") ?: "عضو DOOSHAT" },
                            activeMembers.take(4).map { it.getString("photoUrl").orEmpty() },
                            activeMembers.take(4).map { member -> if (member.id == user.uid) notificationPhotoData(ownPhotoBitmap) else "" }
                        )
                        updateActiveRoomBanners()
                        activeMembers.forEach { doc ->
                            val memberName = doc.getString("displayName") ?: "عضو DOOSHAT"
                            val speaking = doc.getBoolean("speaking") == true
                            val micOn = doc.getBoolean("micEnabled") == true
                            val tile = LinearLayout(this).apply {
                                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                                setPadding(dp(7), dp(10), dp(7), dp(10))
                                background = shape(if (C.darkMode) 0xFF313338.toInt() else 0xFFF1F5F9.toInt(), if (C.darkMode) 0xFF41444B.toInt() else 0xFFD6E0E9.toInt(), 1)
                                elevation = dp(1).toFloat()
                            }
                            // The silver/green ring belongs to the circular avatar only.
                            val avatarFrame = FrameLayout(this).apply {
                                clipChildren = false
                                clipToPadding = false
                                // Silver while idle; green only while the microphone detects speech.
                                val inset = dp(6)
                                setPadding(inset, inset, inset, inset)
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.OVAL
                                    setColor(Color.TRANSPARENT)
                                    setStroke(dp(3), if (speaking) 0xFF23D18B.toInt() else 0xFF9AA3AD.toInt())
                                }
                            }
                            val avatarContent = FrameLayout(this).apply {
                                clipToOutline = true
                                background = GradientDrawable().apply {
                                    shape = GradientDrawable.OVAL
                                    setColor(0xFF202127.toInt())
                                }
                            }
                            val avatar = TextView(this).apply {
                                text = memberName.take(1).uppercase(); gravity = Gravity.CENTER
                                textSize = 25f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE)
                            }
                            avatarContent.addView(avatar, FrameLayout.LayoutParams(-1, -1))
                            if (doc.id == user.uid && ownPhotoBitmap != null) {
                                val ownPhoto = ImageView(this).apply {
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT) }
                                    clipToOutline = true
                                    setImageBitmap(ownPhotoBitmap)
                                }
                                avatarContent.addView(ownPhoto, FrameLayout.LayoutParams(-1, -1))
                                avatar.visibility = View.GONE
                            }
                            val photoUrl = doc.getString("photoUrl").orEmpty()
                            val remoteUid = doc.getString("uid").orEmpty()
                            if (doc.id != user.uid && remoteUid.isNotBlank()) {
                                // One image view per member: profile photoData wins, photoUrl is fallback.
                                // This prevents two asynchronous image loads from covering each other.
                                val photo = ImageView(this).apply {
                                    scaleType = ImageView.ScaleType.CENTER_CROP
                                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.TRANSPARENT) }
                                    clipToOutline = true
                                    visibility = View.GONE
                                }
                                avatarContent.addView(photo, FrameLayout.LayoutParams(-1, -1))
                                db.collection("users").document(remoteUid).get().addOnSuccessListener { profile ->
                                    if (tile.parent != null) {
                                        val profileName = profile.getString("displayName")?.trim()?.takeIf { it.isNotEmpty() }
                                            ?: profile.getString("username")?.trim()?.takeIf { it.isNotEmpty() }
                                        if (!profileName.isNullOrBlank()) {
                                            doc.reference.update("displayName", profileName)
                                            (tile.getChildAt(1) as? TextView)?.text = profileName
                                            avatar.text = profileName.take(1).uppercase()
                                        }
                                        val profileBitmap = decodeProfileImage(profile.getString("photoData"))
                                        if (profileBitmap != null) {
                                            photo.setImageBitmap(profileBitmap)
                                            photo.visibility = View.VISIBLE
                                            avatar.visibility = View.GONE
                                        } else if (photoUrl.isNotBlank()) {
                                            Thread {
                                                val bitmap = try { java.net.URL(photoUrl).openStream().use { android.graphics.BitmapFactory.decodeStream(it) } } catch (_: Exception) { null }
                                                if (bitmap != null) runOnUiThread {
                                                    if (tile.parent != null) {
                                                        photo.setImageBitmap(bitmap)
                                                        photo.visibility = View.VISIBLE
                                                        avatar.visibility = View.GONE
                                                    }
                                                }
                                            }.start()
                                        }
                                    }
                                }.addOnFailureListener {
                                    if (photoUrl.isNotBlank()) Thread {
                                        val bitmap = try { java.net.URL(photoUrl).openStream().use { android.graphics.BitmapFactory.decodeStream(it) } } catch (_: Exception) { null }
                                        if (bitmap != null) runOnUiThread {
                                            if (tile.parent != null) { photo.setImageBitmap(bitmap); photo.visibility = View.VISIBLE; avatar.visibility = View.GONE }
                                        }
                                    }.start()
                                }
                            }
                            avatarFrame.addView(avatarContent, FrameLayout.LayoutParams(-1, -1))
                            tile.addView(avatarFrame, LinearLayout.LayoutParams(dp(76), dp(76)))
                            tile.addView(txt(memberName, 12f, Color.WHITE, true).apply { gravity = Gravity.CENTER; maxLines = 1 })
                            tile.addView(txt(if (micOn) "● الميكروفون مفتوح" else "● مكتوم", 10f, 0xFFB5BAC1.toInt()).apply { gravity = Gravity.CENTER })
                            val lp = android.widget.GridLayout.LayoutParams().apply {
                                width = 0; height = dp(142); columnSpec = android.widget.GridLayout.spec(GridLayout.UNDEFINED, 1f)
                                setMargins(dp(4), dp(4), dp(4), dp(4))
                            }
                            grid.addView(tile, lp)
                        }
                    }
                mic.text = if (muted) "مكتوم" else "مفتوح"
                mic.setCompoundDrawablesWithIntrinsicBounds(null, getDrawable(resources.getIdentifier(if (muted) "ic_room_mic_off" else "ic_room_mic", "drawable", packageName))?.mutate()?.apply { setTint(C.white) }, null, null)
                mic.setOnClickListener {
                    muted = !muted; manager.setMuted(muted)
                    mic.setCompoundDrawablesWithIntrinsicBounds(null, getDrawable(resources.getIdentifier(if (muted) "ic_room_mic_off" else "ic_room_mic", "drawable", packageName))?.mutate()?.apply { setTint(C.white) }, null, null)
                    mic.text = if (muted) "مكتوم" else "مفتوح"
                    mic.background = shape(C.bg, 0xFF8293A3.toInt(), if (muted) 1 else 2)
                    db.collection(StudyRoomProtocol.ROOMS).document(roomId).collection(StudyRoomProtocol.PARTICIPANTS)
                        .document(user.uid).update(mapOf("micEnabled" to !muted, "lastSeenAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                    VoiceRoomNotificationService.update(this, roomName, activeRoomParticipantCount, muted, speakerOn,
                        listOf(participant["displayName"]?.toString() ?: "عضو DOOSHAT"),
                        listOf(participant["photoUrl"]?.toString().orEmpty()),
                        listOf(notificationPhotoData(ownPhotoBitmap)))
                }
                VoiceRoomNotificationService.setActionHandler { action ->
                    runOnUiThread {
                        when (action) {
                            VoiceRoomNotificationService.ACTION_MIC -> mic.performClick()
                            VoiceRoomNotificationService.ACTION_SPEAKER -> speaker.performClick()
                            VoiceRoomNotificationService.ACTION_LEAVE -> leave.performClick()
                        }
                    }
                }
                VoiceRoomNotificationService.show(
                    this, roomName, activeRoomParticipantCount, muted, speakerOn,
                    listOf(participant["displayName"]?.toString() ?: "عضو DOOSHAT"),
                    listOf(participant["photoUrl"]?.toString().orEmpty()),
                    listOf(notificationPhotoData(ownPhotoBitmap))
                )
                speaker.setOnClickListener {
                    speakerOn = !speakerOn; manager.setSpeakerEnabled(speakerOn)
                    speaker.setCompoundDrawablesWithIntrinsicBounds(null, getDrawable(resources.getIdentifier(if (speakerOn) "ic_room_volume" else "ic_room_phone", "drawable", packageName))?.mutate()?.apply { setTint(C.white) }, null, null)
                    speaker.text = if (speakerOn) "السماعة" else "الهاتف"
                    speaker.background = shape(C.bg, 0xFF8293A3.toInt(), if (speakerOn) 2 else 1)
                    VoiceRoomNotificationService.update(this, roomName, activeRoomParticipantCount, muted, speakerOn)
                }
                // The room and local microphone are ready immediately. Remote ICE state is
                // tracked separately and never downgrades this participant's local room status.
            }.addOnFailureListener { error -> status.text = "تعذر دخول الغرفة: ${error.localizedMessage ?: "راجع صلاحيات Firestore"}" }
        }
        db.collection("users").document(user.uid).get().addOnSuccessListener { profileDoc ->
            participant["displayName"] = profileDoc.getString("displayName")?.trim()?.takeIf { it.isNotEmpty() }
                ?: profileDoc.getString("username")?.trim()?.takeIf { it.isNotEmpty() }
                ?: "عضو DOOSHAT"
            participant["photoUrl"] = profileDoc.getString("photoUrl").orEmpty()
            ownPhotoBitmap = decodeProfileImage(profileDoc.getString("photoData"))
            participantRef.get().addOnSuccessListener { previous ->
                if (previous.exists()) {
                    participantRef.delete().addOnSuccessListener { createFreshParticipant() }
                        .addOnFailureListener { error -> status.text = "تعذر إنهاء الجلسة السابقة: ${error.localizedMessage ?: "راجع صلاحيات Firestore"}" }
                } else createFreshParticipant()
            }.addOnFailureListener { error ->
                status.text = "تعذر التحقق من عضويتك في الغرفة: ${error.localizedMessage ?: "راجع صلاحيات Firestore"}"
            }
        }.addOnFailureListener { error ->
            status.text = "تعذر تحميل بيانات الحساب: ${error.localizedMessage ?: "حاول مرة أخرى"}"
        }
    }

    private fun createGroupScreen(currentUid: String) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(16)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("إنشاء مجموعة", 22f, C.white, true))
        val groupName = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اسم المجموعة"; setSingleLine(true); setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(12), 0, dp(12), 0)
        }
        root.addView(groupName, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })
        root.addView(txt("اختار الأصدقاء اللي هتضيفهم", 14f, C.silver).apply { setPadding(0, dp(12), 0, dp(8)) })
        val selected = mutableSetOf<String>()
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(action("إنشاء المجموعة") {
            val title = groupName.text.toString().trim()
            if (title.length < 2) toast("اكتب اسم المجموعة")
            else if (selected.isEmpty()) toast("اختار صديقًا واحدًا على الأقل")
            else db.collection("groups").add(hashMapOf(
                "name" to title, "memberUids" to (selected + currentUid).toList(),
                "createdBy" to currentUid, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )).addOnSuccessListener { toast("تم إنشاء المجموعة"); privateMessagesScreen() }
                .addOnFailureListener { e -> toast("تعذر إنشاء المجموعة: ${e.localizedMessage ?: "راجع قواعد Firestore"}") }
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        loadFriendUids(currentUid) { ids ->
            if (ids.isEmpty()) list.addView(txt("لا يوجد أصدقاء لإضافتهم للمجموعة.", 13f, C.muted))
            ids.forEach { friendUid ->
                db.collection("users").document(friendUid).get().addOnSuccessListener { profile ->
                    if (profile.exists()) {
                        val memberRow = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(dp(8), dp(5), dp(8), dp(5))
                            background = shape(C.panel, 0xFFDDEFE4.toInt(), 1)
                        }
                        val avatar = ImageView(this).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.bg) }
                            clipToOutline = true
                        }
                        decodeProfileImage(profile.getString("photoData"))?.let { avatar.setImageBitmap(it) }
                        memberRow.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(10) })
                        val check = CheckBox(this).apply {
                            text = profile.getString("displayName") ?: "صديق"
                            setTextColor(C.white)
                            setOnCheckedChangeListener { _, checked -> if (checked) selected.add(friendUid) else selected.remove(friendUid) }
                        }
                        memberRow.addView(check, LinearLayout.LayoutParams(0, -2, 1f))
                        list.addView(memberRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
                    }
                }
            }
        }
        showMainSection(root, 3)
    }

    private fun searchFriends(raw: String, results: LinearLayout) {
        val exactName = raw.trim().replace(Regex("\\s+"), " ")
        val usernameTerm = exactName.removePrefix("@").lowercase()
        results.removeAllViews()
        if (exactName.length < 2) {
            results.addView(txt("اكتب الاسم الكامل للبحث عن الحسابات الخاصة، أو اسم المستخدم للحسابات العامة.", 13f, C.muted))
            return
        }
        val currentUid = auth.currentUser?.uid
        val peopleById = linkedMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
        var completed = 0
        fun render() {
            results.removeAllViews()
            val people = peopleById.values.filter { person ->
                person.id != currentUid && (person.getBoolean("privateAccount") != true ||
                    (person.getString("displayName") ?: "").trim().equals(exactName, ignoreCase = true))
            }
            if (people.isEmpty()) {
                results.addView(txt("مفيش حساب مطابق. الحسابات الخاصة تحتاج كتابة الاسم الكامل بالضبط.", 13f, C.muted))
                return
            }
            people.forEach { person ->
                val uid = person.id
                val requestId = "${currentUid}_${uid}"
                db.collection("friendRequests").document(requestId).get().addOnSuccessListener { request ->
                    val status = request.getString("status")
                    val label = when (status) {
                        "pending" -> "تم إرسال الطلب"
                        "accepted" -> "أصدقاء"
                        "rejected" -> "الطلب مرفوض"
                        else -> "إضافة صديق"
                    }
                    results.addView(friendUserRow(
                        person.getString("displayName") ?: "مستخدم DOOSHAT",
                        person.getString("username") ?: "",
                        label,
                        if (status == null) ({ sendFriendRequest(uid) { searchFriends(raw, results) } }) else null,
                        uid
                    ))
                }
            }
        }
        fun finished(snapshot: com.google.firebase.firestore.QuerySnapshot) {
            snapshot.documents.forEach { peopleById[it.id] = it }
            completed++
            if (completed == 2) render()
        }
        db.collection("users").orderBy("username").startAt(usernameTerm).endAt(usernameTerm + "\uf8ff").limit(30).get()
            .addOnSuccessListener { finished(it) }
            .addOnFailureListener { completed++; if (completed == 2) render() }
        db.collection("users").whereEqualTo("displayName", exactName).limit(20).get()
            .addOnSuccessListener { finished(it) }
            .addOnFailureListener { completed++; if (completed == 2) render() }
    }

    private fun loadFriendUids(uid: String, onLoaded: (Set<String>) -> Unit) {
        if (uid.isBlank()) { onLoaded(emptySet()); return }
        val found = mutableSetOf<String>()
        var completed = 0
        val queries = listOf(
            db.collection("friendRequests").whereEqualTo("senderUid", uid),
            db.collection("friendRequests").whereEqualTo("recipientUid", uid)
        )
        queries.forEach { query ->
            query.get().addOnSuccessListener { result ->
                result.documents.forEach { doc ->
                    if (doc.getString("status") != "accepted") return@forEach
                    val sender = doc.getString("senderUid") ?: ""
                    val recipient = doc.getString("recipientUid") ?: ""
                    val other = if (sender == uid) recipient else sender
                    if (other.isNotBlank()) found.add(other)
                }
                completed++
                if (completed == queries.size) onLoaded(found)
            }.addOnFailureListener {
                completed++
                if (completed == queries.size) onLoaded(found)
            }
        }
    }

    private fun canViewPost(doc: com.google.firebase.firestore.DocumentSnapshot, viewerUid: String, friends: Set<String>): Boolean {
        val owner = doc.getString("ownerUid") ?: return false
        if (owner == viewerUid) return true
        return when (doc.getString("visibility") ?: "public") {
            "private" -> false
            "friends" -> friends.contains(owner)
            else -> true
        }
    }

    private fun refreshFriendButton(targetUid: String, container: LinearLayout) {
        val currentUid = auth.currentUser?.uid ?: return
        container.removeAllViews()
        val queries = listOf(
            db.collection("friendRequests").whereEqualTo("senderUid", currentUid).whereEqualTo("recipientUid", targetUid),
            db.collection("friendRequests").whereEqualTo("senderUid", targetUid).whereEqualTo("recipientUid", currentUid)
        )
        val found = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
        var completed = 0
        queries.forEach { query ->
            query.limit(1).get().addOnSuccessListener { snapshot ->
                found.addAll(snapshot.documents)
                completed++
                if (completed == queries.size) {
                    val accepted = found.firstOrNull { it.getString("status") == "accepted" }
                    val incoming = found.firstOrNull {
                        it.getString("status") == "pending" && it.getString("recipientUid") == currentUid
                    }
                    val outgoing = found.firstOrNull {
                        it.getString("status") == "pending" && it.getString("senderUid") == currentUid
                    }
                    container.removeAllViews()
                    if (accepted != null) {
                        container.addView(action("✓ صديق") { toast("هذا الشخص ضمن أصدقائك بالفعل") },
                            LinearLayout.LayoutParams(-1, dp(46)))
                        container.addView(action("مراسلة") { openChat(targetUid) },
                            LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
                    } else if (incoming != null) {
                        container.addView(action("قبول طلب الصداقة") {
                            incoming.reference.update(
                                "status", "accepted",
                                "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()
                            ).addOnSuccessListener {
                                auth.currentUser?.let { sendFriendPushNotificationViaAppsScript(it, incoming.id, "friend_accepted") }
                                toast("تم قبول طلب الصداقة")
                                refreshFriendButton(targetUid, container)
                            }.addOnFailureListener { e ->
                                toast("فشل قبول الطلب: ${e.localizedMessage ?: "تحقق من قواعد Firestore"}")
                            }
                        }, LinearLayout.LayoutParams(-1, dp(46)))
                    } else if (outgoing != null) {
                        container.addView(action("✓ طلب مُرسل") { toast("طلب الصداقة قيد الانتظار") },
                            LinearLayout.LayoutParams(-1, dp(46)))
                    } else {
                        container.addView(action("＋ إضافة صديق") { sendFriendRequest(targetUid) {
                            refreshFriendButton(targetUid, container)
                        } },
                            LinearLayout.LayoutParams(-1, dp(46)))
                    }
                }
            }.addOnFailureListener { e ->
                completed++
                if (completed == queries.size) {
                    container.removeAllViews()
                    container.addView(txt("تعذر التحقق من حالة الصداقة: ${e.localizedMessage ?: "راجع قواعد Firestore"}", 12f, C.muted))
                }
            }
        }
    }

    private fun startPresence() {
        val uid = auth.currentUser?.uid ?: return
        if (presenceUid == uid && presenceRunnable != null) return
        stopPresence()
        presenceUid = uid
        fun beat() {
            if (auth.currentUser?.uid != uid) return
            db.collection("users").document(uid).update(mapOf(
                "isOnline" to true,
                "presenceUpdatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            ))
            presenceRunnable = Runnable { beat() }.also { handler.postDelayed(it, 45000L) }
        }
        beat()
    }

    private fun stopPresence() {
        presenceRunnable?.let { handler.removeCallbacks(it) }
        presenceRunnable = null
        val uid = presenceUid ?: authOrNull()?.currentUser?.uid
        presenceUid = null
        if (!uid.isNullOrBlank() && ::db.isInitialized) db.collection("users").document(uid).update(mapOf(
            "isOnline" to false,
            "lastSeen" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        ))
    }

    private fun isRecentlyOnline(profile: com.google.firebase.firestore.DocumentSnapshot): Boolean {
        if (profile.getBoolean("isOnline") != true) return false
        val updated = profile.getTimestamp("presenceUpdatedAt")?.toDate()?.time ?: return false
        return System.currentTimeMillis() - updated < 120000L
    }

    private fun presenceLabel(profile: com.google.firebase.firestore.DocumentSnapshot): String {
        if (isRecentlyOnline(profile)) return "متصل الآن"
        val lastSeen = profile.getTimestamp("lastSeen")
        return if (lastSeen == null) "غير متصل" else "آخر ظهور ${formatChatTime(lastSeen)}"
    }

    private fun formatChatTime(timestamp: com.google.firebase.Timestamp?): String {
        if (timestamp == null) return ""
        val date = timestamp.toDate()
        val today = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale("ar", "EG"))
        val clock = java.text.SimpleDateFormat("hh:mm a", java.util.Locale("ar", "EG"))
        return if (today.format(date) == today.format(java.util.Date())) clock.format(date)
        else java.text.SimpleDateFormat("dd/MM", java.util.Locale("ar", "EG")).format(date)
    }

    private fun friendAvatar(uid: String, sizeDp: Int = 58, onClick: () -> Unit): View {
        val frame = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(sizeDp + 12), dp(sizeDp + 12))
            clipChildren = false
            clipToPadding = false
            isClickable = true
            setOnClickListener { onClick() }
        }
        val photoFrame = FrameLayout(this).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel); setStroke(dp(2), C.blue) }
            clipToOutline = true
        }
        frame.addView(photoFrame, FrameLayout.LayoutParams(dp(sizeDp), dp(sizeDp), Gravity.TOP or Gravity.START))
        val photo = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        photoFrame.addView(photo, FrameLayout.LayoutParams(-1, -1))
        val fallback = ImageView(this).apply {
            setImageResource(R.drawable.default_profile_avatar)
            scaleType = ImageView.ScaleType.CENTER_CROP
        }
        photoFrame.addView(fallback, FrameLayout.LayoutParams(-1, -1))
        val dot = View(this).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xFF20C76A.toInt())
                setStroke(dp(2), C.bg)
            }
            visibility = View.GONE
        }
        frame.addView(dot, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.BOTTOM or Gravity.END))
        db.collection("users").document(uid).addSnapshotListener { profile, _ ->
            if (profile != null && profile.exists()) {
                val bitmap = decodeProfileImage(profile.getString("photoData"))
                if (bitmap != null) {
                    photo.setImageBitmap(bitmap)
                    fallback.visibility = View.GONE
                } else {
                    photo.setImageResource(R.drawable.default_profile_avatar)
                    fallback.visibility = View.VISIBLE
                }
                dot.visibility = if (isRecentlyOnline(profile)) View.VISIBLE else View.GONE
                frame.contentDescription = "${profile.getString("displayName") ?: "صديق"}، ${presenceLabel(profile)}"
            }
        }
        return frame
    }

    private fun privateMessagesScreen() {
        val current = auth.currentUser ?: run { loginScreen(); return }
        markIncomingMessagesDelivered(current.uid)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(10), dp(2))
            setBackgroundColor(if (C.darkMode) 0xFF101820.toInt() else 0xFFF4F7F5.toInt())
        }
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(1), dp(4), dp(1))
        }
        topBar.addView(ImageView(this).apply {
            setImageResource(R.mipmap.ic_launcher)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(2), dp(2), dp(2), dp(2))
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        val titleBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, 0, 0) }
        titleBlock.addView(txt("المحادثات", 17f, C.white, true))
        topBar.addView(titleBlock, LinearLayout.LayoutParams(0, -2, 1f))
        topBar.addView(topIcon("⌂") { home() })
        topBar.addView(topIcon("⋮") {
            android.widget.PopupMenu(this@MainActivity, topBar.getChildAt(topBar.childCount - 1)).apply {
                menu.add("إنشاء مجموعة").setOnMenuItemClickListener { createGroupScreen(current.uid); true }
                menu.add("إعدادات المحادثات").setOnMenuItemClickListener { settingsScreen(); true }
            }.show()
        })
        root.addView(topBar, LinearLayout.LayoutParams(-1, dp(38)).apply { bottomMargin = dp(1) })

        val chatSearch = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "ابحث عن محادثة أو رسالة..."
            textSize = 13f
            setSingleLine(true)
            setTextColor(C.white)
            setHintTextColor(C.muted)
            background = shape(C.panel, if (C.darkMode) 0xFF40594F.toInt() else 0xFFD0E1D7.toInt(), 1)
            setPadding(dp(12), 0, dp(12), 0)
        }
        root.addView(chatSearch, LinearLayout.LayoutParams(-1, dp(40)).apply { bottomMargin = dp(5) })
        root.addView(txt("الأصدقاء", 12f, C.muted, true).apply {
            setPadding(dp(3), 0, dp(3), dp(2))
        })
        val friendsStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            clipChildren = false
            clipToPadding = false
            setPadding(dp(5), dp(2), dp(5), dp(2))
        }
        val friendsStripScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            clipChildren = false
            clipToPadding = false
            setFillViewport(false)
            addView(friendsStrip)
        }
        root.addView(friendsStripScroll, LinearLayout.LayoutParams(-1, dp(88)).apply { bottomMargin = dp(5) })
        // فاصل بصري هادئ بين شريط الأصدقاء وقائمة المحادثات.
        root.addView(View(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(0x00A9C8B8, if (C.darkMode) 0xFF40594F.toInt() else 0xFFD0DED6.toInt(), 0x00A9C8B8)
            )
        }, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(5)
            bottomMargin = dp(7)
        })
        // عنوان المحادثات وأدواتها موجودة بالفعل في الشريط العلوي؛ لا نكررها هنا.
        val groupHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(3), dp(2), dp(3), dp(2))
        }
        groupHeader.addView(txt("المجموعات", 14f, C.white, true), LinearLayout.LayoutParams(-1, dp(32)))
        root.addView(groupHeader, LinearLayout.LayoutParams(-1, dp(36)).apply { topMargin = dp(2) })
        val groupList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun loadGroupsIntoList() {
            groupList.removeAllViews()
            db.collection("groups").whereArrayContains("memberUids", current.uid).limit(30).get()
                .addOnSuccessListener { groups ->
                    groupList.removeAllViews()
                    if (groups.isEmpty) {
                        groupList.addView(txt("مفيش مجموعات لسه. تقدر تنشئ مجموعة من قائمة الثلاث نقاط.", 12f, C.muted).apply {
                            setPadding(dp(8), dp(12), dp(8), dp(12))
                        })
                    } else groups.documents.forEach { group ->
                        val name = group.getString("name") ?: "مجموعة"
                        val members = (group.get("memberUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
                        val row = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            layoutDirection = View.LAYOUT_DIRECTION_RTL
                            gravity = Gravity.CENTER_VERTICAL
                            clipChildren = false
                            clipToPadding = false
                            setPadding(dp(8), dp(5), dp(8), dp(5))
                            minimumHeight = dp(62)
                            isClickable = true
                            isFocusable = true
                            setOnClickListener { openGroupChat(group.id, name) }
                        }
                        row.addView(groupAvatar(members, 54), LinearLayout.LayoutParams(dp(58), dp(58)).apply {
                            marginEnd = dp(10)
                        })
                        val info = LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutDirection = View.LAYOUT_DIRECTION_RTL
                        }
                        info.addView(txt(name, 14f, C.white, true).apply {
                            maxLines = 1
                            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                        })
                        info.addView(View(this@MainActivity).apply {
                            setBackgroundColor(if (C.darkMode) 0xFF40584D.toInt() else 0xFFE7EFEA.toInt())
                        }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(5); bottomMargin = dp(4) })
                        info.addView(txt("مجموعة • ${members.size} أعضاء", 12f, C.muted))
                        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
                        groupList.addView(row, LinearLayout.LayoutParams(-1, -2))
                        if (group.id != groups.documents.lastOrNull()?.id) {
                            groupList.addView(View(this@MainActivity).apply {
                                setBackgroundColor(if (C.darkMode) 0xFF293A42.toInt() else 0xFFE4EBE6.toInt())
                            }, LinearLayout.LayoutParams(-1, dp(1)).apply {
                                marginStart = dp(8); marginEnd = dp(8)
                            })
                        }
                    }
                }.addOnFailureListener {
                    groupList.removeAllViews()
                    groupList.addView(txt("تعذر تحميل المجموعات", 12f, C.muted))
                }
        }
        loadGroupsIntoList()
        // يوضع قسم المجموعات داخل نفس مساحة التمرير مع المحادثات.
        loadFriendUids(current.uid) { friendUids ->
            friendsStrip.removeAllViews()
            if (friendUids.isEmpty()) {
                friendsStrip.addView(txt("أضف أصدقاء لعرضهم هنا", 12f, C.muted).apply {
                    gravity = Gravity.CENTER_VERTICAL
                })
            } else {
                friendUids.forEach { friendUid ->
                    val item = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        clipChildren = false
                        clipToPadding = false
                        setPadding(dp(3), 0, dp(3), 0)
                    }
                    item.addView(friendAvatar(friendUid, 50) { openChat(friendUid) })
                    val name = txt("...", 10f, C.white, true).apply {
                        gravity = Gravity.CENTER
                        maxLines = 1
                        ellipsize = android.text.TextUtils.TruncateAt.END
                    }
                    item.addView(name, LinearLayout.LayoutParams(dp(74), dp(18)))
                    db.collection("users").document(friendUid).addSnapshotListener { profile, _ ->
                        if (profile != null && profile.exists()) {
                            name.text = profile.getString("displayName") ?: "صديق"
                            name.setTextColor(if (isRecentlyOnline(profile)) 0xFF20C76A.toInt() else C.white)
                        }
                    }
                    friendsStrip.addView(item, LinearLayout.LayoutParams(dp(80), -2))
                }
            }
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val chatContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(groupList, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(3) })
            addView(list, LinearLayout.LayoutParams(-1, -2))
        }
        val scroll = ScrollView(this).apply { addView(chatContent) }

        var chatListGeneration = 0L
        // يمنع callbacks الخاصة بتحميل ملفات الأصدقاء من رسم صفوف نسخة أقدم من القائمة.
        var chatRenderRevision = 0L
        var privateChatsListener: com.google.firebase.firestore.ListenerRegistration? = null
        // آخر نسخة وصلت من كاش Firestore؛ نحتفظ بها إذا رفض الخادم تحديث المستمع.
        var lastKnownChatDocuments: List<com.google.firebase.firestore.DocumentSnapshot> = emptyList()

        fun renderChatRows(chats: List<com.google.firebase.firestore.DocumentSnapshot>, generation: Long) {
            if (generation != chatListGeneration) return
            val renderRevision = ++chatRenderRevision
            lastKnownChatDocuments = chats
            list.removeAllViews()
            val visibleChats = chats.filter { (it.get("hiddenFor") as? List<*>)?.contains(current.uid) != true }
            val sorted = visibleChats.sortedWith(
                compareByDescending<com.google.firebase.firestore.DocumentSnapshot> {
                    (it.get("pinnedBy") as? List<*>)?.contains(current.uid) == true
                }.thenByDescending { it.getTimestamp("lastMessageAt")?.seconds ?: 0L }
            )
            if (sorted.isEmpty()) {
                list.addView(txt("لسه مفيش محادثات. افتح بروفايل صديق وابدأ مراسلته.", 14f, C.muted)
                    .apply { setPadding(dp(8), dp(24), dp(8), dp(24)) })
                return
            }
            sorted.forEach { chat ->
                val participants = chat.get("participantUids") as? List<*> ?: emptyList<Any>()
                val otherUid = participants.filterIsInstance<String>().firstOrNull { it != current.uid }
                    ?: listOf(current.uid, chat.id.substringAfter(current.uid + "_")).lastOrNull()
                    ?: return@forEach
                db.collection("users").document(otherUid).get()
                    .addOnSuccessListener { profile ->
                        // Firestore قد يرسل نسخة الكاش ثم نسخة الخادم؛ تجاهل أي تحميل
                        // ملف صديق تابع للرسم السابق حتى لا يضيف صفًا مكررًا للقائمة الحالية.
                        if (generation != chatListGeneration ||
                            renderRevision != chatRenderRevision || !profile.exists()) return@addOnSuccessListener
                        val row = LinearLayout(this).apply {
                            orientation = LinearLayout.HORIZONTAL
                            layoutDirection = View.LAYOUT_DIRECTION_RTL
                            gravity = Gravity.CENTER_VERTICAL
                            clipChildren = false
                            clipToPadding = false
                            setPadding(dp(6), dp(7), dp(6), dp(7))
                            background = shape(if (C.darkMode) 0xFF101820.toInt() else 0xFFF4F7F5.toInt(), if (C.darkMode) 0xFF293A42.toInt() else 0xFFDCE5DF.toInt(), 0)
                            elevation = 0f
                            minimumHeight = dp(68)
                            isClickable = true
                            setOnClickListener { openChat(otherUid) }
                        }
                        row.addView(friendAvatar(otherUid, 48) { openChat(otherUid) }, LinearLayout.LayoutParams(dp(60), dp(60)).apply { marginEnd = dp(10) })
                        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                        info.addView(txt(profile.getString("displayName") ?: "مستخدم DOOSHAT", 14f, C.white, true).apply {
                            gravity = Gravity.START
                            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
                            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                        })
                        info.addView(View(this).apply {
                            setBackgroundColor(if (C.darkMode) 0xFF40584D.toInt() else 0xFFE7EFEA.toInt())
                        }, LinearLayout.LayoutParams(-1, dp(1)).apply { topMargin = dp(4); bottomMargin = dp(4) })
                        info.addView(txt(chat.getString("lastMessage").orEmpty().ifBlank { "ابدأ المحادثة برسالة" }, 13f, C.muted).apply {
                            maxLines = 1
                            ellipsize = android.text.TextUtils.TruncateAt.END
                        })
                        row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
                        val meta = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
                        meta.addView(txt("●", 11f, if (isRecentlyOnline(profile)) 0xFF20C76A.toInt() else 0xFF9AA7A0.toInt()))
                        meta.addView(txt(formatChatTime(chat.getTimestamp("lastMessageAt")), 10f, C.muted))
                        row.addView(meta, LinearLayout.LayoutParams(dp(48), -2))
                        val menuButton = topIcon("⋮") {
                            android.widget.PopupMenu(this@MainActivity, row.getChildAt(row.childCount - 1)).apply {
                                val pinned = (chat.get("pinnedBy") as? List<*>)?.contains(current.uid) == true
                                menu.add(if (pinned) "إلغاء التثبيت" else "تثبيت بالأعلى").setOnMenuItemClickListener {
                                    val ref = db.collection("chats").document(chat.id)
                                    if (pinned) ref.update("pinnedBy", com.google.firebase.firestore.FieldValue.arrayRemove(current.uid))
                                    else ref.update("pinnedBy", com.google.firebase.firestore.FieldValue.arrayUnion(current.uid))
                                    true
                                }
                                menu.add("حذف المحادثة").setOnMenuItemClickListener {
                                    android.app.AlertDialog.Builder(this@MainActivity)
                                        .setTitle("حذف المحادثة")
                                        .setMessage("سيتم إخفاء المحادثة من قائمتك فقط، ولن تُحذف رسائل الطرف الآخر.")
                                        .setNegativeButton("إلغاء", null)
                                        .setPositiveButton("حذف") { _, _ ->
                                            db.collection("chats").document(chat.id)
                                                .update("hiddenFor", com.google.firebase.firestore.FieldValue.arrayUnion(current.uid))
                                                .addOnSuccessListener { row.visibility = View.GONE; toast("تم حذف المحادثة من قائمتك") }
                                                .addOnFailureListener { toast("تعذر حذف المحادثة") }
                                        }.show()
                                    true
                                }
                                menu.add("فتح المحادثة").setOnMenuItemClickListener { openChat(otherUid); true }
                            }.show()
                        }
                        row.addView(menuButton, LinearLayout.LayoutParams(dp(34), dp(44)))
                        val searchable = ((profile.getString("displayName") ?: "") + " " +
                            (chat.getString("lastMessage") ?: "")).lowercase()
                        row.tag = searchable
                        row.visibility = if (chatSearch.text.isNullOrBlank() ||
                            searchable.contains(chatSearch.text.toString().trim().lowercase())) View.VISIBLE else View.GONE
                        list.addView(row, LinearLayout.LayoutParams(-1, -2).apply {
                            bottomMargin = dp(1)
                        })
                    }
                    .addOnFailureListener { error ->
                        android.util.Log.e("DOOSHAT_CHAT_LIST", "Partner profile fetch failed: $otherUid", error)
                    }
            }
        }

        chatSearch.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val query = s?.toString()?.trim()?.lowercase().orEmpty()
                for (i in 0 until list.childCount) {
                    val child = list.getChildAt(i)
                    val text = (child as? View)?.contentDescription?.toString().orEmpty()
                    if (child.tag is String) {
                        child.visibility = if (query.isBlank() || (child.tag as String).contains(query)) View.VISIBLE else View.GONE
                    }
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        fun loadPrivateChats() {
            chatListGeneration += 1L
            val generation = chatListGeneration
            privateChatsListener?.remove()
            privateChatsListener = null
            list.removeAllViews()
            list.addView(txt("جاري تحميل المحادثات...", 13f, C.muted).apply {
                setPadding(dp(8), dp(18), dp(8), dp(18))
            })
            // استعلام مقيد بالطرف الحالي؛ مستمع واحد فقط لكل عرض، مع تجاهل أي نتيجة قديمة.
            privateChatsListener = db.collection("chats")
                .whereArrayContains("participantUids", current.uid)
                .addSnapshotListener { snapshot, error ->
                    if (generation != chatListGeneration) return@addSnapshotListener
                    if (error != null) {
                        android.util.Log.e("DOOSHAT_CHAT_LIST", "Private chat list listener failed", error)
                        // أحيانًا يصل كاش المحادثات أولًا ثم يرفض الخادم تحديث المستمع.
                        // لا نمسح المحادثات التي ظهرت بالفعل ولا نعرض خطأ فوقها.
                        if (lastKnownChatDocuments.isNotEmpty()) {
                            renderChatRows(lastKnownChatDocuments, generation)
                            return@addSnapshotListener
                        }
                        list.removeAllViews()
                        val code = (error as? com.google.firebase.firestore.FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
                        val detail = error.localizedMessage?.takeIf { it.isNotBlank() } ?: error.message ?: "سبب غير معروف"
                        list.addView(txt("تعذر تحميل المحادثات ($code)\\n$detail\\nتحقق من صلاحيات Firestore واتصال الإنترنت ثم اسحب للتحديث.", 12f, C.muted).apply {
                            setTextIsSelectable(true)
                            setPadding(dp(8), dp(12), dp(8), dp(12))
                        })
                        return@addSnapshotListener
                    }
                    if (snapshot == null) return@addSnapshotListener
                    renderChatRows(snapshot.documents, generation)
                }
        }

        fun showChatLoadError(message: String) {
            list.removeAllViews()
            list.addView(txt(message, 13f, C.muted).apply {
                setTextIsSelectable(true)
                setPadding(dp(8), dp(12), dp(8), dp(12))
            })
        }



        root.addView(pullToRefresh(scroll) {
            loadPrivateChats()
            loadGroupsIntoList()
            toast("جاري تحديث المحادثات")
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        showMainSection(root, 1)
        loadPrivateChats()
    }

    private fun showChatAttachmentMenu(chatId: String, recipientUid: String) {
        activeChatId = chatId
        activeChatRecipient = recipientUid
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF24343B.toInt() else 0xFFF8FCF9.toInt())
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF526B60.toInt() else 0xFFD5E5DB.toInt())
            }
            elevation = dp(12).toFloat()
        }
        val popup = android.widget.PopupWindow(panel, dp(190), -2, true).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            elevation = dp(12).toFloat()
        }
        fun option(icon: String, title: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (C.darkMode) 0xFF30443D.toInt() else 0xFFEAF4EE.toInt())
                    cornerRadius = dp(18).toFloat()
                }
                isClickable = true
                setOnClickListener { popup.dismiss(); action() }
            }
            val iconName = when (icon) {
                "📷" -> "ic_camera"
                "🖼️" -> "ic_photo"
                "📎" -> "ic_share"
                "👤" -> "ic_profile"
                "📍" -> "ic_globe"
                else -> "ic_more"
            }
            row.addView(iconImage(iconName, 22, C.blue), LinearLayout.LayoutParams(dp(42), dp(42)))
            row.addView(txt(title, 13f, C.white, true), LinearLayout.LayoutParams(0, dp(42), 1f))
            panel.addView(row, LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(5) })
        }
        option("📷", "الكاميرا") {
            try { startActivityForResult(Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE), chatCameraRequest) }
            catch (_: Exception) { toast("الكاميرا غير متاحة على الجهاز") }
        }
        option("🖼️", "الصور والمعرض") { startActivityForResult(Intent(this, DooshatMediaPickerActivity::class.java), chatImageRequest) }
        option("📎", "ملف") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }, chatFileRequest) }
        option("👤", "جهة اتصال") { startActivityForResult(Intent(Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI), chatContactRequest) }
        option("📍", "موقعي الحالي") { shareCurrentLocation() }
        popup.showAtLocation(window.decorView, Gravity.BOTTOM or Gravity.START, dp(12), dp(112))
    }
    private fun showChatSendDiagnostic(title: String, path: String, mediaType: String, error: Exception) {
        val firestoreError = error as? com.google.firebase.firestore.FirebaseFirestoreException
        val code = firestoreError?.code?.name ?: "غير متاح"
        val user = auth.currentUser
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown" } catch (_: Exception) { "unknown" }
        val report = buildString {
            appendLine("DOOSHAT - تقرير فشل إرسال")
            appendLine("الوقت: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())}")
            appendLine("الإصدار: $version")
            appendLine("نوع المرفق: $mediaType")
            appendLine("المسار: ${path.replace(Regex("[A-Za-z0-9_-]{20,}"), "[hidden]")}")
            appendLine("Firestore code: $code")
            appendLine("نوع الخطأ: ${error.javaClass.name}")
            appendLine("رسالة الخطأ: ${error.localizedMessage ?: error.message ?: "لا توجد تفاصيل"}")
            appendLine("السبب التقني: ${error.stackTraceToString().take(3500)}")
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage("فشل حفظ الرسالة على الخادم. اضغط «نسخ تقرير المشكلة» ثم ابعته هنا عشان نحدد السبب بدقة.")
            .setPositiveButton("نسخ تقرير المشكلة") { _, _ ->
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("DOOSHAT error report", report))
                toast("تم نسخ تقرير المشكلة. ابعته هنا في الشات")
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun sendActiveChatPayload(text: String, extra: Map<String, Any>) {
        val chatId = activeChatId ?: return
        if (activeChatIsGroup) {
            val user = auth.currentUser ?: return
            val data = hashMapOf<String, Any>(
                "senderUid" to user.uid, "text" to text,
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
            data.putAll(extra)
            db.collection("groups").document(chatId).collection("messages").add(data)
                .addOnSuccessListener { toast("تم الإرسال للمجموعة") }
                .addOnFailureListener { e -> showChatSendDiagnostic("تعذر إرسال المرفق", "groups/$chatId/messages", extra["mediaType"]?.toString() ?: "text", e) }
        } else {
            val recipient = activeChatRecipient ?: return
            sendChatPayload(chatId, recipient, text, extra)
        }
    }

    private fun markIncomingMessagesDelivered(uid: String) {
        db.collectionGroup("messages").whereEqualTo("recipientUid", uid).get()
            .addOnSuccessListener { snapshot ->
                val pending = snapshot.documents.filter {
                    !((it.get("deliveredTo") as? List<*>)?.contains(uid) ?: false)
                }.take(400)
                if (pending.isEmpty()) return@addOnSuccessListener
                val batch = db.batch()
                pending.forEach { message ->
                    batch.update(message.reference, "deliveredTo",
                        com.google.firebase.firestore.FieldValue.arrayUnion(uid))
                }
                batch.commit()
            }
    }

    private fun sendAdminTestUpdateNotification() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        android.app.AlertDialog.Builder(this)
            .setTitle("اختبار إشعارات DOOSHAT")
            .setMessage("هيتبعت إشعار تجريبي لكل الأجهزة المشتركة في تنبيهات تحديثات التطبيق. هل تريد المتابعة؟")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("إرسال") { _, _ ->
                toast("جارٍ إرسال الإشعار التجريبي...")
                user.getIdToken(false).addOnSuccessListener { tokenResult ->
                    val idToken = tokenResult.token
                    if (idToken.isNullOrBlank()) {
                        toast("تعذر الحصول على رمز تسجيل الدخول")
                        return@addOnSuccessListener
                    }
                    Thread {
                        var connection: HttpURLConnection? = null
                        try {
                            val endpoint = "https://script.google.com/macros/s/AKfycby_Y7OsvHr0f1Vv7EPE6LNQn8dcCL6uc2rUS7zk2fApVY197QluFVAflGF315bMTmNAfw/exec"
                            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                                requestMethod = "POST"
                                connectTimeout = 15000
                                readTimeout = 25000
                                doOutput = true
                                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                            }
                            val payload = JSONObject()
                                .put("action", "admin_test_update")
                                .put("idToken", idToken)
                                .toString()
                            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                            val status = connection.responseCode
                            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                            val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                            val result = try { JSONObject(response) } catch (_: Exception) { JSONObject() }
                            val ok = result.optBoolean("ok", false)
                            val sent = result.optBoolean("sent", false)
                            val error = result.optString("error", "")
                            runOnUiThread {
                                when {
                                    status in 200..299 && ok && sent ->
                                        toast("تم إرسال الإشعار التجريبي إلى FCM")
                                    error == "admin_only" ->
                                        toast("هذا الاختبار متاح للسوبر أدمن فقط")
                                    error == "unauthorized" ->
                                        toast("انتهت جلسة تسجيل الدخول؛ سجّل الدخول مرة أخرى")
                                    error == "fcm_send_failed" ->
                                        toast("فشل FCM في الإرسال (رمز ${result.optInt("status", 0)})")
                                    error.isNotBlank() ->
                                        toast("فشل الاختبار: $error")
                                    else ->
                                        toast("رد غير مفهوم من خدمة الإشعارات (HTTP $status)")
                                }
                                android.util.Log.i("DOOSHAT_PUSH", "Admin test HTTP $status response: $response")
                            }
                        } catch (e: Exception) {
                            android.util.Log.e("DOOSHAT_PUSH", "Admin test request failed", e)
                            runOnUiThread { toast("تعذر الاتصال بخدمة الإشعارات") }
                        } finally {
                            connection?.disconnect()
                        }
                    }.start()
                }.addOnFailureListener {
                    toast("تعذر التحقق من حساب الأدمن")
                }
            }
            .show()
    }

    private fun sendPushNotificationViaAppsScript(user: com.google.firebase.auth.FirebaseUser, chatId: String, messageId: String) {
        val endpoint = "https://script.google.com/macros/s/AKfycby_Y7OsvHr0f1Vv7EPE6LNQn8dcCL6uc2rUS7zk2fApVY197QluFVAflGF315bMTmNAfw/exec"
        user.getIdToken(false).addOnSuccessListener { tokenResult ->
            val idToken = tokenResult.token ?: return@addOnSuccessListener
            Thread {
                var connection: HttpURLConnection? = null
                try {
                    connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 20000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                    val payload = JSONObject()
                        .put("idToken", idToken)
                        .put("chatId", chatId)
                        .put("messageId", messageId)
                        .toString()
                    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val result = try { JSONObject(response) } catch (_: Exception) { JSONObject() }
                    val ok = result.optBoolean("ok", status in 200..299)
                    android.util.Log.i("DOOSHAT_PUSH", "Chat gateway HTTP $status response: $response")
                    if (status !in 200..299 || !ok) {
                        val reason = result.optString("error").ifBlank { "HTTP $status" }
                        runOnUiThread { if (!isFinishing && !isDestroyed) toast("تعذر إرسال إشعار الرسالة: $reason") }
                    }
                } catch (e: Exception) {
                    android.util.Log.e("DOOSHAT_PUSH", "Push request failed", e)
                } finally {
                    connection?.disconnect()
                }
            }.start()
        }.addOnFailureListener { e ->
            android.util.Log.e("DOOSHAT_PUSH", "Could not get Firebase ID token", e)
        }
    }

    private fun sendPostPushNotificationViaAppsScript(
        user: com.google.firebase.auth.FirebaseUser,
        postId: String,
        eventType: String,
        itemId: String
    ) {
        user.getIdToken(false).addOnSuccessListener { tokenResult ->
            val idToken = tokenResult.token ?: return@addOnSuccessListener
            Thread {
                var connection: HttpURLConnection? = null
                try {
                    val endpoint = "https://script.google.com/macros/s/AKfycby_Y7OsvHr0f1Vv7EPE6LNQn8dcCL6uc2rUS7zk2fApVY197QluFVAflGF315bMTmNAfw/exec"
                    connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15000
                        readTimeout = 20000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                    val payload = JSONObject()
                        .put("action", "post_event")
                        .put("idToken", idToken)
                        .put("postId", postId)
                        .put("eventType", eventType)
                        .put("itemId", itemId)
                        .toString()
                    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                    val response = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    if (status !in 200..299) android.util.Log.e("DOOSHAT_PUSH", "Post notification failed ($status): $response")
                } catch (e: Exception) {
                    android.util.Log.e("DOOSHAT_PUSH", "Post notification request failed", e)
                } finally {
                    connection?.disconnect()
                }
            }.start()
        }.addOnFailureListener { e ->
            android.util.Log.e("DOOSHAT_PUSH", "Could not get Firebase ID token for post notification", e)
        }
    }

    private fun sendFriendPushNotificationViaAppsScript(
        user: com.google.firebase.auth.FirebaseUser,
        requestId: String,
        eventType: String
    ) {
        user.getIdToken(false).addOnSuccessListener { tokenResult ->
            val idToken = tokenResult.token ?: return@addOnSuccessListener
            Thread {
                var connection: HttpURLConnection? = null
                try {
                    val endpoint = "https://script.google.com/macros/s/AKfycby_Y7OsvHr0f1Vv7EPE6LNQn8dcCL6uc2rUS7zk2fApVY197QluFVAflGF315bMTmNAfw/exec"
                    connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"; connectTimeout = 15000; readTimeout = 20000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    }
                    val payload = JSONObject().put("action", "friend_event").put("idToken", idToken)
                        .put("requestId", requestId).put("eventType", eventType).toString()
                    connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                    val status = connection.responseCode
                    if (status !in 200..299) {
                        val response = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                        android.util.Log.e("DOOSHAT_PUSH", "Friend notification failed ($status): $response")
                    }
                } catch (e: Exception) {
                    android.util.Log.e("DOOSHAT_PUSH", "Friend notification request failed", e)
                } finally { connection?.disconnect() }
            }.start()
        }.addOnFailureListener { android.util.Log.e("DOOSHAT_PUSH", "Could not get Firebase ID token for friend notification", it) }
    }

    private fun sendChatPayload(chatId: String, recipientUid: String, text: String, extra: Map<String, Any>, done: (() -> Unit)? = null) {
        val user = auth.currentUser
        if (user == null || !hasRealSignIn(user)) {
            auth.signOut()
            screenStack.clear()
            loginScreen()
            toast("لن تتمكن من إرسال رسائل قبل تسجيل الدخول بحساب حقيقي")
            return
        }
        // Clear the composer immediately. Firestore security rules remain the authority
        // for profileComplete; waiting for a separate profile read made every send feel stuck.
        if (auth.currentUser?.uid != user.uid) return
        done?.invoke()
        performChatPayload(user, chatId, recipientUid, text, extra, null)
    }

    private fun performChatPayload(user: com.google.firebase.auth.FirebaseUser, chatId: String, recipientUid: String, text: String, extra: Map<String, Any>, done: (() -> Unit)?) {
        val preview = when (extra["mediaType"]) {
            "image" -> "📷 صورة"
            "audio" -> "🎙 رسالة صوتية"
            "file" -> "📎 ملف"
            "contact" -> "👤 جهة اتصال"
            "location" -> "📍 موقع"
            else -> text
        }
        val data = hashMapOf<String, Any>(
            "senderUid" to user.uid,
            "recipientUid" to recipientUid,
            "text" to text,
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "deliveredTo" to emptyList<String>(),
            "readBy" to emptyList<String>()
        )
        data.putAll(extra)
        val chatRef = db.collection("chats").document(chatId)
        val messageRef = chatRef.collection("messages").document()
        val batch = db.batch()
        batch.set(chatRef, mapOf(
            "participantUids" to listOf(user.uid, recipientUid).sorted(),
            "lastMessage" to preview,
            "lastMessageAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "lastSenderUid" to user.uid
        ), com.google.firebase.firestore.SetOptions.merge())
        batch.set(messageRef, data)
        batch.commit().addOnSuccessListener {
            sendPushNotificationViaAppsScript(user, chatId, messageRef.id)
            playUiSound(if (extra["mediaType"] == "audio") "voice_sent" else "send")
            done?.invoke()
        }.addOnFailureListener { e ->
            showChatSendDiagnostic("تعذر إرسال الرسالة", "chats/$chatId/messages", extra["mediaType"]?.toString() ?: "text", e)
        }
    }

    private fun createVoiceRecordingBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(7))
            background = shape(if (C.darkMode) 0xFF263449.toInt() else 0xFFEAF5EF.toInt(), if (C.darkMode) 0xFF355C7D.toInt() else 0xFFC8E5D5.toInt(), 1)
            visibility = View.GONE
        }
        bar.addView(txt("●", 12f, 0xFFE53935.toInt(), true), LinearLayout.LayoutParams(dp(16), -2))
        bar.addView(txt("تسجيل صوتي", 12f, C.white, true), LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(4) })
        val wave = VoiceWaveformView(this)
        activeChatWaveform = wave
        bar.addView(wave, LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginStart = dp(8); marginEnd = dp(8) })
        val timer = txt("00:00", 12f, C.white, true).apply { gravity = Gravity.CENTER }
        activeChatRecordingTime = timer
        bar.addView(timer, LinearLayout.LayoutParams(dp(42), -2))
        val delete = txt("إلغاء 🗑", 13f, 0xFFE53935.toInt(), true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            contentDescription = "إلغاء التسجيل وحذف الرسالة الصوتية"
            setPadding(dp(5), 0, dp(5), 0)
            setOnClickListener { activeChatMicButton?.let { cancelChatVoiceRecording(it) } }
        }
        activeChatRecordingCancelView = delete
        bar.addView(delete, LinearLayout.LayoutParams(dp(68), dp(34)).apply { marginStart = dp(5) })
        activeChatRecordingBar = bar
        return bar
    }

    private fun startVoiceRecordingUi() {
        voiceRecordingStartedAt = android.os.SystemClock.elapsedRealtime()
        activeChatRecordingBar?.visibility = View.VISIBLE
        activeChatComposerRow?.visibility = View.GONE
        activeChatRecordingCancelView?.visibility = View.VISIBLE
        activeChatWaveform?.setActive(true)
        voiceUiRunnable?.let { handler.removeCallbacks(it) }
        val tick = object : Runnable {
            override fun run() {
                if (voiceRecorder == null) return
                val seconds = ((android.os.SystemClock.elapsedRealtime() - voiceRecordingStartedAt) / 1000L).coerceAtMost(20L)
                activeChatRecordingTime?.text = String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
                activeChatWaveform?.invalidate()
                handler.postDelayed(this, 120)
            }
        }
        voiceUiRunnable = tick
        handler.post(tick)
    }

    private fun stopVoiceRecordingUi() {
        voiceUiRunnable?.let { handler.removeCallbacks(it) }
        voiceUiRunnable = null
        activeChatWaveform?.setActive(false)
        activeChatRecordingBar?.visibility = View.GONE
        activeChatRecordingCancelView?.visibility = View.VISIBLE
        activeChatRecordingBar?.background = shape(if (C.darkMode) 0xFF263449.toInt() else 0xFFEAF5EF.toInt(), if (C.darkMode) 0xFF355C7D.toInt() else 0xFFC8E5D5.toInt(), 1)
        activeChatComposerRow?.visibility = View.VISIBLE
        voiceDeleteArmed = false
    }

    private fun startChatVoiceRecording(chatId: String, recipientUid: String, button: TextView) {
        activeChatId = chatId
        activeChatRecipient = recipientUid
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), chatVoicePermissionRequest)
            toast("اسمح باستخدام الميكروفون لتسجيل رسالة صوتية")
            return
        }
        try {
            val file = File(cacheDir, "dooshat-voice-${System.currentTimeMillis()}.m4a")
            val recorder = android.media.MediaRecorder()
            recorder.setAudioSource(android.media.MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(android.media.MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(android.media.MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(24000)
            recorder.setAudioSamplingRate(22050)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            playUiSound("voice_start")
            voiceRecorder = recorder
            voiceRecordingFile = file
            button.text = "■"
            startVoiceRecordingUi()
            handler.postDelayed({
                if (voiceRecorder === recorder) stopChatVoiceRecording(chatId, recipientUid, button)
            }, 20000)
            toast("جاري التسجيل… اضغط لإيقاف وإرسال الرسالة (حد أقصى 20 ثانية)")
        } catch (e: Exception) {
            voiceRecorder?.release()
            voiceRecorder = null
            toast("تعذر بدء التسجيل: ${e.localizedMessage ?: "تحقق من إذن الميكروفون"}")
        }
    }

    private fun cancelChatVoiceRecording(button: TextView) {
        val recorder = voiceRecorder
        voiceRecorder = null
        try { recorder?.stop() } catch (_: Exception) {}
        try { recorder?.release() } catch (_: Exception) {}
        voiceRecordingFile?.delete()
        voiceRecordingFile = null
        stopVoiceRecordingUi()
        button.text = "🎙"
        toast("تم حذف التسجيل الصوتي")
    }

    private fun stopChatVoiceRecording(chatId: String, recipientUid: String, button: TextView) {
        val recorder = voiceRecorder ?: return
        val file = voiceRecordingFile
        try {
            recorder.stop()
            recorder.release()
            voiceRecorder = null
            voiceRecordingFile = null
            stopVoiceRecordingUi()
            button.text = "🎙"
            if (file == null || !file.exists() || file.length() == 0L) throw IllegalStateException("التسجيل فارغ")
            if (file.length() > 220_000) throw IllegalStateException("التسجيل كبير؛ حاول تسجيل رسالة أقصر")
            val encoded = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            sendActiveChatPayload("رسالة صوتية", mapOf("mediaType" to "audio", "audioData" to encoded))
            file.delete()
        } catch (e: Exception) {
            try { recorder.reset(); recorder.release() } catch (_: Exception) {}
            voiceRecorder = null
            voiceRecordingFile?.delete()
            voiceRecordingFile = null
            stopVoiceRecordingUi()
            button.text = "🎙"
            toast("تعذر حفظ التسجيل؛ جرّب تسجيلًا أقصر")
        }
    }

    private fun addChatAudioBubble(parent: LinearLayout, encoded: String?, textColor: Int) {
        val bytes = try { if (encoded.isNullOrBlank()) null else Base64.decode(encoded, Base64.DEFAULT) }
            catch (_: Exception) { null }
        if (bytes == null) {
            parent.addView(txt("الرسالة الصوتية غير متاحة", 12f, C.muted))
            return
        }
        val file = File(cacheDir, "dooshat-audio-ui-${System.currentTimeMillis()}.m4a")
        try { file.writeBytes(bytes) } catch (_: Exception) {
            parent.addView(txt("تعذر تحميل التسجيل", 12f, C.muted)); return
        }
        val audioRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(9), dp(5), dp(9), dp(5))
            minimumWidth = dp(205)
        }
        val play = TextView(this).apply {
            text = "▶"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(textColor)
            background = shape(0x3372D3A0, 0x3372D3A0, 1)
        }
        audioRow.addView(play, LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(8) })
        val wave = VoiceWaveformView(this)
        audioRow.addView(wave, LinearLayout.LayoutParams(0, dp(34), 1f))
        val duration = txt("00:00", 10f, textColor, true).apply { gravity = Gravity.CENTER }
        audioRow.addView(duration, LinearLayout.LayoutParams(dp(42), -2).apply { marginStart = dp(7) })
        parent.addView(audioRow, LinearLayout.LayoutParams(dp(248), dp(52)))
        var player: android.media.MediaPlayer? = null
        var tick: Runnable? = null
        var prepared = false
        fun releasePlayer() {
            tick?.let { handler.removeCallbacks(it) }
            tick = null
            try { player?.release() } catch (_: Exception) {}
            player = null
            prepared = false
            play.text = "▶"
            wave.setActive(false)
            wave.setProgress(0f)
        }
        play.setOnClickListener {
            if (player != null && prepared) {
                val p = player!!
                if (p.isPlaying) {
                    p.pause()
                    play.text = "▶"
                    wave.setActive(false)
                } else {
                    p.start()
                    play.text = "Ⅱ"
                    wave.setActive(true)
                    val update = object : Runnable {
                        override fun run() {
                            val current = player ?: return
                            if (!current.isPlaying) return
                            val total = current.duration.coerceAtLeast(1)
                            val elapsed = current.currentPosition.coerceAtLeast(0)
                            wave.setProgress(elapsed.toFloat() / total)
                            duration.text = String.format(java.util.Locale.US, "%02d:%02d",
                                (elapsed / 1000) / 60, (elapsed / 1000) % 60)
                            handler.postDelayed(this, 100)
                        }
                    }
                    tick = update
                    handler.post(update)
                }
                return@setOnClickListener
            }
            if (player != null) return@setOnClickListener
            try {
                val p = android.media.MediaPlayer()
                player = p
                p.setDataSource(file.absolutePath)
                p.setOnPreparedListener {
                    prepared = true
                    duration.text = String.format(java.util.Locale.US, "%02d:%02d",
                        (it.duration / 1000) / 60, (it.duration / 1000) % 60)
                    it.start()
                    play.text = "Ⅱ"
                    wave.setActive(true)
                    val update = object : Runnable {
                        override fun run() {
                            val current = player ?: return
                            if (!current.isPlaying) return
                            val total = current.duration.coerceAtLeast(1)
                            val elapsed = current.currentPosition.coerceAtLeast(0)
                            wave.setProgress(elapsed.toFloat() / total)
                            handler.postDelayed(this, 100)
                        }
                    }
                    tick = update
                    handler.post(update)
                }
                p.setOnCompletionListener {
                    duration.text = String.format(java.util.Locale.US, "%02d:%02d",
                        (it.duration / 1000) / 60, (it.duration / 1000) % 60)
                    releasePlayer()
                }
                p.setOnErrorListener { _, _, _ ->
                    releasePlayer()
                    toast("تعذر تشغيل الرسالة الصوتية")
                    true
                }
                play.text = "…"
                p.prepareAsync()
            } catch (_: Exception) {
                releasePlayer()
                toast("تعذر تشغيل الرسالة الصوتية")
            }
        }
    }

    private fun playChatAudio(encoded: String?) {
        if (encoded.isNullOrBlank()) { toast("الرسالة الصوتية غير متاحة"); return }
        try {
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val file = File(cacheDir, "dooshat-play-${System.currentTimeMillis()}.m4a")
            file.writeBytes(bytes)
            val player = android.media.MediaPlayer()
            player.setDataSource(file.absolutePath)
            player.setOnCompletionListener { it.release(); file.delete() }
            player.setOnErrorListener { mp, _, _ -> mp.release(); file.delete(); toast("تعذر تشغيل الرسالة الصوتية"); true }
            player.prepareAsync()
            player.setOnPreparedListener { it.start() }
        } catch (_: Exception) { toast("تعذر تشغيل الرسالة الصوتية") }
    }

    private fun openChatFile(encoded: String?, name: String?, mime: String?) {
        if (encoded.isNullOrBlank()) { toast("الملف غير متاح"); return }
        try {
            val safeName = (name ?: "attachment.bin").replace(Regex("[^A-Za-z0-9._-]"), "_")
            val file = File(cacheDir, "chat-${System.currentTimeMillis()}-$safeName")
            file.writeBytes(Base64.decode(encoded, Base64.DEFAULT))
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime ?: "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) { toast("لا يوجد تطبيق مناسب لفتح الملف") }
    }

    private fun shareCurrentLocation() {
        val fine = android.Manifest.permission.ACCESS_FINE_LOCATION
        val coarse = android.Manifest.permission.ACCESS_COARSE_LOCATION
        if (checkSelfPermission(fine) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(fine, coarse), chatLocationPermissionRequest)
            toast("اسمح بالموقع الدقيق عشان نحدد مكانك صح")
            return
        }
        sendCurrentLocation()
    }

    @Suppress("MissingPermission")
    private fun sendCurrentLocation() {
        toast("جاري تحديد موقعك بدقة من GPS...")
        try {
            val client = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(this)
            val tokenSource = com.google.android.gms.tasks.CancellationTokenSource()
            client.getCurrentLocation(
                com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY,
                tokenSource.token
            ).addOnSuccessListener { location ->
                if (location == null) {
                    toast("ملقيناش موقع حالي. شغّل GPS وحاول في مكان مفتوح.")
                    return@addOnSuccessListener
                }
                val accuracy = location.accuracy
                if (accuracy > 80f) {
                    toast("دقة الموقع ضعيفة حاليًا (حوالي ${accuracy.toInt()} متر). استنى شوية وجرب تاني عشان ما نبعتش مكان غلط.")
                    return@addOnSuccessListener
                }
                sendActiveChatPayload("موقعي الحالي", mapOf(
                    "mediaType" to "location",
                    "latitude" to location.latitude,
                    "longitude" to location.longitude
                ))
                toast("تم تحديد موقعك بدقة ±${accuracy.toInt()} متر")
            }.addOnFailureListener {
                toast("تعذر تحديد الموقع. تأكد من تشغيل GPS وخدمات Google.")
            }
        } catch (_: SecurityException) {
            toast("اسمح بإذن الموقع الدقيق من إعدادات التطبيق")
        } catch (_: Exception) {
            toast("تعذر تحديد موقعك؛ تأكد من تشغيل GPS")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (grantResults.isEmpty() || grantResults[0] != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            toast("لم يتم منح الإذن؛ لم يتم تنفيذ العملية")
            return
        }
        when (requestCode) {
            chatVoicePermissionRequest -> {
                val chatId = activeChatId ?: return
                val recipient = activeChatRecipient ?: return
                val button = activeChatMicButton ?: TextView(this)
                startChatVoiceRecording(chatId, recipient, button)
            }
            callPermissionRequest -> {
                val targetUid = pendingCallTargetUid ?: return
                val targetName = pendingCallTargetName
                pendingCallTargetUid = null
                beginOutgoingAudioCall(targetUid, targetName)
            }
            incomingCallPermissionRequest -> {
                val callId = pendingIncomingCallId ?: return
                pendingIncomingCallId = null
                val callerUid = pendingIncomingCallerUid ?: return
                pendingIncomingCallerUid = null
                acceptIncomingAudioCall(callId, callerUid, pendingIncomingCallName)
            }
            chatLocationPermissionRequest -> {
                if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    sendCurrentLocation()
                } else {
                    toast("لازم تسمح بالموقع الدقيق، مش التقريبي، عشان نحدد مكانك صح")
                }
            }
        }
    }


    private fun writeCallLog(callId: String, call: com.google.firebase.firestore.DocumentSnapshot, peerUid: String) {
        val currentUid = auth.currentUser?.uid ?: return
        val callerUid = call.getString("callerUid") ?: return
        val calleeUid = call.getString("calleeUid") ?: return
        // الكاتب الوحيد للسجل هو المتصل؛ الطرف الآخر يقرأ نفس المستند ولا ينشئ نسخة متعارضة.
        if (currentUid != callerUid || peerUid != calleeUid) return
        val chatId = listOf(callerUid, calleeUid).sorted().joinToString("_")
        val status = call.getString("status") ?: "ringing"
        val acceptedAt = call.getLong("acceptedAtMillis") ?: 0L
        val endedAt = call.getLong("endedAtMillis") ?: 0L
        val duration = if (acceptedAt > 0L) (((if (endedAt > 0L) endedAt else System.currentTimeMillis()) - acceptedAt) / 1000L).coerceAtLeast(0L) else 0L
        val label = when (status) {
            "ringing" -> "مكالمة صادرة — جارٍ الاتصال"
            "accepted" -> "مكالمة متصلة"
            "rejected" -> "مكالمة مرفوضة"
            "missed" -> "لم يتم الرد"
            "ended" -> if (acceptedAt > 0L) "انتهت المكالمة" else "لم يتم الرد"
            else -> "مكالمة"
        }
        val chatRef = db.collection("chats").document(chatId)
        chatRef.set(mapOf(
            "participantUids" to listOf(callerUid, calleeUid).sorted(),
            "lastMessage" to label,
            "lastMessageAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "lastSenderUid" to currentUid
        ), com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener {
                val messageRef = chatRef.collection("messages").document("call_$callId")
                messageRef.get().addOnSuccessListener { existing ->
                    val updates = mapOf(
                        "text" to label,
                        "callStatus" to status,
                        "callDurationSeconds" to duration
                    )
                    if (existing.exists()) {
                        messageRef.update(updates)
                    } else {
                        val message = hashMapOf<String, Any>(
                            "senderUid" to callerUid,
                            "recipientUid" to calleeUid,
                            "text" to label,
                            "mediaType" to "call",
                            "callId" to callId,
                            "callStatus" to status,
                            "callDurationSeconds" to duration,
                            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                        )
                        messageRef.set(message)
                    }
                }.addOnFailureListener { error ->
                    android.util.Log.e("DOOSHAT_CALL_LOG", "Could not check call record", error)
                }
            }
            .addOnFailureListener { error ->
                android.util.Log.e("DOOSHAT_CALL_LOG", "Could not update chat summary", error)
            }
    }

    private fun observeCallForChatLog(callId: String, peerUid: String) {
        activeCallLogListener?.remove()
        activeCallLogListener = db.collection("calls").document(callId).addSnapshotListener { call, error ->
            if (error == null && call != null && call.exists()) {
                writeCallLog(callId, call, peerUid)
                when (call.getString("status")) {
                    "accepted", "ended", "missed", "rejected" -> stopCallTone()
                }
                val currentCallStatus = call.getString("status")
                if (currentCallStatus == "missed" || currentCallStatus == "rejected" || currentCallStatus == "ended") activeCallDialog?.dismiss()
            }
        }
        handler.postDelayed({
            db.collection("calls").document(callId).get().addOnSuccessListener { call ->
                if (call.getString("status") == "ringing") {
                    db.collection("calls").document(callId).update(mapOf(
                        "status" to "missed", "endedAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ))
                    stopCallTone()
                }
            }
        }, 35000L)
    }

    private fun startCallTone(incoming: Boolean) {
        stopCallTone()
        if (!getSharedPreferences("dooshat_sound_settings", MODE_PRIVATE).getBoolean("enabled", true)) return
        val toneType = if (incoming) android.media.ToneGenerator.TONE_SUP_RINGTONE else android.media.ToneGenerator.TONE_SUP_CALL_WAITING
        callToneGenerator = android.media.ToneGenerator(android.media.AudioManager.STREAM_RING, 80)
        val pulse = object : Runnable {
            override fun run() {
                val generator = callToneGenerator ?: return
                generator.startTone(toneType, 1800)
                callToneRunnable = this
                handler.postDelayed(this, 3000L)
            }
        }
        callToneRunnable = pulse
        handler.post(pulse)
    }

    private fun stopCallTone() {
        callToneRunnable?.let { handler.removeCallbacks(it) }
        callToneRunnable = null
        try { callToneGenerator?.stopTone(); callToneGenerator?.release() } catch (_: Exception) {}
        callToneGenerator = null
    }

    private fun requestAudioCall(targetUid: String, targetName: String) {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            pendingCallTargetUid = targetUid
            pendingCallTargetName = targetName
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), callPermissionRequest)
            return
        }
        beginOutgoingAudioCall(targetUid, targetName)
    }

    private fun createAudioCallManager(): AudioCallManager? {
        val current = auth.currentUser ?: return null
        activeCallManager?.release()
        return AudioCallManager(this, db, current.uid) { status ->
            runOnUiThread {
                activeCallStatusText?.text = status
                if (status == "المكالمة متصلة" || status == "انتهت المكالمة" || status == "الطرف الآخر رفض المكالمة") stopCallTone()
                if (status == "انتهت المكالمة" || status == "الطرف الآخر رفض المكالمة") {
                    handler.postDelayed({
                        activeCallDialog?.dismiss()
                        activeCallDialog = null
                        activeCallManager = null
                        activeCallStatusText = null
                    }, 1200)
                }
            }
        }.also { activeCallManager = it }
    }

    private fun showActiveAudioCallDialog(title: String, otherUid: String, otherName: String) {
        callMuted = false
        callSpeakerEnabled = true
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(34), dp(26), dp(28))
            setBackgroundColor(C.bg)
        }
        page.addView(txt("DOOSHAT", 19f, C.blue, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.16f
        }, LinearLayout.LayoutParams(-1, dp(44)))
        page.addView(txt("مكالمة صوتية", 14f, C.silver).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(34)))
        page.addView(friendAvatar(otherUid, 148) { }, LinearLayout.LayoutParams(dp(160), dp(160)).apply {
            gravity = Gravity.CENTER
            topMargin = dp(34)
            bottomMargin = dp(22)
        })
        page.addView(txt(otherName, 25f, C.white, true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(48)))
        val status = txt("جاري الاتصال...", 15f, C.silver, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, dp(24))
        }
        activeCallStatusText = status
        page.addView(status, LinearLayout.LayoutParams(-1, dp(48)))
        val spacer = View(this)
        page.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        lateinit var mute: View
        mute = action("🎙\nكتم") {
            callMuted = !callMuted
            activeCallManager?.setMuted(callMuted)
            (mute as? TextView)?.text = if (callMuted) "🔇\nإلغاء الكتم" else "🎙\nكتم"
        }
        lateinit var speaker: View
        speaker = action("🔊\nالسماعة") {
            callSpeakerEnabled = !callSpeakerEnabled
            activeCallManager?.setSpeakerEnabled(callSpeakerEnabled)
            (speaker as? TextView)?.text = if (callSpeakerEnabled) "🔊\nالسماعة" else "📞\nسماعة الأذن"
        }
        val end = action("📵\nإنهاء") {
            val callDialog = activeCallDialog
            activeCallManager?.endCall()
            activeCallManager = null
            activeCallDialog = null
            activeCallStatusText = null
            callDialog?.dismiss()
        }
        listOf(mute, speaker, end).forEachIndexed { index, view ->
            controls.addView(view, LinearLayout.LayoutParams(0, dp(76), 1f).apply {
                if (index > 0) marginStart = dp(8)
                if (index < 2) marginEnd = dp(8)
            })
        }
        page.addView(controls, LinearLayout.LayoutParams(-1, dp(80)))
        page.addView(txt(title, 11f, C.muted).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, 0)
        }, LinearLayout.LayoutParams(-1, dp(30)))
        val dialog = android.app.AlertDialog.Builder(this).setView(page).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.setLayout(-1, -1)
        }
        dialog.setOnCancelListener {
            activeCallManager?.endCall()
            activeCallManager = null
            activeCallDialog = null
            activeCallStatusText = null
        }
        dialog.setCancelable(false)
        activeCallDialog = dialog
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(-1, -1)
    }

    private fun beginOutgoingAudioCall(targetUid: String, targetName: String) {
        if (activeCallManager != null) {
            toast("أنهِ المكالمة الحالية أولاً")
            return
        }
        val manager = createAudioCallManager() ?: run { toast("سجّل الدخول أولاً"); return }
        showActiveAudioCallDialog("مكالمة صوتية مع $targetName", targetUid, targetName)
        manager.startCall(targetUid) { success, message ->
            runOnUiThread {
                if (!success) {
                    toast(message ?: "تعذر بدء المكالمة")
                    activeCallDialog?.dismiss()
                    activeCallDialog = null
                    activeCallManager?.release()
                    activeCallManager = null
                    activeCallStatusText = null
                } else {
                    activeCallStatusText?.text = "بيرن عند $targetName..."
                    val callId = message.orEmpty()
                    if (callId.isNotBlank()) {
                        observeCallForChatLog(callId, targetUid)
                        startCallTone(false)
                    }
                }
            }
        }
    }

    private fun startIncomingCallListener() {
        if (incomingCallsListener != null) return
        val currentUid = auth.currentUser?.uid ?: return
        incomingCallsListener = db.collection("calls")
            .whereEqualTo("calleeUid", currentUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null || isFinishing || isDestroyed) return@addSnapshotListener
                snapshot.documentChanges.forEach { change ->
                    if (change.type != com.google.firebase.firestore.DocumentChange.Type.ADDED) return@forEach
                    val call = change.document
                    if (call.getString("status") != "ringing") return@forEach
                    if (!shownIncomingCallIds.add(call.id)) return@forEach
                    val callerUid = call.getString("callerUid") ?: return@forEach
                    observeCallForChatLog(call.id, callerUid)
                    startCallTone(true)
                    db.collection("users").document(callerUid).get().addOnSuccessListener { profile ->
                        if (isFinishing || isDestroyed || activeCallManager != null) return@addOnSuccessListener
                        val callerName = profile.getString("displayName") ?: "مستخدم DOOSHAT"
                        showIncomingAudioCallDialog(call.id, callerUid, callerName)
                    }
                }
            }
    }

    private fun showIncomingAudioCallDialog(callId: String, callerUid: String, callerName: String) {
        if (activeCallDialog?.isShowing == true || activeCallManager != null) return
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(26), dp(30), dp(26), dp(26))
            setBackgroundColor(C.bg)
        }
        page.addView(txt("DOOSHAT", 20f, C.blue, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, dp(48)))
        page.addView(txt("مكالمة صوتية واردة", 17f, C.white, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, dp(54)))
        page.addView(friendAvatar(callerUid, 150) { }, LinearLayout.LayoutParams(dp(162), dp(162)).apply {
            gravity = Gravity.CENTER
            topMargin = dp(24)
            bottomMargin = dp(20)
        })
        page.addView(txt(callerName, 25f, C.white, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, dp(50)))
        page.addView(txt("بيتصل بيك دلوقتي...", 14f, C.silver).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, dp(42)))
        val spacer = View(this)
        page.addView(spacer, LinearLayout.LayoutParams(1, 0, 1f))
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val answer = action("📞\nرد") { }
        val reject = action("✕\nرفض") { }
        buttons.addView(answer, LinearLayout.LayoutParams(0, dp(72), 1f).apply { marginEnd = dp(10) })
        buttons.addView(reject, LinearLayout.LayoutParams(0, dp(72), 1f).apply { marginStart = dp(10) })
        page.addView(buttons, LinearLayout.LayoutParams(-1, dp(76)))
        val dialog = android.app.AlertDialog.Builder(this).setView(page).create()
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            dialog.window?.setLayout(-1, -1)
        }
        answer.setOnClickListener {
            dialog.dismiss()
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                pendingIncomingCallId = callId
                pendingIncomingCallName = callerName
                pendingIncomingCallerUid = callerUid
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), incomingCallPermissionRequest)
                return@setOnClickListener
            }
            acceptIncomingAudioCall(callId, callerUid, callerName)
        }
        reject.setOnClickListener {
            db.collection("calls").document(callId).update(
                mapOf("status" to "rejected", "endedAtMillis" to System.currentTimeMillis(),
                    "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())
            )
            stopCallTone()
            shownIncomingCallIds.remove(callId)
            dialog.dismiss()
        }
        dialog.setOnCancelListener { shownIncomingCallIds.remove(callId) }
        dialog.setCancelable(true)
        activeCallDialog = dialog
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(-1, -1)
    }

    private var pendingIncomingCallId: String? = null
    private var pendingIncomingCallName: String = "صديقك"
    private var pendingIncomingCallerUid: String? = null
    private val incomingCallPermissionRequest = 4116

    private fun acceptIncomingAudioCall(callId: String, callerUid: String, callerName: String) {
        if (activeCallManager != null) return
        val manager = createAudioCallManager() ?: return
        showActiveAudioCallDialog("مكالمة صوتية من $callerName", callerUid, callerName)
        manager.acceptCall(callId) { success, message ->
            runOnUiThread {
                if (!success) {
                    toast(message ?: "تعذر قبول المكالمة")
                    activeCallDialog?.dismiss()
                    activeCallDialog = null
                    activeCallManager?.release()
                    activeCallManager = null
                    activeCallStatusText = null
                }
            }
        }
    }

    private fun openChat(otherUid: String, rememberCurrent: Boolean = true) {
        val current = auth.currentUser ?: run { loginScreen(); return }
        if (current.uid == otherUid) { toast("لا يمكنك مراسلة نفسك"); return }
        val chatId = listOf(current.uid, otherUid).sorted().joinToString("_")
        val root = FrameLayout(this).apply {
            tag = "dooshat_private_chat:" + chatId
            setBackgroundColor(chatTheme(chatId).background)
        }
        val wallpaper = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.88f
            setBackgroundColor(chatTheme(chatId).background)
            contentDescription = "خلفية المحادثة"
        }
        root.addView(wallpaper, FrameLayout.LayoutParams(-1, -1))
        chatWallpaperUrl(getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).getInt(chatId, 0))?.let {
            loadChatWallpaper(wallpaper, it)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(16), dp(14), dp(12))
            setBackgroundColor(Color.TRANSPARENT)
        }
        val otherName = txt("مستخدم DOOSHAT", 16f, C.white, true)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = shape(C.panel, C.panel, 0)
        }
        header.addView(topIcon("‹") { privateMessagesScreen() })
        header.addView(iconAction("ic_settings", "إعدادات المحادثة") { chatSettingsDialog(chatId, false) },
            LinearLayout.LayoutParams(dp(44), dp(42)).apply { marginEnd = dp(4) })
        header.addView(iconAction("ic_phone_call", "اتصال صوتي") { requestAudioCall(otherUid, otherName.text.toString()) },
            LinearLayout.LayoutParams(dp(44), dp(42)).apply { marginEnd = dp(6) })
        header.addView(friendAvatar(otherUid, 44) { },
            LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(9) })
        val headerInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val otherStatus = txt("غير متصل", 11f, C.muted)
        headerInfo.addView(otherName)
        headerInfo.addView(otherStatus)
        header.addView(headerInfo, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(header)
        db.collection("users").document(otherUid).addSnapshotListener { profile, _ ->
            if (profile != null && profile.exists()) {
                otherName.text = profile.getString("displayName") ?: "مستخدم DOOSHAT"
                otherStatus.text = "● " + presenceLabel(profile)
                otherStatus.setTextColor(if (isRecentlyOnline(profile)) 0xFF20C76A.toInt() else 0xFFE05252.toInt())
            }
        }
        val messages = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.TRANSPARENT); addView(messages) }
        val chatArea = FrameLayout(this).apply { setBackgroundColor(Color.TRANSPARENT) }
        chatArea.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        content.addView(chatArea, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12) })
        activeChatId = chatId
        activeChatRecipient = otherUid
        activeChatIsGroup = false
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(5), dp(7), dp(5))
            background = GradientDrawable().apply {
                setColor(0xFFF1F4FA.toInt())
                cornerRadius = dp(34).toFloat()
                setStroke(dp(1), 0xFFDCE5F2.toInt())
            }
            elevation = dp(3).toFloat()
        }
        val emojiButton = TextView(this).apply {
            text = "☺"; textSize = 27f; gravity = Gravity.CENTER
            setTextColor(0xFF173B69.toInt())
        }
        composer.addView(emojiButton, LinearLayout.LayoutParams(dp(42), dp(46)))
        val input = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اكتب رسالة..."
            setTextColor(0xFF18365F.toInt()); setHintTextColor(0xFF8998B1.toInt()); textSize = 16f
            background = null
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setPadding(dp(8), 0, dp(5), 0)
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) {
                    val message = text.toString().trim()
                    if (message.isNotEmpty()) sendChatPayload(chatId, otherUid, message, emptyMap()) { setText("") }
                    true
                } else false
            }
        }
        emojiButton.setOnClickListener {
            val open = emojiButton.tag as? android.widget.PopupWindow
            if (open?.isShowing == true) {
                open.dismiss()
                emojiButton.tag = null
            } else {
                emojiButton.tag = showChatEmojiBar(input)
            }
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(46), 1f))
        val attachButton = iconImage("ic_share", 25, 0xFF173B69.toInt()).apply {
            setPadding(dp(7), dp(7), dp(7), dp(7))
            setOnClickListener { showChatAttachmentMenu(chatId, otherUid) }
        }
        composer.addView(attachButton, LinearLayout.LayoutParams(dp(42), dp(46)))
        val cameraButton = iconImage("ic_camera", 25, 0xFF173B69.toInt()).apply {
            setPadding(dp(7), dp(7), dp(7), dp(7))
            setOnClickListener { showChatAttachmentMenu(chatId, otherUid) }
        }
        composer.addView(cameraButton, LinearLayout.LayoutParams(dp(42), dp(46)))
        val composerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        composerRow.addView(composer, LinearLayout.LayoutParams(0, dp(58), 1f))
        lateinit var micButton: View
        micButton = TextView(this).apply {
            text = "🎙"; textSize = 25f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(0xFF238CF0.toInt())
                shape = GradientDrawable.OVAL
            }
            elevation = dp(4).toFloat()
            setOnClickListener {
                val label = micButton as TextView
                if (voiceRecorder == null) startChatVoiceRecording(chatId, otherUid, label)
                else stopChatVoiceRecording(chatId, otherUid, label)
            }
        }
        activeChatMicButton = micButton as TextView
        composerRow.addView(micButton, LinearLayout.LayoutParams(dp(58), dp(58)).apply { marginStart = dp(8) })
        activeChatComposerRow = composerRow
        (micButton as TextView).setOnTouchListener { view, event ->
            val label = view as TextView
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    voiceTouchDownX = event.rawX
                    voiceHoldTriggered = false
                    voiceDeleteArmed = false
                    voiceHoldRunnable?.let { handler.removeCallbacks(it) }
                    val hold = Runnable {
                        if (voiceRecorder == null) {
                            voiceHoldTriggered = true
                            startChatVoiceRecording(chatId, otherUid, label)
                        }
                    }
                    voiceHoldRunnable = hold
                    handler.postDelayed(hold, 260L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (voiceRecorder != null) {
                        val dx = event.rawX - voiceTouchDownX
                        val armed = dx < -dp(70)
                        if (armed != voiceDeleteArmed) {
                            voiceDeleteArmed = armed
                            activeChatRecordingCancelView?.let { view ->
                                view.visibility = View.VISIBLE
                                view.alpha = if (armed) 1f else .55f
                                (view as? TextView)?.setShadowLayer(if (armed) dp(12).toFloat() else 0f, 0f, 0f, 0xFFFF3030.toInt())
                            }
                            activeChatRecordingBar?.background = shape(
                                if (armed) 0xFFFFE3E3.toInt() else if (C.darkMode) 0xFF263449.toInt() else 0xFFEAF5EF.toInt(),
                                if (armed) 0xFFFF3030.toInt() else if (C.darkMode) 0xFF355C7D.toInt() else 0xFFC8E5D5.toInt(), 1)
                            activeChatRecordingTime?.text = if (armed) "احذف" else String.format(java.util.Locale.US, "%02d:%02d",
                                ((android.os.SystemClock.elapsedRealtime() - voiceRecordingStartedAt) / 1000L) / 60,
                                ((android.os.SystemClock.elapsedRealtime() - voiceRecordingStartedAt) / 1000L) % 60)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    voiceHoldRunnable?.let { handler.removeCallbacks(it) }
                    voiceHoldRunnable = null
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL && voiceRecorder != null) {
                        cancelChatVoiceRecording(label)
                    } else if (voiceRecorder != null && voiceDeleteArmed) {
                        cancelChatVoiceRecording(label)
                    } else if (voiceHoldTriggered) {
                        if (voiceDeleteArmed) cancelChatVoiceRecording(label)
                        else if (voiceRecorder != null) stopChatVoiceRecording(chatId, otherUid, label)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP) {
                        if (voiceRecorder == null) startChatVoiceRecording(chatId, otherUid, label)
                        else stopChatVoiceRecording(chatId, otherUid, label)
                    }
                    true
                }
                else -> true
            }
        }
        content.addView(createVoiceRecordingBar(), LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        content.addView(composerRow, LinearLayout.LayoutParams(-1, dp(64)).apply { topMargin = dp(4) })
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val hasText = !s.isNullOrBlank()
                attachButton.visibility = if (hasText) View.GONE else View.VISIBLE
                cameraButton.visibility = if (hasText) View.GONE else View.VISIBLE
                micButton.visibility = if (hasText) View.GONE else View.VISIBLE
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        root.addView(content, FrameLayout.LayoutParams(-1, -1))
        showScreen(root, rememberCurrent)
        val chatRef = db.collection("chats").document(chatId)
        // جهّز مستند المحادثة أولاً، ثم ابدأ الاستماع للرسائل بعد نجاح الكتابة.
        chatRef.set(mapOf(
            "participantUids" to listOf(current.uid, otherUid).sorted(),
            "lastMessage" to "",
            "lastMessageAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "lastSenderUid" to current.uid
        ), com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener {
                var initialMessageSnapshot = true
                chatRef.collection("messages")
                    .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.ASCENDING)
                    .limit(200).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snapshot, error ->
                        if (snapshot != null) {
                            if (initialMessageSnapshot) initialMessageSnapshot = false
                            else if (snapshot.documentChanges.any { change ->
                                change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED &&
                                    change.document.getString("senderUid") != current.uid &&
                                    change.document.getString("mediaType") != "call"
                            }) playUiSound("receive")
                        }
                        messages.removeAllViews()
                        if (error != null) {
                            messages.addView(txt("تعذر تحميل المحادثة: ${error.localizedMessage ?: error.message ?: "خطأ غير معروف"}", 13f, C.muted))
                            return@addSnapshotListener
                        }
                if (snapshot == null || snapshot.isEmpty) {
                    messages.addView(txt("ابدأ المحادثة برسالة لطيفة.", 13f, C.muted))
                } else {
                    snapshot.documents.forEach { item ->
                        val hiddenFor = item.get("deletedFor") as? List<*>
                        if (hiddenFor?.contains(current.uid) == true) return@forEach
                        if (item.getString("recipientUid") == current.uid &&
                            !((item.get("readBy") as? List<*>)?.contains(current.uid) ?: false)) {
                            item.reference.update("readBy",
                                com.google.firebase.firestore.FieldValue.arrayUnion(current.uid))
                        }
                        val mine = item.getString("senderUid") == current.uid
                        val bubble = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(15), dp(11), dp(15), dp(9))
                            val theme = chatTheme(chatId)
                            val bubbleColor = if (mine) theme.mine else if (!C.darkMode && getSharedPreferences("dooshat_chat_themes", MODE_PRIVATE).getInt(chatId, 0) == 0) 0xFFE1E4E8.toInt() else theme.theirs
                            background = shape(bubbleColor, bubbleColor, 0)
                            if (item.getBoolean("deleted") == true) {
                                addView(txt("🚫 تم حذف هذه الرسالة", 13f, C.muted))
                            } else {
                                when (item.getString("mediaType")) {
                                    "image" -> {
                                        decodeProfileImage(item.getString("imageData"))?.let { bitmap ->
                                            val preview = ImageView(this@MainActivity).apply { setImageBitmap(bitmap); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER }
                                            addView(preview, LinearLayout.LayoutParams(dp(220), dp(220)))
                                            preview.setOnClickListener {
                                                val imageDialog = ImageView(this@MainActivity).apply { setImageBitmap(bitmap); adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER }
                                                android.app.AlertDialog.Builder(this@MainActivity).setView(imageDialog).setPositiveButton("إغلاق", null).show()
                                            }
                                        }
                                    }
                                    "audio" -> addChatAudioBubble(this, item.getString("audioData"), theme.text)
                                    "call" -> {
                                        val callStatus = item.getString("callStatus") ?: "ended"
                                        val seconds = item.getLong("callDurationSeconds") ?: 0L
                                        val durationText = if (seconds > 0L) String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60) else ""
                                        val direction = if (mine) "outgoing" else "incoming"
                                        val callLabel = when (callStatus) {
                                            "ringing" -> if (direction == "outgoing") "📞 مكالمة صادرة..." else "📲 مكالمة واردة"
                                            "accepted" -> "📞 مكالمة متصلة"
                                            "rejected" -> "📵 مكالمة مرفوضة"
                                            "missed" -> if (direction == "outgoing") "📞 لم يتم الرد" else "📵 مكالمة فائتة"
                                            else -> if (seconds > 0L) "📞 انتهت المكالمة" else "📵 لم يتم الرد"
                                        }
                                        addView(txt(callLabel + if (durationText.isNotBlank()) "\\nالمدة $durationText" else "", 14f,
                                            if (callStatus == "missed" || callStatus == "rejected") 0xFFE05252.toInt() else theme.text, true))
                                    }
                                    "file" -> addView(action("📎 ${item.getString("fileName") ?: "ملف مرفق"}") {
                                        openChatFile(item.getString("fileData"), item.getString("fileName"), item.getString("mimeType"))
                                    })
                                    "contact" -> addView(txt("👤 ${item.getString("contactName") ?: "جهة اتصال"}\n${item.getString("contactPhone") ?: ""}", 14f, theme.text))
                                    "location" -> addView(action("📍 عرض الموقع على الخريطة") {
                                        val lat = item.getDouble("latitude"); val lon = item.getDouble("longitude")
                                        if (lat != null && lon != null) try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$lat,$lon?q=$lat,$lon"))) } catch (_: Exception) { toast("لا يوجد تطبيق خرائط") }
                                    })
                                    else -> addView(txt(item.getString("text") ?: "", 14f, theme.text).apply { maxWidth = dp(250) })
                                }
                            }
                            val recipientUid = item.getString("recipientUid")
                            val delivered = !recipientUid.isNullOrBlank() &&
                                ((item.get("deliveredTo") as? List<*>)?.contains(recipientUid) ?: false)
                            val read = !recipientUid.isNullOrBlank() &&
                                ((item.get("readBy") as? List<*>)?.contains(recipientUid) ?: false)
                            val pendingWrite = item.metadata.hasPendingWrites()
                            val receipt = if (mine && !recipientUid.isNullOrBlank()) {
                                when {
                                    pendingWrite -> "  ◷"
                                    read -> "  ✓✓"
                                    delivered -> "  ✓✓"
                                    else -> "  ✓"
                                }
                            } else ""
                            addView(txt(formatChatTime(item.getTimestamp("createdAt")) + receipt, 10f,
                                if (mine && read) 0xFF2196F3.toInt() else 0xFF718096.toInt()).apply {
                                gravity = Gravity.END
                                setPadding(0, dp(4), 0, 0)
                            })
                        }
                        if (mine && item.getBoolean("deleted") != true) {
                            bubble.setOnLongClickListener {
                                android.app.AlertDialog.Builder(this)
                                    .setTitle("حذف الرسالة")
                                    .setMessage("هل تريد حذف هذه الرسالة لدى الطرفين؟ سيظهر للطرف الآخر أنها حُذفت دون عرض محتواها.")
                                    .setNegativeButton("إلغاء", null)
                                    .setPositiveButton("حذف لدى الجميع") { _, _ ->
                                        val messageRef = db.collection("chats").document(chatId).collection("messages").document(item.id)
                                        messageRef.update(mapOf(
                                            "deleted" to true,
                                            "text" to "",
                                            "deletedFor" to com.google.firebase.firestore.FieldValue.arrayUnion(current.uid),
                                            "imageData" to com.google.firebase.firestore.FieldValue.delete(),
                                            "audioData" to com.google.firebase.firestore.FieldValue.delete(),
                                            "fileData" to com.google.firebase.firestore.FieldValue.delete(),
                                            "fileName" to com.google.firebase.firestore.FieldValue.delete(),
                                            "mimeType" to com.google.firebase.firestore.FieldValue.delete(),
                                            "contactName" to com.google.firebase.firestore.FieldValue.delete(),
                                            "contactPhone" to com.google.firebase.firestore.FieldValue.delete(),
                                            "latitude" to com.google.firebase.firestore.FieldValue.delete(),
                                            "longitude" to com.google.firebase.firestore.FieldValue.delete(),
                                            "mediaType" to com.google.firebase.firestore.FieldValue.delete()
                                        )).addOnSuccessListener {
                                            db.collection("chats").document(chatId).update(
                                                mapOf("lastMessage" to "تم حذف رسالة",
                                                    "lastMessageAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                                                    "lastSenderUid" to current.uid)
                                            )
                                            toast("اختفت الرسالة من عندك، وظهر إشعار الحذف للطرف الآخر")
                                        }.addOnFailureListener { e ->
                                            showChatSendDiagnostic("تعذر حذف الرسالة", "chats/$chatId/messages", "delete", e)
                                        }
                                    }.show()
                                true
                            }
                        }
                        val params = LinearLayout.LayoutParams(-1, -2).apply {
                            bottomMargin = dp(7)
                            marginStart = if (mine) dp(34) else 0
                            marginEnd = if (mine) 0 else dp(34)
                        }
                        val messageRow = LinearLayout(this).apply {
                             orientation = LinearLayout.HORIZONTAL
                             gravity = if (mine) Gravity.END else Gravity.START
                         }
                         messageRow.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply {
                             bottomMargin = dp(2)
                             marginStart = if (mine) dp(34) else 0
                             marginEnd = if (mine) 0 else dp(34)
                         })
                         messages.addView(messageRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
                    }
                    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
                }
            }
            }
            .addOnFailureListener { e ->
                messages.removeAllViews()
                messages.addView(txt("تعذر تهيئة المحادثة: ${e.localizedMessage ?: e.message ?: "راجع صلاحيات Firestore"}", 13f, C.muted))
            }
    }

    private fun sendFriendRequest(recipientUid: String, onUpdated: (() -> Unit)? = null) {
        val sender = auth.currentUser ?: run { loginScreen(); return }
        if (sender.uid == recipientUid) { toast("مينفعش تضيف نفسك"); return }
        val requestId = "${sender.uid}_${recipientUid}"
        val ref = db.collection("friendRequests").document(requestId)
        ref.get().addOnSuccessListener { existing ->
            if (existing.exists()) {
                toast("يوجد طلب سابق بينكما")
                onUpdated?.invoke()
            } else {
                val data = hashMapOf<String, Any>(
                    "senderUid" to sender.uid,
                    "recipientUid" to recipientUid,
                    "status" to "pending",
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
                ref.set(data).addOnSuccessListener {
                    sendFriendPushNotificationViaAppsScript(sender, requestId, "friend_request")
                    toast("تم إرسال طلب الصداقة")
                    onUpdated?.invoke()
                }.addOnFailureListener { toast("تعذر إرسال الطلب. يلزم تحديث قواعد Firestore") }
            }
        }.addOnFailureListener { toast("تعذر التحقق من الطلب السابق") }
    }

    private fun loadFriendRequests(uid: String, results: LinearLayout, mode: String) {
        results.removeAllViews()
        val queries: List<com.google.firebase.firestore.Query> = when (mode) {
            "incoming" -> listOf(db.collection("friendRequests").whereEqualTo("recipientUid", uid))
            "outgoing" -> listOf(db.collection("friendRequests").whereEqualTo("senderUid", uid))
            else -> listOf(
                db.collection("friendRequests").whereEqualTo("senderUid", uid),
                db.collection("friendRequests").whereEqualTo("recipientUid", uid)
            )
        }
        val collected = mutableListOf<com.google.firebase.firestore.DocumentSnapshot>()
        var finished = 0
        queries.forEach { query ->
            query.limit(50).get().addOnSuccessListener { snapshot ->
                collected.addAll(snapshot.documents.filter { request ->
                    val expected = if (mode == "friends") "accepted" else "pending"
                    request.getString("status") == expected
                })
                finished++
                if (finished == queries.size) {
                    val docs = collected.distinctBy { it.id }
                    if (docs.isEmpty()) {
                        results.addView(txt(when (mode) {
                            "incoming" -> "مفيش طلبات صداقة واردة حاليًا."
                            "outgoing" -> "مفيش طلبات صداقة مرسلة."
                            else -> "قائمة أصدقائك لسه فاضية."
                        }, 13f, C.muted))
                    } else {
                        docs.forEach { request ->
                            val senderUid = request.getString("senderUid") ?: return@forEach
                            val recipientUid = request.getString("recipientUid") ?: return@forEach
                            val otherUid = if (senderUid == uid) recipientUid else senderUid
                            db.collection("users").document(otherUid).get().addOnSuccessListener { profile ->
                                if (!profile.exists()) return@addOnSuccessListener
                                val name = profile.getString("displayName") ?: "مستخدم DOOSHAT"
                                val username = profile.getString("username") ?: ""
                                when (mode) {
                                    "incoming" -> results.addView(friendUserRow(name, username, "قبول الطلب", {
                                        request.reference.update("status", "accepted", "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                                            .addOnSuccessListener {
                                                auth.currentUser?.let { sendFriendPushNotificationViaAppsScript(it, request.id, "friend_accepted") }
                                                toast("تم قبول طلب الصداقة"); loadFriendRequests(uid, results, mode)
                                            }
                                            .addOnFailureListener { toast("تعذر قبول الطلب. راجع قواعد Firestore") }
                                    }, otherUid))
                                    "outgoing" -> results.addView(friendUserRow(name, username, "طلب مُرسل", null, otherUid))
                                    else -> results.addView(friendUserRow(name, username, "صديق", null, otherUid))
                                }
                            }
                        }
                    }
                }
            }.addOnFailureListener {
                results.addView(txt("تعذر تحميل القائمة. يلزم نشر قواعد الصداقة في Firestore.", 13f, C.muted))
            }
        }
    }

    private fun friendUserRow(name: String, username: String, buttonText: String, click: (() -> Unit)?, uid: String = ""): View {
        val row = panel().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val avatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel); setStroke(dp(1), C.blue) }
            clipToOutline = true
        }
        row.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) })
        if (uid.isNotBlank()) db.collection("users").document(uid).get().addOnSuccessListener { profile ->
            if (profile.exists()) decodeProfileImage(profile.getString("photoData"))?.let { avatar.setImageBitmap(it) }
        }
        val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        details.addView(txt(name, 14f, C.white, true))
        details.addView(txt(if (username.isBlank()) "" else "@$username", 12f, C.muted))
        val onlineLine = txt("● غير متصل", 11f, 0xFFE05252.toInt())
        details.addView(onlineLine)
        if (uid.isNotBlank()) db.collection("users").document(uid).addSnapshotListener { profile, _ ->
            if (profile != null && profile.exists()) {
                val online = isRecentlyOnline(profile)
                onlineLine.text = if (online) "● متصل الآن" else "● ${presenceLabel(profile)}"
                onlineLine.setTextColor(if (online) 0xFF20C76A.toInt() else 0xFFE05252.toInt())
            }
        }
        details.setOnClickListener {
            db.collection("users").whereEqualTo("username", username).limit(1).get()
                .addOnSuccessListener { result -> result.documents.firstOrNull()?.let { profileScreen(it.id) } }
        }
        row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(action(buttonText) { click?.invoke() }, LinearLayout.LayoutParams(dp(112), dp(40)))
        return row
    }

    private fun blockedUsersScreen() {
        val current = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(18)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("المستخدمون المحظورون", 23f, C.white, true))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(list) }
        root.addView(pullToRefresh(scroll) {
            list.removeAllViews()
            db.collection("blocks").whereEqualTo("blockerUid", current.uid).get()
                .addOnSuccessListener { docs ->
                    if (docs.isEmpty) list.addView(txt("لا يوجد مستخدمون محظورون.", 14f, C.muted))
                    docs.documents.forEach { block ->
                        val target = block.getString("blockedUid") ?: return@forEach
                        db.collection("users").document(target).get().addOnSuccessListener { profile ->
                            val name = profile.getString("displayName") ?: "مستخدم"
                            list.addView(action("إلغاء حظر $name") {
                                block.reference.delete().addOnSuccessListener { toast("تم إلغاء الحظر"); blockedUsersScreen() }
                                    .addOnFailureListener { toast("تعذر إلغاء الحظر") }
                            }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
                        }
                    }
                }.addOnFailureListener { toast("تعذر تحديث القائمة") }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(action("رجوع للإعدادات") { settingsScreen() }, LinearLayout.LayoutParams(-1, dp(46)))
        showScreen(root)
        db.collection("blocks").whereEqualTo("blockerUid", current.uid).get()
            .addOnSuccessListener { docs ->
                if (docs.isEmpty) list.addView(txt("لا يوجد مستخدمون محظورون.", 14f, C.muted))
                docs.documents.forEach { block ->
                    val target = block.getString("blockedUid") ?: return@forEach
                    db.collection("users").document(target).get().addOnSuccessListener { profile ->
                        val name = profile.getString("displayName") ?: "مستخدم"
                        list.addView(action("إلغاء حظر $name") {
                            block.reference.delete().addOnSuccessListener { toast("تم إلغاء الحظر"); blockedUsersScreen() }
                                .addOnFailureListener { toast("تعذر إلغاء الحظر؛ راجع قواعد Firestore") }
                        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
                    }
                }
            }.addOnFailureListener { list.addView(txt("تعذر تحميل القائمة؛ تحقق من قواعد Firestore.", 13f, C.muted)) }
    }

    private fun addNotificationRow(list: LinearLayout, photoData: String?, message: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = shape(C.panel, 0xFFDDEFE4.toInt(), 1)
        }
        val avatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.bg) }
            clipToOutline = true
        }
        decodeProfileImage(photoData)?.let { avatar.setImageBitmap(it) }
        row.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) })
        row.addView(txt(message, 14f, C.white, true), LinearLayout.LayoutParams(0, -2, 1f))
        list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
    }

    private fun loadNotifications(list: LinearLayout, currentUid: String) {
        list.removeAllViews()
        db.collection("users").document(currentUid).collection("notifications")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(100).get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.isEmpty) {
                    list.addView(txt("مفيش إشعارات جديدة لحد دلوقتي.", 14f, C.muted).apply {
                        gravity = Gravity.CENTER; setPadding(dp(12), dp(28), dp(12), dp(28))
                    })
                    return@addOnSuccessListener
                }
                snapshot.documents.forEach { item ->
                    val senderUid = item.getString("senderUid").orEmpty()
                    // Ignore legacy/self-generated activity notifications in the inbox.
                    if (senderUid == currentUid) {
                        if (item.getBoolean("read") != true) item.reference.update("read", true)
                        return@forEach
                    }
                    val title = item.getString("title") ?: "إشعار جديد"
                    val body = item.getString("body").orEmpty()
                    val type = item.getString("type") ?: "general"
                    val targetId = item.getString("targetId").orEmpty()
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                        setPadding(dp(11), dp(10), dp(11), dp(10))
                        background = shape(C.panel, if (C.darkMode) 0xFF344B48.toInt() else 0xFFDDEFE4.toInt(), 1)
                        alpha = if (item.getBoolean("read") == true) 0.72f else 1f
                    }
                    val avatarFrame = FrameLayout(this).apply {
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.bg); setStroke(dp(1), C.blue) }
                        clipToOutline = true
                    }
                    val avatar = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
                    avatarFrame.addView(avatar, FrameLayout.LayoutParams(-1, -1))
                    val fallback = txt(title.take(1).ifBlank { "D" }, 17f, C.blue, true).apply { gravity = Gravity.CENTER }
                    avatarFrame.addView(fallback, FrameLayout.LayoutParams(-1, -1))
                    row.addView(avatarFrame, LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(10) })
                    val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                    column.addView(txt(title, 14f, C.white, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                    column.addView(txt(body, 12f, C.silver).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
                    row.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
                    list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
                    if (senderUid.isNotBlank()) db.collection("users").document(senderUid).get().addOnSuccessListener { profile ->
                        val bitmap = decodeProfileImage(profile.getString("photoData"))
                        if (bitmap != null) { avatar.setImageBitmap(bitmap); fallback.visibility = View.GONE }
                        else { fallback.text = (profile.getString("displayName") ?: title).take(1).uppercase() }
                    }
                    row.setOnClickListener {
                        item.reference.update("read", true)
                        when (type) {
                            "message" -> if (senderUid.isNotBlank()) openChat(senderUid)
                            "post_comment", "post_reaction" -> { home(); toast("افتح المنشور لعرض التفاعل أو التعليق") }
                            else -> if (senderUid.isNotBlank()) profileScreen(senderUid)
                        }
                    }
                }
            }
            .addOnFailureListener { error ->
                android.util.Log.e("DOOSHAT_NOTIFICATIONS", "Could not load notification feed", error)
                list.addView(txt("تعذر تحميل الإشعارات. حاول تحديث الصفحة.", 14f, C.muted))
            }
    }

    private fun notificationsScreen() {
        val current = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(18)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("الإشعارات", 23f, C.white, true))
        val notificationsAllowed = if (android.os.Build.VERSION.SDK_INT >= 33) {
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            (getSystemService(android.app.NotificationManager::class.java)?.areNotificationsEnabled() == true)
        }
        root.addView(txt(
            if (notificationsAllowed) "إشعارات الهاتف مفعّلة على هذا الجهاز."
            else "سيطلب DOOSHAT إذن إشعارات الهاتف تلقائيًا عند أول تسجيل أو إنشاء حساب. لو رفضت الإذن، يمكنك تفعيله من إعدادات الهاتف.",
            13f, C.silver
        ).apply { setPadding(0, dp(8), 0, dp(12)) })
        root.addView(action("فتح إعدادات إشعارات DOOSHAT على الهاتف") {
            try {
                val settingsIntent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                startActivity(settingsIntent)
            } catch (_: Exception) {
                try { startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
                catch (_: Exception) { toast("افتح إعدادات الهاتف ثم التطبيقات ثم DOOSHAT ثم الإشعارات") }
            }
        }, LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(10) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(list) }
        root.addView(pullToRefresh(scroll) { loadNotifications(list, current.uid) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(action("رجوع للرئيسية") { home() }, LinearLayout.LayoutParams(-1, dp(46)))
        showScreen(root)
        loadNotifications(list, current.uid)
    }

    private fun confirmBlockUser(targetUid: String, targetName: String) {
        val current = auth.currentUser ?: return
        android.app.AlertDialog.Builder(this).setTitle("حظر المستخدم")
            .setMessage("هل تريد حظر $targetName؟")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حظر") { _, _ ->
                db.collection("blocks").document("${current.uid}_$targetUid")
                    .set(hashMapOf("blockerUid" to current.uid, "blockedUid" to targetUid,
                        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
                    .addOnSuccessListener { toast("تم حظر المستخدم"); friendsScreen() }
                    .addOnFailureListener { toast("تعذر الحظر؛ تحقق من قواعد Firestore") }
            }.show()
    }

    private fun simpleSection(title: String, message: String) {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(20)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt(title, 24f, C.white, true)); root.addView(txt(message, 14f, C.silver).apply { setPadding(0, dp(12), 0, dp(20)) })
        root.addView(action("رجوع للرئيسية") { home() }, LinearLayout.LayoutParams(-1, dp(48))); showScreen(root)
    }

    private fun blurredPrivatePreview(encoded: String?): Bitmap? {
        val source = decodeProfileImage(encoded) ?: return null
        return try {
            val w = (source.width / 28).coerceAtLeast(1)
            val h = (source.height / 28).coerceAtLeast(1)
            Bitmap.createScaledBitmap(Bitmap.createScaledBitmap(source, w, h, true), source.width, source.height, false)
        } catch (_: Exception) { source }
    }

    private fun showPrivateProfileScreen(uid: String, doc: com.google.firebase.firestore.DocumentSnapshot) {
        val name = doc.getString("displayName") ?: "حساب خاص"
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(18))
            setBackgroundColor(C.bg)
        }
        root.addView(homeShortcut())
        val preview = FrameLayout(this).apply {
            background = shape(C.panel, C.panel, 0)
            clipToOutline = true
        }
        val cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            blurredPrivatePreview(doc.getString("coverData"))?.let { setImageBitmap(it) }
            setBackgroundColor(if (C.darkMode) 0xFF293B45.toInt() else 0xFFD7DED9.toInt())
        }
        preview.addView(cover, FrameLayout.LayoutParams(-1, dp(190)))
        val avatar = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel); setStroke(dp(4), C.bg) }
            clipToOutline = true
            blurredPrivatePreview(doc.getString("photoData"))?.let { setImageBitmap(it) }
        }
        preview.addView(avatar, FrameLayout.LayoutParams(dp(112), dp(112), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = dp(8) })
        val lock = TextView(this).apply {
            text = "🔒"
            textSize = 30f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xEFFFFFFF.toInt()) }
        }
        preview.addView(lock, FrameLayout.LayoutParams(dp(58), dp(58), Gravity.CENTER))
        root.addView(preview, LinearLayout.LayoutParams(-1, dp(310)).apply { bottomMargin = dp(14) })
        root.addView(txt(name, 23f, C.white, true).apply { gravity = Gravity.CENTER })
        root.addView(txt("هذا الحساب خاص 🔒", 17f, C.blue, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(4))
        })
        root.addView(txt("محتوى المنشورات والصور وصورة الغلاف مخفي. أرسل طلب صداقة وانتظر موافقة صاحب الحساب لمشاهدة الملف بالكامل.", 14f, C.silver).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(6), dp(8), dp(16))
        })
        val friendArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(friendArea, LinearLayout.LayoutParams(-1, -2))
        refreshFriendButton(uid, friendArea)
        root.addView(action("رجوع") { if (screenStack.isNotEmpty()) onBackPressed() else home() },
            LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(12) })
        showScreen(root)
    }

    // Facebook-style blue scalloped verification seal with a centered white check.
    private fun verificationMark(sizeDp: Int = 18): View {
        return object : View(this) {
            private val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF1877F2.toInt()
                style = android.graphics.Paint.Style.FILL
            }
            private val check = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 2.2f
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
            }
            override fun onDraw(canvas: android.graphics.Canvas) {
                super.onDraw(canvas)
                val cx = width / 2f
                val cy = height / 2f
                val radius = minOf(width, height) * 0.47f
                val path = android.graphics.Path()
                for (i in 0 until 24) {
                    val angle = Math.PI * 2.0 * i / 24.0 - Math.PI / 2.0
                    val r = radius * if (i % 2 == 0) 1f else 0.86f
                    val x = cx + (kotlin.math.cos(angle) * r).toFloat()
                    val y = cy + (kotlin.math.sin(angle) * r).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                canvas.drawPath(path, fill)
                val tick = android.graphics.Path().apply {
                    moveTo(cx - radius * 0.42f, cy + radius * 0.02f)
                    lineTo(cx - radius * 0.12f, cy + radius * 0.31f)
                    lineTo(cx + radius * 0.43f, cy - radius * 0.30f)
                }
                canvas.drawPath(tick, check)
            }
        }.apply {
            contentDescription = "حساب موثّق"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            layoutParams = ViewGroup.LayoutParams(dp(sizeDp), dp(sizeDp))
        }
    }

    private fun isVerifiedSuperAdmin(uid: String, onResult: (Boolean) -> Unit) {
        // The official DOOSHAT Super Admin is always verified; other accounts
        // receive the same badge only when explicitly approved from Admin Center.
        db.collection("admins").document(uid).get().addOnSuccessListener { admin ->
            val isSuperAdmin = admin.exists() && admin.getBoolean("active") == true &&
                admin.getString("role") == "super_admin"
            if (isSuperAdmin) {
                onResult(true)
            } else {
                db.collection("users").document(uid).get()
                    .addOnSuccessListener { user -> onResult(user.getBoolean("isVerified") == true) }
                    .addOnFailureListener { onResult(false) }
            }
        }.addOnFailureListener {
            db.collection("users").document(uid).get()
                .addOnSuccessListener { user -> onResult(user.getBoolean("isVerified") == true) }
                .addOnFailureListener { onResult(false) }
        }
    }

    private fun verifiedNameView(name: String, uid: String?, size: Float = 14f, color: Int = C.white): LinearLayout {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        line.addView(txt(name, size, color, true))
        if (!uid.isNullOrBlank()) isVerifiedSuperAdmin(uid) { verified ->
            if (verified) {
                line.addView(verificationMark(if (size >= 22f) 23 else if (size >= 15f) 19 else 17),
                    LinearLayout.LayoutParams(dp(if (size >= 22f) 23 else if (size >= 15f) 19 else 17),
                        dp(if (size >= 22f) 23 else if (size >= 15f) 19 else 17)).apply { leftMargin = dp(5) })
            }
        }
        return line
    }

    private fun profileScreen(uid: String, allowPrivateView: Boolean = false) {
        db.collection("users").document(uid).get().addOnSuccessListener { doc ->
            if (!doc.exists()) { toast("الملف الشخصي غير موجود"); return@addOnSuccessListener }
            val own = auth.currentUser?.uid == uid
            if (!own && doc.getBoolean("privateAccount") == true && !allowPrivateView) {
                val viewerUid = auth.currentUser?.uid.orEmpty()
                loadFriendUids(viewerUid) { friends ->
                    if (friends.contains(uid)) profileScreen(uid, true)
                    else showPrivateProfileScreen(uid, doc)
                }
                return@addOnSuccessListener
            }
            val name = doc.getString("displayName") ?: "مستخدم DOOSHAT"
            val username = doc.getString("username").orEmpty()
            val bio = doc.getString("bio").orEmpty()
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundColor(if (C.darkMode) 0xFF101820.toInt() else 0xFFF5F0E7.toInt())
            }
            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(4), dp(12), dp(4))
                setBackgroundColor(if (C.darkMode) 0xFF101820.toInt() else 0xFFF5F0E7.toInt())
            }
            val back = TextView(this).apply {
                text = "←"; textSize = 31f; gravity = Gravity.CENTER
                setTextColor(C.white); setOnClickListener {
                    if (screenStack.isNotEmpty()) onBackPressed() else home()
                }
            }
            top.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
            top.addView(txt("DOOSHAT", 21f, C.white, true).apply {
                gravity = Gravity.CENTER
                letterSpacing = 0.06f
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            val more = TextView(this).apply {
                text = "⋮"; textSize = 27f; gravity = Gravity.CENTER
                setTextColor(C.white)
                setOnClickListener {
                    val options = if (own) arrayOf("تعديل الملف الشخصي", "الإعدادات والخصوصية") else arrayOf("حظر هذا المستخدم")
                    android.app.AlertDialog.Builder(this@MainActivity).setItems(options) { _, which ->
                        if (own && which == 0) editProfileScreen(uid)
                        else if (own) settingsScreen()
                        else confirmBlockUser(uid, name)
                    }.show()
                }
            }
            top.addView(more, LinearLayout.LayoutParams(dp(42), dp(48)))
            root.addView(top)

            val scroll = ScrollView(this).apply { clipToPadding = false }
            val body = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, dp(18))
                setBackgroundColor(if (C.darkMode) 0xFF101820.toInt() else 0xFFF5F0E7.toInt())
            }
            val hero = FrameLayout(this).apply {
                setBackgroundColor(if (C.darkMode) 0xFF26352E.toInt() else 0xFFD9D0C0.toInt())
                clipChildren = false
                clipToPadding = false
            }
            val cover = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                decodeProfileImage(doc.getString("coverData"))?.let { setImageBitmap(it) }
                setOnClickListener { decodeProfileImage(doc.getString("coverData"))?.let { showImageViewer(it) } }
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    intArrayOf(0xFF667B70.toInt(), 0xFFB7A68B.toInt(), 0xFF3D5147.toInt()))
            }
            hero.addView(cover, FrameLayout.LayoutParams(-1, dp(300), Gravity.TOP))
            val pageBackground = if (C.darkMode) 0xFF101820.toInt() else 0xFFF5F0E7.toInt()
            val coverFade = View(this).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf(0x00000000, 0x00000000, (pageBackground and 0x00FFFFFF) or 0x99000000.toInt(), pageBackground)
                )
                isClickable = false
            }
            hero.addView(coverFade, FrameLayout.LayoutParams(-1, -1))
            val avatarFrame = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (C.darkMode) 0xFF1B2936.toInt() else 0xFFF5F0E7.toInt())
                    setStroke(dp(5), if (C.darkMode) 0xFF101820.toInt() else 0xFFF5F0E7.toInt())
                }
                clipToOutline = false
                clipChildren = false
                clipToPadding = false
            }
            val avatar = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL }
                clipToOutline = true
                decodeProfileImage(doc.getString("photoData"))?.let { setImageBitmap(it) }
                setOnClickListener {
                    decodeProfileImage(doc.getString("photoFullData") ?: doc.getString("photoData"))?.let { showImageViewer(it) }
                }
            }
            avatarFrame.addView(avatar, FrameLayout.LayoutParams(-1, -1))
            hero.addView(avatarFrame, FrameLayout.LayoutParams(dp(136), dp(136), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(0)
            })
            body.addView(hero, LinearLayout.LayoutParams(-1, dp(300)))

            val nameLine = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(2))
            }
            nameLine.addView(txt("A", 12f, C.muted, true), LinearLayout.LayoutParams(-2, -2).apply {
                marginEnd = dp(5)
            })
            nameLine.addView(verifiedNameView(name, uid, 25f, C.white))
            body.addView(nameLine)
            if (username.isNotBlank()) body.addView(txt("@$username", 13f, C.muted).apply { gravity = Gravity.CENTER })
            val stats = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(4))
            }
            val statsText = txt("الأصدقاء • المتابعون", 13f, C.muted)
            stats.addView(statsText)
            body.addView(stats)
            db.collection("friendRequests").whereEqualTo("status", "accepted").get().addOnSuccessListener { result ->
                val count = result.documents.count {
                    it.getString("senderUid") == uid || it.getString("recipientUid") == uid
                }
                statsText.text = "$count صديق"
            }
            if (bio.isNotBlank()) body.addView(txt("💚  $bio", 15f, C.white).apply {
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(8), dp(18), dp(12))
            })

            val actions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(8), dp(14), dp(10))
            }
            if (own) {
                actions.addView(action("✎  تعديل الملف الشخصي") { editProfileScreen(uid) },
                    LinearLayout.LayoutParams(0, dp(48), 1f))
            } else {
                val friendArea = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                actions.addView(friendArea, LinearLayout.LayoutParams(0, -2, 1f))
                refreshFriendButton(uid, friendArea)
                actions.addView(action("✉  مراسلة") { openChat(uid) },
                    LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
            }
            body.addView(actions)

            val tabs = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(5), dp(10), dp(5))
                background = GradientDrawable().apply {
                    setColor(if (C.darkMode) 0xFF26343B.toInt() else 0xFFE8E0D4.toInt())
                    cornerRadius = dp(28).toFloat()
                }
            }
            val posts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(8), dp(12), dp(8)) }
            val tabNames = listOf("المنشورات", "الصور", "القصص", "حول")
            val tabViews = mutableListOf<TextView>()
            fun showProfileTab(index: Int) {
                tabViews.forEachIndexed { i, view ->
                    view.setTextColor(if (i == index) 0xFF174B34.toInt() else C.white)
                    view.background = if (i == index) GradientDrawable().apply {
                        setColor(if (C.darkMode) 0xFF648A73.toInt() else 0xFFD5DDC7.toInt())
                        cornerRadius = dp(24).toFloat()
                    } else null
                }
                posts.removeAllViews()
                when (index) {
                    0, 1 -> {
                        posts.addView(txt(if (index == 0) "المنشورات" else "الصور", 18f, C.white, true).apply {
                            setPadding(dp(4), dp(8), dp(4), dp(8))
                        })
                        db.collection("posts").whereEqualTo("ownerUid", uid).limit(100).get()
                            .addOnSuccessListener { result ->
                                val viewerUid = auth.currentUser?.uid ?: ""
                                loadFriendUids(viewerUid) { friends ->
                                    val visible = result.documents.filter { canViewPost(it, viewerUid, friends) }
                                        .filter { index == 0 || !it.getString("imageData").isNullOrBlank() || !it.getString("mediaUrl").isNullOrBlank() || !it.getString("imageUrl").isNullOrBlank() }
                                    if (visible.isEmpty()) posts.addView(txt(if (index == 0) "لا توجد منشورات متاحة للعرض." else "لا توجد صور منشورة.", 13f, C.muted))
                                    visible.forEachIndexed { postIndex, item ->
                                        posts.addView(post(item.id, item.getString("authorName") ?: name,
                                            item.getString("content") ?: "", uid, item.getString("imageData"),
                                            item.getString("visibility") ?: "public", item.getString("mediaUrl") ?: item.getString("imageUrl"), item.getString("mediaType")))
                                        if (postIndex < visible.lastIndex) {
                                            posts.addView(View(this).apply {
                                                setBackgroundColor(if (C.darkMode) 0xFF46515A.toInt() else 0xFFB8BEC2.toInt())
                                            }, LinearLayout.LayoutParams(-1, dp(1)).apply {
                                                topMargin = dp(10)
                                                bottomMargin = dp(10)
                                            })
                                        }
                                    }
                                }
                            }.addOnFailureListener { posts.addView(txt("تعذر تحميل المحتوى.", 13f, C.muted)) }
                    }
                    2 -> posts.addView(txt("القصص", 18f, C.white, true).apply { setPadding(dp(4), dp(12), dp(4), dp(8)) })
                    3 -> {
                        posts.addView(txt("حول $name", 18f, C.white, true).apply { setPadding(dp(4), dp(12), dp(4), dp(8)) })
                        posts.addView(txt(if (bio.isBlank()) "لا توجد نبذة مضافة حتى الآن." else bio, 14f, C.silver))
                        if (username.isNotBlank()) posts.addView(txt("اسم المستخدم: @$username", 14f, C.silver).apply { setPadding(0, dp(8), 0, 0) })
                    }
                }
            }
            tabNames.forEachIndexed { index, label ->
                val tab = TextView(this).apply {
                    text = label; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER; setPadding(dp(8), dp(12), dp(8), dp(12))
                    setOnClickListener { showProfileTab(index) }
                }
                tabViews.add(tab)
                tabs.addView(tab, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            body.addView(tabs, LinearLayout.LayoutParams(-1, -2).apply {
                leftMargin = dp(12); rightMargin = dp(12); topMargin = dp(6); bottomMargin = dp(4)
            })
            body.addView(posts)
            showProfileTab(0)
            scroll.addView(body)
            root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
            showMainSection(root, 4)
        }.addOnFailureListener { toast("تعذر تحميل الملف الشخصي") }
    }

    private fun editProfileScreen(uid: String) {
        db.collection("users").document(uid).get().addOnSuccessListener { doc ->
            val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), dp(12), dp(18), dp(18)); setBackgroundColor(C.bg) }
            root.addView(homeShortcut())
            root.addView(txt("إعدادات الملف الشخصي", 23f, C.white, true))
            root.addView(txt("حدّث بياناتك وصورك بالشكل اللي يناسبك", 13f, C.silver).apply { setPadding(0, dp(5), 0, dp(8)) })
            val name = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); setText(doc.getString("displayName") ?: ""); hint = "الاسم الظاهر"; setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(12), 0, dp(12), 0) }
            val bio = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL); setText(doc.getString("bio") ?: ""); hint = "نبذة عنك"; minLines = 3; setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(12), dp(10), dp(12), dp(10)) }
            root.addView(name, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(16) })
            root.addView(bio, LinearLayout.LayoutParams(-1, dp(100)).apply { topMargin = dp(10) })
            val photoPreview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.panel); setStroke(dp(2), C.blue) }
                clipToOutline = true
                decodeProfileImage(doc.getString("photoData"))?.let { setImageBitmap(it) }
            }
            val coverPreview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
                decodeProfileImage(doc.getString("coverData"))?.let { setImageBitmap(it) }
            }
            root.addView(txt("الصورة الشخصية", 13f, C.silver, true).apply { setPadding(0, dp(14), 0, dp(6)) })
            root.addView(photoPreview, LinearLayout.LayoutParams(dp(92), dp(92)))
            root.addView(action("اختيار وقص الصورة الشخصية") { chooseProfileImage("photoData") }, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
            root.addView(txt("صورة الغلاف", 13f, C.silver, true).apply { setPadding(0, dp(14), 0, dp(6)) })
            root.addView(coverPreview, LinearLayout.LayoutParams(-1, dp(105)))
            root.addView(action("اختيار وضبط صورة الغلاف") { chooseProfileImage("coverData") }, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
            root.addView(action("حفظ التعديلات") {
                val newName = name.text.toString().trim()
                if (newName.length < 2) toast("اكتب اسمًا صحيحًا")
                else db.collection("users").document(uid).update("displayName", newName, "bio", bio.text.toString().trim(), "updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp())
                    .addOnSuccessListener { toast("تم حفظ الملف الشخصي"); profileScreen(uid) }
                    .addOnFailureListener { toast("تعذر حفظ التعديلات") }
            }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(14) })
            root.addView(action("رجوع") { profileScreen(uid) }, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(8) })
            showScreen(root)
        }.addOnFailureListener { toast("تعذر فتح التعديل") }
    }

    private fun accountScreen() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(20)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("حسابي", 24f, C.white, true))
        root.addView(txt(user.phoneNumber ?: "حساب DOOSHAT", 14f, C.silver).apply { setPadding(0, dp(8), 0, dp(18)) })
        root.addView(action("عرض ملفي الشخصي") { profileScreen(user.uid) }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(10) })
        root.addView(action("الإعدادات والخصوصية") { settingsScreen() }, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(10) })
        root.addView(action("تسجيل الخروج") {
            android.app.AlertDialog.Builder(this).setTitle("تسجيل الخروج")
                .setMessage("هل أنت متأكد أنك تريد تسجيل الخروج؟")
                .setNegativeButton("لا", null)
                .setPositiveButton("نعم") { _, _ -> auth.signOut(); screenStack.clear(); loginScreen(); toast("تم تسجيل الخروج") }
                .show()
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(12) })
        // Keep administration tools in a separate, lower section so the account menu stays uncluttered.
        val adminEntry = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(24), 0, dp(8))
        }
        adminEntry.addView(txt("إدارة المنصة", 13f, C.muted, true))
        adminEntry.addView(action("مركز إدارة ودعم DOOSHAT") { adminScreen() },
            LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(9) })
        root.addView(adminEntry)
        db.collection("admins").document(user.uid).get().addOnSuccessListener { doc ->
            if (doc.exists() && doc.getBoolean("active") == true) {
                adminEntry.visibility = View.VISIBLE
                if (doc.getString("role") == "super_admin") {
                    adminEntry.addView(action("اختبار إشعارات التحديث") { sendAdminTestUpdateNotification() },
                        LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
                }
            } else {
                adminEntry.visibility = View.GONE
            }
        }.addOnFailureListener { adminEntry.visibility = View.GONE }
        showScreen(root)
    }


    private fun isEnglish(): Boolean =
        getSharedPreferences("dooshat_settings", MODE_PRIVATE).getString("ui_language", "ar") == "en"

    private fun tr(value: String): String {
        if (!isEnglish()) return value
        val translations = mapOf(
            "الرئيسية" to "Home", "الدردشة" to "Chat", "الأصدقاء" to "Friends",
            "المجموعات" to "Groups", "الفيديوهات" to "Videos", "حسابي" to "Profile",
            "آخر المنشورات" to "Latest posts", "وصلت لنهاية المنشورات" to "You're all caught up",
            "قصتك" to "Your story", "إنشاء قصة" to "Create story", "إضافة ستوري" to "Add story",
            "الإعدادات والخصوصية" to "Settings & privacy", "تعديل الملف الشخصي" to "Edit profile",
            "بيانات الحساب وتغيير كلمة المرور" to "Account details & password",
            "الخصوصية" to "Privacy", "الأمان وتسجيل الدخول" to "Security & login",
            "اللغة / Language" to "Language", "الإشعارات" to "Notifications",
            "حظر المستخدمين" to "Blocked users", "المساعدة والإبلاغ" to "Help & support",
            "حول DOOSHAT" to "About DOOSHAT", "رجوع" to "Back",
            "الأصدقاء" to "Friends", "المحادثات" to "Chats",
            "ابحث عن محادثة أو رسالة..." to "Search chats or messages...",
            "أضف أصدقاء لعرضهم هنا" to "Add friends to see them here",
            "آخر المنشورات" to "Latest posts", "مفيش منشورات متاحة ليك حاليًا." to "No posts available right now.",
            "تعذر تحميل المنشورات. تأكد من قواعد Firestore واتصال الإنترنت." to "Couldn't load posts. Check your connection and try again.",
            "وصلت لنهاية المنشورات" to "You're all caught up"
        )
        return translations[value] ?: value
    }

    private fun languageSettingsScreen() {
        val current = if (isEnglish()) "English" else "العربية"
        android.app.AlertDialog.Builder(this)
            .setTitle("لغة التطبيق / App language")
            .setSingleChoiceItems(arrayOf("العربية", "English"), if (isEnglish()) 1 else 0) { dialog, which ->
                getSharedPreferences("dooshat_settings", MODE_PRIVATE).edit()
                    .putString("ui_language", if (which == 1) "en" else "ar").apply()
                dialog.dismiss()
                toast(if (which == 1) "App language changed to English" else "تم تغيير لغة التطبيق إلى العربية")
                home()
            }
            .setNegativeButton(if (isEnglish()) "Cancel" else "إلغاء", null)
            .show()
    }

    private fun settingsScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(20)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("الإعدادات والخصوصية", 23f, C.white, true))
        listOf("تعديل الملف الشخصي", "بيانات الحساب وتغيير كلمة المرور", "الخصوصية", "الأمان وتسجيل الدخول", "اللغة / Language", "الإشعارات", "حظر المستخدمين", "المساعدة والإبلاغ", "حول DOOSHAT").forEach { item ->
            root.addView(action(item) {
                when (item) {
                    "بيانات الحساب وتغيير كلمة المرور" -> accountCredentialsScreen()
                    "الإشعارات" -> notificationsScreen()
                    "حظر المستخدمين" -> blockedUsersScreen()
                    "تعديل الملف الشخصي" -> auth.currentUser?.uid?.let { editProfileScreen(it) }
                    "الخصوصية" -> privacySettingsScreen()
                    "الأمان وتسجيل الدخول" -> securitySettingsScreen()
                    "اللغة / Language" -> languageSettingsScreen()
                    "المساعدة والإبلاغ" -> helpSettingsScreen()
                    "حول DOOSHAT" -> aboutSettingsScreen()
                }
            }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(9) })
        }
        root.addView(action("رجوع") { accountScreen() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(16) }); showScreen(root)
    }

    private fun accountCredentialsScreen() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(24))
            setBackgroundColor(C.bg)
        }
        root.addView(homeShortcut())
        root.addView(txt("بيانات الحساب", 23f, C.white, true))
        root.addView(txt("غيّر اسم المستخدم وكلمة المرور بأمان. اسم المستخدم هو اللي تقدر تدخل بيه بدل البريد الإلكتروني.", 13f, C.silver)
            .apply { setPadding(0, dp(8), 0, dp(16)) })
        val emailLabel = txt("البريد الإلكتروني: ${user.email ?: "غير مضاف"}", 13f, C.silver)
        root.addView(emailLabel, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        val username = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اسم المستخدم بالإنجليزية"
            isSingleLine = true
            textSize = 14f
            setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            setPadding(dp(14), 0, dp(14), 0)
        }
        root.addView(username, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
        val saveUsername = action("حفظ اسم المستخدم الجديد") {
            val handle = username.text.toString().trim().removePrefix("@").lowercase()
            if (!handle.matches(Regex("^[a-z0-9_]{3,20}$"))) {
                toast("اسم المستخدم من 3 إلى 20 حرفًا أو رقمًا أو _"); return@action
            }
            val userRef = db.collection("users").document(user.uid)
            showAuthLoading("جاري تحديث اسم المستخدم...")
            userRef.get().addOnSuccessListener { profile ->
                val oldHandle = profile.getString("username").orEmpty().lowercase()
                val newRef = db.collection("usernames").document(handle)
                val oldRef = if (oldHandle.isNotBlank()) db.collection("usernames").document(oldHandle) else null
                db.runTransaction { tx ->
                    val existing = tx.get(newRef)
                    if (existing.exists() && existing.getString("uid") != user.uid)
                        throw IllegalStateException("USERNAME_TAKEN")
                    if (oldRef != null && oldHandle != handle) {
                        val oldDoc = tx.get(oldRef)
                        if (oldDoc.getString("uid") == user.uid) tx.delete(oldRef)
                    }
                    tx.set(newRef, mapOf(
                        "uid" to user.uid,
                        "username" to handle,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ))
                    tx.set(userRef, mapOf(
                        "username" to handle,
                        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                    ), com.google.firebase.firestore.SetOptions.merge())
                    null
                }.addOnSuccessListener {
                    toast("تم تحديث اسم المستخدم")
                    accountCredentialsScreen()
                }.addOnFailureListener { error ->
                    accountCredentialsScreen()
                    if (error.message?.contains("USERNAME_TAKEN") == true)
                        toast("اسم المستخدم محجوز، اختار اسمًا تاني")
                    else toast("تعذر تحديث اسم المستخدم: ${error.localizedMessage ?: "حاول مرة أخرى"}")
                }
            }.addOnFailureListener { error ->
                accountCredentialsScreen()
                toast("تعذر قراءة بيانات الحساب: ${error.localizedMessage ?: "حاول مرة أخرى"}")
            }
        }
        root.addView(saveUsername, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(20) })
        val divider = View(this).apply { setBackgroundColor(if (C.darkMode) 0xFF344B48.toInt() else 0xFFDDE7E2.toInt()) }
        root.addView(divider, LinearLayout.LayoutParams(-1, dp(1)).apply { bottomMargin = dp(16) })
        root.addView(txt("تغيير كلمة المرور", 18f, C.white, true))
        if (user.email.isNullOrBlank()) {
            root.addView(txt("حسابك مربوط برقم الهاتف فقط. اربط بريدًا إلكترونيًا وكلمة مرور أولًا حتى تقدر تدخل باسم المستخدم.", 13f, C.silver)
                .apply { setPadding(0, dp(8), 0, dp(12)) })
            root.addView(action("إضافة بريد وكلمة مرور") { linkPhoneAccountEmail() },
                LinearLayout.LayoutParams(-1, dp(50)))
        } else if (!user.providerData.any { it.providerId == "password" }) {
            root.addView(txt("حساب Google لا يحتوي على كلمة مرور مستقلة حتى الآن. فعّل كلمة مرور للدخول بالبريد واسم المستخدم.", 13f, C.silver)
                .apply { setPadding(0, dp(8), 0, dp(12)) })
            root.addView(action("إنشاء كلمة مرور للحساب") {
                db.collection("users").document(user.uid).get()
                    .addOnSuccessListener { googleCredentialsSetupScreen(it.getString("username").orEmpty()) }
                    .addOnFailureListener { googleCredentialsSetupScreen() }
            }, LinearLayout.LayoutParams(-1, dp(50)))
        } else {
            val currentPass = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                hint = "كلمة المرور الحالية"
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(14), 0, dp(14), 0)
            }
            val newPass = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                hint = "كلمة المرور الجديدة (6 أحرف على الأقل)"
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(14), 0, dp(14), 0)
            }
            val confirmPass = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                hint = "تأكيد كلمة المرور الجديدة"
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                setTextColor(C.white); setHintTextColor(C.muted); background = shape(C.panel, 0xFFD6EEE0.toInt(), 1); setPadding(dp(14), 0, dp(14), 0)
            }
            listOf(currentPass, newPass, confirmPass).forEach { field ->
                root.addView(field, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(9) })
            }
            root.addView(action("تحديث كلمة المرور") {
                val oldValue = currentPass.text.toString()
                val nextValue = newPass.text.toString()
                if (oldValue.isBlank()) { toast("اكتب كلمة المرور الحالية"); return@action }
                if (nextValue.length < 6) { toast("كلمة المرور الجديدة لازم تكون 6 أحرف على الأقل"); return@action }
                if (nextValue != confirmPass.text.toString()) { toast("تأكيد كلمة المرور غير مطابق"); return@action }
                val email = user.email ?: run { toast("البريد الإلكتروني غير متاح"); return@action }
                showAuthLoading("جاري تأمين الحساب وتغيير كلمة المرور...")
                val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(email, oldValue)
                user.reauthenticate(credential).addOnSuccessListener {
                    user.updatePassword(nextValue).addOnSuccessListener {
                        toast("تم تغيير كلمة المرور بنجاح")
                        accountCredentialsScreen()
                    }.addOnFailureListener { error ->
                        accountCredentialsScreen()
                        toast(error.localizedMessage ?: "تعذر تغيير كلمة المرور")
                    }
                }.addOnFailureListener { error ->
                    accountCredentialsScreen()
                    toast("كلمة المرور الحالية غير صحيحة أو يلزم تسجيل الدخول من جديد")
                }
            }, LinearLayout.LayoutParams(-1, dp(50)))
        }
        root.addView(action("الأمان وتسجيل الدخول") { securitySettingsScreen() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(action("رجوع للإعدادات") { settingsScreen() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
            if (auth.currentUser?.uid != user.uid) return@addOnSuccessListener
            username.setText(profile.getString("username").orEmpty())
        }
        showScreen(root)
    }

    private fun privacySettingsScreen() {
        val prefs = getSharedPreferences("dooshat_settings", MODE_PRIVATE)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(20)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("الخصوصية", 23f, C.white, true))
        root.addView(txt("اختار الجمهور الافتراضي للمنشورات الجديدة. تقدر تغيّر الجمهور لكل منشور وقت النشر.", 13f, C.silver).apply { setPadding(0, dp(8), 0, dp(12)) })
        val audience = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("عام — الكل يقدر يشوفه", "الأصدقاء فقط", "خاص — أنا فقط"))
            setSelection(when (prefs.getString("default_post_visibility", "public")) { "friends" -> 1; "private" -> 2; else -> 0 })
        }
        root.addView(audience, LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(action("حفظ إعداد الخصوصية") {
            val value = when (audience.selectedItemPosition) { 1 -> "friends"; 2 -> "private"; else -> "public" }
            prefs.edit().putString("default_post_visibility", value).apply()
            toast("تم حفظ جمهور المنشورات الافتراضي")
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        val downloadSetting = Switch(this).apply {
            text = "السماح للآخرين بتحميل صور منشوراتي"
            textSize = 14f
            setTextColor(C.white)
            isEnabled = false
        }
        root.addView(downloadSetting, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(14) })
        root.addView(txt(
            "عند تفعيل الاختيار، يستطيع الأشخاص المسموح لهم برؤية منشوراتك تحميل صورها. لا يشمل ذلك صورة البروفايل أو الغلاف.",
            12f, C.silver
        ).apply { setPadding(0, 0, 0, dp(8)) })
        val currentUid = auth.currentUser?.uid
        if (currentUid != null) {
            db.collection("users").document(currentUid).get()
                .addOnSuccessListener { userDoc ->
                    downloadSetting.isChecked = userDoc.getBoolean("allowPostImageDownloads") != false
                    lateinit var persistDownloadSetting: (Boolean) -> Unit
                    persistDownloadSetting = { allowed ->
                        db.collection("users").document(currentUid)
                            .update("allowPostImageDownloads", allowed)
                            .addOnSuccessListener {
                                toast(if (allowed) "تم السماح بتحميل صور منشوراتك" else "تم إيقاف تحميل صور منشوراتك")
                            }
                            .addOnFailureListener {
                                downloadSetting.setOnCheckedChangeListener(null)
                                downloadSetting.isChecked = !allowed
                                downloadSetting.setOnCheckedChangeListener { _, checked -> persistDownloadSetting(checked) }
                                toast("تعذر حفظ إعداد تحميل الصور")
                            }
                    }
                    downloadSetting.setOnCheckedChangeListener { _, checked -> persistDownloadSetting(checked) }
                    downloadSetting.isEnabled = true
                }
                .addOnFailureListener { toast("تعذر تحميل إعدادات الخصوصية") }
        }
        root.addView(action("إدارة المستخدمين المحظورين") { blockedUsersScreen() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(action("رجوع للإعدادات") { settingsScreen() }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(16) })
        showScreen(root)
    }

    private fun linkPhoneAccountEmail() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        if (!user.phoneNumber.isNullOrBlank() && !user.email.isNullOrBlank()) {
            toast("الحساب مرتبط بالفعل ببريد إلكتروني")
            return
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(4))
        }
        fun field(hintText: String, type: Int) = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = hintText
            inputType = type
            setSingleLine(true)
            textSize = 14f
            setTextColor(C.white)
            setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            setPadding(dp(12), 0, dp(12), 0)
        }
        val email = field("بريد إلكتروني تقدر تفتحه", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val password = field("كلمة مرور جديدة (6 أحرف على الأقل)", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        val confirm = field("تأكيد كلمة المرور", android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD)
        listOf(email, password, confirm).forEach { box.addView(it, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(9) }) }
        android.app.AlertDialog.Builder(this)
            .setTitle("ربط بريد وكلمة مرور بالحساب")
            .setMessage("هنربط البريد بالحساب الحالي من غير إنشاء حساب جديد أو تغيير رقم الهاتف. استخدم بريدًا تملكه.")
            .setView(box)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("ربط الحساب", null)
            .create().also { dialog ->
                dialog.setOnShowListener {
                    dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val mail = email.text.toString().trim()
                        val pass = password.text.toString()
                        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
                            toast("اكتب بريدًا إلكترونيًا صحيحًا"); return@setOnClickListener
                        }
                        if (pass.length < 6) {
                            toast("كلمة المرور لازم تكون 6 أحرف على الأقل"); return@setOnClickListener
                        }
                        if (pass != confirm.text.toString()) {
                            toast("كلمتا المرور غير متطابقتين"); return@setOnClickListener
                        }
                        val credential = com.google.firebase.auth.EmailAuthProvider.getCredential(mail, pass)
                        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        user.linkWithCredential(credential).addOnCompleteListener(this) { task ->
                            if (task.isSuccessful) {
                                val linked = auth.currentUser ?: user
                                db.collection("users").document(linked.uid).update(
                                    mapOf("email" to mail, "emailVerified" to false, "loginMethod" to "phone_email")
                                ).addOnFailureListener { error ->
                                    android.util.Log.w("DOOSHAT_AUTH", "Could not update linked email profile", error)
                                }
                                linked.sendEmailVerification().addOnCompleteListener {
                                    dialog.dismiss()
                                    securitySettingsScreen()
                                    if (it.isSuccessful) toast("تم ربط البريد وكلمة المرور. افتح رسالة التحقق لتأكيد البريد.")
                                    else toast("تم ربط البريد، لكن تعذر إرسال رسالة التأكيد. يمكنك إعادة المحاولة من إعدادات الأمان.")
                                }
                            } else {
                                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).isEnabled = true
                                val error = task.exception
                                val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode.orEmpty()
                                toast(when {
                                    code.contains("EMAIL_ALREADY_IN_USE") -> "البريد مرتبط بحساب آخر. استخدم بريدًا مختلفًا."
                                    code.contains("CREDENTIAL_ALREADY_IN_USE") -> "بيانات الدخول دي مرتبطة بحساب آخر بالفعل."
                                    code.contains("RECENT_LOGIN") -> "سجّل خروج وادخل برقم الهاتف مرة أخرى ثم حاول الربط."
                                    else -> error?.localizedMessage ?: "تعذر ربط البريد بالحساب"
                                })
                            }
                        }
                    }
                }
                dialog.show()
            }
    }

    private fun securitySettingsScreen() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(20))
            setBackgroundColor(C.bg)
        }
        root.addView(homeShortcut())
        root.addView(txt("الأمان وتسجيل الدخول", 23f, C.white, true))
        val loginLabel = when {
            !user.email.isNullOrBlank() && !user.phoneNumber.isNullOrBlank() -> "الهاتف: ${user.phoneNumber}\nالبريد: ${user.email}"
            !user.email.isNullOrBlank() -> "البريد: ${user.email}"
            !user.phoneNumber.isNullOrBlank() -> "رقم الهاتف: ${user.phoneNumber}"
            else -> "حساب DOOSHAT"
        }
        root.addView(txt(loginLabel, 13f, C.silver).apply { setPadding(0, dp(10), 0, dp(14)) })
        if (user.email.isNullOrBlank()) {
            root.addView(txt("حسابك مسجل برقم الهاتف فقط. تقدر تضيف بريدًا وكلمة مرور لنفس الحساب، وبعدها تستعيد كلمة المرور من البريد عند نسيانها.", 13f, C.silver)
                .apply { setPadding(0, 0, 0, dp(12)) })
            root.addView(action("إضافة بريد وكلمة مرور للحساب") { linkPhoneAccountEmail() },
                LinearLayout.LayoutParams(-1, dp(50)))
            root.addView(txt("ولو فضلت تستخدم رقم الهاتف فقط، تقدر تدخل أو تستعيد الوصول عن طريق كود SMS.", 12f, C.muted)
                .apply { setPadding(0, dp(10), 0, dp(10)) })
        } else {
            root.addView(action("إرسال رابط إعادة تعيين كلمة المرور") {
                auth.sendPasswordResetEmail(user.email!!)
                    .addOnSuccessListener { toast("تم إرسال رابط تغيير كلمة المرور إلى بريدك") }
                    .addOnFailureListener { e -> toast(e.localizedMessage ?: "تعذر إرسال رابط إعادة التعيين") }
            }, LinearLayout.LayoutParams(-1, dp(50)))
            if (!user.isEmailVerified) {
                root.addView(action("إعادة إرسال رسالة تأكيد البريد") {
                    user.sendEmailVerification()
                        .addOnSuccessListener { toast("تم إرسال رسالة تأكيد البريد") }
                        .addOnFailureListener { e -> toast(e.localizedMessage ?: "تعذر إرسال رسالة التأكيد") }
                }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
            } else {
                root.addView(txt("البريد الإلكتروني مؤكد ✓", 12f, C.blue).apply { setPadding(0, dp(8), 0, dp(4)) })
            }
        }
        root.addView(action("تسجيل الخروج") {
            android.app.AlertDialog.Builder(this).setTitle("تسجيل الخروج")
                .setMessage("هل تريد تسجيل الخروج من هذا الجهاز؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("تسجيل الخروج") { _, _ -> auth.signOut(); screenStack.clear(); loginScreen() }
                .show()
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(14) })
        root.addView(action("رجوع للإعدادات") { settingsScreen() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(16) })
        showScreen(root)
    }

    private fun helpSettingsScreen() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(20))
            setBackgroundColor(C.bg)
        }
        root.addView(homeShortcut())
        root.addView(txt("مركز المساعدة والدعم", 23f, C.white, true))
        root.addView(txt("اكتب مشكلتك، وهيتم تسجيل طلب دعم تقدر الإدارة تتابعه من مركز DOOSHAT.", 13f, C.silver)
            .apply { setPadding(0, dp(8), 0, dp(14)) })
        val subject = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "عنوان المشكلة"
            setSingleLine(true)
            setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            setPadding(dp(12), 0, dp(12), 0)
        }
        val message = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اشرح المشكلة بالتفصيل..."
            minLines = 5
            gravity = Gravity.TOP
            setTextColor(C.white); setHintTextColor(C.muted)
            background = shape(C.panel, 0xFFD6EEE0.toInt(), 1)
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(subject, LinearLayout.LayoutParams(-1, dp(52)).apply { bottomMargin = dp(10) })
        root.addView(message, LinearLayout.LayoutParams(-1, dp(170)))
        root.addView(txt("متابعة طلبات الدعم السابقة", 16f, C.white, true).apply {
            setPadding(0, dp(18), 0, dp(8))
        })
        val ticketHistory = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ticketHistory, LinearLayout.LayoutParams(-1, -2))
        db.collection("supportTickets").whereEqualTo("userUid", user.uid).limit(20).get()
            .addOnSuccessListener { tickets ->
                ticketHistory.removeAllViews()
                val ordered = tickets.documents.sortedByDescending {
                    it.getTimestamp("createdAt")?.seconds ?: 0L
                }
                ordered.forEach { ticket ->
                    val status = when (ticket.getString("status")) {
                        "resolved" -> "تم الحل"
                        "in_progress" -> "قيد المتابعة"
                        else -> "جديد"
                    }
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = shape(C.panel, 0xFF29445F.toInt(), 1)
                    }
                    card.addView(txt(ticket.getString("subject") ?: "طلب دعم", 14f, C.white, true))
                    card.addView(txt("الحالة: $status", 11f, C.blue).apply {
                        setPadding(0, dp(4), 0, dp(4))
                    })
                    val reply = ticket.getString("adminReply")
                    if (!reply.isNullOrBlank()) {
                        card.addView(txt("رد الإدارة: $reply", 12f, C.silver))
                    }
                    ticketHistory.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                        bottomMargin = dp(8)
                    })
                }
                if (ordered.isEmpty()) ticketHistory.addView(txt("لسه ما بعتّش أي طلب دعم.", 12f, C.muted))
            }
        root.addView(action("إرسال طلب الدعم") {
            val title = subject.text.toString().trim()
            val details = message.text.toString().trim()
            if (title.length < 3) { toast("اكتب عنوانًا واضحًا للمشكلة"); return@action }
            if (details.length < 5) { toast("اكتب تفاصيل أكثر للمشكلة"); return@action }
            val version = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "غير معروف" }
                catch (_: Exception) { "غير معروف" }
            val ticket = hashMapOf<String, Any>(
                "userUid" to user.uid,
                "userName" to (user.displayName ?: "مستخدم DOOSHAT"),
                "email" to (user.email ?: ""),
                "subject" to title,
                "message" to details,
                "status" to "new",
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "appVersion" to version
            )
            db.collection("supportTickets").add(ticket)
                .addOnSuccessListener {
                    subject.setText("")
                    message.setText("")
                    toast("تم إرسال طلبك إلى فريق الدعم")
                    settingsScreen()
                }
                .addOnFailureListener { e -> toast(e.localizedMessage ?: "تعذر إرسال طلب الدعم") }
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(12) })
        root.addView(action("رجوع للإعدادات") { settingsScreen() },
            LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(12) })
        showScreen(root)
    }

    private fun aboutSettingsScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(12), dp(20), dp(20)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("حول DOOSHAT", 23f, C.white, true))
        root.addView(txt("DOOSHAT — مساحتك للتواصل والمشاركة", 15f, C.silver, true).apply { setPadding(0, dp(12), 0, dp(8)) })
        root.addView(txt("الإصدار " + "1.3.5", 13f, C.muted))
        root.addView(txt("منصة للتواصل ومشاركة المنشورات والصور والرسائل.", 13f, C.silver).apply { setPadding(0, dp(10), 0, dp(16)) })
        root.addView(action("رجوع للإعدادات") { settingsScreen() }, LinearLayout.LayoutParams(-1, dp(48)))
        showScreen(root)
    }

    private fun sharePost(author: String, message: String, postId: String) {
        val shareText = buildString {
            append("منشور من ").append(author).append(" على DOOSHAT")
            if (message.isNotBlank()) append("\n\n").append(message)
            append("\n\nمعرّف المنشور: ").append(postId)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        try { startActivity(Intent.createChooser(send, "مشاركة المنشور")) }
        catch (_: Exception) { toast("لا يوجد تطبيق متاح للمشاركة") }
    }

    private fun adminScreen() {
        val user = auth.currentUser ?: run { loginScreen(); return }
        db.collection("admins").document(user.uid).get()
            .addOnSuccessListener { admin ->
                if (!admin.exists() || admin.getBoolean("active") != true) {
                    toast("هذا الحساب غير مصرح له بدخول مركز الإدارة")
                    accountScreen()
                    return@addOnSuccessListener
                }
                val isSuperAdmin = admin.getString("role") == "super_admin"
                val root = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(18), dp(12), dp(18), dp(22))
                    setBackgroundColor(C.bg)
                }
                root.addView(homeShortcut())
                root.addView(action("رجوع إلى حسابي") { accountScreen() },
                    LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
                root.addView(txt("مركز إدارة DOOSHAT", 25f, C.white, true).apply {
                    setPadding(0, dp(22), 0, dp(5))
                })
                root.addView(txt("لوحة منظمة لإدارة المنصة ومراجعة المحتوى والمستخدمين.", 13f, C.silver).apply {
                    setPadding(0, 0, 0, dp(18))
                })
                fun section(title: String, description: String, icon: String) {
                    val card = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(15), dp(13), dp(15), dp(13))
                        background = shape(C.panel, C.panel, 16)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { openAdminWebPortal() }
                    }
                    card.addView(txt(icon + "  " + title, 16f, C.white, true))
                    card.addView(txt(description, 11f, C.silver).apply { setPadding(0, dp(5), 0, 0) })
                    root.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
                }
                section("المستخدمون والحسابات", "عرض الحسابات وصورها وحالاتها وإجراءات الإشراف.", "👥")
                section("المنشورات والتعليقات", "مراجعة المحتوى والتعامل مع المخالفات.", "▤")
                section("معرض الصور والوسائط", "مراجعة صور الملفات الشخصية والأغلفة والمنشورات.", "▧")
                section("البلاغات والدعم", "متابعة البلاغات وطلبات المساعدة.", "⚑")
                section("إعلانات وأخبار DOOSHAT", "إدارة الإعلانات والتحديثات الرسمية.", "✦")
                section("سجل الإدارة والحماية", "متابعة إجراءات الإدارة وصلاحيات الوصول.", "◇")
                root.addView(action("فتح لوحة التحكم المتقدمة") { openAdminWebPortal() },
                    LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(5) })
                if (isSuperAdmin) {
                    root.addView(action("اختبار إشعارات التحديث") { sendAdminTestUpdateNotification() },
                        LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(9) })
                }
                showScreen(root)
            }
            .addOnFailureListener { toast("تعذر التحقق من صلاحيات الأدمن") }
    }

    private fun openAdminWebPortal() {
        val portal = "https://dooshat.github.io/dooshat/admin/"
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(portal)))
        } catch (_: Exception) {
            toast("تعذر فتح لوحة التحكم")
        }
    }

    private fun createPostScreen() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(18), dp(20), dp(16)); setBackgroundColor(C.bg) }
        root.addView(homeShortcut())
        root.addView(txt("إنشاء منشور", 23f, C.white, true))
        val input = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "بتفكر في إيه؟"
            minLines = 4
            gravity = Gravity.TOP
            setTextColor(C.white); setHintTextColor(C.muted)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(C.panel)
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF40564C.toInt() else 0xFFD6E3DB.toInt())
            }
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setText(pendingPostText)
        }
        root.addView(input, LinearLayout.LayoutParams(-1, dp(140)).apply { topMargin = dp(14) })
        if (!pendingPostImageData.isNullOrBlank()) {
            decodeProfileImage(pendingPostImageData)?.let { bitmap ->
                val preview = ImageView(this).apply {
                    setImageBitmap(bitmap)
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setOnClickListener { showImageViewer(bitmap) }
                }
                root.addView(preview, LinearLayout.LayoutParams(-1, dp(190)).apply { topMargin = dp(10) })
                root.addView(txt("تم تجهيز الصورة للنشر", 12f, C.silver).apply { setPadding(0, dp(5), 0, 0) })
            }
            root.addView(action("إزالة الصورة") { pendingPostImageData = null; createPostScreen() },
                LinearLayout.LayoutParams(-1, dp(40)).apply { topMargin = dp(6) })
        }
        root.addView(action("فتح استوديو الصور والفيديو") {
            pendingPostText = input.text.toString()
            startActivityForResult(Intent(this, PostStudioActivity::class.java).putExtra("initialText", input.text.toString()), 9405)
        }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        root.addView(action("نشر") {
            pendingPostText = input.text.toString()
            startActivityForResult(Intent(this, PostStudioActivity::class.java)
                .putExtra("initialText", pendingPostText), 9405)
        }, LinearLayout.LayoutParams(-1, dp(50)).apply { topMargin = dp(12) })
        showScreen(root)
    }



    private data class YouTubeStory(val id: String, val title: String)

    // مقاطع Shorts متنوعة من ترند مصر: كوميديا، ألعاب، مواقف، وأكل.
    private val youtubeStoryPool = listOf(
        YouTubeStory("nwNfiQHWgNE", "تحدي وألغاز ممتعة 🧩"),
        YouTubeStory("RrykETBa5Ww", "موقف مضحك ومفاجأة 😂"),
        YouTubeStory("SuT2ocuqTaU", "لقطات ترفيهية مصرية 🎬"),
        YouTubeStory("oorbnvUn3Co", "أكل ومغامرة في البر 🍖"),
        YouTubeStory("XsxpiHj-o7c", "مواقف وحظوظ غريبة 😍"),
        YouTubeStory("BsqTXrG4_cU", "مواقف مضحكة من البيت 😂"),
        YouTubeStory("8TWx6q9cR0U", "كوميديا ومواقف زوجية 😄"),
        YouTubeStory("ICJPG16K-dI", "اسكتش كوميدي قصير 😅")
    )

    private fun youtubeStoriesScreen() {
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val playlist = mutableListOf<YouTubeStory>().apply { addAll(youtubeStoryPool.shuffled()) }
        var currentIndex = 0
        var currentWeb: android.webkit.WebView? = null
        var nextWeb: android.webkit.WebView? = null
        var transitionRunning = false
        var endHandled = false
        lateinit var moveStory: (Int) -> Unit
        val root = StorySwipeFrameLayout(this) { direction -> moveStory(direction) }
        root.setBackgroundColor(0xFF000000.toInt())
        val pageHeight = { root.height.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels }

        fun ensureFollowingItem() {
            if (currentIndex >= playlist.lastIndex) {
                val lastId = playlist.lastOrNull()?.id
                playlist.addAll(youtubeStoryPool.filter { it.id != lastId }.shuffled())
            }
        }

        val close = TextView(this).apply {
            text = "✕"; textSize = 22f; gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            background = GradientDrawable().apply { setColor(0x99000000.toInt()); shape = GradientDrawable.OVAL }
            setOnClickListener { dialog.dismiss() }
        }
        val title = TextView(this).apply {
            textSize = 15f; setTextColor(0xFFFFFFFF.toInt()); maxLines = 2
            setShadowLayer(5f, 1f, 2f, 0xFF000000.toInt())
            setPadding(dp(18), dp(8), dp(18), dp(22))
        }

        fun makeStoryWeb(story: YouTubeStory, index: Int, playImmediately: Boolean): android.webkit.WebView {
            lateinit var web: android.webkit.WebView
            web = android.webkit.WebView(this).apply {
                setBackgroundColor(0xFF000000.toInt())
                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptCanOpenWindowsAutomatically = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.databaseEnabled = true
                settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                android.webkit.CookieManager.getInstance().setAcceptCookie(true)
                android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webChromeClient = android.webkit.WebChromeClient()
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun onReceivedError(
                        view: android.webkit.WebView?,
                        request: android.webkit.WebResourceRequest?,
                        error: android.webkit.WebResourceError?
                    ) {
                        super.onReceivedError(view, request, error)
                        if (request?.isForMainFrame == true) {
                            android.util.Log.e("DOOSHAT_YOUTUBE", "WebView error: ${error?.description}")
                        }
                    }
                    override fun onReceivedHttpError(
                        view: android.webkit.WebView?,
                        request: android.webkit.WebResourceRequest?,
                        errorResponse: android.webkit.WebResourceResponse?
                    ) {
                        super.onReceivedHttpError(view, request, errorResponse)
                        if (request?.isForMainFrame == true) {
                            android.util.Log.e("DOOSHAT_YOUTUBE", "HTTP error: ${errorResponse?.statusCode}")
                        }
                    }
                }
                addJavascriptInterface(object {
                    @android.webkit.JavascriptInterface
                    fun onEnded() {
                        runOnUiThread {
                            if (dialog.isShowing && currentWeb === web && currentIndex == index && !endHandled) {
                                endHandled = true
                                handler.postDelayed({
                                    if (dialog.isShowing && currentWeb === web && currentIndex == index) moveStory(1)
                                }, 220)
                            }
                        }
                    }
                }, "AndroidStory")
                val auto = if (playImmediately) 1 else 0
                val html = """
                    <!doctype html><html><head>
                    <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no">
                    <style>html,body,#player{margin:0;padding:0;width:100%;height:100%;overflow:hidden;background:#000}</style>
                    </head><body>
                    <div id="player" style="position:fixed;inset:0;width:100vw;height:100vh"></div>
                    <script>
                    var player=null, advanceSent=false;
                    function notifyEnded(){
                      if(advanceSent) return;
                      advanceSent=true;
                      try{AndroidStory.onEnded();}catch(e){}
                    }
                    var tag=document.createElement("script");
                    tag.src="https://www.youtube.com/iframe_api";
                    document.head.appendChild(tag);
                    function onYouTubeIframeAPIReady(){
                      player=new YT.Player("player",{
                        width:"100%",height:"100%",videoId:"${story.id}",host:"https://www.youtube.com",
                        playerVars:{autoplay:${auto},playsinline:1,controls:1,rel:0,modestbranding:1,iv_load_policy:3,enablejsapi:1,origin:"https://dooshat.github.io"},
                        events:{
                          onReady:function(e){
                            try{
                              if(${playImmediately}){e.target.playVideo();}
                              else{
                                e.target.mute();
                                e.target.loadVideoById("${story.id}");
                                setTimeout(function(){try{e.target.pauseVideo();}catch(x){}},350);
                              }
                            }catch(x){}
                          },
                          onStateChange:function(e){if(e.data===0) notifyEnded();},
                          onError:function(){notifyEnded();}
                        }
                      });
                    }
                    </script></body></html>
                """.trimIndent()
                loadDataWithBaseURL("https://dooshat.github.io/dooshat/", html, "text/html", "UTF-8", null)
            }
            return web
        }

        fun destroyStoryWeb(web: android.webkit.WebView?) {
            if (web == null) return
            (web.parent as? android.view.ViewGroup)?.removeView(web)
            try { web.stopLoading(); web.loadUrl("about:blank"); web.destroy() } catch (_: Exception) {}
        }

        fun prepareNext() {
            ensureFollowingItem()
            if (nextWeb != null || transitionRunning) return
            val nextIndex = currentIndex + 1
            val story = playlist.getOrNull(nextIndex) ?: return
            val web = makeStoryWeb(story, nextIndex, false)
            nextWeb = web
            root.addView(web, 0, FrameLayout.LayoutParams(-1, -1))
            web.translationY = pageHeight().toFloat()
        }

        fun keepControlsOnTop() {
            root.bringChildToFront(title)
            root.bringChildToFront(close)
        }

        moveStory = move@{ direction ->
            if (transitionRunning || !dialog.isShowing) return@move
            val old = currentWeb ?: return@move
            val height = pageHeight().toFloat().coerceAtLeast(1f)
            val forward = direction > 0
            val targetIndex = if (forward) currentIndex + 1 else currentIndex - 1
            if (targetIndex < 0) return@move
            ensureFollowingItem()
            val incoming = if (forward) {
                nextWeb ?: run {
                    val story = playlist.getOrNull(targetIndex) ?: return@move
                    makeStoryWeb(story, targetIndex, false).also {
                        root.addView(it, 0, FrameLayout.LayoutParams(-1, -1))
                        it.translationY = height
                    }
                }
            } else {
                val story = playlist.getOrNull(targetIndex) ?: return@move
                makeStoryWeb(story, targetIndex, false).also {
                    root.addView(it, 0, FrameLayout.LayoutParams(-1, -1))
                    it.translationY = -height
                }
            }
            if (forward) nextWeb = null
            transitionRunning = true
            endHandled = false
            incoming.bringToFront()
            keepControlsOnTop()
            val incomingStart = if (forward) height else -height
            incoming.translationY = incomingStart
            val outgoingEnd = if (forward) -height else height
            val animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 360
                interpolator = android.view.animation.DecelerateInterpolator(1.35f)
                addUpdateListener { value ->
                    val p = value.animatedValue as Float
                    old.translationY = outgoingEnd * p
                    incoming.translationY = incomingStart * (1f - p)
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        destroyStoryWeb(old)
                        currentWeb = incoming
                        currentIndex = targetIndex
                        title.text = playlist[currentIndex].title
                        incoming.translationY = 0f
                        transitionRunning = false
                        incoming.evaluateJavascript("try{player&&player.unMute();player&&player.playVideo();}catch(e){}", null)
                        if (!forward) {
                            destroyStoryWeb(nextWeb)
                            nextWeb = null
                        }
                        prepareNext()
                    }
                    override fun onAnimationCancel(animation: android.animation.Animator) {
                        transitionRunning = false
                    }
                })
            }
            animator.start()
        }

        title.text = playlist[currentIndex].title
        currentWeb = makeStoryWeb(playlist[currentIndex], currentIndex, true)
        root.addView(currentWeb, 0, FrameLayout.LayoutParams(-1, -1))
        root.addView(close, FrameLayout.LayoutParams(dp(46), dp(46), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(18); marginEnd = dp(14)
        })
        root.addView(title, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        dialog.setContentView(root)
        dialog.setOnDismissListener {
            destroyStoryWeb(currentWeb)
            destroyStoryWeb(nextWeb)
            currentWeb = null
            nextWeb = null
        }
        dialog.show()
        dialog.window?.setLayout(-1, -1)
        dialog.window?.setFlags(
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN,
            android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
        )
        root.post { prepareNext() }
    }

    private data class WatchPlatform(val title: String, val subtitle: String, val icon: String, val homeUrl: String, val searchUrl: (String) -> String)

    private fun watchDiscoverScreen() {
        val platforms = listOf(
            WatchPlatform("YouTube", "الفيديوهات الرائجة", "▶", "https://m.youtube.com/feed/trending") { "https://m.youtube.com/results?search_query=${android.net.Uri.encode(it)}" },
            WatchPlatform("Shorts", "مقاطع قصيرة", "▣", "https://m.youtube.com/shorts") { "https://m.youtube.com/results?search_query=${android.net.Uri.encode(it)}+shorts" },
            WatchPlatform("TikTok", "اكتشف المقاطع", "♪", "https://www.tiktok.com/explore") { "https://www.tiktok.com/search?q=${android.net.Uri.encode(it)}" },
            WatchPlatform("Facebook Watch", "فيديوهات عامة", "f", "https://m.facebook.com/watch/") { "https://m.facebook.com/watch/search/?q=${android.net.Uri.encode(it)}" },
            WatchPlatform("Instagram Reels", "ريلز عامة", "◎", "https://www.instagram.com/reels/") { "https://www.instagram.com/explore/search/keyword/?q=${android.net.Uri.encode(it)}" },
            WatchPlatform("Vimeo", "أفلام ومقاطع", "V", "https://vimeo.com/watch") { "https://vimeo.com/search?q=${android.net.Uri.encode(it)}" },
            WatchPlatform("Dailymotion", "فيديوهات متنوعة", "D", "https://www.dailymotion.com/") { "https://www.dailymotion.com/search/${android.net.Uri.encode(it)}/videos" },
            WatchPlatform("Spotlight", "مقاطع قصيرة", "✦", "https://www.snapchat.com/spotlight") { "https://www.snapchat.com/spotlight" }
        )
        var selected = 0
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0xFF17283A.toInt() else 0xFF142D43.toInt())
                cornerRadii = floatArrayOf(0f,0f,0f,0f,dp(28).toFloat(),dp(28).toFloat(),dp(28).toFloat(),dp(28).toFloat())
            }
        }
        val topLine = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val back = TextView(this).apply {
            text = "‹"; textSize = 34f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29475F.toInt()) }
            setOnClickListener { if (screenStack.isNotEmpty()) { val previous = screenStack.removeLast(); showScreen(previous, false) } else home() }
        }
        topLine.addView(back, LinearLayout.LayoutParams(dp(42), dp(42)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(12),0,0,0) }
        brand.addView(txt("DOOSHAT WATCH", 19f, Color.WHITE, true))
        brand.addView(txt("كل الفيديوهات في مكان واحد", 11f, 0xFFB9D0DF.toInt()))
        topLine.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        val refresh = TextView(this).apply {
            text = "↻"; textSize = 24f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29475F.toInt()) }
        }
        topLine.addView(refresh, LinearLayout.LayoutParams(dp(42), dp(42)))
        val fullScreenButton = TextView(this).apply {
            text = "⛶"; textSize = 23f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29475F.toInt()) }
            visibility = View.GONE
            contentDescription = "تكبير TikTok لملء الشاشة"
        }
        topLine.addView(fullScreenButton, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginStart = dp(7) })
        header.addView(topLine)
        val intro = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(0xFF24445A.toInt()); cornerRadius = dp(22).toFloat()
                setStroke(dp(1), 0xFF42677D.toInt())
            }
        }
        intro.addView(txt("اكتشف، شغّل، وكمّل تصفّح", 17f, Color.WHITE, true))
        intro.addView(txt("تصفّح المحتوى العام داخل DOOSHAT من غير ما تحتاج تسجّل دخول هنا.", 12f, 0xFFD0E0E8.toInt()).apply { setPadding(0,dp(5),0,0) })
        header.addView(intro, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        root.addView(header, LinearLayout.LayoutParams(-1, -2))

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(4))
        }
        val search = EditText(this).apply {
            hint = "ابحث عن فيديو أو موضوع..."
            textSize = 13f; setSingleLine(true); setTextColor(C.white); setHintTextColor(C.muted)
            setPadding(dp(14), 0, dp(14), 0)
            background = GradientDrawable().apply {
                setColor(C.panel); cornerRadius = dp(22).toFloat()
                setStroke(dp(1), if (C.darkMode) 0xFF40566B.toInt() else 0xFFD9E3E9.toInt())
            }
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        }
        val go = TextView(this).apply {
            text = "بحث"; gravity = Gravity.CENTER; textSize = 13f; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { setColor(0xFF287FAE.toInt()); cornerRadius = dp(20).toFloat() }
        }
        searchRow.addView(search, LinearLayout.LayoutParams(0, dp(46), 1f))
        searchRow.addView(go, LinearLayout.LayoutParams(dp(68), dp(46)).apply { marginStart = dp(8) })
        root.addView(searchRow)

        val categoryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(dp(12), dp(5), dp(12), dp(8))
        }
        val categoryRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        categoryScroll.addView(categoryRow)
        root.addView(categoryScroll, LinearLayout.LayoutParams(-1, dp(54)))

        val web = android.webkit.WebView(this).apply {
            setBackgroundColor(if (C.darkMode) 0xFF101820.toInt() else Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mediaPlaybackRequiresUserGesture = true
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = settings.userAgentString
            webChromeClient = android.webkit.WebChromeClient()
            webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                    val scheme = request?.url?.scheme ?: return true
                    return scheme != "https" && scheme != "http"
                }
                override fun onReceivedError(view: android.webkit.WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
                    super.onReceivedError(view, request, error)
                    if (request?.isForMainFrame == true) toast("تعذر تحميل الصفحة. جرّب تحديثها أو منصة أخرى.")
                }
            }
        }
        go.setOnClickListener {
            val query = search.text?.toString().orEmpty().trim()
            if (query.isNotBlank()) { web.loadUrl(platforms[selected].searchUrl(query)); search.clearFocus() }
        }
        search.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                go.performClick(); true
            } else false
        }
        refresh.setOnClickListener { web.reload() }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        val footer = txt("بعض المنصات قد تقيّد التصفح العام أو تطلب تسجيل دخول حسب البلد والمحتوى.", 10f, C.muted).apply {
            gravity = Gravity.CENTER; setPadding(dp(10), dp(5), dp(10), dp(5))
        }
        root.addView(footer, LinearLayout.LayoutParams(-1, dp(28)))

        var isTikTokFullscreen = false
        var fullscreenBar: LinearLayout? = null
        var savedSystemUiVisibility = window.decorView.systemUiVisibility

        fun leaveTikTokFullscreen() {
            if (!isTikTokFullscreen) return
            isTikTokFullscreen = false
            fullscreenBar?.let { root.removeView(it) }
            fullscreenBar = null
            header.visibility = View.VISIBLE
            searchRow.visibility = View.VISIBLE
            categoryScroll.visibility = View.VISIBLE
            footer.visibility = View.VISIBLE
            fullScreenButton.text = "⛶"
            window.decorView.systemUiVisibility = savedSystemUiVisibility
            exitWatchFullscreen = null
        }

        fun enterTikTokFullscreen() {
            if (isTikTokFullscreen || selected != 2) return
            isTikTokFullscreen = true
            savedSystemUiVisibility = window.decorView.systemUiVisibility
            header.visibility = View.GONE
            searchRow.visibility = View.GONE
            categoryScroll.visibility = View.GONE
            footer.visibility = View.GONE

            val compactBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(5), dp(12), dp(5))
                background = GradientDrawable().apply {
                    setColor(if (C.darkMode) 0xFF142638.toInt() else 0xFF142D43.toInt())
                    cornerRadius = dp(18).toFloat()
                }
                elevation = dp(7).toFloat()
            }
            val homeButton = TextView(this).apply {
                text = "⌂"; textSize = 24f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29475F.toInt()) }
                contentDescription = "العودة إلى الصفحة الرئيسية"
                setOnClickListener {
                    leaveTikTokFullscreen()
                    screenStack.clear()
                    home()
                }
            }
            compactBar.addView(homeButton, LinearLayout.LayoutParams(dp(42), dp(42)))
            compactBar.addView(txt("DOOSHAT  •  TikTok", 13f, Color.WHITE, true),
                LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(12) })
            val exitButton = TextView(this).apply {
                text = "⤢"; textSize = 22f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29475F.toInt()) }
                contentDescription = "إغلاق وضع ملء الشاشة"
                setOnClickListener { leaveTikTokFullscreen() }
            }
            compactBar.addView(exitButton, LinearLayout.LayoutParams(dp(42), dp(42)))
            fullscreenBar = compactBar
            root.addView(compactBar, 0, LinearLayout.LayoutParams(-1, dp(54)).apply {
                setMargins(dp(8), dp(6), dp(8), dp(5))
            })
            window.decorView.systemUiVisibility =
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            fullScreenButton.text = "⤢"
            exitWatchFullscreen = {
                if (isTikTokFullscreen) {
                    leaveTikTokFullscreen()
                    true
                } else false
            }
        }

        fun loadPlatform(index: Int, query: String? = null) {
            if (isTikTokFullscreen) leaveTikTokFullscreen()
            selected = index
            fullScreenButton.visibility = if (index == 2) View.VISIBLE else View.GONE
            categoryRow.removeAllViews()
            platforms.forEachIndexed { i, platform ->
                val chip = TextView(this).apply {
                    text = platform.icon + "  " + platform.title
                    textSize = 12f; gravity = Gravity.CENTER
                    setPadding(dp(15), 0, dp(15), 0)
                    setTextColor(if (i == index) Color.WHITE else C.white)
                    background = GradientDrawable().apply {
                        setColor(if (i == index) 0xFF287FAE.toInt() else C.panel)
                        cornerRadius = dp(20).toFloat()
                        if (i == index) setStroke(dp(1), 0xFF67B6D7.toInt())
                    }
                    setOnClickListener { loadPlatform(i) }
                }
                categoryRow.addView(chip, LinearLayout.LayoutParams(-2, dp(38)).apply { marginEnd = dp(7) })
            }
            val target = if (query.isNullOrBlank()) platforms[index].homeUrl else platforms[index].searchUrl(query.trim())
            web.loadUrl(target)
        }
        fullScreenButton.setOnClickListener {
            if (isTikTokFullscreen) leaveTikTokFullscreen() else enterTikTokFullscreen()
        }
        showMainSection(root, 5)
        loadPlatform(0)
    }

    private fun iconImage(name: String, size: Int = 24, tint: Int = if (C.darkMode) Color.WHITE else Color.BLACK): ImageView =
        ImageView(this).apply {
            val resource = resources.getIdentifier(name, "drawable", packageName)
            if (resource != 0) setImageResource(resource)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setColorFilter(tint, android.graphics.PorterDuff.Mode.SRC_IN)
            layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        }

    private fun voiceRoomNavIcon(sizeDp: Int, tint: Int): View = object : View(this) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val side = minOf(width, height).toFloat()
            val cx = width / 2f; val cy = height / 2f
            val scale = side / 32f
            canvas.save(); canvas.translate(cx, cy); canvas.scale(scale, scale)
            p.color = tint; p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.strokeCap = Paint.Cap.ROUND
            canvas.save(); canvas.rotate(-24f, -5f, 2f)
            p.style = Paint.Style.FILL
            val body = android.graphics.Path().apply {
                moveTo(-13f, -5f); lineTo(-6f, -5f); lineTo(2f, -12f)
                quadTo(4f, -13f, 4f, -10f); lineTo(4f, 10f)
                quadTo(4f, 13f, 2f, 12f); lineTo(-6f, 5f); lineTo(-13f, 5f); close()
            }
            canvas.drawPath(body, p)
            p.style = Paint.Style.STROKE
            canvas.drawLine(-10f, -3f, -10f, 3f, p)
            canvas.restore()
            p.style = Paint.Style.STROKE
            canvas.drawArc(1f, -12f, 22f, 12f, -58f, 116f, false, p)
            canvas.drawArc(5f, -8f, 17f, 8f, -58f, 116f, false, p)
            p.style = Paint.Style.FILL
            val spark = android.graphics.Path().apply {
                moveTo(13f, -13f); lineTo(16f, -7f); lineTo(22f, -5f)
                lineTo(16f, -2f); lineTo(13f, 4f); lineTo(11f, -2f)
                lineTo(5f, -5f); lineTo(11f, -7f); close()
            }
            canvas.drawPath(spark, p)
            canvas.restore()
        }
    }.apply { contentDescription = "غرف صوتية" }

    private fun bottomBar(activeIndex: Int = 0): View {
        val bar = LinearLayout(this).apply {
            tag = "dooshat_bottom_navigation"
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(if (C.darkMode) 0xFF17212B.toInt() else Color.WHITE)
            elevation = dp(9).toFloat()
        }
        val navHost = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        val navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(dp(3), dp(4), dp(3), dp(4))
        }
        val slotWidth = (resources.displayMetrics.widthPixels / 6)
        val activeIndicator = View(this).apply {
            tag = "dooshat_navigation_indicator"
            background = GradientDrawable().apply {
                setColor(if (C.darkMode) 0x263A9BFF else 0x183A9BFF)
                cornerRadius = dp(13).toFloat()
            }
        }
        navHost.addView(activeIndicator, FrameLayout.LayoutParams(
            (slotWidth - dp(6)).coerceAtLeast(dp(32)), dp(44), Gravity.TOP or Gravity.LEFT
        ).apply { leftMargin = activeIndex * slotWidth + dp(3); topMargin = dp(2) })
        val items = listOf(
            Triple("ic_home", tr("الرئيسية"), 0),
            Triple("ic_messenger", tr("الدردشة"), 1),
            Triple("ic_friends", tr("الأصدقاء"), 2),
            Triple("ic_voice_room", tr("غرف صوتية"), 3),
            Triple("ic_profile", tr("الملف الشخصي"), 4),
            Triple("ic_video", tr("الفيديوهات"), 5)
        )
        items.forEach { (iconName, label, index) ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(0, dp(2), 0, dp(1))
                setOnClickListener {
                    when (index) {
                        0 -> { screenStack.clear(); home() }
                        1 -> privateMessagesScreen()
                        2 -> friendsScreen()
                        3 -> voiceRoomsScreen()
                        4 -> auth.currentUser?.uid?.let { profileScreen(it) } ?: loginScreen()
                        5 -> watchDiscoverScreen()
                    }
                }
            }
            val selected = index == activeIndex
            val tint = if (selected) 0xFF2796FF.toInt() else if (C.darkMode) Color.WHITE else 0xFF111820.toInt()
            item.addView(iconImage(iconName, if (index == 3) 27 else 25, tint), LinearLayout.LayoutParams(dp(27), dp(27)))
            item.addView(TextView(this).apply {
                text = label
                gravity = Gravity.CENTER
                textSize = 9f
                setTextColor(if (selected) 0xFF2796FF.toInt() else if (C.darkMode) 0xFFD0D8E0.toInt() else 0xFF606770.toInt())
                maxLines = 1
            }, LinearLayout.LayoutParams(-1, dp(16)))
            navRow.addView(item, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        navHost.addView(navRow, FrameLayout.LayoutParams(-1, -1))
        bar.addView(navHost, LinearLayout.LayoutParams(-1, dp(56)))
        return bar
    }

    private fun homeShortcut(): View {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, dp(8)) }
        row.addView(txt("DOOSHAT", 19f, C.white, true), LinearLayout.LayoutParams(0, dp(44), 1f))
        row.addView(topIcon("⌂") { screenStack.clear(); home() })
        return row
    }
    private fun topIcon(symbol: String, click: () -> Unit): View {
        val iconName = when (symbol) {
            "⌂" -> "ic_home"
            "⚙" -> "ic_settings"
            "♧" -> "ic_bell"
            "♟" -> "ic_friends"
            "⌕" -> "ic_search"
            "+" -> "ic_add"
            "☰" -> "ic_menu"
            "✕" -> "ic_close"
            "◖))" -> "ic_room_mic"
            "▶" -> "ic_watch"
            else -> "ic_more"
        }
        return FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(42))
            isClickable = true
            isFocusable = true
            contentDescription = when (symbol) {
                "⚙" -> "الإعدادات"
                "♧" -> "الإشعارات"
                "♟" -> "الأصدقاء"
                "◖))" -> "اختبار الميكروفون"
                "⌕" -> "بحث"
                else -> symbol
            }
            addView(iconImage(iconName, 22, if (C.darkMode) Color.WHITE else Color.BLACK),
                FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            if (symbol == "♧") {
                val badge = TextView(this@MainActivity).apply {
                    text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString()
                    textSize = 8.5f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        setColor(0xFFE53935.toInt())
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), C.bg)
                    }
                    visibility = if (unreadNotificationCount > 0) View.VISIBLE else View.GONE
                    minWidth = dp(16)
                }
                notificationBadgeView = badge
                addView(badge, FrameLayout.LayoutParams(dp(22), dp(17), Gravity.TOP or Gravity.END).apply {
                    topMargin = dp(1); rightMargin = dp(0)
                })
            }
            setOnClickListener { click() }
        }
    }

    private fun iconAction(iconName: String, description: String, click: () -> Unit): View =
        FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(42))
            isClickable = true
            isFocusable = true
            contentDescription = description
            addView(iconImage(iconName, 22, if (C.darkMode) Color.WHITE else 0xFF17212B.toInt()),
                FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER))
            setOnClickListener { click() }
        }

    private fun action(text: String, click: () -> Unit): View =
        TextView(this).apply {
            this.text = tr(text); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(0xFF174B34.toInt())
            background = shape(C.blue, C.blue, 0); setOnClickListener { click() }
        }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        background = shape(C.panel, C.panel, 0)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    }

    private fun showImageViewer(bitmap: Bitmap, postId: String = "", caption: String = "", ownerUid: String? = null) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(C.panel)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(txt("عرض الصورة", 18f, C.white, true), LinearLayout.LayoutParams(0, dp(48), 1f))
        val downloadButton = action("⬇ تحميل") { savePostImage(bitmap) }.apply {
            visibility = View.GONE
        }
        top.addView(downloadButton, LinearLayout.LayoutParams(dp(100), dp(42)))
        if (postId.isNotBlank() && !ownerUid.isNullOrBlank()) {
            val viewerUid = auth.currentUser?.uid.orEmpty()
            db.collection("posts").document(postId).get().addOnSuccessListener { postDoc ->
                val actualOwner = postDoc.getString("ownerUid").orEmpty()
                if (postDoc.exists() && actualOwner == ownerUid) {
                    loadFriendUids(viewerUid) { friends ->
                        if (canViewPost(postDoc, viewerUid, friends)) {
                            if (viewerUid == actualOwner) {
                                downloadButton.visibility = View.VISIBLE
                            } else {
                                db.collection("users").document(actualOwner).get()
                                    .addOnSuccessListener { ownerProfile ->
                                        if (ownerProfile.getBoolean("allowPostImageDownloads") != false) {
                                            downloadButton.visibility = View.VISIBLE
                                        }
                                    }
                            }
                        }
                    }
                }
            }
        }
        top.addView(action("✕") { (root.parent as? android.view.View)?.let { } ; (root.getTag() as? android.app.Dialog)?.dismiss() },
            LinearLayout.LayoutParams(dp(48), dp(42)).apply { marginStart = dp(6) })
        root.addView(top)

        val zoomImage = ZoomablePostImageView(this).apply {
            setImageBitmap(bitmap)
            setBackgroundColor(C.panel)
        }
        root.addView(zoomImage, LinearLayout.LayoutParams(-1, 0, 1f))

        if (caption.isNotBlank()) {
            root.addView(txt(caption, 15f, C.white).apply {
                setPadding(dp(8), dp(10), dp(8), dp(10))
            })
        } else {
            root.addView(txt("صورة المنشور", 13f, 0xFFB8C7C0.toInt()).apply {
                setPadding(dp(8), dp(8), dp(8), dp(8))
            })
        }

        root.addView(txt("التعليقات", 16f, C.white, true).apply {
            setPadding(dp(8), dp(8), dp(8), dp(6))
        })
        val commentList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val commentScroll = ScrollView(this).apply {
            addView(commentList)
        }
        root.addView(commentScroll, LinearLayout.LayoutParams(-1, dp(118)))
        val commentRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val commentInput = EditText(this).apply {
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            hint = "اكتب تعليقك على الصورة..."
            setTextColor(C.white); setHintTextColor(C.muted)
            background = GradientDrawable().apply { shape = GradientDrawable.RECTANGLE; setColor(C.bg); cornerRadius = dp(18).toFloat(); setStroke(dp(2), if (C.darkMode) 0xFF8AA9C5.toInt() else 0xFF91A9BF.toInt()) }
            setPadding(dp(16), dp(8), dp(16), dp(8))
            textSize = 14f
            minHeight = dp(46)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = true
        }
        commentRow.addView(commentInput, LinearLayout.LayoutParams(0, dp(46), 1f))
        val sendImageComment = action("إرسال") {
            if (postId.isBlank()) { toast("التعليقات متاحة لصور المنشورات فقط"); return@action }
            val user = auth.currentUser ?: run { loginScreen(); return@action }
            val value = commentInput.text.toString().trim()
            if (value.isBlank()) { toast("اكتب التعليق الأول"); return@action }
            db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
                val data = hashMapOf<String, Any>(
                    "uid" to user.uid,
                    "authorName" to (profile.getString("displayName") ?: "مستخدم DOOSHAT"),
                    "content" to value,
                    "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                )
                db.collection("posts").document(postId).collection("comments").add(data)
                    .addOnSuccessListener { commentRef -> sendPostPushNotificationViaAppsScript(user, postId, "post_comment", commentRef.id); playUiSound("comment"); commentInput.setText(""); loadImagePostComments(postId, commentList); toast("تم إضافة تعليقك") }
                    .addOnFailureListener { e -> toast(e.localizedMessage ?: "تعذر إضافة التعليق") }
            }.addOnFailureListener { toast("تعذر قراءة ملفك الشخصي") }
        }
        sendImageComment.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(15).toFloat()
            setColor(if (C.darkMode) 0xFF28669A.toInt() else 0xFF287FC0.toInt())
            setStroke(dp(1), if (C.darkMode) 0xFF5795C5.toInt() else 0xFF1D6EA8.toInt())
        }
        (sendImageComment as TextView).setTextColor(Color.WHITE)
        sendImageComment.setPadding(dp(12), 0, dp(12), 0)
        commentRow.addView(sendImageComment, LinearLayout.LayoutParams(dp(82), dp(46)).apply { marginStart = dp(8) })
        root.addView(commentRow, LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(8) })

        val dialog = android.app.Dialog(this, android.R.style.Theme_Material_NoActionBar_Fullscreen)
        root.setTag(dialog)
        dialog.setContentView(root)
        dialog.show()
        if (postId.isNotBlank()) loadImagePostComments(postId, commentList)
    }

    private fun loadImagePostComments(
        postId: String,
        target: LinearLayout,
        showEmptyMessage: Boolean = true,
        onLoaded: ((Int) -> Unit)? = null
    ) {
        target.removeAllViews()
        db.collection("posts").document(postId).collection("comments")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.ASCENDING).limit(100).get()
            .addOnSuccessListener { result ->
                if (result.isEmpty && showEmptyMessage) target.addView(txt("لسه مفيش تعليقات. اكتب أول تعليق.", 13f, C.silver))
                result.documents.forEach { item ->
                    val block = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                        setPadding(dp(10), dp(8), dp(10), dp(8))
                        background = shape(C.panel, if (C.darkMode) 0xFF344B48.toInt() else 0xFFDCE9E1.toInt(), 1)
                    }
                    val header = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutDirection = View.LAYOUT_DIRECTION_RTL
                    }
                    val avatar = ImageView(this).apply {
                        layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply { marginEnd = dp(9) }
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(C.bg) }
                        clipToOutline = true
                    }
                    val bitmap = decodeProfileImage(item.getString("photoData"))
                    if (bitmap != null) avatar.setImageBitmap(bitmap)
                    else {
                        avatar.setImageResource(brandLogoResource())
                        val commenterUid = item.getString("uid")
                        if (!commenterUid.isNullOrBlank()) {
                            db.collection("users").document(commenterUid).get().addOnSuccessListener { profile ->
                                val profileBitmap = decodeProfileImage(profile.getString("photoData"))
                                if (profileBitmap != null) avatar.setImageBitmap(profileBitmap)
                            }
                        }
                    }
                    header.addView(avatar)
                    header.addView(txt(item.getString("authorName") ?: "مستخدم DOOSHAT", 14f, C.white, true).apply {
                        gravity = Gravity.CENTER_VERTICAL
                    }, LinearLayout.LayoutParams(0, dp(38), 1f))
                    block.addView(header)
                    block.addView(txt(item.getString("content") ?: "", 14f, C.white).apply {
                        setPadding(dp(47), dp(5), dp(4), dp(2))
                    })
                    target.addView(block, LinearLayout.LayoutParams(-1, -2).apply {
                        bottomMargin = dp(7)
                    })
                }
                onLoaded?.invoke(result.size())
            }.addOnFailureListener { e ->
                target.addView(txt(e.localizedMessage ?: "تعذر تحميل التعليقات", 12f, 0xFFFFA0A0.toInt()))
            }
    }

    private fun savePostImage(bitmap: Bitmap) {
        try {
            val name = "DOOSHAT_${System.currentTimeMillis()}.jpg"
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DOOSHAT")
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val uri = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("تعذر إنشاء ملف الصورة")
            contentResolver.openOutputStream(uri)?.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)) throw IllegalStateException("تعذر حفظ الصورة")
            } ?: throw IllegalStateException("تعذر فتح ملف الصورة")
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                val done = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
                }
                contentResolver.update(uri, done, null, null)
            }
            toast("تم حفظ الصورة في معرض الصور داخل مجلد DOOSHAT")
        } catch (e: Exception) {
            toast(e.localizedMessage ?: "تعذر تحميل الصورة")
        }
    }

    private fun applyDooshatLetterSpans(text: Spannable) {
        text.getSpans(0, text.length, DooshatLogoLetterSpan::class.java).forEach { text.removeSpan(it) }
        Regex("[Dd]").findAll(text).forEach { match ->
            text.setSpan(DooshatLogoLetterSpan(dooshatSymbolTypeface), match.range.first, match.range.first + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun applyBrandAccent(view: View) {
        if (view is EditText) {
            if (logoStyledInputs.put(view, true) == null) {
                view.addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                    override fun afterTextChanged(s: Editable?) { s?.let { applyDooshatLetterSpans(it) } }
                })
            }
            applyDooshatLetterSpans(view.text)
            val raw = view.text?.toString().orEmpty()
            if (raw.contains("DOOSHAT", ignoreCase = true)) {
                val styled = android.text.SpannableString(view.text)
                Regex("DOOSHAT", RegexOption.IGNORE_CASE).findAll(raw).forEach { match ->
                    styled.setSpan(android.text.style.ForegroundColorSpan(0xFFE32636.toInt()),
                        match.range.first, match.range.first + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }
                applyDooshatLetterSpans(styled)
                val selectionStart = view.selectionStart
                val selectionEnd = view.selectionEnd
                view.setText(styled)
                view.setSelection(selectionStart.coerceIn(0, view.length()), selectionEnd.coerceIn(0, view.length()))
            }
        } else if (view is TextView) {
            val raw = view.text?.toString().orEmpty()
            val styled = android.text.SpannableStringBuilder(view.text)
            if (raw.contains("DOOSHAT", ignoreCase = true)) {
                Regex("DOOSHAT", RegexOption.IGNORE_CASE).findAll(raw).toList().asReversed().forEach { match ->
                    styled.setSpan(android.text.style.ForegroundColorSpan(0xFFE32636.toInt()),
                        match.range.first, match.range.first + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    // Isolate the Latin brand word from surrounding Arabic RTL text.
                    // This keeps the custom D glyph at the beginning of DOOSHAT.
                    if (match.range.first == 0 || raw.getOrNull(match.range.first - 1) != '\u2066') {
                        styled.insert(match.range.last + 1, "\u2069")
                        styled.insert(match.range.first, "\u2066")
                    }
                }
            }
            applyDooshatLetterSpans(styled)
            view.text = styled
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) applyBrandAccent(view.getChildAt(i))
        }
    }

    private fun txt(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = tr(text); textSize = size; setTextColor(color)
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            if (bold) typeface = Typeface.create(typeface, Typeface.BOLD)
            applyBrandAccent(this)
        }

    private fun shape(color: Int, stroke: Int, width: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(16).toFloat()
            if (width > 0) setStroke(dp(width), stroke)
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        incomingCallsListener?.remove()
        incomingCallsListener = null
        activeCallLogListener?.remove()
        activeCallLogListener = null
        stopCallTone()
        activeCallManager?.endCall()
        activeCallManager = null
        activeLiveKitAudioRoomManager?.release()
        activeLiveKitAudioRoomManager = null
        activeAudioRoomId?.let { roomId ->
            auth.currentUser?.uid?.let { uid ->
                db.collection(StudyRoomProtocol.ROOMS).document(roomId)
                    .collection(StudyRoomProtocol.PARTICIPANTS).document(uid)
                    .update(mapOf("state" to StudyRoomProtocol.STATE_LEFT, "micEnabled" to false,
                        "lastSeenAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()))
            }
        }
        updateExecutor.shutdownNow()
        super.onDestroy()
    }
}

private class StorySwipeFrameLayout(
    context: android.content.Context,
    private val onStorySwipe: (Int) -> Unit
) : FrameLayout(context) {
    private var downX = 0f
    private var downY = 0f
    private var swipeDirection = 0

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swipeDirection = 0
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (kotlin.math.abs(dy) > dp(58) && kotlin.math.abs(dy) > kotlin.math.abs(dx) * 1.2f) {
                    swipeDirection = if (dy < 0) 1 else -1
                    return true
                }
            }
        }
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            if (swipeDirection != 0) onStorySwipe(swipeDirection)
            swipeDirection = 0
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_CANCEL) swipeDirection = 0
        return true
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

private class ZoomablePostImageView(context: android.content.Context) : ImageView(context) {
    private val imageMatrixValue = android.graphics.Matrix()
    private val mappedImageRect = android.graphics.RectF()
    private var baseMatrixReady = false
    private val scaleDetector = android.view.ScaleGestureDetector(context,
        object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                val next = (currentScale * detector.scaleFactor).coerceIn(1f, 5f)
                val factor = next / currentScale
                currentScale = next
                imageMatrixValue.postScale(factor, factor, detector.focusX, detector.focusY)
                clampImageToBounds()
                imageMatrix = imageMatrixValue
                return true
            }
        })
    private var currentScale = 1f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false

    init {
        scaleType = ScaleType.MATRIX
        imageMatrix = imageMatrixValue
        isClickable = true
        isFocusable = true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val d = drawable ?: return
        if (w <= 0 || h <= 0 || d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0) return
        val source = android.graphics.RectF(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        val target = android.graphics.RectF(0f, 0f, w.toFloat(), h.toFloat())
        imageMatrixValue.setRectToRect(source, target, android.graphics.Matrix.ScaleToFit.CENTER)
        currentScale = 1f
        baseMatrixReady = true
        clampImageToBounds()
        imageMatrix = imageMatrixValue
    }

    // Keep at least one image edge aligned with each viewport edge; if the
    // image is smaller on an axis, center it instead of allowing empty drags.
    private fun clampImageToBounds() {
        if (!baseMatrixReady || width <= 0 || height <= 0) return
        val d = drawable ?: return
        mappedImageRect.set(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
        imageMatrixValue.mapRect(mappedImageRect)
        var dx = 0f
        var dy = 0f
        if (mappedImageRect.width() <= width) {
            dx = width / 2f - mappedImageRect.centerX()
        } else if (mappedImageRect.left > 0f) {
            dx = -mappedImageRect.left
        } else if (mappedImageRect.right < width) {
            dx = width - mappedImageRect.right
        }
        if (mappedImageRect.height() <= height) {
            dy = height / 2f - mappedImageRect.centerY()
        } else if (mappedImageRect.top > 0f) {
            dy = -mappedImageRect.top
        } else if (mappedImageRect.bottom < height) {
            dy = height - mappedImageRect.bottom
        }
        if (dx != 0f || dy != 0f) imageMatrixValue.postTranslate(dx, dy)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
                parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && event.pointerCount == 1 && !scaleDetector.isInProgress && currentScale > 1f) {
                    imageMatrixValue.postTranslate(event.x - lastX, event.y - lastY)
                    clampImageToBounds()
                    imageMatrix = imageMatrixValue
                }
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val remaining = if (event.actionIndex == 0) 1 else 0
                if (event.pointerCount > 1) {
                    lastX = event.getX(remaining)
                    lastY = event.getY(remaining)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return true
    }
}


// Finger-controlled horizontal navigation; vertical scrolling and pull-to-refresh keep priority.
private class SwipeFrameLayout(
    context: android.content.Context,
    private val pageIndex: Int,
    private val onDrawerSwipe: (Boolean) -> Unit,
    private val prepareNeighbor: (Int) -> View?,
    private val onPageSwipe: (Int) -> Unit
) : FrameLayout(context) {
    private var downX = 0f
    private var downY = 0f
    private var tracking = false
    private var drawerEdge = false
    private var pageGesture = false
    private var draggingChild: View? = null
    private var neighborChild: View? = null
    private var neighborDirection = 0
    private var drawerIsOpen = false

    fun performDrawerSwipe(open: Boolean) {
        if (pageIndex != 0) return
        drawerIsOpen = open
        onDrawerSwipe(open)
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                tracking = false
                // Drawer gesture is reserved for the home screen only.
                drawerEdge = pageIndex == 0 && downX <= dp(84)
                pageGesture = pageIndex in 0..5
                return false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - downX
                val dy = event.y - downY
                if (!tracking && kotlin.math.abs(dx) > dp(if (drawerEdge) 10 else 18) &&
                    kotlin.math.abs(dx) > kotlin.math.abs(dy) * (if (drawerEdge) 1.12f else 1.45f)) {
                    val validDrawer = drawerEdge && if (drawerIsOpen) dx < 0 else dx > 0
                    val validPage = pageGesture && !drawerEdge &&
                        ((dx < 0 && pageIndex < 5) || (dx > 0 && pageIndex > 0))
                    if (validDrawer || validPage) {
                        if (validPage) {
                            neighborDirection = if (dx < 0) 1 else -1
                            neighborChild?.let { removeView(it) }
                            val prepared = prepareNeighbor(neighborDirection) ?: return false
                            neighborChild = prepared
                            val current = getChildAt(0)
                            addView(prepared, 0, FrameLayout.LayoutParams(-1, -1))
                            prepared.translationX = if (neighborDirection > 0) width.toFloat() else -width.toFloat()
                            prepared.elevation = 0f
                            current?.elevation = dp(3).toFloat()
                            draggingChild = current
                        } else {
                            draggingChild = getChildAt(0)
                        }
                        tracking = true
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                tracking = false
                drawerEdge = false
                pageGesture = false
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (tracking) {
                    val dx = event.x - downX
                    if (drawerEdge) {
                        val amount = if (drawerIsOpen) dx.coerceAtMost(0f) else dx.coerceAtLeast(0f)
                        val drawer = getChildAt(childCount - 1)
                        if (drawer != null) drawer.translationX =
                            -dp(310).toFloat() + amount.coerceIn(0f, dp(310).toFloat())
                    } else {
                        // No fake preview layer: the live page follows the finger without revealing a placeholder.
                        val travel = dx.coerceIn(-width.toFloat(), width.toFloat())
                        draggingChild?.translationX = travel
                        draggingChild?.findViewWithTag<View>("dooshat_bottom_navigation")?.let { nav ->
                            nav.translationX = -travel
                            nav.findViewWithTag<View>("dooshat_navigation_indicator")?.translationX = -travel
                        }
                        neighborChild?.findViewWithTag<View>("dooshat_bottom_navigation")?.visibility = View.INVISIBLE
                        neighborChild?.translationX = (if (neighborDirection > 0) width.toFloat() else -width.toFloat()) + travel
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (tracking) {
                    val dx = event.x - downX
                    if (drawerEdge) {
                        val open = if (drawerIsOpen) dx > -dp(52) else dx > dp(52)
                        performDrawerSwipe(open)
                    } else {
                        // Settle on whichever page occupies the larger half of the screen.
                        val commit = kotlin.math.abs(dx) >= width * .50f
                        val child = draggingChild
                        val target = if (commit) if (dx < 0) -width.toFloat() else width.toFloat() else 0f
                        val neighbor = neighborChild
                        val nav = child?.findViewWithTag<View>("dooshat_bottom_navigation")
                        child?.animate()?.translationX(target)?.setDuration(if (commit) 150L else 170L)
                            ?.setInterpolator(android.view.animation.DecelerateInterpolator(1.2f))?.start()
                        nav?.animate()?.translationX(if (commit) -target else 0f)
                            ?.setDuration(if (commit) 150L else 170L)
                            ?.setInterpolator(android.view.animation.DecelerateInterpolator(1.2f))?.start()
                        nav?.findViewWithTag<View>("dooshat_navigation_indicator")?.animate()
                            ?.translationX(if (commit) -target else 0f)
                            ?.setDuration(if (commit) 150L else 170L)
                            ?.setInterpolator(android.view.animation.DecelerateInterpolator(1.2f))?.start()
                        neighbor?.animate()?.translationX(
                            if (commit) 0f else if (neighborDirection > 0) width.toFloat() else -width.toFloat()
                        )?.setDuration(if (commit) 150L else 170L)
                            ?.setInterpolator(android.view.animation.DecelerateInterpolator(1.2f))
                            ?.withEndAction {
                                if (commit) onPageSwipe(if (dx < 0) 1 else -1)
                                neighborChild?.let { removeView(it) }
                                neighborChild = null
                                child?.translationX = 0f
                            }?.start()
                    }
                }
                tracking = false
                drawerEdge = false
                pageGesture = false
                draggingChild = null
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                draggingChild?.animate()?.translationX(0f)?.setDuration(140L)?.start()
                draggingChild?.findViewWithTag<View>("dooshat_bottom_navigation")?.let { nav ->
                    nav.animate()?.translationX(0f)?.setDuration(140L)?.start()
                    nav.findViewWithTag<View>("dooshat_navigation_indicator")?.animate()
                        ?.translationX(0f)?.setDuration(140L)?.start()
                }
                neighborChild?.animate()?.translationX(
                    if (neighborDirection > 0) width.toFloat() else -width.toFloat()
                )?.setDuration(140L)?.withEndAction {
                    neighborChild?.let { removeView(it) }
                    neighborChild = null
                }?.start()
                if (drawerEdge) performDrawerSwipe(drawerIsOpen)
                tracking = false
                drawerEdge = false
                pageGesture = false
                draggingChild = null
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return tracking
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

private class OrbitLogoView(activity: Activity) : FrameLayout(activity) {
    init {
        clipChildren = false
        clipToPadding = false
        addView(DooshatOrbitMarkView(activity), LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT
        ))
    }
}


private class DooshatOrbitMarkView(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var phase = 0f
    private val logo: Bitmap? = run {
        val name = if (C.darkMode) "dooshat_logo_white" else "dooshat_logo_black"
        val id = resources.getIdentifier(name, "drawable", context.packageName)
        if (id == 0) null else {
            // The source PNGs are large; decode a small display-sized bitmap to avoid an OOM on startup.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeResource(resources, id, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
            BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            })
        }
    }
    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 4200L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { phase = it.animatedValue as Float; invalidate() }
    }
    init { setLayerType(View.LAYER_TYPE_SOFTWARE, null); setBackgroundColor(Color.TRANSPARENT) }
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!animator.isStarted) animator.start() else if (!animator.isRunning) animator.resume()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w=width.toFloat(); val h=height.toFloat()
        if(w<=0f||h<=0f)return
        val cx=w*.5f; val cy=h*.5f; val rx=w*.44f; val ry=h*.28f
        val tint=if(C.darkMode)Color.WHITE else Color.BLACK
        paint.style=Paint.Style.STROKE; paint.strokeCap=Paint.Cap.ROUND
        paint.strokeWidth=w*.03f; paint.color=tint; paint.alpha=155
        canvas.save(); canvas.rotate(-27f,cx,cy); canvas.drawOval(cx-rx,cy-ry,cx+rx,cy+ry,paint); canvas.restore()
        logo?.takeUnless { it.isRecycled }?.let { bitmap ->
            val scale=minOf(w*.58f/bitmap.width,h*.58f/bitmap.height)
            val dw=bitmap.width*scale; val dh=bitmap.height*scale
            paint.style=Paint.Style.FILL; paint.alpha=255
            canvas.drawBitmap(bitmap,null,android.graphics.RectF(cx-dw/2f,cy-dh/2f,cx+dw/2f,cy+dh/2f),paint)
        }
        val angle=Math.toRadians(phase.toDouble()); val tilt=Math.toRadians(-27.0)
        val x=rx*kotlin.math.cos(angle).toFloat(); val y=ry*kotlin.math.sin(angle).toFloat()
        val px=cx+x*kotlin.math.cos(tilt).toFloat()-y*kotlin.math.sin(tilt).toFloat()
        val py=cy+x*kotlin.math.sin(tilt).toFloat()+y*kotlin.math.cos(tilt).toFloat()
        val r=w*.065f
        paint.style=Paint.Style.FILL; paint.alpha=255
        paint.shader=android.graphics.RadialGradient(px-r*.3f,py-r*.34f,r*1.8f,
            intArrayOf(Color.WHITE,if(C.darkMode)0xFFB9D9F5.toInt() else 0xFF8CC9F4.toInt(),
                if(C.darkMode)0xFF477DA8.toInt() else 0xFF285A82.toInt()),null,android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(px,py,r,paint); paint.shader=null
        paint.style=Paint.Style.STROKE; paint.strokeWidth=w*.012f; paint.color=tint; paint.alpha=210
        canvas.drawCircle(px,py,r,paint); paint.alpha=255
    }
    override fun onDetachedFromWindow() {
        if (animator.isRunning) animator.pause()
        super.onDetachedFromWindow()
    }
}


private class PullRefreshContainer(
    context: android.content.Context,
    private val scroll: ScrollView,
    private val iconSize: Int,
    private val tint: Int,
    private val refresh: () -> Unit
) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = tint
        style = Paint.Style.STROKE
        strokeWidth = 2.6f * density
        strokeCap = Paint.Cap.ROUND
    }
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private val trigger = 76f * density
    private var downX = 0f
    private var downY = 0f
    private var pull = 0f
    private var dragging = false
    private var refreshing = false
    private var rotation = 0f
    private val spinnerAnimator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 850L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            rotation = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)
        addView(scroll, LayoutParams(-1, -1))
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val distance = event.y - downY
                if (!refreshing && scroll.scrollY <= 0 && distance > slop && distance > kotlin.math.abs(event.x - downX) * 1.35f) {
                    dragging = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
        }
        return super.onInterceptTouchEvent(event)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    pull = ((event.y - downY) * 0.55f).coerceAtMost(trigger * 1.55f)
                    invalidate()
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    val shouldRefresh = pull >= trigger
                    dragging = false
                    if (shouldRefresh && !refreshing) {
                        refreshing = true
                        pull = trigger
                        rotation = 0f
                        spinnerAnimator.start()
                        invalidate()
                        refresh()
                        postDelayed({
                            refreshing = false
                            spinnerAnimator.cancel()
                            rotation = 0f
                            pull = 0f
                            invalidate()
                        }, 1400)
                    } else {
                        pull = 0f
                        invalidate()
                    }
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return true
                }
            }
        }
        return true
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (pull <= 0f) return
        val cx = width / 2f
        val cy = (20f * density + pull * 0.40f).coerceAtMost(84f * density)
        val radius = 11f * density
        val progress = (pull / trigger).coerceIn(0f, 1f)
        paint.style = Paint.Style.STROKE
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeWidth = 2.8f * density
        paint.alpha = 42
        canvas.drawCircle(cx, cy, radius, paint)
        paint.alpha = 255
        val start = if (refreshing) -90f + rotation else -90f
        val sweep = if (refreshing) 292f else 300f * progress
        canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius, start, sweep, false, paint)
        val angle = Math.toRadians((start + sweep).toDouble())
        val tipX = cx + kotlin.math.cos(angle).toFloat() * radius
        val tipY = cy + kotlin.math.sin(angle).toFloat() * radius
        val tx = -kotlin.math.sin(angle).toFloat()
        val ty = kotlin.math.cos(angle).toFloat()
        val nx = kotlin.math.cos(angle).toFloat()
        val ny = kotlin.math.sin(angle).toFloat()
        val back = 6.2f * density
        val wing = 3.8f * density
        val path = android.graphics.Path().apply {
            moveTo(tipX, tipY)
            lineTo(tipX - tx * back + nx * wing, tipY - ty * back + ny * wing)
            lineTo(tipX - tx * back - nx * wing, tipY - ty * back - ny * wing)
            close()
        }
        paint.style = Paint.Style.FILL
        canvas.drawPath(path, paint)
    }
}

private class ProfileCropView(
    context: android.content.Context,
    private val source: Bitmap,
    private val circular: Boolean,
    private var cropAspect: Float = 2.35f
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val matrix = android.graphics.Matrix()
    private var zoom = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var baseScale = 1f
    private var initialized = false
    private var lastX = 0f
    private var lastY = 0f
    private var pinchStart = 0f
    private var zoomStart = 1f
    private val cropRect = android.graphics.RectF()
    private val scaleDetector = android.view.ScaleGestureDetector(context, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScaleBegin(detector: android.view.ScaleGestureDetector): Boolean {
            zoomStart = zoom
            return true
        }
        override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
            zoom = (zoom * detector.scaleFactor).coerceIn(1f, 5f)
            clampOffsets()
            invalidate()
            return true
        }
    })

    fun setCropAspectRatio(value: Float) { cropAspect = value.coerceIn(0.45f, 2.6f); initialized = false; invalidate() }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF101A25.toInt())
        val rectWidth: Float
        val rectHeight: Float
        if (circular) {
            val side = minOf(width.toFloat() - dp(24), height.toFloat() - dp(24))
            rectWidth = side
            rectHeight = side
        } else {
            val availableWidth = width.toFloat() - dp(20)
            val availableHeight = height.toFloat() - dp(24)
            rectWidth = minOf(availableWidth, availableHeight * cropAspect)
            rectHeight = rectWidth / cropAspect
        }
        val left = (width - rectWidth) / 2f
        val top = (height - rectHeight) / 2f
        cropRect.set(left, top, left + rectWidth, top + rectHeight)
        if (!initialized && cropRect.width() > 0 && cropRect.height() > 0) {
            baseScale = maxOf(cropRect.width() / source.width, cropRect.height() / source.height)
            offsetX = cropRect.centerX() - source.width * baseScale / 2f
            offsetY = cropRect.centerY() - source.height * baseScale / 2f
            initialized = true
        }
        val scale = baseScale * zoom
        matrix.reset()
        matrix.setScale(scale, scale)
        matrix.postTranslate(offsetX, offsetY)
        val save = canvas.save()
        canvas.clipRect(cropRect)
        canvas.drawBitmap(source, matrix, paint)
        canvas.restoreToCount(save)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = dp(2).toFloat()
        paint.color = 0xFF72D3A0.toInt()
        if (circular) canvas.drawCircle(cropRect.centerX(), cropRect.centerY(), cropRect.width() / 2f, paint)
        else canvas.drawRoundRect(cropRect, dp(16).toFloat(), dp(16).toFloat(), paint)
        paint.style = Paint.Style.FILL
    }

    private fun clampOffsets() {
        if (!initialized) return
        val scale = baseScale * zoom
        val minX = cropRect.right - source.width * scale
        val maxX = cropRect.left
        val minY = cropRect.bottom - source.height * scale
        val maxY = cropRect.top
        offsetX = if (minX > maxX) (minX + maxX) / 2f else offsetX.coerceIn(minX, maxX)
        offsetY = if (minY > maxY) (minY + maxY) / 2f else offsetY.coerceIn(minY, maxY)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = event.x; lastY = event.y; pinchStart = zoom; return true }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    offsetX += event.x - lastX
                    offsetY += event.y - lastY
                    clampOffsets()
                    invalidate()
                }
                lastX = event.x; lastY = event.y
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }

    fun getCroppedBitmap(): Bitmap {
        if (!initialized) throw IllegalStateException("الصورة لم تجهز بعد")
        val scale = baseScale * zoom
        var left = ((cropRect.left - offsetX) / scale).toInt().coerceIn(0, source.width - 1)
        var top = ((cropRect.top - offsetY) / scale).toInt().coerceIn(0, source.height - 1)
        var right = ((cropRect.right - offsetX) / scale).toInt().coerceIn(left + 1, source.width)
        var bottom = ((cropRect.bottom - offsetY) / scale).toInt().coerceIn(top + 1, source.height)
        if (circular) {
            val side = minOf(right - left, bottom - top).coerceAtLeast(1)
            val centerX = (left + right) / 2
            val centerY = (top + bottom) / 2
            left = (centerX - side / 2).coerceIn(0, source.width - side)
            top = (centerY - side / 2).coerceIn(0, source.height - side)
            right = left + side
            bottom = top + side
        }
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }
}


private class VoiceWaveformView(context: android.content.Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var active = false
    private var progress = 0f
    private val density = resources.displayMetrics.density
    fun setActive(value: Boolean) { active = value; invalidate() }
    fun setProgress(value: Float) { progress = value.coerceIn(0f, 1f); invalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = 27
        val gap = 3.2f * density
        val barWidth = ((width - gap * (count - 1)) / count).coerceAtLeast(2f)
        val center = height / 2f
        val phase = android.os.SystemClock.elapsedRealtime() / 145.0
        for (i in 0 until count) {
            val wave = kotlin.math.abs(kotlin.math.sin(phase + i * 0.57))
            val pulse = if (active) (0.18 + wave * 0.82).toFloat() else 0.22f
            val barHeight = (height * 0.78f * pulse).coerceAtLeast(3f * density)
            val left = i * (barWidth + gap)
            paint.color = if (i.toFloat() / count <= progress) 0xFF1D9B68.toInt()
                else if (active) 0xFF6E9F87.toInt() else 0xFF8AA99A.toInt()
            canvas.drawRoundRect(left, center - barHeight / 2f, left + barWidth, center + barHeight / 2f, barWidth, barWidth, paint)
        }
    }
}
