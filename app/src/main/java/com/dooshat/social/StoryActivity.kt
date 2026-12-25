package com.dooshat.social

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.Base64
import java.io.File
import java.io.FileOutputStream
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.firebase.Timestamp
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import java.net.HttpURLConnection
import java.net.URL
import java.util.Date
import java.util.concurrent.Executors

class StoryActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private var mediaUri: Uri? = null
    private var musicUri: Uri? = null
    private var editingId: String? = null
    private var mediaUrl: String? = null
    private var musicUrl: String? = null
    private var musicName: String = ""
    private var musicBadge: TextView? = null
    private var mediaType = "image"
    private var caption: EditText? = null
    private var overlay: EditText? = null
    private var privacy: Spinner? = null
    private var musicInfo: TextView? = null
    private var mediaStatus: TextView? = null
    private var mediaPreview: ImageView? = null
    private var videoPreview: VideoView? = null
    private var videoSeekBar: SeekBar? = null
    private var videoTimeLabel: TextView? = null
    private var videoProgressRunnable: Runnable? = null
    private var videoStartMs: Int = 0
    private var videoDurationMs: Int = 15000
    private var musicSeekBar: SeekBar? = null
    private var musicTimeLabel: TextView? = null
    private var musicPreviewButton: TextView? = null
    private var musicProgressRunnable: Runnable? = null
    private var storyPreviewElapsedMs = 0
    private var storyPreviewTimer: Runnable? = null
    private var musicBanner: View? = null
    private var storyEditorToolbar: View? = null
    private var storyEditorCaption: View? = null
    private var previewOverlay: TextView? = null
    private var overlayX = 0.5f
    private var overlayY = 0.5f
    private var overlayColor = Color.WHITE
    private var overlaySize = 26f
    private var overlaySticker = ""
    private var overlayTypeface = "normal"
    private var overlayBackground = "none"
    private var overlayAlignment = "center"
    private var overlayRotation = 0f
    private var overlayBold = false
    private var overlayItalic = false
    private var selectedFilter = "normal"
    private var musicVolume = 100
    private var musicStartMs = 0
    private var musicDurationMs = 15000
    private var previewMusicPlayer: MediaPlayer? = null
    private var storyRecorder: MediaRecorder? = null
    private var storyVoiceFile: File? = null
    private var storyTransformer: Transformer? = null
    private val audioHandler = Handler(Looper.getMainLooper())
    private var recordLimit: Runnable? = null
    private var musicLoop: Runnable? = null
    private val bg = 0xFFF3F8FF.toInt()
    private val panel = 0xFFEAF3FF.toInt()
    private val green = 0xFF2386CF.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (auth.currentUser == null) { finish(); return }
        val sourceCaption = intent.getStringExtra("sourcePostCaption")
        val sourceImage = intent.getStringExtra("sourcePostImageData").orEmpty()
        if (sourceCaption != null || sourceImage.isNotBlank()) {
            try {
                val file = File(cacheDir, "story_from_post_" + System.currentTimeMillis() + ".jpg")
                if (sourceImage.isNotBlank()) {
                    FileOutputStream(file).use { it.write(Base64.decode(sourceImage, Base64.DEFAULT)) }
                } else {
                    val bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(0xFF123C62.toInt())
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.WHITE; textSize = 58f; textAlign = Paint.Align.CENTER
                        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
                    }
                    val words = (sourceCaption ?: "منشور من DOOSHAT").take(52)
                    canvas.drawText(words, 540f, 960f, paint)
                    FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                    bitmap.recycle()
                }
                mediaUri = Uri.fromFile(file)
                mediaType = "image"
            } catch (_: Exception) { toast("تعذر تجهيز المنشور كستوري") }
            drawEditor(mapOf("caption" to (sourceCaption ?: "")))
        } else {
            dashboard()
            val openId = intent.getStringExtra("openStoryId")
            if (!openId.isNullOrBlank()) {
                db.collection("stories").document(openId).get().addOnSuccessListener { story ->
                    if (story.exists()) viewer(story.id, story.data ?: emptyMap())
                    else toast("الستوري انتهت أو لم تعد متاحة")
                }
            }
        }
    }

    private fun label(s: String, size: Float = 14f, color: Int = Color.WHITE, bold: Boolean = false) =
        TextView(this).apply {
            text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

    private fun btn(s: String, click: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; setOnClickListener { click() }
    }

    private fun page(title: String) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(16, 14, 16, 20); setBackgroundColor(bg)
        }
        root.addView(label(title, 22f, 0xFF163B5A.toInt(), true), LinearLayout.LayoutParams(-1, 52))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun dashboard() {
        page("قصص DOOSHAT")
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val muted = 0xFF6B8499.toInt()
        val border = 0xFFC9DFF5.toInt()
        val accent = 0xFF2386CF.toInt()

        fun framed(color: Int = panel, radius: Int = 20): GradientDrawable =
            GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(radius).toFloat()
                setStroke(dp(1), border)
            }

        fun sectionTitle(text: String): TextView =
            label(text, 16f, 0xFF163B5A.toInt(), true).apply {
                setPadding(dp(2), dp(8), dp(2), dp(8))
            }

        fun actionCard(title: String, subtitle: String, icon: String, primary: Boolean, action: () -> Unit): LinearLayout {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(14), dp(12), dp(14))
                background = framed(if (primary) 0xFFDCE8DD.toInt() else panel, 18)
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            val symbol = label(icon, 25f, if (primary) accent else 0xFF42617C.toInt(), true).apply { gravity = Gravity.CENTER }
            card.addView(symbol, LinearLayout.LayoutParams(-1, dp(34)))
            card.addView(label(title, 14f, 0xFF163B5A.toInt(), true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, dp(28)))
            card.addView(label(subtitle, 10f, muted).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, dp(22)))
            return card
        }

        val intro = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = framed(0xFFE8E4D9.toInt(), 22)
        }
        intro.addView(label("مساحتك للحظات اليومية", 19f, 0xFF163B5A.toInt(), true))
        intro.addView(label("أنشئ ستوري جديدة أو تابع قصصك وقصص الأصدقاء من مكان واحد.", 12f, muted).apply {
            setPadding(0, dp(6), 0, dp(2))
        })
        root.addView(intro, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(actionCard("إنشاء ستوري", "شارك لحظتك الآن", "＋", true) { editor(null) },
            LinearLayout.LayoutParams(0, dp(116), 1f).apply { marginEnd = dp(6) })
        actions.addView(actionCard("تحديث القصص", "عرض أحدث القصص", "↻", false) { dashboard() },
            LinearLayout.LayoutParams(0, dp(116), 1f).apply { marginStart = dp(6) })
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(18) })

        val listHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        listHeader.addView(sectionTitle("القصص النشطة"), LinearLayout.LayoutParams(0, dp(42), 1f))
        listHeader.addView(label("تختفي القصص بعد 12 ساعة", 10f, muted))
        root.addView(listHeader)

        val listFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = framed(0xFFE8E4D9.toInt(), 20)
        }
        root.addView(listFrame, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

        val loading = label("◌  جاري تحميل القصص…", 12f, accent).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(18), dp(8), dp(18))
        }
        listFrame.addView(loading)
        val uid = auth.currentUser?.uid ?: return
        val storyDocs = linkedMapOf<String, com.google.firebase.firestore.DocumentSnapshot>()
        var completed = 0
        var friendQueriesDone = 0
        var friendStoriesPending = 0
        var friendLoadingComplete = false
        val loadErrors = mutableListOf<String>()
        fun renderStories() {
            if (completed < 2 || !friendLoadingComplete) return
            loading.visibility = View.GONE
            if (listFrame.childCount > 1) listFrame.removeViews(1, listFrame.childCount - 1)
            val now = System.currentTimeMillis()
            val items = storyDocs.values.filter {
                val createdAt = it.getTimestamp("createdAt")?.toDate()?.time ?: 0L
                val expiry = it.getTimestamp("expiresAt")?.toDate()?.time
                    ?: if (createdAt > 0L) createdAt + 12L * 60L * 60L * 1000L else 0L
                expiry > now
            }.sortedByDescending { it.getTimestamp("createdAt")?.toDate()?.time ?: 0L }
            if (items.isEmpty() && listFrame.childCount <= 1) {
                val empty = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(24), dp(12), dp(24))
                }
                if (loadErrors.isNotEmpty()) {
                    empty.addView(label("تعذر تحميل القصص", 14f, 0xFF163B5A.toInt(), true).apply { gravity = Gravity.CENTER })
                    empty.addView(label(loadErrors.joinToString(" • "), 11f, muted).apply { gravity = Gravity.CENTER })
                } else {
                    empty.addView(label("◌", 30f, accent).apply { gravity = Gravity.CENTER })
                    empty.addView(label("لا توجد قصص نشطة حاليًا", 14f, 0xFF163B5A.toInt(), true).apply { gravity = Gravity.CENTER })
                    empty.addView(label("ابدأ بمشاركة أول لحظة مع أصحابك.", 11f, muted).apply { gravity = Gravity.CENTER })
                }
                listFrame.addView(empty)
            }
            items.forEach { doc ->
                val own = doc.getString("ownerUid") == uid
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    background = framed(panel, 16)
                }
                val details = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(10), 0, 0, 0)
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                }
                val preview = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = framed(0xFFDCE8DD.toInt(), 10)
                    clipToOutline = true
                }
                card.addView(preview, LinearLayout.LayoutParams(dp(76), dp(128)))
                val previewUrl = doc.getString("mediaUrl").orEmpty()
                if (previewUrl.isNotBlank()) io.execute {
                    try {
                        val bitmap = URL(previewUrl).openStream().use { BitmapFactory.decodeStream(it) }
                        if (bitmap != null) runOnUiThread { if (preview.parent != null) preview.setImageBitmap(bitmap) }
                    } catch (_: Exception) {}
                }
                card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                val nameRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val avatarMark = label("◉", 18f, accent, true).apply {
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFDCE8DD.toInt()) }
                }
                nameRow.addView(avatarMark, LinearLayout.LayoutParams(dp(38), dp(38)))
                val nameColumn = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(9), 0, 0, 0)
                }
                nameColumn.addView(label(doc.getString("authorName") ?: "مستخدم DOOSHAT", 14f, 0xFF163B5A.toInt(), true))
                nameColumn.addView(label(if (own) "قصتك" else "من مجتمع DOOSHAT", 10f, accent))
                nameRow.addView(nameColumn, LinearLayout.LayoutParams(0, -2, 1f))
                nameRow.addView(label(if (doc.getString("mediaType") == "video") "▶ فيديو" else "▧ صورة", 10f, muted))
                details.addView(nameRow)

                val captionText = doc.getString("caption").orEmpty().ifBlank { "ستوري بدون وصف" }
                details.addView(label(captionText, 12f, muted).apply {
                    setPadding(dp(2), dp(10), dp(2), dp(10))
                })
                val buttons = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER
                }
                fun smallAction(text: String, action: () -> Unit): TextView =
                    label(text, 11f, 0xFF163B5A.toInt(), true).apply {
                        gravity = Gravity.CENTER
                        setPadding(dp(8), dp(10), dp(8), dp(10))
                        background = framed(0xFFF0EBE1.toInt(), 12)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener { action() }
                    }
                buttons.addView(smallAction("فتح الستوري  ◉") { viewer(doc.id, doc.data ?: emptyMap()) },
                    LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(4) })
                if (own) {
                    buttons.addView(smallAction("إدارة قصتك  ⋯") { ownerOptions(doc.id) },
                        LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(4) })
                } else {
                    buttons.addView(smallAction("إبلاغ  ⚑") { report(doc.id) },
                        LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginStart = dp(4) })
                }
                details.addView(buttons)
                listFrame.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                    if (listFrame.childCount > 1) topMargin = dp(10)
                })
            }
        }
        db.collection("stories").whereEqualTo("visibility", "public").get()
            .addOnSuccessListener { snap -> snap.documents.forEach { storyDocs[it.id] = it }; completed++; renderStories() }
            .addOnFailureListener { e -> loadErrors.add("العامة: " + (e.message ?: "صلاحيات Firestore")); completed++; renderStories() }
        db.collection("stories").whereEqualTo("ownerUid", uid).get()
            .addOnSuccessListener { snap -> snap.documents.forEach { storyDocs[it.id] = it }; completed++; renderStories() }
            .addOnFailureListener { e -> loadErrors.add("قصصك: " + (e.message ?: "صلاحيات Firestore")); completed++; renderStories() }
        val friendUids = mutableSetOf<String>()
        fun finishFriendLoading() {
            friendQueriesDone++
            if (friendQueriesDone == 2) {
                friendStoriesPending = friendUids.size
                if (friendStoriesPending == 0) {
                    friendLoadingComplete = true
                    renderStories()
                } else {
                    friendUids.forEach { friendUid ->
                        db.collection("stories").whereEqualTo("ownerUid", friendUid)
                            .whereEqualTo("visibility", "friends").get()
                            .addOnSuccessListener { snap ->
                                snap.documents.forEach { storyDocs[it.id] = it }
                                friendStoriesPending--
                                if (friendStoriesPending == 0) friendLoadingComplete = true
                                renderStories()
                            }
                            .addOnFailureListener { e ->
                                loadErrors.add("قصص الأصدقاء: " + (e.message ?: "تعذر التحميل"))
                                friendStoriesPending--
                                if (friendStoriesPending == 0) friendLoadingComplete = true
                                renderStories()
                            }
                    }
                }
            }
        }
        fun collectAccepted(snapshot: com.google.firebase.firestore.QuerySnapshot, sentByMe: Boolean) {
            snapshot.documents.forEach { request ->
                if (request.getString("status") == "accepted") {
                    val other = if (sentByMe) request.getString("recipientUid") else request.getString("senderUid")
                    if (!other.isNullOrBlank() && other != uid) friendUids.add(other)
                }
            }
            finishFriendLoading()
        }
        db.collection("friendRequests").whereEqualTo("senderUid", uid).get()
            .addOnSuccessListener { collectAccepted(it, true) }
            .addOnFailureListener { e -> loadErrors.add("طلبات الصداقة: " + (e.message ?: "تعذر التحميل")); finishFriendLoading() }
        db.collection("friendRequests").whereEqualTo("recipientUid", uid).get()
            .addOnSuccessListener { collectAccepted(it, false) }
            .addOnFailureListener { e -> loadErrors.add("طلبات الصداقة: " + (e.message ?: "تعذر التحميل")); finishFriendLoading() }
    }

    private fun editor(id: String?) {
        editingId = id; mediaUri = null; musicUri = null; mediaUrl = null; musicUrl = null; musicName = ""; mediaType = "image"
        if (id == null) drawEditor(emptyMap())
        else db.collection("stories").document(id).get().addOnSuccessListener { doc ->
            if (doc.getString("ownerUid") != auth.currentUser?.uid) { toast("مش مسموح بالتعديل"); return@addOnSuccessListener }
            mediaUrl = doc.getString("mediaUrl"); mediaType = doc.getString("mediaType") ?: "image"
            musicUrl = doc.getString("musicUrl"); musicName = doc.getString("musicName").orEmpty(); drawEditor(doc.data ?: emptyMap())
        }.addOnFailureListener { toast("تعذر فتح الستوري") }
    }

    private fun drawEditor(data: Map<String, Any>) {
        overlayX = (data["overlayX"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: 0.5f
        overlayY = (data["overlayY"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: 0.5f
        overlayColor = (data["overlayColor"] as? Number)?.toInt() ?: Color.WHITE
        overlaySize = (data["overlaySize"] as? Number)?.toFloat()?.coerceIn(14f, 48f) ?: 26f
        overlaySticker = data["overlaySticker"] as? String ?: ""
        overlayTypeface = data["overlayTypeface"] as? String ?: "normal"
        overlayBackground = data["overlayBackground"] as? String ?: "none"
        overlayAlignment = data["overlayAlignment"] as? String ?: "center"
        overlayRotation = (data["overlayRotation"] as? Number)?.toFloat() ?: 0f
        overlayBold = data["overlayBold"] as? Boolean ?: false
        overlayItalic = data["overlayItalic"] as? Boolean ?: false
        selectedFilter = data["storyFilter"] as? String ?: "normal"
        musicVolume = (data["musicVolume"] as? Number)?.toInt()?.coerceIn(0, 100) ?: 100
        musicStartMs = (data["musicStartMs"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
        musicDurationMs = (data["musicDurationMs"] as? Number)?.toInt()?.coerceIn(1000, 15000) ?: 15000

        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(6))
            setBackgroundColor(0xFFF3F8FF.toInt())
        }
        setContentView(root)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = 0xFFEAF3FF.toInt()
        window.navigationBarColor = 0xFFEAF3FF.toInt()

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(label(if (editingId == null) "إنشاء ستوري" else "تعديل الستوري", 19f, 0xFF163B5A.toInt(), true),
            LinearLayout.LayoutParams(0, dp(46), 1f))
        header.addView(btn("إغلاق") { dashboard() }, LinearLayout.LayoutParams(dp(82), dp(42)))
        root.addView(header)

        val previewFrame = FrameLayout(this).apply {
            setBackgroundColor(0xFF142B40.toInt())
        }
        mediaPreview = ImageView(this).apply {
            setBackgroundColor(0xFF142B40.toInt())
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "معاينة الستوري"
            setColorFilter(storyColorFilter(selectedFilter))
        }
        previewFrame.addView(mediaPreview, FrameLayout.LayoutParams(-1, -1))
        videoPreview = VideoView(this).apply { visibility = View.GONE; setBackgroundColor(Color.BLACK) }
        previewFrame.addView(videoPreview, FrameLayout.LayoutParams(-1, -1))
        val videoControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply { setColor(0x99000000.toInt()); cornerRadius = dp(18).toFloat() }
            visibility = View.GONE
        }
        val videoRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val videoPlay = TextView(this).apply {
            text = "▶"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setOnClickListener { val player = videoPreview ?: return@setOnClickListener; if (player.isPlaying) { player.pause(); text = "▶" } else { player.start(); text = "Ⅱ" } }
        }
        videoRow.addView(videoPlay, LinearLayout.LayoutParams(dp(34), dp(30)))
        videoTimeLabel = TextView(this).apply { text = "00:00 / 00:00"; textSize = 11f; setTextColor(Color.WHITE); gravity = Gravity.CENTER_VERTICAL }
        videoRow.addView(videoTimeLabel, LinearLayout.LayoutParams(-1, dp(30)))
        videoControls.addView(videoRow)
        videoSeekBar = SeekBar(this).apply {
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(0xFF72BDFF.toInt())
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) videoPreview?.let { player -> if (player.duration > 0) player.seekTo(videoStartMs + (videoDurationMs * value) / 1000) }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        videoControls.addView(videoSeekBar, LinearLayout.LayoutParams(-1, dp(28)))
        previewFrame.addView(videoControls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        previewOverlay = TextView(this).apply {
            text = (overlaySticker + " " + (data["overlayText"] as? String).orEmpty()).trim()
            setTextColor(overlayColor)
            textSize = overlaySize
            setShadowLayer(5f, 1f, 2f, Color.BLACK)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(6), dp(10), dp(6))
            isClickable = true
            isFocusable = true
        }
        applyOverlayStyle()
        previewFrame.addView(previewOverlay, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        previewFrame.post { placePreviewOverlay() }
        var dragOffsetX = 0f
        var dragOffsetY = 0f
        var touchStartX = 0f
        var touchStartY = 0f
        previewOverlay?.setOnTouchListener { view, event ->
            val frame = view.parent as? FrameLayout ?: return@setOnTouchListener false
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    frame.requestDisallowInterceptTouchEvent(true)
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    dragOffsetX = event.rawX - view.x
                    dragOffsetY = event.rawY - view.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    view.isPressed = true
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val maxX = (frame.width - view.width).coerceAtLeast(0).toFloat()
                    val maxY = (frame.height - view.height).coerceAtLeast(0).toFloat()
                    view.x = (event.rawX - dragOffsetX).coerceIn(0f, maxX)
                    view.y = (event.rawY - dragOffsetY).coerceIn(0f, maxY)
                    true
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    view.isPressed = false
                    frame.requestDisallowInterceptTouchEvent(false)
                    overlayX = ((view.x + view.width / 2f) / frame.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    overlayY = ((view.y + view.height / 2f) / frame.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    if (kotlin.math.abs(event.rawX - touchStartX) < dp(10) && kotlin.math.abs(event.rawY - touchStartY) < dp(10)) beginInlineOverlayEdit()
                    true
                }
                else -> true
            }
        }
        root.addView(previewFrame, LinearLayout.LayoutParams(-1, 0, 1f).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        })
        musicBadge = TextView(this).apply {
            text = "♫"; textSize = 22f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xDD2386CF.toInt()); setStroke(dp(2), Color.WHITE) }
            elevation = dp(8).toFloat()
            visibility = View.VISIBLE
            contentDescription = "إعدادات موسيقى الستوري"
            setOnClickListener { showMusicOptions() }
        }
        previewFrame.addView(musicBadge, FrameLayout.LayoutParams(dp(52), dp(52), Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dp(14); bottomMargin = dp(14)
        })

        mediaStatus = label("اختار صورة أو فيديو لبدء الستوري", 11f, 0xFF54718B.toInt())
        root.addView(mediaStatus, LinearLayout.LayoutParams(-1, dp(25)))
        if (mediaUri != null) showPreview(mediaUri!!, mediaType == "video")
        else if (!mediaUrl.isNullOrBlank()) loadRemotePreview(mediaUrl!!, mediaType == "video")

        caption = EditText(this).apply {
            hint = "اكتب وصف الستوري (اختياري)"
            setText(data["caption"] as? String ?: "")
            setTextColor(0xFF163B5A.toInt())
            setHintTextColor(0xFF71879A.toInt())
            setBackground(GradientDrawable().apply {
                setColor(0xFFEAF3FF.toInt()); cornerRadius = dp(16).toFloat()
            })
            setPadding(dp(12), 0, dp(12), 0)
            setSingleLine(true)
            textSize = 13f
        }
        root.addView(caption, LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(6) })
        storyEditorCaption = caption

        overlay = EditText(this).apply {
            setText(data["overlayText"] as? String ?: "")
            visibility = View.GONE
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    previewOverlay?.text = (overlaySticker + " " + s.toString()).trim()
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }

        privacy = Spinner(this).apply {
            adapter = ArrayAdapter(this@StoryActivity, android.R.layout.simple_spinner_dropdown_item, listOf("عام", "الأصدقاء", "أنا فقط"))
            setSelection(when (data["visibility"] as? String) { "friends" -> 1; "private" -> 2; else -> 0 })
            visibility = View.GONE
        }
        musicInfo = label(if (musicUri != null || musicUrl != null) "تمت إضافة صوت — المقطع 15 ثانية" else "بدون موسيقى", 11f, green)
        musicInfo?.visibility = View.VISIBLE

        val toolbarScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackground(GradientDrawable().apply {
                setColor(0xFFE4F1FC.toInt())
                cornerRadius = dp(18).toFloat()
            })
        }
        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(5), dp(5), dp(5), dp(5))
        }
        fun tool(title: String, icon: String, action: () -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(7), dp(5), dp(12), dp(5))
                background = GradientDrawable().apply { setColor(0xFFD6EAFE.toInt()); cornerRadius = dp(28).toFloat() }
                isClickable = true; isFocusable = true; setOnClickListener { action() }
            }
            val badge = TextView(this).apply {
                text = icon; textSize = 18f; gravity = Gravity.CENTER; setTextColor(0xFFF7F3E9.toInt())
                background = GradientDrawable().apply { setColor(0xFF2386CF.toInt()); shape = GradientDrawable.OVAL }
            }
            item.addView(badge, LinearLayout.LayoutParams(dp(38), dp(38)))
            item.addView(label(title, 12f, 0xFF173B5B.toInt(), true).apply { setPadding(dp(8), 0, 0, 0) })
            toolbar.addView(item, LinearLayout.LayoutParams(-2, dp(48)).apply { leftMargin = dp(4); rightMargin = dp(4) })
        }

        tool("الوسائط", "＋") {
            startActivityForResult(Intent(this, DooshatMediaPickerActivity::class.java), 7201)
        }
        tool("النص", "T") { openTextStudio() }
        tool("فلاتر", "🖼") {
            val names = arrayOf("عادي", "أبيض وأسود", "دافئ", "بارد")
            val keys = arrayOf("normal", "mono", "warm", "cool")
            AlertDialog.Builder(this).setTitle("فلتر الصورة").setItems(names) { _, i ->
                selectedFilter = keys[i]
                mediaPreview?.setColorFilter(storyColorFilter(selectedFilter))
            }.show()
        }
        tool("مايك", "🎙") { if (storyRecorder == null) startStoryVoiceRecording() else stopStoryVoiceRecording() }
        tool("الصوت", "🔊") {
            val seek = SeekBar(this).apply { max = 100; progress = musicVolume }
            AlertDialog.Builder(this).setTitle("مستوى صوت الموسيقى")
                .setView(seek).setPositiveButton("تم", null).show()
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) { musicVolume = progress }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        tool("الخصوصية", "🔒") {
            val names = arrayOf("عام", "الأصدقاء", "أنا فقط")
            AlertDialog.Builder(this).setTitle("مين يشوف الستوري؟").setSingleChoiceItems(names, privacy?.selectedItemPosition ?: 0) { dialog, which ->
                privacy?.setSelection(which)
                dialog.dismiss()
            }.show()
        }
        tool("نشر", "✓") { save() }
        toolbarScroll.addView(toolbar)
        storyEditorToolbar = toolbarScroll
        root.addView(toolbarScroll, LinearLayout.LayoutParams(-1, dp(70)))
        musicInfo?.let { it.visibility = View.GONE }
        val audioBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(6), dp(12), dp(6))
            background = GradientDrawable().apply { setColor(0xFFE5F1FC.toInt()); cornerRadius = dp(18).toFloat() }
            visibility = if (musicUri != null || !musicUrl.isNullOrBlank()) View.VISIBLE else View.GONE
        }
        val audioHeader = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        musicPreviewButton = TextView(this).apply {
            text = "▶"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(0xFF17466D.toInt())
            setOnClickListener { toggleStoryPreview() }
        }
        audioHeader.addView(musicPreviewButton, LinearLayout.LayoutParams(dp(36), dp(30)))
        audioHeader.addView(label(if (musicUri != null || !musicUrl.isNullOrBlank()) "معاينة الستوري — 15 ثانية" else "معاينة الستوري — 15 ثانية", 12f, 0xFF17466D.toInt(), true), LinearLayout.LayoutParams(0, dp(30), 1f))
        musicTimeLabel = label("00:00 / " + formatDuration(musicDurationMs), 11f, 0xFF42617C.toInt())
        audioHeader.addView(musicTimeLabel)
        audioBanner.addView(audioHeader)
        musicSeekBar = SeekBar(this).apply {
            max = 15000
            progressTintList = android.content.res.ColorStateList.valueOf(0xFF287FC0.toInt())
            thumbTintList = android.content.res.ColorStateList.valueOf(0xFF287FC0.toInt())
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) musicTimeLabel?.text = formatDuration(value) + " / " + formatDuration(musicDurationMs)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {
                    if (bar == null) return
                    if (musicUri != null || !musicUrl.isNullOrBlank()) seekMusicPreview(bar.progress)
                    else storyPreviewElapsedMs = bar.progress.coerceIn(0, musicDurationMs)
                }
            })
        }
        audioBanner.addView(musicSeekBar, LinearLayout.LayoutParams(-1, dp(26)))
        musicBanner = audioBanner
        audioBanner.visibility = if (musicUri != null || !musicUrl.isNullOrBlank()) View.VISIBLE else View.GONE
        root.addView(audioBanner, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8); bottomMargin = dp(8) })
        root.addView(btn("رجوع إلى القصص") { dashboard() }, LinearLayout.LayoutParams(-1, dp(40)))
    }

    private fun beginInlineOverlayEdit() {
        val frame = previewOverlay?.parent as? FrameLayout ?: return
        if (frame.findViewWithTag<EditText>("dooshat_inline_story_text") != null) return
        val preview = previewOverlay ?: return
        preview.background = GradientDrawable().apply { setColor(0x33FFFFFF.toInt()); setStroke(dp(1), green); cornerRadius = dp(8).toFloat() }
        preview.visibility = View.INVISIBLE
        val input = EditText(this).apply {
            tag = "dooshat_inline_story_text"
            setText(this@StoryActivity.overlay?.getText()?.toString().orEmpty())
            setTextColor(overlayColor); textSize = overlaySize; setSingleLine(false)
            minWidth = dp(120); maxWidth = frame.width * 4 / 5
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = GradientDrawable().apply { setColor(0x55202A32); setStroke(dp(1), green); cornerRadius = dp(8).toFloat() }
            setSelection(text.length)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, action, _ ->
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                    finishInlineOverlayEdit(frame, preview, this); true
                } else false
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { preview.text = (overlaySticker + " " + s.toString()).trim() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        frame.addView(input, FrameLayout.LayoutParams((frame.width * 0.82f).toInt().coerceAtLeast(dp(120)), -2).apply {
            leftMargin = preview.x.toInt().coerceAtLeast(0); topMargin = preview.y.toInt().coerceAtLeast(0)
        })
        storyEditorToolbar?.visibility = View.GONE
        storyEditorCaption?.visibility = View.GONE
        musicBadge?.visibility = View.GONE
        input.requestFocus()
        input.post { (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }
    }

    private fun finishInlineOverlayEdit(frame: FrameLayout, preview: TextView, input: EditText) {
        overlay?.setText(input.text.toString().take(120))
        preview.text = (overlaySticker + " " + input.text.toString().take(120)).trim()
        (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        frame.removeView(input); preview.visibility = View.VISIBLE
        storyEditorToolbar?.visibility = View.VISIBLE
        storyEditorCaption?.visibility = View.VISIBLE
        musicBadge?.visibility = View.VISIBLE
        applyOverlayStyle(); placePreviewOverlay()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun applyOverlayStyle() {
        val view = previewOverlay ?: return
        val family = when (overlayTypeface) {
            "serif" -> "serif"
            "mono" -> "monospace"
            "rounded" -> "sans-serif-rounded"
            else -> "sans-serif"
        }
        val style = when {
            overlayBold && overlayItalic -> android.graphics.Typeface.BOLD_ITALIC
            overlayBold -> android.graphics.Typeface.BOLD
            overlayItalic -> android.graphics.Typeface.ITALIC
            else -> android.graphics.Typeface.NORMAL
        }
        view.typeface = android.graphics.Typeface.create(family, style)
        view.gravity = when (overlayAlignment) {
            "left" -> Gravity.CENTER_VERTICAL or Gravity.LEFT
            "right" -> Gravity.CENTER_VERTICAL or Gravity.RIGHT
            else -> Gravity.CENTER
        }
        view.rotation = overlayRotation
        view.background = when (overlayBackground) {
            "dark" -> GradientDrawable().apply { setColor(0xCC000000.toInt()); cornerRadius = 14f }
            "light" -> GradientDrawable().apply { setColor(0xCCFFFFFF.toInt()); cornerRadius = 14f }
            "accent" -> GradientDrawable().apply { setColor(0xCC72D3A0.toInt()); cornerRadius = 14f }
            else -> null
        }
        view.setTextColor(if (overlayBackground == "light") Color.BLACK else overlayColor)
        view.setShadowLayer(if (overlayBackground == "none") 6f else 0f, 1f, 2f, Color.BLACK)
        view.textSize = overlaySize
        view.requestLayout()
    }

    private fun openTextStudio() {
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(10), dp(14), dp(8)); background = GradientDrawable().apply { setColor(0xFF172B3B.toInt()); cornerRadius = dp(18).toFloat() } }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun chip(title: String, action: () -> Unit) { val v = TextView(this).apply { text = title; gravity = Gravity.CENTER; textSize = 12f; setTextColor(Color.WHITE); setPadding(dp(8), dp(8), dp(8), dp(8)); background = GradientDrawable().apply { setColor(0xFF29465C.toInt()); cornerRadius = dp(12).toFloat() }; setOnClickListener { action() } }; row.addView(v, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) }) }
        chip(if (overlayBold) "عريض ✓" else "عريض") { overlayBold = !overlayBold; applyOverlayStyle() }
        chip(if (overlayItalic) "مائل ✓" else "مائل") { overlayItalic = !overlayItalic; applyOverlayStyle(); openTextStudio() }
        chip("نوع الخط") { overlayTypeface = when (overlayTypeface) { "normal" -> "serif"; "serif" -> "rounded"; "rounded" -> "mono"; else -> "normal" }; applyOverlayStyle(); openTextStudio() }
        panel.addView(label("خصائص النص", 14f, Color.WHITE, true)); panel.addView(row)
        panel.addView(label("اللون", 11f, 0xFFB8CBD9.toInt()))
        val colors = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(Color.WHITE, 0xFFFFD54F.toInt(), 0xFFFF80AB.toInt(), 0xFF80D8FF.toInt(), 0xFF69F0AE.toInt()).forEach { color -> val dot = TextView(this).apply { text = "●"; textSize = 24f; gravity = Gravity.CENTER; setTextColor(color); setOnClickListener { overlayColor = color; applyOverlayStyle() } }; colors.addView(dot, LinearLayout.LayoutParams(0, dp(38), 1f)) }
        panel.addView(colors); panel.addView(label("حجم النص", 11f, 0xFFB8CBD9.toInt()))
        panel.addView(SeekBar(this).apply { max = 34; progress = (overlaySize - 14f).toInt().coerceIn(0, 34); setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener { override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) { if (fromUser) { overlaySize = (value + 14).toFloat(); applyOverlayStyle() } }; override fun onStartTrackingTouch(bar: SeekBar?) {}; override fun onStopTrackingTouch(bar: SeekBar?) {} }) })
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        chipButton(bottom, "خلفية") { overlayBackground = when (overlayBackground) { "none" -> "dark"; "dark" -> "light"; "light" -> "accent"; else -> "none" }; applyOverlayStyle() }
        chipButton(bottom, "محاذاة") { overlayAlignment = when (overlayAlignment) { "center" -> "right"; "right" -> "left"; else -> "center" }; applyOverlayStyle() }
        chipButton(bottom, "اكتب") { beginInlineOverlayEdit() }
        panel.addView(bottom)
        val dialog = Dialog(this); dialog.setContentView(panel); dialog.window?.setBackgroundDrawableResource(android.R.color.transparent); dialog.show(); dialog.window?.setLayout(-1, -2); dialog.window?.setGravity(Gravity.BOTTOM)
    }

    private fun chipButton(parent: LinearLayout, title: String, action: () -> Unit) {
        val v = TextView(this).apply { text = title; gravity = Gravity.CENTER; textSize = 12f; setTextColor(Color.WHITE); setPadding(dp(8), dp(8), dp(8), dp(8)); background = GradientDrawable().apply { setColor(0xFF315D79.toInt()); cornerRadius = dp(12).toFloat() }; setOnClickListener { action() } }
        parent.addView(v, LinearLayout.LayoutParams(0, dp(40), 1f).apply { marginEnd = dp(5) })
    }
    private fun placePreviewOverlay() {
        val frame = previewOverlay?.parent as? FrameLayout ?: return
        val view = previewOverlay ?: return
        view.post {
            view.x = (overlayX * frame.width - view.width / 2f).coerceIn(0f, (frame.width - view.width).coerceAtLeast(0).toFloat())
            view.y = (overlayY * frame.height - view.height / 2f).coerceIn(0f, (frame.height - view.height).coerceAtLeast(0).toFloat())
        }
    }

    private fun storyColorFilter(name: String): android.graphics.ColorFilter? {
        val matrix = when (name) {
            "mono" -> android.graphics.ColorMatrix().apply { setSaturation(0f) }
            "warm" -> android.graphics.ColorMatrix(floatArrayOf(1.12f,0f,0f,0f,12f, 0f,1.02f,0f,0f,4f, 0f,0f,0.88f,0f,0f, 0f,0f,0f,1f,0f))
            "cool" -> android.graphics.ColorMatrix(floatArrayOf(0.92f,0f,0f,0f,0f, 0f,1.02f,0f,0f,0f, 0f,0f,1.12f,0f,10f, 0f,0f,0f,1f,0f))
            else -> return null
        }
        return android.graphics.ColorMatrixColorFilter(matrix)
    }

    private fun pick(code: Int, type: String, mimeTypes: Array<String>?) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            this.type = type
            addCategory(Intent.CATEGORY_OPENABLE)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            if (mimeTypes != null) putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes)
        }
        startActivityForResult(intent, code)
    }

    @Deprecated("Legacy picker callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: data?.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        if (uri == null) { toast("لم يصل ملف من أداة الاختيار؛ جرّب اختيار الصورة مرة أخرى"); return }
        try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        catch (_: Exception) { /* Provider may grant temporary access only. */ }
        if (requestCode == 7201) {
            val mime = contentResolver.getType(uri) ?: ""
            if (!mime.startsWith("image/") && !mime.startsWith("video/")) { toast("اختار صورة أو فيديو"); return }
            val isVideo = mime.startsWith("video/")
            var detectedDuration = 0
            if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(this, uri)
                    detectedDuration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0
                    if (detectedDuration <= 0) { toast("تعذر قراءة مدة الفيديو"); return }
                } catch (_: Exception) {
                    toast("تعذر قراءة الفيديو. جرّب اختيار ملف MP4 من الجهاز"); return
                } finally { try { retriever.release() } catch (_: Exception) {} }
            }
            mediaUri = uri
            mediaUrl = null
            mediaType = if (isVideo) "video" else "image"
            if (isVideo) {
                videoStartMs = 0
                videoDurationMs = minOf(15000, detectedDuration)
            }
            showPreview(uri, isVideo)
            mediaStatus?.text = if (isVideo) "الفيديو شغال في المعاينة — تقدر تحدد الجزء اللي هتنشره" else "تم اختيار الصورة — جاهزة للتعديل"
            if (isVideo && detectedDuration > 15000) showVideoTrimDialog(detectedDuration)
            toast("تم اختيار الوسائط")
        } else if (requestCode == 7202) {
            val mime = contentResolver.getType(uri).orEmpty()
            if (!mime.startsWith("audio/")) { toast("اختار ملف صوتي"); return }
            musicUri = uri; musicUrl = null
            musicName = queryDisplayName(uri).ifBlank { "أغنية من الجهاز" }
            musicStartMs = 0
            musicSeekBar?.progress = 0
            musicBanner?.visibility = View.VISIBLE
            musicBadge?.visibility = View.VISIBLE
            musicInfo?.text = "♫ " + musicName + " — اختار جزء 15 ثانية"
            showMusicTrimDialog(uri)
        }
    }


    private fun showMusicTrimDialog(uri: Uri) {
        val duration = try {
            MediaMetadataRetriever().let { retriever ->
                try { retriever.setDataSource(this, uri); retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: 0 }
                finally { try { retriever.release() } catch (_: Exception) {} }
            }
        } catch (_: Exception) { 0 }
        if (duration <= 0) { toast("تعذر قراءة مدة الأغنية"); return }
        val clipLength = minOf(15000, duration).coerceAtLeast(1000)
        val maxStart = (duration - clipLength).coerceAtLeast(0)
        var proposedStart = musicStartMs.coerceIn(0, maxStart)
        val info = TextView(this).apply { textSize = 14f; setTextColor(0xFF163B5A.toInt()); gravity = Gravity.CENTER }
        val startSeek = SeekBar(this).apply { max = maxStart; progress = proposedStart }
        val selectedWindow = TextView(this).apply {
            text = "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
            textSize = 17f; gravity = Gravity.CENTER; setTextColor(0xFF2386CF.toInt())
            background = GradientDrawable().apply { setColor(0xFFDCEEFF.toInt()); cornerRadius = dp(14).toFloat(); setStroke(dp(1),0xFF8CBDE8.toInt()) }
            setPadding(dp(8),dp(8),dp(8),dp(8))
        }
        fun update() {
            proposedStart = startSeek.progress
            info.text = "من " + formatDuration(proposedStart) + " إلى " + formatDuration(proposedStart + clipLength) + "  •  مدة المقطع 15 ثانية"
        }
        startSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) { update() }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        update()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(18),dp(12),dp(18),dp(8))
            addView(label("♫  " + musicName.ifBlank { "الأغنية المختارة" },14f,0xFF163B5A.toInt(),true))
            addView(info,LinearLayout.LayoutParams(-1,dp(42)))
            addView(selectedWindow,LinearLayout.LayoutParams(-1,dp(42)))
            addView(startSeek,LinearLayout.LayoutParams(-1,dp(52)))
            addView(label("اسحب الشريط لتحريك نافذة الـ15 ثانية من أول الأغنية لآخرها.",12f,0xFF6B8499.toInt()))
        }
        val dialog=AlertDialog.Builder(this).setTitle("اختيار وقص الأغنية").setView(content)
            .setNeutralButton("▶ اختبار الجزء",null).setNegativeButton("إلغاء",null).setPositiveButton("موافق",null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { previewMusicSegment(uri,proposedStart,clipLength) }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                musicStartMs=proposedStart;musicDurationMs=clipLength
                musicBanner?.visibility=View.VISIBLE
                musicSeekBar?.max=musicDurationMs
                musicSeekBar?.progress=0
                musicTimeLabel?.text="00:00 / "+formatDuration(musicDurationMs)
                try { previewMusicPlayer?.stop();previewMusicPlayer?.release() } catch (_:Exception) {};previewMusicPlayer=null
                musicInfo?.text="♫ "+musicName+" — "+formatDuration(musicStartMs)+" إلى "+formatDuration(musicStartMs+musicDurationMs)
                musicBadge?.visibility=View.VISIBLE
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun queryDisplayName(uri: Uri): String {
        return try {
            contentResolver.query(uri,arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),null,null,null)?.use { c ->
                if(c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        } catch (_:Exception) { "" }
    }

    private fun showMusicOptions() {
        val uri=musicUri
        if(uri==null && musicUrl.isNullOrBlank()) { chooseStoryMusic(); return }
        val choices=arrayOf("▶ اختبار الأغنية المختارة","تغيير الأغنية من الجهاز","قص أو تغيير الجزء المحدد (15 ثانية)","مستوى صوت الأغنية","إزالة الأغنية من الستوري")
        AlertDialog.Builder(this).setTitle(musicName.ifBlank { "موسيقى الستوري" }).setItems(choices) { _,which ->
            when(which) {
                0 -> toggleMusicPreview()
                1 -> chooseStoryMusic()
                2 -> if(uri!=null) showMusicTrimDialog(uri) else toast("اختيار جزء جديد متاح بعد اختيار الأغنية من الجهاز")
                3 -> {
                    val bar=SeekBar(this).apply { max=100;progress=musicVolume }
                    AlertDialog.Builder(this).setTitle("مستوى صوت الأغنية").setView(bar)
                        .setPositiveButton("حفظ",null).show()
                    bar.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                        override fun onProgressChanged(s:SeekBar?,v:Int,fromUser:Boolean){musicVolume=v}
                        override fun onStartTrackingTouch(s:SeekBar?){}
                        override fun onStopTrackingTouch(s:SeekBar?){}
                    })
                }
                4 -> {
                    musicUri=null;musicUrl=null;musicName="";musicStartMs=0;musicDurationMs=15000
                    musicBadge?.visibility=View.GONE
                    try{previewMusicPlayer?.stop();previewMusicPlayer?.release()}catch(_:Exception){}
                    previewMusicPlayer=null;musicInfo?.text="بدون موسيقى";toast("تمت إزالة الأغنية")
                }
            }
        }.show()
    }

    private fun chooseStoryMusic() {
        startActivityForResult(Intent(this,DooshatMediaPickerActivity::class.java).putExtra("kind","audio"),7202)
    }

    private fun toggleStoryPreview() {
        if (musicUri != null || !musicUrl.isNullOrBlank()) {
            toggleMusicPreview()
            return
        }
        if (storyPreviewTimer != null) {
            audioHandler.removeCallbacks(storyPreviewTimer!!)
            storyPreviewTimer = null
            musicPreviewButton?.text = "▶"
            return
        }
        if (storyPreviewElapsedMs >= 15000) storyPreviewElapsedMs = 0
        musicPreviewButton?.text = "Ⅱ"
        val startedAt = System.currentTimeMillis() - storyPreviewElapsedMs
        storyPreviewTimer = object : Runnable {
            override fun run() {
                storyPreviewElapsedMs = (System.currentTimeMillis() - startedAt).toInt().coerceAtMost(15000)
                musicSeekBar?.progress = storyPreviewElapsedMs
                musicTimeLabel?.text = formatDuration(storyPreviewElapsedMs) + " / 00:15"
                if (storyPreviewElapsedMs >= 15000) {
                    storyPreviewTimer = null
                    musicPreviewButton?.text = "▶"
                    storyPreviewElapsedMs = 0
                    musicSeekBar?.progress = 0
                    musicTimeLabel?.text = "00:00 / 00:15"
                } else {
                    audioHandler.postDelayed(this, 100)
                }
            }
        }
        audioHandler.post(storyPreviewTimer!!)
    }

    private fun toggleMusicPreview() {
        try {
            val current = previewMusicPlayer
            if (current != null && current.isPlaying) {
                current.pause(); musicPreviewButton?.text = "▶"; return
            }
            if (current != null && current.currentPosition > 0) {
                current.start(); musicPreviewButton?.text = "Ⅱ"; startMusicProgress(); return
            }
            val uri = musicUri
            val remote = musicUrl
            if (uri == null && remote.isNullOrBlank()) { toast("اختار أغنية الأول"); return }
            val player = MediaPlayer()
            previewMusicPlayer = player
            if (uri != null) player.setDataSource(this, uri) else player.setDataSource(remote!!)
            player.setOnPreparedListener { mp ->
                val startAt = musicStartMs.coerceAtMost((mp.duration - 500).coerceAtLeast(0))
                mp.seekTo(startAt); mp.setVolume(0.85f, 0.85f); mp.start()
                musicPreviewButton?.text = "Ⅱ"; startMusicProgress()
            }
            player.setOnCompletionListener { musicPreviewButton?.text = "▶" }
            player.prepareAsync()
        } catch (_: Exception) { toast("تعذر تشغيل المقطع الصوتي") }
    }

    private fun seekMusicPreview(offsetMs: Int) {
        val player = previewMusicPlayer ?: return
        try {
            player.seekTo(musicStartMs + offsetMs)
            if (!player.isPlaying) { player.start(); musicPreviewButton?.text = "Ⅱ"; startMusicProgress() }
        } catch (_: Exception) {}
    }

    private fun startMusicProgress() {
        musicProgressRunnable?.let { audioHandler.removeCallbacks(it) }
        musicProgressRunnable = object : Runnable {
            override fun run() {
                val player = previewMusicPlayer ?: return
                try {
                    val elapsed = (player.currentPosition - musicStartMs).coerceAtLeast(0)
                    musicSeekBar?.progress = elapsed.coerceAtMost(musicDurationMs)
                    musicTimeLabel?.text = formatDuration(elapsed) + " / " + formatDuration(musicDurationMs)
                    if (elapsed >= musicDurationMs) {
                        player.pause(); player.seekTo(musicStartMs); musicPreviewButton?.text = "▶"; return
                    }
                } catch (_: Exception) { return }
                audioHandler.postDelayed(this, 180)
            }
        }
        audioHandler.post(musicProgressRunnable!!)
    }

    private fun previewMusicSegment(uri: Uri, startMs: Int, lengthMs: Int) {
        try {
            previewMusicPlayer?.release()
            previewMusicPlayer = MediaPlayer().apply {
                setDataSource(this@StoryActivity, uri)
                setOnPreparedListener { player ->
                    player.seekTo(startMs.coerceAtMost((player.duration - 500).coerceAtLeast(0)))
                    player.setVolume(0.8f, 0.8f)
                    player.start()
                    audioHandler.postDelayed({
                        try { if (player.isPlaying) player.pause(); player.seekTo(startMs) } catch (_: Exception) {}
                    }, lengthMs.toLong())
                }
                setOnErrorListener { _, _, _ -> toast("تعذر تشغيل معاينة المقطع"); true }
                prepareAsync()
            }
        } catch (_: Exception) { toast("تعذر تشغيل معاينة المقطع") }
    }

    private fun startStoryVoiceRecording() {
        if (android.os.Build.VERSION.SDK_INT >= 23 &&
            checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), 7303)
            return
        }
        try {
            val file = File(cacheDir, "dooshat_story_voice_" + System.currentTimeMillis() + ".m4a")
            val recorder = if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else MediaRecorder()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(96000)
            recorder.setAudioSamplingRate(44100)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            storyRecorder = recorder
            storyVoiceFile = file
            musicInfo?.text = "🎙 جاري تسجيل صوتك — الحد الأقصى 15 ثانية"
            toast("بدأ تسجيل الصوت")
            recordLimit = Runnable { stopStoryVoiceRecording() }
            audioHandler.postDelayed(recordLimit!!, 15000)
        } catch (e: Exception) {
            try { storyRecorder?.release() } catch (_: Exception) {}
            storyRecorder = null
            toast("تعذر تشغيل المايك: " + (e.message ?: ""))
        }
    }

    private fun stopStoryVoiceRecording() {
        val recorder = storyRecorder ?: return
        audioHandler.removeCallbacks(recordLimit ?: return)
        recordLimit = null
        try {
            recorder.stop()
            recorder.release()
            storyRecorder = null
            val file = storyVoiceFile
            storyVoiceFile = null
            if (file != null && file.exists() && file.length() > 1000L) {
                musicUri = Uri.fromFile(file)
                musicUrl = null
                musicStartMs = 0
                musicDurationMs = 15000
                musicBanner?.visibility = View.VISIBLE
                musicSeekBar?.progress = 0
                musicInfo?.text = "🎙 تم تسجيل صوتك — هيضاف للستوري"
                toast("تم تسجيل الصوت")
            } else {
                file?.delete()
                toast("التسجيل قصير جدًا؛ جرّب مرة تانية")
            }
        } catch (_: Exception) {
            try { recorder.reset(); recorder.release() } catch (_: Exception) {}
            storyRecorder = null
            toast("تعذر حفظ التسجيل")
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 7303) {
            if (grantResults.isNotEmpty() && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
                startStoryVoiceRecording()
            else toast("لازم تسمح باستخدام المايك لتسجيل صوتك")
        }
    }


    private fun showPreview(uri: Uri, isVideo: Boolean) {
        if (isVideo) {
            mediaPreview?.visibility = View.GONE
            videoPreview?.visibility = View.VISIBLE
            (videoPreview?.parent as? FrameLayout)?.let { frame ->
                for (i in 0 until frame.childCount) if (frame.getChildAt(i) is LinearLayout) frame.getChildAt(i).visibility = View.VISIBLE
            }
            mediaStatus?.text = "الفيديو جاهز للمعاينة — شغّله واسحب الشريط للتنقل بالثواني"
            videoPreview?.setVideoURI(uri)
            videoPreview?.setOnPreparedListener { player ->
                player.isLooping = false
                player.seekTo(videoStartMs)
                videoTimeLabel?.text = "00:00 / " + formatDuration(videoDurationMs)
                player.start()
                startVideoProgress()
            }
            videoPreview?.setOnCompletionListener { videoPreview?.seekTo(0); videoPreview?.start() }
            videoPreview?.setOnErrorListener { _, _, _ -> mediaStatus?.text = "تعذر تشغيل الفيديو"; true }
        } else {
            try { videoPreview?.stopPlayback() } catch (_: Exception) {}
            videoPreview?.visibility = View.GONE
            mediaPreview?.visibility = View.VISIBLE
            (videoPreview?.parent as? FrameLayout)?.let { frame ->
                for (i in 0 until frame.childCount) if (frame.getChildAt(i) is LinearLayout) frame.getChildAt(i).visibility = View.GONE
            }
            mediaStatus?.text = "معاينة الصورة — جاهزة للتعديل"
            io.execute {
                try {
                    val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    runOnUiThread { mediaPreview?.setImageBitmap(bitmap) }
                } catch (_: Exception) { runOnUiThread { mediaStatus?.text = "تعذر قراءة الصورة" } }
            }
        }
    }

    private fun loadRemotePreview(url: String, isVideo: Boolean) {
        if (isVideo) {
            mediaPreview?.visibility = View.GONE
            videoPreview?.visibility = View.VISIBLE
            (videoPreview?.parent as? FrameLayout)?.let { frame ->
                for (i in 0 until frame.childCount) if (frame.getChildAt(i) is LinearLayout) frame.getChildAt(i).visibility = View.VISIBLE
            }
            mediaStatus?.text = "معاينة الفيديو المحفوظ"
            videoPreview?.setVideoURI(Uri.parse(url))
            videoPreview?.setOnPreparedListener { player ->
                player.isLooping = true
                videoTimeLabel?.text = "00:00 / " + formatDuration(player.duration)
                player.start()
                startVideoProgress()
            }
            return
        }
        mediaPreview?.visibility = View.VISIBLE
        videoPreview?.visibility = View.GONE
        mediaStatus?.text = "جاري تحميل معاينة الصورة المحفوظة…"
        io.execute {
            try {
                val bitmap = URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                runOnUiThread { mediaPreview?.setImageBitmap(bitmap); mediaStatus?.text = if (bitmap != null) "معاينة الصورة الحالية" else "تعذر تحميل المعاينة" }
            } catch (_: Exception) { runOnUiThread { mediaStatus?.text = "تعذر تحميل المعاينة الحالية" } }
        }
    }

    private fun showVideoTrimDialog(durationMs: Int) {
        val clipMs = minOf(15000, durationMs).coerceAtLeast(1000)
        val maxStart = ((durationMs - clipMs).coerceAtLeast(0) / 1000)
        val info = TextView(this).apply { textSize = 13f; setTextColor(0xFF173B5B.toInt()); gravity = Gravity.CENTER }
        val start = SeekBar(this).apply { max = maxStart; progress = (videoStartMs / 1000).coerceIn(0, maxStart) }
        fun update() {
            videoStartMs = start.progress * 1000
            videoDurationMs = clipMs
            info.text = "الجزء المحدد: " + formatDuration(videoStartMs) + " — " + formatDuration(videoStartMs + clipMs) +
                "  •  المدة " + formatDuration(clipMs)
        }
        start.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) { update() }
            override fun onStartTrackingTouch(bar: SeekBar?) {}
            override fun onStopTrackingTouch(bar: SeekBar?) {}
        })
        update()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(6))
            addView(info, LinearLayout.LayoutParams(-1, dp(42)))
            addView(start, LinearLayout.LayoutParams(-1, dp(46)))
            addView(label("حرّك المؤشر لاختيار بداية الجزء. سيتم نشر المقطع المحدد فقط.", 12f, 0xFF54718B.toInt()))
        }
        AlertDialog.Builder(this).setTitle("قص الفيديو")
            .setView(content)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("اعتماد الجزء") { _, _ -> update(); videoPreview?.seekTo(videoStartMs); videoPreview?.start(); mediaStatus?.text = "تم تحديد الجزء: " + formatDuration(videoStartMs) + " — " + formatDuration(videoStartMs + videoDurationMs) }
            .show()
    }

    private fun applyVideoTrim(url: String): String {
        if (mediaType != "video" || mediaUri == null || videoDurationMs <= 0) return url
        val start = String.format(java.util.Locale.US, "%.3f", videoStartMs / 1000f)
        val end = String.format(java.util.Locale.US, "%.3f", (videoStartMs + videoDurationMs) / 1000f)
        return url.replace("/video/upload/", "/video/upload/so_$start,eo_$end/")
    }

    private fun formatDuration(ms: Int): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        return String.format(java.util.Locale.US, "%02d:%02d", seconds / 60, seconds % 60)
    }

    private fun startVideoProgress() {
        videoProgressRunnable?.let { audioHandler.removeCallbacks(it) }
        videoProgressRunnable = object : Runnable {
            override fun run() {
                val player = videoPreview ?: return
                if (player.duration > 0) {
                    if (player.currentPosition >= videoStartMs + videoDurationMs) {
                        player.seekTo(videoStartMs)
                        player.start()
                    }
                    val elapsed = (player.currentPosition - videoStartMs).coerceAtLeast(0)
                    videoSeekBar?.progress = (elapsed * 1000 / videoDurationMs.coerceAtLeast(1)).coerceIn(0, 1000)
                    videoTimeLabel?.text = formatDuration(elapsed) + " / " + formatDuration(videoDurationMs)
                }
                audioHandler.postDelayed(this, 250)
            }
        }
        audioHandler.post(videoProgressRunnable!!)
    }

    private fun save() {
        val uid = auth.currentUser?.uid ?: return
        if (mediaUri == null && mediaUrl.isNullOrBlank()) { toast("اختار صورة أو فيديو"); return }
        val captionText = caption?.text?.toString()?.trim().orEmpty().take(1500)
        val overlayText = overlay?.getText()?.toString()?.trim().orEmpty().take(120)
        val visibility = when (privacy?.selectedItemPosition ?: 0) { 1 -> "friends"; 2 -> "private"; else -> "public" }
        val hasMusic = musicUri != null || !musicUrl.isNullOrBlank()
        if (hasMusic) {
            val sourceMedia = mediaUri ?: Uri.parse(mediaUrl!!)
            val sourceAudio = musicUri ?: Uri.parse(musicUrl!!)
            toast("جاري تحويل الصورة والأغنية إلى فيديو MP4…")
            exportStoryVideo(sourceMedia, mediaType, sourceAudio) { output ->
                io.execute {
                    try {
                        val uploaded = upload(Uri.fromFile(output), "video")
                        runOnUiThread { persistStory(uploaded, "video", captionText, overlayText, visibility, true) }
                    } catch (e: Exception) {
                        runOnUiThread { toast("فشل رفع فيديو الستوري: " + (e.message ?: "خطأ اتصال")) }
                    }
                }
            }
            return
        }
        toast("جاري رفع الوسائط…")
        io.execute {
            try {
                val uploadedMedia = if (mediaUri != null) upload(mediaUri!!, mediaType) else mediaUrl!!
                val finalMedia = applyVideoTrim(uploadedMedia)
                runOnUiThread { persistStory(finalMedia, mediaType, captionText, overlayText, visibility, false) }
            } catch (e: Exception) {
                runOnUiThread { toast("فشل الرفع: " + (e.message ?: "خطأ اتصال")) }
            }
        }
    }

    @UnstableApi
    private fun exportStoryVideo(imageOrVideo: Uri, sourceType: String, audio: Uri, onReady: (File) -> Unit) {
        try {
            val durationMs = musicDurationMs.coerceIn(1000, 15000)
            val videoMediaItem = if (sourceType == "image") {
                MediaItem.Builder()
                    .setUri(imageOrVideo)
                    .setImageDurationMs(durationMs.toLong())
                    .build()
            } else {
                MediaItem.Builder()
                    .setUri(imageOrVideo)
                    .setClippingConfiguration(
                        MediaItem.ClippingConfiguration.Builder()
                            .setStartPositionMs(videoStartMs.toLong())
                            .setEndPositionMs((videoStartMs + videoDurationMs).toLong())
                            .build()
                    )
                    .build()
            }
            val editedVideo = EditedMediaItem.Builder(videoMediaItem)
                .apply { if (sourceType == "image") setFrameRate(30) }
                .build()
            val videoSequence = if (sourceType == "image") {
                EditedMediaItemSequence.withVideoFrom(listOf(editedVideo))
            } else {
                EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedVideo))
            }

            val audioMediaItem = MediaItem.Builder()
                .setUri(audio)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(musicStartMs.toLong())
                        .setEndPositionMs((musicStartMs + durationMs).toLong())
                        .build()
                )
                .build()
            val editedAudio = EditedMediaItem.Builder(audioMediaItem).build()
            val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(editedAudio))
            val composition = Composition.Builder(videoSequence, audioSequence).build()
            val output = File(cacheDir, "dooshat_story_${System.currentTimeMillis()}.mp4")
            storyTransformer = Transformer.Builder(this)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        storyTransformer = null
                        if (output.exists() && output.length() > 0L) onReady(output)
                        else toast("تعذر تجهيز ملف فيديو الستوري")
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: androidx.media3.transformer.ExportException) {
                        storyTransformer = null
                        toast("فشل تحويل الستوري إلى MP4: " + (exportException.message ?: "صيغة الوسائط غير مدعومة"))
                    }
                })
                .build()
            storyTransformer?.start(composition, output.absolutePath)
        } catch (e: Exception) {
            storyTransformer = null
            toast("تعذر تجهيز فيديو الستوري: " + (e.message ?: "خطأ في الوسائط"))
        }
    }

    private fun persistStory(
        finalMedia: String,
        finalMediaType: String,
        captionText: String,
        overlayText: String,
        visibility: String,
        hasMuxedAudio: Boolean
    ) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("users").document(uid).get().addOnSuccessListener { profile ->
            val now = Timestamp.now()
            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid, "authorName" to (profile.getString("displayName") ?: "مستخدم DOOSHAT"),
                "mediaUrl" to finalMedia, "mediaType" to finalMediaType, "caption" to captionText,
                "overlayText" to overlayText, "overlayX" to overlayX, "overlayY" to overlayY,
                "overlayColor" to overlayColor, "overlaySize" to overlaySize, "overlaySticker" to overlaySticker,
                "overlayTypeface" to overlayTypeface, "overlayBackground" to overlayBackground,
                "overlayAlignment" to overlayAlignment, "overlayRotation" to overlayRotation,
                "overlayBold" to overlayBold, "overlayItalic" to overlayItalic,
                "storyFilter" to selectedFilter, "musicVolume" to musicVolume,
                "musicStartMs" to musicStartMs, "musicDurationMs" to musicDurationMs,
                "visibility" to visibility, "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to Timestamp(Date(now.toDate().time + 12L * 60L * 60L * 1000L)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hasMuxedAudio && musicName.isNotBlank()) payload["musicName"] = musicName
            if (editingId == null) {
                payload["likesCount"] = 0L; payload["viewsCount"] = 0L
                db.collection("stories").add(payload).addOnSuccessListener {
                    toast("تم نشر الستوري كفيديو MP4")
                    dashboard()
                }.addOnFailureListener { e ->
                    toast("فشل نشر الستوري: " + (e.message ?: "راجع صلاحيات Firestore"))
                }
            } else {
                val changes = hashMapOf<String, Any>(
                    "mediaUrl" to finalMedia, "mediaType" to finalMediaType, "caption" to captionText,
                    "overlayText" to overlayText, "overlayX" to overlayX, "overlayY" to overlayY,
                    "overlayColor" to overlayColor, "overlaySize" to overlaySize, "overlaySticker" to overlaySticker,
                    "overlayTypeface" to overlayTypeface, "overlayBackground" to overlayBackground,
                    "overlayAlignment" to overlayAlignment, "overlayRotation" to overlayRotation,
                    "overlayBold" to overlayBold, "overlayItalic" to overlayItalic,
                    "storyFilter" to selectedFilter, "musicVolume" to musicVolume,
                    "musicStartMs" to musicStartMs, "musicDurationMs" to musicDurationMs, "visibility" to visibility,
                    "expiresAt" to Timestamp(Date(now.toDate().time + 12L * 60L * 60L * 1000L)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (hasMuxedAudio && musicName.isNotBlank()) changes["musicName"] = musicName
                changes["musicUrl"] = FieldValue.delete()
                db.collection("stories").document(editingId!!).update(changes)
                    .addOnSuccessListener { toast("تم حفظ الستوري كفيديو MP4"); dashboard() }
                    .addOnFailureListener { e -> toast("تعذر حفظ التعديلات: " + (e.message ?: "راجع صلاحيات Firestore")) }
            }
        }.addOnFailureListener { e ->
            toast("تعذر قراءة بيانات الحساب: " + (e.message ?: ""))
        }
    }

    private fun upload(uri: Uri, kind: String): String {
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("تعذر قراءة الملف")
        if (bytes.isEmpty() || bytes.size > 80 * 1024 * 1024) throw Exception("الملف أكبر من 80 ميجابايت")
        val mime = contentResolver.getType(uri) ?: when (kind) { "image" -> "image/jpeg"; "video" -> "video/mp4"; else -> if (uri.toString().endsWith(".m4a")) "audio/mp4" else "audio/mpeg" }
        val resource = when (kind) { "image" -> "image"; "audio" -> "raw"; else -> "video" }
        val boundary = "----DOOSHAT" + System.currentTimeMillis()
        val conn = URL("https://api.cloudinary.com/v1_1/udivymfz/" + resource + "/upload").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true; conn.connectTimeout = 20000; conn.readTimeout = 90000
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
        val out = conn.outputStream
        fun field(name: String, value: String) {
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n").toByteArray())
        }
        field("upload_preset", "dooshat_stories")
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"story_upload\"\r\nContent-Type: " + mime + "\r\n\r\n").toByteArray())
        out.write(bytes); out.write(("\r\n--" + boundary + "--\r\n").toByteArray()); out.flush(); out.close()
        val code = conn.responseCode
        val response = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) throw Exception("Cloudinary HTTP " + code + ": " + response.take(150))
        return org.json.JSONObject(response).optString("secure_url").takeIf { it.isNotBlank() } ?: throw Exception("لم يرجع رابط الملف")
    }

    private fun viewer(id: String, data: Map<String, Any>) {
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(12, 20, 12, 14); setBackgroundColor(Color.BLACK) }
        box.addView(label(data["caption"] as? String ?: "", 15f, Color.WHITE, true))
        box.addView(label(data["overlayText"] as? String ?: "", 20f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        val stats = label("جاري تحميل الإعجابات والمشاهدات…", 12f, 0xFF54718B.toInt())
        box.addView(stats)
        fun refreshStats() {
            val ref = db.collection("stories").document(id)
            ref.collection("likes").get().addOnSuccessListener { likes ->
                ref.collection("views").get().addOnSuccessListener { views ->
                    stats.text = "الإعجابات: " + likes.size() + "   •   المشاهدات: " + views.size()
                }
            }
        }
        refreshStats()
        val url = data["mediaUrl"] as? String ?: ""
        var musicPlayer: MediaPlayer? = null
        val audioUrl = data["musicUrl"] as? String
        val selectedStartMs = (data["musicStartMs"] as? Number)?.toInt()?.coerceAtLeast(0) ?: 0
        val selectedLengthMs = (data["musicDurationMs"] as? Number)?.toInt()?.coerceIn(1000, 15000) ?: 15000
        val selectedVolume = ((data["musicVolume"] as? Number)?.toInt() ?: 100).coerceIn(0, 100) / 100f
        var segmentLoop: Runnable? = null
        if (!audioUrl.isNullOrBlank()) {
            try {
                musicPlayer = MediaPlayer().apply {
                    setDataSource(audioUrl)
                    setOnPreparedListener { player ->
                        val startAt = selectedStartMs.coerceAtMost((player.duration - 500).coerceAtLeast(0))
                        val stopAt = (startAt + selectedLengthMs).coerceAtMost(player.duration)
                        player.setVolume(selectedVolume, selectedVolume)
                        player.seekTo(startAt)
                        player.start()
                        segmentLoop = object : Runnable {
                            override fun run() {
                                try {
                                    if (!player.isPlaying) return
                                    if (player.currentPosition >= stopAt) {
                                        player.seekTo(startAt)
                                        player.start()
                                    }
                                    audioHandler.postDelayed(this, 100)
                                } catch (_: Exception) {}
                            }
                        }
                        audioHandler.postDelayed(segmentLoop!!, 100)
                    }
                    prepareAsync()
                }
            } catch (_: Exception) { musicPlayer?.release(); musicPlayer = null }
        }
        if (data["mediaType"] == "video") {
            val video = VideoView(this).apply { setBackgroundColor(Color.BLACK) }
            box.addView(video, LinearLayout.LayoutParams(-1, 0, 1f))
            video.setOnPreparedListener { player -> player.isLooping = true; player.setVolume(1f, 1f); video.start() }
            video.setOnErrorListener { _, what, extra -> toast("تعذر تشغيل فيديو الستوري"); true }
            video.setVideoURI(Uri.parse(url))
        } else {
            val image = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setColorFilter(storyColorFilter(data["storyFilter"] as? String ?: "normal"))
            }
            box.addView(image, LinearLayout.LayoutParams(-1, 0, 1f))
            io.execute {
                try { val bitmap = URL(url).openStream().use { BitmapFactory.decodeStream(it) }; runOnUiThread { image.setImageBitmap(bitmap) } } catch (_: Exception) {}
            }
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        row.addView(btn("👍 إعجاب") {
            val uid = auth.currentUser?.uid ?: return@btn
            val likeRef = db.collection("stories").document(id).collection("likes").document(uid)
            likeRef.get().addOnSuccessListener { liked ->
                if (liked.exists()) likeRef.delete().addOnSuccessListener { toast("تم إلغاء الإعجاب"); refreshStats() }
                else likeRef.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { toast("تم تسجيل الإعجاب"); refreshStats() }
            }
        })
        row.addView(btn("💬 رد") { reply(id) })
        row.addView(btn("إغلاق") { dialog.dismiss() })
        box.addView(row); dialog.setContentView(box); dialog.window?.setLayout(-1, -1); dialog.show()
        dialog.setOnDismissListener {
            segmentLoop?.let { audioHandler.removeCallbacks(it) }
            try { musicPlayer?.stop(); musicPlayer?.release() } catch (_: Exception) {}
        }
        val uid = auth.currentUser?.uid ?: return
        val viewRef = db.collection("stories").document(id).collection("views").document(uid)
        viewRef.get().addOnSuccessListener { viewed ->
            if (!viewed.exists()) viewRef.set(mapOf("uid" to uid, "viewedAt" to FieldValue.serverTimestamp()))
                .addOnSuccessListener { refreshStats() }
            else refreshStats()
        }
    }

    private fun reply(id: String) {
        val input = EditText(this).apply { hint = "اكتب ردك" }
        AlertDialog.Builder(this).setTitle("رد على الستوري").setView(input)
            .setNegativeButton("إلغاء", null).setPositiveButton("إرسال") { _, _ ->
                val message = input.text.toString().trim()
                if (message.isNotBlank()) db.collection("stories").document(id).collection("replies")
                    .add(mapOf("uid" to auth.currentUser!!.uid, "text" to message.take(500), "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { toast("تم إرسال الرد") }
            }.show()
    }

    private fun ownerOptions(id: String) {
        AlertDialog.Builder(this).setTitle("إدارة الستوري")
            .setItems(arrayOf("تعديل", "المشاهدات", "حذف")) { _, choice ->
                when (choice) {
                    0 -> editor(id)
                    1 -> db.collection("stories").document(id).collection("views").get().addOnSuccessListener { toast("عدد المشاهدات: " + it.size()) }
                    2 -> AlertDialog.Builder(this).setMessage("حذف الستوري نهائيًا؟").setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف") { _, _ ->
                            db.collection("stories").document(id).delete().addOnSuccessListener { toast("تم الحذف"); dashboard() }
                        }.show()
                }
            }.show()
    }

    private fun report(id: String) {
        val reasons = arrayOf("محتوى غير لائق", "تنمر أو مضايقة", "انتحال شخصية", "مخالفة أخرى")
        AlertDialog.Builder(this).setTitle("الإبلاغ عن الستوري").setItems(reasons) { _, index ->
            db.collection("storyReports").add(mapOf(
                "storyId" to id, "reporterUid" to auth.currentUser!!.uid, "reason" to reasons[index],
                "status" to "new", "createdAt" to FieldValue.serverTimestamp()
            )).addOnSuccessListener { toast("تم إرسال البلاغ") }
                .addOnFailureListener { toast("تعذر إرسال البلاغ") }
        }.show()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    override fun onDestroy() {
        try { videoPreview?.stopPlayback() } catch (_: Exception) {}
        try { previewMusicPlayer?.release() } catch (_: Exception) {}
        previewMusicPlayer = null
        try { storyRecorder?.stop(); storyRecorder?.release() } catch (_: Exception) {}
        storyRecorder = null
        audioHandler.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

}
