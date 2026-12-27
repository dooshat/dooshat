package com.dooshat.social

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.Intent
import android.graphics.Typeface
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
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.*
import com.google.firebase.Timestamp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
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

@UnstableApi
class StoryActivity : Activity() {
    private val dooshatSymbolTypeface: Typeface by lazy { Typeface.createFromAsset(assets, "fonts/DOOSHAT-Symbol.ttf") }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var root: LinearLayout
    private var mediaUri: Uri? = null
    private var musicUri: Uri? = null
    private var editingId: String? = null
    private var mediaUrl: String? = null
    private var coverUri: Uri? = null
    private var coverUrl: String? = null
    private var coverSelectionStatus: TextView? = null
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
    private var videoPreview: PlayerView? = null
    private var studioVideoPlayer: ExoPlayer? = null
    private var videoSeekBar: SeekBar? = null
    private var videoTimeLabel: TextView? = null
    private var videoProgressRunnable: Runnable? = null
    private var videoStartMs: Int = 0
    private var videoDurationMs: Int = 15000
    private var selectedStoryDurationMs: Int = 15000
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
    private var storyTone: StudioTone? = null
    private var storyEnhancementFile: File? = null
    private var musicVolume = 100
    private var musicStartMs = 0
    private var musicDurationMs = 15000
    private var previewMusicPlayer: MediaPlayer? = null
    private var storyRecorder: MediaRecorder? = null
    private var storyVoiceFile: File? = null
    private var storyTransformer: Transformer? = null
    private val audioHandler = Handler(Looper.getMainLooper())
    private var recordLimit: Runnable? = null
    private var closeAfterStoryViewer = false
    private var publishingStory = false
    private var publishDialog: Dialog? = null
    private var publishStageLabel: TextView? = null
    private fun playUiSound(kind: String) {
        if (!getSharedPreferences("dooshat_sound_settings", MODE_PRIVATE).getBoolean("enabled", true)) return
        val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 70)
        val type = when (kind) {
            "like" -> android.media.ToneGenerator.TONE_PROP_ACK
            "comment" -> android.media.ToneGenerator.TONE_PROP_BEEP2
            "send" -> android.media.ToneGenerator.TONE_PROP_BEEP
            else -> android.media.ToneGenerator.TONE_PROP_ACK
        }
        tone.startTone(type, 115)
        audioHandler.postDelayed({ tone.release() }, 250)
    }
    private var musicLoop: Runnable? = null
    private val bg = 0xFFF3F8FF.toInt()
    private val panel = 0xFFEAF3FF.toInt()
    private val green = 0xFF2386CF.toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only the full-screen story viewer needs a transparent activity so its swipe-to-home
        // gesture can reveal MainActivity. The archive and editor must be fully opaque.
        val opensStoryViewer = !intent.getStringExtra("openStoryId").isNullOrBlank()
        val activityBackground = if (opensStoryViewer) Color.TRANSPARENT else bg
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(activityBackground))
        window.decorView.setBackgroundColor(activityBackground)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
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
            val openId = intent.getStringExtra("openStoryId")
            if (!openId.isNullOrBlank()) {
                // Start with the selected story, then allow swiping through every active story visible to this account.
                closeAfterStoryViewer = true
                db.collection("stories").document(openId).get().addOnSuccessListener { selected ->
                    val expiresAt = selected.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                    if (selected.exists() && expiresAt > System.currentTimeMillis()) {
                        loadStorySequence(selected.id, selected.data ?: emptyMap())
                    } else {
                        if (selected.exists() && selected.getString("ownerUid") == auth.currentUser?.uid) selected.reference.delete()
                        toast("الستوري انتهت أو لم تعد متاحة")
                        finish()
                    }
                }.addOnFailureListener { error ->
                    toast("تعذر فتح الستوري: ${error.localizedMessage ?: "خطأ اتصال"}")
                    finish()
                }
            } else {
                dashboard()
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

    private fun showPublishLoading(stage: String) {
        runOnUiThread {
            publishStageLabel?.text = stage
            if (publishDialog?.isShowing == true) return@runOnUiThread
            val content = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(26), dp(26), dp(26), dp(24))
                background = GradientDrawable().apply {
                    setColor(0xFF101B27.toInt())
                    cornerRadius = dp(26).toFloat()
                    setStroke(dp(1), 0xFF4A7898.toInt())
                }
            }
            val spinner = ProgressBar(this, null, android.R.attr.progressBarStyleLarge).apply {
                isIndeterminate = true
                indeterminateTintList = android.content.res.ColorStateList.valueOf(0xFF72BDFF.toInt())
            }
            content.addView(spinner, LinearLayout.LayoutParams(dp(58), dp(58)).apply { gravity = Gravity.CENTER })
            content.addView(label("DOOSHAT", 18f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(5))
            })
            val stageView = label(stage, 13f, 0xFFD6E8F5.toInt()).apply {
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
            }
            publishStageLabel = stageView
            content.addView(stageView, LinearLayout.LayoutParams(-1, dp(44)))
            content.addView(label("من فضلك ما تقفلش الاستوديو لحد ما يكتمل النشر", 10f, 0xFF9FB8CC.toInt()).apply {
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
            })
            publishDialog = Dialog(this).apply {
                setContentView(content)
                setCancelable(false)
                window?.setBackgroundDrawableResource(android.R.color.transparent)
                show()
                window?.setBackgroundDrawableResource(android.R.color.transparent)
                window?.setLayout(-1, -1)
            }
        }
    }

    private fun updatePublishLoading(stage: String) {
        runOnUiThread { publishStageLabel?.text = stage }
    }

    private fun hidePublishLoading() {
        runOnUiThread {
            try { publishDialog?.dismiss() } catch (_: Exception) {}
            publishDialog = null
            publishStageLabel = null
        }
    }

    private fun storyDateText(value: Timestamp?): String {
        if (value == null) return "غير متاح"
        return java.text.SimpleDateFormat("dd/MM  hh:mm a", java.util.Locale.getDefault()).format(value.toDate())
    }

    private fun page(title: String) {
        // Archive/dashboard pages are normal opaque screens, never a transparent layer over Home.
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(bg))
        window.decorView.setBackgroundColor(bg)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(20))
            setBackgroundColor(bg)
        }
        root.addView(label(title, 22f, 0xFF163B5A.toInt(), true), LinearLayout.LayoutParams(-1, dp(52)))
        val pageScroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            setBackgroundColor(bg)
            addView(root, android.widget.FrameLayout.LayoutParams(-1, -2))
        }
        setContentView(pageScroll)
        DooshatBranding.apply(pageScroll, this)
    }

    private fun loadStorySequence(selectedId: String, selectedData: Map<String, Any>) {
        val uid = auth.currentUser?.uid ?: return
        val requestTasks = listOf(
            db.collection("friendRequests").whereEqualTo("senderUid", uid).whereEqualTo("status", "accepted").get(),
            db.collection("friendRequests").whereEqualTo("recipientUid", uid).whereEqualTo("status", "accepted").get()
        )
        com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.QuerySnapshot>(requestTasks)
            .addOnSuccessListener { requestSnapshots ->
                val friendIds = requestSnapshots.flatMap { snapshot ->
                    snapshot.documents.mapNotNull { request ->
                        (if (request.getString("senderUid") == uid) request.getString("recipientUid") else request.getString("senderUid"))
                    }
                }.filter { it.isNotBlank() && it != uid }.toSet()
                val storyTasks = mutableListOf<com.google.android.gms.tasks.Task<com.google.firebase.firestore.QuerySnapshot>>()
                storyTasks.add(db.collection("stories").whereEqualTo("ownerUid", uid).get())
                storyTasks.add(db.collection("stories").whereEqualTo("visibility", "public").get())
                friendIds.forEach { friend ->
                    storyTasks.add(db.collection("stories").whereEqualTo("ownerUid", friend)
                        .whereEqualTo("visibility", "friends").get())
                }
                com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.QuerySnapshot>(storyTasks)
                    .addOnSuccessListener { snapshots ->
                        val now = System.currentTimeMillis()
                        val all = linkedMapOf<String, Map<String, Any>>()
                        all[selectedId] = selectedData
                        snapshots.flatMap { it.documents }.forEach { doc ->
                            val data = doc.data ?: return@forEach
                            val owner = doc.getString("ownerUid").orEmpty()
                            val visibility = doc.getString("visibility") ?: "public"
                            val expires = doc.getTimestamp("expiresAt")?.toDate()?.time ?: 0L
                            val visible = owner == uid || visibility == "public" || (visibility == "friends" && owner in friendIds)
                            if (expires > now && visible) all[doc.id] = data
                        }
                        val remaining = all.entries.filter { it.key != selectedId }
                            .sortedBy { (it.value["createdAt"] as? Timestamp)?.toDate()?.time ?: 0L }
                            .map { it.key to it.value }
                        val queue = listOf(selectedId to selectedData) + remaining
                        viewer(selectedId, selectedData, queue)
                    }
                    .addOnFailureListener {
                        viewer(selectedId, selectedData, listOf(selectedId to selectedData))
                    }
            }
            .addOnFailureListener {
                db.collection("stories").whereEqualTo("visibility", "public").get()
                    .addOnSuccessListener { snapshot ->
                        val now = System.currentTimeMillis()
                        val queue = (listOf(selectedId to selectedData) + snapshot.documents
                            .filter { it.id != selectedId && (it.getTimestamp("expiresAt")?.toDate()?.time ?: 0L) > now }
                            .map { it.id to (it.data ?: emptyMap<String, Any>()) })
                        viewer(selectedId, selectedData, queue)
                    }
                    .addOnFailureListener { viewer(selectedId, selectedData, listOf(selectedId to selectedData)) }
            }
    }

    private fun dashboard() {
        page("معرض قصصك")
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
        intro.addView(label("أرشيف ستورياتك", 19f, 0xFF163B5A.toInt(), true))
        intro.addView(label("هنا تظهر كل القصص التي نشرتها أنت فقط، بما فيها القصص المنتهية.", 12f, muted).apply {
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
        listHeader.addView(sectionTitle("كل قصصك"), LinearLayout.LayoutParams(0, dp(42), 1f))
        listHeader.addView(label("خاص بك فقط", 10f, muted))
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
        val renderedIds = mutableSetOf<String>()
        var completed = 0
        val loadErrors = mutableListOf<String>()
        fun renderStories() {
            if (completed < 2) return
            loading.visibility = View.GONE
                // The archive contains active published stories only. Expired entries are removed locally and deleted from Firestore when owned by this account.
            val now = System.currentTimeMillis()
            storyDocs.values.filter { (it.getTimestamp("expiresAt")?.toDate()?.time ?: 0L) <= now }
                .filter { it.getString("ownerUid") == uid }
                .forEach { expired -> expired.reference.delete() }
            val items = storyDocs.values.filter {
                (it.getTimestamp("expiresAt")?.toDate()?.time ?: 0L) > now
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
                if (!renderedIds.add(doc.id)) return@forEach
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
                val savedCover = doc.getString("thumbnailUrl")?.takeIf { it.isNotBlank() }
                val previewUrl = savedCover ?: doc.getString("mediaUrl").orEmpty()
                val previewIsVideo = savedCover == null && doc.getString("mediaType") == "video"
                if (previewUrl.isNotBlank()) io.execute {
                    var connection: HttpURLConnection? = null
                    var bitmap: Bitmap? = null
                    try {
                        if (previewIsVideo) {
                            val retriever = MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(previewUrl, HashMap())
                                bitmap = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            } finally { retriever.release() }
                        } else {
                            connection = (URL(previewUrl).openConnection() as HttpURLConnection).apply {
                                connectTimeout = 10000
                                readTimeout = 12000
                                instanceFollowRedirects = true
                                connect()
                            }
                            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
                            bitmap = connection.inputStream.use { BitmapFactory.decodeStream(it, null, options) }
                        }
                        val loadedPreview = bitmap
                        if (loadedPreview != null) runOnUiThread {
                            if (!isFinishing && preview.parent != null) preview.setImageBitmap(loadedPreview)
                            else if (!loadedPreview.isRecycled) loadedPreview.recycle()
                        }
                    } catch (_: Exception) {
                    } finally { connection?.disconnect() }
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
                    setPadding(dp(2), dp(10), dp(2), dp(6))
                })
                val createdAt = doc.getTimestamp("createdAt")
                val expiresAt = doc.getTimestamp("expiresAt")
                details.addView(label(
                    "الحالة: نشط  •  نُشرت: ${storyDateText(createdAt)}  •  تنتهي: ${storyDateText(expiresAt)}",
                    10f, accent
                ).apply { setPadding(dp(2), 0, dp(2), dp(8)) })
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
                buttons.addView(smallAction("فتح الستوري  ◉") { viewer(doc.id, doc.data ?: emptyMap(), items.map { it.id to (it.data ?: emptyMap()) }) },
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
            val savedDraft = getSharedPreferences("story_studio_draft", MODE_PRIVATE).getString("draft", null)
            if (!savedDraft.isNullOrBlank()) {
                val draftCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(12), dp(14), dp(12))
                    background = framed(0xFFE4E8E9.toInt(), 16)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { editor(null) }
                }
                draftCard.addView(label("مسودة محفوظة  •  غير منشورة", 14f, 0xFF8A6428.toInt(), true))
                draftCard.addView(label("هذه الستوري محفوظة على جهازك ولم تظهر لأي شخص.", 11f, muted).apply {
                    setPadding(0, dp(5), 0, 0)
                })
                listFrame.addView(draftCard, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
            }
        }
        db.collection("stories").whereEqualTo("ownerUid", uid).get()
            .addOnSuccessListener { snap ->
                storyDocs.clear()
                snap.documents.forEach { storyDocs[it.id] = it }
                completed = 2
                renderStories()
            }
            .addOnFailureListener { e ->
                loadErrors.add("قصصك: " + (e.message ?: "صلاحيات Firestore"))
                completed = 2
                renderStories()
            }
    }

    private fun editor(id: String?) {
        storyTone = null
        editingId = id; mediaUri = null; musicUri = null; mediaUrl = null; musicUrl = null; musicName = ""; mediaType = "image"
        if (id == null) {
            val draftText = getSharedPreferences("story_studio_draft", MODE_PRIVATE).getString("draft", null)
            if (!draftText.isNullOrBlank()) {
                try {
                    val draft = org.json.JSONObject(draftText)
                    AlertDialog.Builder(this).setTitle("مسودة محفوظة").setMessage("وجدنا تعديلات محفوظة. هل تريد استكمالها؟")
                        .setPositiveButton("استكمال") { _, _ ->
                            mediaUri = draft.optString("mediaUri").takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                            mediaUrl = draft.optString("mediaUrl").takeIf { it.isNotBlank() }
                            mediaType = draft.optString("mediaType", "image")
                            storyTone = if (draft.has("toneBrightness") && draft.has("toneContrast")) StudioTone(
                                draft.optDouble("toneBrightness").toFloat(), draft.optDouble("toneContrast").toFloat()) else null
                            coverUri = draft.optString("coverUri").takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                            coverUrl = draft.optString("coverUrl").takeIf { it.isNotBlank() }
                            musicUri = draft.optString("musicUri").takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
                            musicUrl = draft.optString("musicUrl").takeIf { it.isNotBlank() }
                            musicName = draft.optString("musicName", "")
                            musicStartMs = draft.optInt("musicStartMs", 0)
                            musicDurationMs = draft.optInt("musicDurationMs", 15000).coerceIn(1000, 15000)
                            videoStartMs = draft.optInt("videoStartMs", 0)
                            videoDurationMs = draft.optInt("videoDurationMs", 15000)
                selectedStoryDurationMs = draft.optInt("selectedStoryDurationMs", videoDurationMs).coerceIn(15000, 30000)
                            drawEditor(mapOf("caption" to draft.optString("caption"), "overlayText" to draft.optString("overlayText")))
                        }.setNegativeButton("مسح المسودة") { _, _ ->
                            getSharedPreferences("story_studio_draft", MODE_PRIVATE).edit().clear().apply()
                            drawEditor(emptyMap())
                        }.setNeutralButton("لاحقًا", null).show()
                } catch (_: Exception) { drawEditor(emptyMap()) }
            } else drawEditor(emptyMap())
        } else db.collection("stories").document(id).get().addOnSuccessListener { doc ->
            if (doc.getString("ownerUid") != auth.currentUser?.uid) { toast("مش مسموح بالتعديل"); return@addOnSuccessListener }
            mediaUrl = doc.getString("mediaUrl"); mediaType = doc.getString("mediaType") ?: "image"
            coverUrl = doc.getString("thumbnailUrl")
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
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            gravity = Gravity.CENTER_VERTICAL
        }
        val exitButton = TextView(this).apply {
            text = "×"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(0xFF163B5A.toInt())
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFFE4F1FC.toInt()) }
            setOnClickListener { confirmStudioExit() }
        }
        header.addView(exitButton, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) })
        header.addView(label(if (editingId == null) "إنشاء ستوري" else "تعديل الستوري", 18f, 0xFF163B5A.toInt(), true),
            LinearLayout.LayoutParams(0, dp(46), 1f))
        val publishButton = TextView(this).apply {
            text = "نشر"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setPadding(dp(18), 0, dp(18), 0)
            background = GradientDrawable().apply { setColor(0xFF2386CF.toInt()); cornerRadius = dp(24).toFloat() }
            setOnClickListener { beginPublishFlow() }
        }
        header.addView(publishButton, LinearLayout.LayoutParams(-2, dp(42)))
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
        videoPreview = PlayerView(this).apply {
            visibility = View.GONE
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(Color.TRANSPARENT)
            setBackgroundColor(Color.TRANSPARENT)
        }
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
            setOnClickListener {
                val player = studioVideoPlayer ?: return@setOnClickListener
                if (player.isPlaying) { player.pause(); text = "▶" }
                else { player.play(); text = "Ⅱ" }
            }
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
                    if (fromUser) studioVideoPlayer?.let { player ->
                        if (player.duration > 0) player.seekTo((videoStartMs + (videoDurationMs * value) / 1000).toLong())
                    }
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
        var overlayLongDragging = false
        val overlayHoldHandler = Handler(Looper.getMainLooper())
        val overlayStartDrag = Runnable {
            overlayLongDragging = true
            previewOverlay?.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }
        previewOverlay?.setOnTouchListener { view, event ->
            val frame = view.parent as? FrameLayout ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    overlayLongDragging = false
                    frame.requestDisallowInterceptTouchEvent(true)
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    val location = IntArray(2)
                    view.getLocationOnScreen(location)
                    dragOffsetX = event.rawX - location[0]
                    dragOffsetY = event.rawY - location[1]
                    overlayHoldHandler.postDelayed(overlayStartDrag, 700L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!overlayLongDragging &&
                        kotlin.math.hypot((event.rawX - touchStartX).toDouble(), (event.rawY - touchStartY).toDouble()) > dp(14)) {
                        overlayHoldHandler.removeCallbacks(overlayStartDrag)
                    }
                    if (overlayLongDragging) {
                        val frameLocation = IntArray(2)
                        frame.getLocationOnScreen(frameLocation)
                        val maxX = (frame.width - view.width).coerceAtLeast(0).toFloat()
                        val maxY = (frame.height - view.height).coerceAtLeast(0).toFloat()
                        view.x = (event.rawX - frameLocation[0] - dragOffsetX).coerceIn(0f, maxX)
                        view.y = (event.rawY - frameLocation[1] - dragOffsetY).coerceIn(0f, maxY)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    overlayHoldHandler.removeCallbacks(overlayStartDrag)
                    frame.requestDisallowInterceptTouchEvent(false)
                    if (overlayLongDragging) {
                        overlayX = ((view.x + view.width / 2f) / frame.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        overlayY = ((view.y + view.height / 2f) / frame.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    } else if (event.actionMasked == MotionEvent.ACTION_UP &&
                        kotlin.math.abs(event.rawX - touchStartX) < dp(14) &&
                        kotlin.math.abs(event.rawY - touchStartY) < dp(14)) {
                        beginInlineOverlayEdit()
                    }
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
            typeface = dooshatSymbolTypeface
            hint = "اكتب النص المصاحب للستوري (اختياري)"
            setText(data["caption"] as? String ?: "")
            setTextColor(0xFF163B5A.toInt())
            setHintTextColor(0xFF71879A.toInt())
            setBackground(GradientDrawable().apply {
                setColor(0xFFEAF3FF.toInt()); cornerRadius = dp(16).toFloat(); setStroke(dp(1), 0xFFC5DDF2.toInt())
            })
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setSingleLine(false)
            minLines = 2
            maxLines = 3
            textSize = 13f
        }
        root.addView(caption, LinearLayout.LayoutParams(-1, dp(44)).apply { bottomMargin = dp(6) })
        storyEditorCaption = caption

        overlay = EditText(this).apply {
            typeface = dooshatSymbolTypeface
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

        tool("اختيار", "＋") { showStorySourceMenu() }
        tool("تحسين", "✨") { openStoryEnhancer() }
        tool("النص", "T") { openTextStudio() }
        tool("المدة", "⏱") { showStoryDurationOptions() }
        tool("قص الصورة", "✂") { openStoryCropper() }
        tool("فلاتر", "🖼") {
            val names = arrayOf("عادي", "أبيض وأسود", "دافئ", "بارد")
            val keys = arrayOf("normal", "mono", "warm", "cool")
            AlertDialog.Builder(this).setTitle("فلتر الصورة").setItems(names) { _, i ->
                selectedFilter = keys[i]
                mediaPreview?.setColorFilter(storyColorFilter(selectedFilter))
            }.show()
        }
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
        DooshatBranding.apply(root, this)
        // زر الخروج السفلي محذوف؛ زر X في رأس الاستوديو يكفي.
    }

    private fun openStoryCropper() {
        if (mediaType != "image") { toast("قص الصور متاح عند اختيار صورة للستوري"); return }
        val sourceUri = mediaUri ?: run { toast("اختار صورة من الجهاز الأول"); return }
        io.execute {
            val bitmap = try { contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it) } }
                catch (_: Exception) { null }
            runOnUiThread {
                if (bitmap == null || bitmap.isRecycled) { toast("تعذر فتح الصورة للقص"); return@runOnUiThread }
                val cropView = StoryCropView(this, bitmap, bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1))
                val wrapper = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutDirection = View.LAYOUT_DIRECTION_RTL
                    setPadding(dp(14), dp(14), dp(14), dp(12))
                    background = GradientDrawable().apply { setColor(0xFF172B3B.toInt()); cornerRadius = dp(24).toFloat(); setStroke(dp(1), 0xFF42627A.toInt()) }
                }
                wrapper.addView(label("قص صورة الستوري", 18f, Color.WHITE, true))
                wrapper.addView(label("حرّك الصورة بإصبعك، واستخدم إصبعين للتكبير والتصغير.", 12f, 0xFFB8CBD9.toInt()).apply {
                    setPadding(0, dp(6), 0, dp(10))
                })
                wrapper.addView(cropView, LinearLayout.LayoutParams(-1, (resources.displayMetrics.heightPixels * 0.48f).toInt().coerceAtLeast(dp(230))))
                val ratios = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8)) }
                listOf("طولي 9:16" to (9f / 16f), "مربع 1:1" to 1f, "عريض 16:9" to (16f / 9f), "الأصلي" to (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1))).forEach { (name, ratio) ->
                    val button = TextView(this).apply {
                        text = name; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                        setPadding(dp(5), dp(9), dp(5), dp(9))
                        background = GradientDrawable().apply { setColor(0xFF29465C.toInt()); cornerRadius = dp(12).toFloat() }
                        setOnClickListener { cropView.setCropAspectRatio(ratio) }
                    }
                    ratios.addView(button, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(4) })
                }
                wrapper.addView(ratios)
                val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                lateinit var dialog: Dialog
                val cancel = TextView(this).apply {
                    text = "إلغاء"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 13f
                    background = GradientDrawable().apply { setColor(0xFF35536A.toInt()); cornerRadius = dp(20).toFloat() }
                    setOnClickListener { dialog.dismiss(); bitmap.recycle() }
                }
                val apply = TextView(this).apply {
                    text = "اعتماد القص"; gravity = Gravity.CENTER; setTextColor(Color.WHITE); textSize = 13f
                    background = GradientDrawable().apply { setColor(0xFF2386CF.toInt()); cornerRadius = dp(20).toFloat() }
                    setOnClickListener {
                        try {
                            val cropped = cropView.getCroppedBitmap()
                            val file = File(cacheDir, "story-crop-${System.currentTimeMillis()}.jpg")
                            FileOutputStream(file).use { out ->
                                if (!cropped.compress(Bitmap.CompressFormat.JPEG, 92, out)) throw IllegalStateException("تعذر حفظ الصورة")
                            }
                            cropped.recycle()
                            mediaUri = Uri.fromFile(file)
                            mediaUrl = null
                            showPreview(mediaUri!!, false)
                            mediaStatus?.text = "تم قص الصورة — جاهزة للنشر"
                            dialog.dismiss()
                            bitmap.recycle()
                            toast("تم اعتماد قص الصورة")
                        } catch (e: Exception) { toast(e.localizedMessage ?: "تعذر اعتماد القص") }
                    }
                }
                actions.addView(cancel, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
                actions.addView(apply, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginStart = dp(6) })
                wrapper.addView(actions)
                dialog = Dialog(this)
                dialog.setContentView(wrapper)
                dialog.setCancelable(false)
                dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
                dialog.show()
                dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
                dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(24)), -2)
            }
        }
    }

    private fun beginInlineOverlayEdit() {
        val frame = previewOverlay?.parent as? FrameLayout ?: return
        if (frame.findViewWithTag<EditText>("dooshat_inline_story_text") != null) return
        val preview = previewOverlay ?: return
        preview.background = GradientDrawable().apply { setColor(0x33FFFFFF.toInt()); setStroke(dp(1), green); cornerRadius = dp(8).toFloat() }
        preview.visibility = View.INVISIBLE
        var draggingInput = false
        var downRawX = 0f
        var downRawY = 0f
        var dragOffsetX = 0f
        var dragOffsetY = 0f
        val touchSlop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        val dragHandler = Handler(Looper.getMainLooper())
        lateinit var input: EditText
        val startDrag = Runnable {
            draggingInput = true
            input.parent?.requestDisallowInterceptTouchEvent(true)
            input.bringToFront()
        }
        input = EditText(this).apply {
            typeface = dooshatSymbolTypeface
            tag = "dooshat_inline_story_text"
            setText(this@StoryActivity.overlay?.getText()?.toString().orEmpty())
            setTextColor(overlayColor); textSize = overlaySize; setSingleLine(false)
            minWidth = dp(120); maxWidth = (frame.width * 0.82f).toInt().coerceAtLeast(dp(120))
            setPadding(dp(10), dp(8), dp(10), dp(8))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { setColor(0x55202A32); setStroke(dp(1), green); cornerRadius = dp(10).toFloat() }
            setSelection(text.length)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, action, _ ->
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                    dragHandler.removeCallbacks(startDrag)
                    finishInlineOverlayEdit(frame, preview, this); true
                } else false
            }
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { preview.text = (overlaySticker + " " + s.toString()).trim() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        draggingInput = false
                        downRawX = event.rawX; downRawY = event.rawY
                        val location = IntArray(2); view.getLocationOnScreen(location)
                        dragOffsetX = event.rawX - location[0]; dragOffsetY = event.rawY - location[1]
                        dragHandler.postDelayed(startDrag, 550L)
                        false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (!draggingInput && kotlin.math.hypot((event.rawX - downRawX).toDouble(), (event.rawY - downRawY).toDouble()) > touchSlop) {
                            dragHandler.removeCallbacks(startDrag)
                        }
                        if (draggingInput) {
                            val frameLocation = IntArray(2); frame.getLocationOnScreen(frameLocation)
                            view.x = (event.rawX - frameLocation[0] - dragOffsetX).coerceIn(0f, (frame.width - view.width).coerceAtLeast(0).toFloat())
                            view.y = (event.rawY - frameLocation[1] - dragOffsetY).coerceIn(0f, (frame.height - view.height).coerceAtLeast(0).toFloat())
                            true
                        } else false
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        dragHandler.removeCallbacks(startDrag)
                        if (draggingInput) {
                            input.parent?.requestDisallowInterceptTouchEvent(false)
                            overlayX = ((view.x + view.width / 2f) / frame.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            overlayY = ((view.y + view.height / 2f) / frame.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            draggingInput = false
                            true
                        } else false
                    }
                    else -> draggingInput
                }
            }
        }
        frame.addView(input, FrameLayout.LayoutParams((frame.width * 0.82f).toInt().coerceAtLeast(dp(120)), -2, Gravity.CENTER))
        storyEditorToolbar?.visibility = View.VISIBLE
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

    private fun showStoryDurationOptions() {
        val labels = arrayOf("15 ثانية", "30 ثانية")
        val current = if (selectedStoryDurationMs >= 30000) 1 else 0
        AlertDialog.Builder(this).setTitle("مدة الستوري")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                selectedStoryDurationMs = if (which == 0) 15000 else 30000
                if (mediaType == "video" && mediaUri != null) {
                    val fullDuration = readVideoDuration(mediaUri!!)
                    videoDurationMs = minOf(selectedStoryDurationMs, fullDuration).coerceAtLeast(1000)
                    videoStartMs = videoStartMs.coerceAtMost((fullDuration - videoDurationMs).coerceAtLeast(0))
                    showVideoTrimDialog(fullDuration)
                }
                mediaStatus?.text = "مدة الستوري المحددة: ${selectedStoryDurationMs / 1000} ثانية"
                dialog.dismiss()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun readVideoDuration(uri: Uri): Int {
        val retriever = MediaMetadataRetriever()
        return try { retriever.setDataSource(this, uri); retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toIntOrNull() ?: selectedStoryDurationMs }
        catch (_: Exception) { selectedStoryDurationMs }
        finally { try { retriever.release() } catch (_: Exception) {} }
    }

    private fun openTextStudio() {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(0xFF172B3B.toInt())
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), 0xFF42627A.toInt())
            }
            elevation = dp(22).toFloat()
        }
        val drawerWidth = (resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(dp(390))
        val drawerHeight = dp(230)
        val drawer = android.widget.PopupWindow(panel, drawerWidth, drawerHeight, true)
        drawer.isOutsideTouchable = true
        drawer.setBackgroundDrawable(GradientDrawable().apply { setColor(Color.TRANSPARENT) })
        drawer.elevation = dp(22).toFloat()
        drawer.animationStyle = android.R.style.Animation_Dialog

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("خصائص النص", 18f, Color.WHITE, true), LinearLayout.LayoutParams(0, dp(48), 1f))
        val close = TextView(this).apply {
            text = "×"; textSize = 28f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29465C.toInt()) }
            setOnClickListener { drawer.dismiss() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(42), dp(42)))
        panel.addView(header)
        panel.addView(label("تحكم في شكل النص ومكانه على الصورة", 12f, 0xFFB8CBD9.toInt()).apply {
            setPadding(0, 0, 0, dp(10))
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(12))
        }
        scroll.addView(controls, LinearLayout.LayoutParams(-1, -2))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun chip(title: String, action: () -> Unit) {
            val v = TextView(this).apply {
                text = title; gravity = Gravity.CENTER; textSize = 12f; setTextColor(Color.WHITE)
                setPadding(dp(8), dp(8), dp(8), dp(8))
                background = GradientDrawable().apply { setColor(0xFF29465C.toInt()); cornerRadius = dp(14).toFloat() }
                setOnClickListener { action() }
            }
            row.addView(v, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        }
        chip(if (overlayBold) "عريض ✓" else "عريض") { overlayBold = !overlayBold; applyOverlayStyle() }
        chip(if (overlayItalic) "مائل ✓" else "مائل") { overlayItalic = !overlayItalic; applyOverlayStyle() }
        chip("نوع الخط") {
            overlayTypeface = when (overlayTypeface) { "normal" -> "serif"; "serif" -> "rounded"; "rounded" -> "mono"; else -> "normal" }
            applyOverlayStyle()
        }
        controls.addView(row)
        controls.addView(label("لون النص", 12f, 0xFFB8CBD9.toInt(), true).apply { setPadding(0, dp(14), 0, dp(4)) })
        val colors = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf(Color.WHITE, 0xFFFFD54F.toInt(), 0xFFFF80AB.toInt(), 0xFF80D8FF.toInt(), 0xFF69F0AE.toInt(), 0xFFFF8A65.toInt()).forEach { color ->
            val dot = TextView(this).apply {
                text = "●"; textSize = 26f; gravity = Gravity.CENTER; setTextColor(color)
                setOnClickListener { overlayColor = color; applyOverlayStyle() }
            }
            colors.addView(dot, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        controls.addView(colors)
        controls.addView(label("حجم النص", 12f, 0xFFB8CBD9.toInt(), true).apply { setPadding(0, dp(12), 0, 0) })
        controls.addView(SeekBar(this).apply {
            max = 42; progress = (overlaySize - 14f).toInt().coerceIn(0, 42)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) { overlaySize = (value + 14).toFloat(); applyOverlayStyle() }
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        })
        controls.addView(label("خلفية النص", 12f, 0xFFB8CBD9.toInt(), true).apply { setPadding(0, dp(12), 0, dp(4)) })
        val backgrounds = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("بدون" to "none", "داكنة" to "dark", "فاتحة" to "light", "ملونة" to "accent").forEach { (title, value) ->
            val item = TextView(this).apply {
                text = title; textSize = 11f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable().apply { setColor(0xFF29465C.toInt()); cornerRadius = dp(12).toFloat() }
                setOnClickListener { overlayBackground = value; applyOverlayStyle() }
            }
            backgrounds.addView(item, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
        }
        controls.addView(backgrounds)
        controls.addView(label("محاذاة النص", 12f, 0xFFB8CBD9.toInt(), true).apply { setPadding(0, dp(12), 0, dp(4)) })
        val alignment = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("يمين" to "right", "وسط" to "center", "يسار" to "left").forEach { (title, value) ->
            val item = TextView(this).apply {
                text = title; textSize = 12f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
                background = GradientDrawable().apply { setColor(0xFF29465C.toInt()); cornerRadius = dp(12).toFloat() }
                setOnClickListener { overlayAlignment = value; applyOverlayStyle() }
            }
            alignment.addView(item, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
        }
        controls.addView(alignment)
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
            background = GradientDrawable().apply { setColor(0xFF172B3B.toInt()) }
        }
        chipButton(bottomBar, "اكتب النص") { drawer.dismiss(); beginInlineOverlayEdit() }
        chipButton(bottomBar, "تم") { drawer.dismiss() }
        panel.addView(bottomBar, LinearLayout.LayoutParams(-1, dp(54)))
        drawer.setTouchInterceptor { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP && event.rawX > resources.displayMetrics.widthPixels * 0.88f) {
                drawer.dismiss(); true
            } else false
        }
        drawer.showAtLocation(root, Gravity.END or Gravity.TOP, 0, dp(14))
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
            storyTone = null
            mediaUri = uri
            mediaUrl = null
            mediaType = if (isVideo) "video" else "image"
            if (isVideo) {
                videoStartMs = 0
                videoDurationMs = minOf(selectedStoryDurationMs, detectedDuration)
            }
            showPreview(uri, isVideo)
            mediaStatus?.text = if (isVideo) "الفيديو شغال في المعاينة — تقدر تحدد الجزء اللي هتنشره" else "تم اختيار الصورة — جاهزة للتعديل"
            if (isVideo) showVideoTrimDialog(detectedDuration)
            toast("تم اختيار الوسائط")
        } else if (requestCode == 7203) {
            val mime = contentResolver.getType(uri).orEmpty()
            if (!mime.startsWith("image/")) { toast("اختار صورة للغلاف"); return }
            coverUri = uri
            coverUrl = null
            coverSelectionStatus?.text = "✓ تم اختيار صورة غلاف من المعرض"
            toast("تم اختيار صورة الغلاف")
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

    private fun showStorySourceMenu() {
        val recording = storyRecorder != null
        val choices = arrayOf("اختيار صورة أو فيديو", if (recording) "إيقاف تسجيل الصوت" else "تسجيل صوتي", "اختيار موسيقى")
        AlertDialog.Builder(this).setTitle("اختيار الوسائط").setItems(choices) { _, which ->
            when (which) {
                0 -> startActivityForResult(Intent(this, DooshatMediaPickerActivity::class.java), 7201)
                1 -> if (storyRecorder == null) startStoryVoiceRecording() else stopStoryVoiceRecording()
                2 -> chooseStoryMusic()
            }
        }.show()
    }

    private fun openStoryEnhancer() {
        val uri = mediaUri ?: run { toast("اختار صورة أو فيديو من الجهاز أولًا"); return }
        val isVideo = mediaType == "video"
        val at = videoStartMs.toLong()
        io.execute {
            try {
                val bitmap = StudioEnhancer.preview(this, uri, isVideo, at)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed && mediaUri == uri && !publishingStory) {
                        StudioEnhancer.show(this, bitmap, isVideo, storyTone, { tone ->
                            storyTone = tone
                            mediaStatus?.text = if (tone == null) "تم إلغاء التحسين" else "تم تطبيق التحسين على نسخة النشر"
                            saveStudioDraft()
                        })
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { toast("تعذرت معاينة التحسين: " + (e.message ?: "خطأ في الملف")) }
            }
        }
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


    private fun prepareStudioVideo(uri: Uri, loop: Boolean, startAtMs: Int) {
        releaseStudioVideo()
        val view = videoPreview ?: return
        val player = ExoPlayer.Builder(this).build()
        studioVideoPlayer = player
        view.player = player
        player.repeatMode = if (loop) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        player.setMediaItem(MediaItem.fromUri(uri))
        player.prepare()
        player.seekTo(startAtMs.coerceAtLeast(0).toLong())
        player.playWhenReady = true
        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val duration = player.duration.coerceAtLeast(0L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
                    videoTimeLabel?.text = "00:00 / " + formatDuration(if (loop) duration else videoDurationMs)
                    mediaStatus?.text = if (loop) "معاينة الفيديو المحفوظ" else "الفيديو جاهز للمعاينة — شغّله واسحب الشريط للتنقل بالثواني"
                    startVideoProgress()
                } else if (playbackState == Player.STATE_ENDED && !loop) {
                    player.seekTo(startAtMs.toLong())
                    player.play()
                }
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                mediaStatus?.text = "تعذر عرض الفيديو — جرّب اختيار الملف مرة أخرى"
            }
        })
    }

    private fun releaseStudioVideo() {
        videoProgressRunnable?.let { audioHandler.removeCallbacks(it) }
        videoProgressRunnable = null
        try { videoPreview?.player = null } catch (_: Exception) {}
        try { studioVideoPlayer?.release() } catch (_: Exception) {}
        studioVideoPlayer = null
    }

    private fun showPreview(uri: Uri, isVideo: Boolean) {
        if (isVideo) {
            mediaPreview?.visibility = View.GONE
            videoPreview?.visibility = View.VISIBLE
            (videoPreview?.parent as? FrameLayout)?.let { frame ->
                for (i in 0 until frame.childCount) if (frame.getChildAt(i) is LinearLayout) frame.getChildAt(i).visibility = View.VISIBLE
            }
            mediaStatus?.text = "الفيديو جاهز للمعاينة — شغّله واسحب الشريط للتنقل بالثواني"
            prepareStudioVideo(uri, loop = false, startAtMs = videoStartMs)
        } else {
            releaseStudioVideo()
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
            prepareStudioVideo(Uri.parse(url), loop = true, startAtMs = 0)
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
        val clipMs = minOf(selectedStoryDurationMs, durationMs).coerceAtLeast(1000)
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
            .setPositiveButton("اعتماد الجزء") { _, _ ->
                update()
                studioVideoPlayer?.seekTo(videoStartMs.toLong())
                studioVideoPlayer?.play()
                mediaStatus?.text = "تم تحديد الجزء: " + formatDuration(videoStartMs) + " — " + formatDuration(videoStartMs + videoDurationMs)
            }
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
                val player = studioVideoPlayer ?: return
                if (player.duration > 0) {
                    if (player.currentPosition >= (videoStartMs + videoDurationMs).toLong()) {
                        player.seekTo(videoStartMs.toLong())
                        player.play()
                    }
                    val elapsed = (player.currentPosition.toInt() - videoStartMs).coerceAtLeast(0)
                    videoSeekBar?.progress = (elapsed * 1000 / videoDurationMs.coerceAtLeast(1)).coerceIn(0, 1000)
                    videoTimeLabel?.text = formatDuration(elapsed) + " / " + formatDuration(videoDurationMs)
                }
                audioHandler.postDelayed(this, 250)
            }
        }
        audioHandler.post(videoProgressRunnable!!)
    }

    private fun confirmStudioExit() {
        AlertDialog.Builder(this).setTitle("الخروج من الاستوديو؟")
            .setMessage("هل تريد حفظ التعديلات قبل الخروج؟")
            .setNeutralButton("حفظ المسودة") { _, _ -> saveStudioDraft(); finish(); toast("تم حفظ المسودة على جهازك") }
            .setNegativeButton("متابعة التعديل", null)
            .setPositiveButton("خروج بدون حفظ") { _, _ ->
                getSharedPreferences("story_studio_draft", MODE_PRIVATE).edit().clear().apply()
                finish()
            }.show()
    }

    private fun saveStudioDraft() {
        val draft = org.json.JSONObject()
        draft.put("mediaUri", mediaUri?.toString().orEmpty()); draft.put("mediaUrl", mediaUrl.orEmpty())
        draft.put("mediaType", mediaType); draft.put("coverUri", coverUri?.toString().orEmpty())
        draft.put("coverUrl", coverUrl.orEmpty()); draft.put("caption", caption?.text?.toString().orEmpty())
        draft.put("musicUri", musicUri?.toString().orEmpty()); draft.put("musicUrl", musicUrl.orEmpty())
        draft.put("musicName", musicName); draft.put("musicStartMs", musicStartMs); draft.put("musicDurationMs", musicDurationMs)
        draft.put("overlayText", overlay?.text?.toString().orEmpty())
        storyTone?.let { draft.put("toneBrightness", it.brightness.toDouble()); draft.put("toneContrast", it.contrast.toDouble()) }
        draft.put("videoStartMs", videoStartMs); draft.put("videoDurationMs", videoDurationMs); draft.put("selectedStoryDurationMs", selectedStoryDurationMs)
        getSharedPreferences("story_studio_draft", MODE_PRIVATE).edit().putString("draft", draft.toString()).apply()
    }

    private fun beginPublishFlow() {
        // Save the current editor state first. Images (including image + music stories)
        // publish immediately on the first tap; videos retain the cover-frame review.
        saveStudioDraft()
        if (mediaUri == null && mediaUrl.isNullOrBlank()) {
            toast("اختار صورة أو فيديو أولًا")
            return
        }
        if (mediaType == "video") {
            showVideoPublishDialog()
            return
        }
        save()
    }

    private fun showVideoPublishDialog() {
        val source = mediaUri ?: mediaUrl?.let { Uri.parse(it) } ?: run {
            toast("اختار فيديو أولًا"); return
        }
        val retriever = MediaMetadataRetriever()
        val frames = ArrayList<Bitmap>(6)
        try {
            retriever.setDataSource(this, source)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (duration <= 0L) { toast("تعذر قراءة مدة الفيديو"); return }
            val start = videoStartMs.toLong().coerceAtLeast(0L)
            val end = (start + videoDurationMs).coerceAtMost(duration).coerceAtLeast(start + 1L)
            val span = (end - start).coerceAtLeast(1L)
            for (index in 0 until 6) {
                val atMs = start + (span * (index + 1) / 7L)
                val frame = try { retriever.getFrameAtTime(atMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } catch (_: Exception) { null }
                if (frame != null) {
                    val width = 240
                    val height = (width.toFloat() * frame.height / frame.width).toInt().coerceAtLeast(1)
                    val thumb = Bitmap.createScaledBitmap(frame, width, height, true)
                    if (thumb !== frame && !frame.isRecycled) frame.recycle()
                    frames.add(thumb)
                }
            }
            if (frames.isEmpty()) throw Exception("تعذر استخراج صور من الفيديو")
            val captionInput = EditText(this).apply {
                typeface = Typeface.create("sans-serif", Typeface.NORMAL)
                hint = "اكتب كلامًا مصاحبًا للستوري (اختياري)"
                setText(caption?.text?.toString().orEmpty()); minLines = 2
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply { setColor(0xFFEAF3FF.toInt()); cornerRadius = dp(12).toFloat(); setStroke(dp(1), 0xFFC5DDF2.toInt()) }
            }
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                background = GradientDrawable().apply { setColor(Color.BLACK); cornerRadius = dp(14).toFloat() }
                setImageBitmap(frames[0])
            }
            var selectedIndex = 0
            val timeLabel = TextView(this).apply { setTextColor(0xFF31516B.toInt()); textSize = 12f; gravity = Gravity.CENTER }
            val thumbsRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; layoutDirection = View.LAYOUT_DIRECTION_LTR }
            val thumbViews = ArrayList<ImageView>()
            fun selectFrame(index: Int) {
                selectedIndex = index.coerceIn(0, frames.lastIndex)
                preview.setImageBitmap(frames[selectedIndex])
                timeLabel.text = "الغلاف " + (selectedIndex + 1) + " من " + frames.size
                thumbViews.forEachIndexed { i, image ->
                    image.background = GradientDrawable().apply {
                        setColor(if (i == selectedIndex) 0xFFB9DEFF.toInt() else 0xFFEAF3FF.toInt())
                        cornerRadius = dp(9).toFloat()
                        setStroke(dp(if (i == selectedIndex) 3 else 1), if (i == selectedIndex) 0xFF1677C8.toInt() else 0xFFC5DDF2.toInt())
                    }
                }
            }
            frames.forEachIndexed { index, bitmap ->
                val thumb = ImageView(this).apply {
                    setImageBitmap(bitmap); scaleType = ImageView.ScaleType.CENTER_CROP
                    setPadding(dp(2), dp(2), dp(2), dp(2)); setOnClickListener { selectFrame(index) }
                }
                thumbViews.add(thumb)
                thumbsRow.addView(thumb, LinearLayout.LayoutParams(0, dp(66), 1f).apply { setMargins(dp(2), dp(3), dp(2), dp(3)) })
            }
            val leftArrow = TextView(this).apply {
                text = "‹"; textSize = 28f; gravity = Gravity.CENTER; setTextColor(0xFF1769A6.toInt())
                setOnClickListener { selectFrame((selectedIndex - 1).coerceAtLeast(0)) }
            }
            val rightArrow = TextView(this).apply {
                text = "›"; textSize = 28f; gravity = Gravity.CENTER; setTextColor(0xFF1769A6.toInt())
                setOnClickListener { selectFrame((selectedIndex + 1).coerceAtMost(frames.lastIndex)) }
            }
            val thumbnailChooser = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                addView(leftArrow, LinearLayout.LayoutParams(dp(34), dp(68)))
                addView(ScrollView(this@StoryActivity).apply { isHorizontalScrollBarEnabled = false; addView(thumbsRow) }, LinearLayout.LayoutParams(0, dp(76), 1f))
                addView(rightArrow, LinearLayout.LayoutParams(dp(34), dp(68)))
            }
            val coverPickerButton = TextView(this).apply {
                text = "🖼 اختيار صورة غلاف من المعرض"; textSize = 13f; gravity = Gravity.CENTER
                setTextColor(0xFF1769A6.toInt()); setPadding(dp(10), dp(10), dp(10), dp(10))
                background = GradientDrawable().apply { setColor(0xFFDCEEFF.toInt()); cornerRadius = dp(14).toFloat(); setStroke(dp(1), 0xFF9CC9EC.toInt()) }
                setOnClickListener {
                    val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                    }
                    startActivityForResult(pick, 7203)
                }
            }
            coverSelectionStatus = TextView(this).apply {
                text = if (coverUri != null || !coverUrl.isNullOrBlank()) "✓ يوجد غلاف مخصص من المعرض" else "اختار واحدة من الصور الستة أو صورة من المعرض"
                textSize = 12f; setTextColor(0xFF52718C.toInt()); gravity = Gravity.CENTER
            }
            val audience = Spinner(this).apply {
                adapter = ArrayAdapter(this@StoryActivity, android.R.layout.simple_spinner_dropdown_item, listOf("الجميع", "الأصدقاء فقط", "أنا فقط"))
                setSelection(privacy?.selectedItemPosition ?: 0)
            }
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(8), dp(14), dp(4))
                addView(preview, LinearLayout.LayoutParams(-1, dp(170)))
                addView(timeLabel, LinearLayout.LayoutParams(-1, dp(28)))
                addView(thumbnailChooser, LinearLayout.LayoutParams(-1, dp(78)))
                addView(TextView(this@StoryActivity).apply {
                    text = "اختار الغلاف من الصور المصغّرة، واستخدم السهمين للتنقل."
                    setTextColor(0xFF607D94.toInt()); textSize = 12f
                }, LinearLayout.LayoutParams(-1, dp(30)))
                addView(coverPickerButton, LinearLayout.LayoutParams(-1, dp(46)))
                addView(coverSelectionStatus, LinearLayout.LayoutParams(-1, dp(26)))
                addView(captionInput, LinearLayout.LayoutParams(-1, dp(76)))
                addView(TextView(this@StoryActivity).apply { text = "مين يقدر يشوف الستوري؟"; textSize = 12f; setTextColor(0xFF31516B.toInt()) }, LinearLayout.LayoutParams(-1, dp(28)))
                addView(audience, LinearLayout.LayoutParams(-1, dp(48)))
            }
            selectFrame(0)
            val dialog = AlertDialog.Builder(this).setTitle("اختيار غلاف الفيديو والنص")
                .setView(ScrollView(this).apply { addView(panel) })
                .setNegativeButton("رجوع للاستوديو", null).setPositiveButton("نشر الستوري", null).create()
            dialog.setOnShowListener {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    try {
                        val chosen = frames[selectedIndex]
                        val file = File(cacheDir, "story_cover_" + System.currentTimeMillis() + ".jpg")
                        FileOutputStream(file).use { stream ->
                            if (!chosen.compress(Bitmap.CompressFormat.JPEG, 88, stream)) throw Exception("تعذر حفظ صورة الغلاف")
                        }
                        coverUri = Uri.fromFile(file); coverUrl = null
                        caption?.setText(captionInput.text.toString()); privacy?.setSelection(audience.selectedItemPosition)
                        saveStudioDraft()
                        dialog.dismiss()
                        save()
                    } catch (e: Exception) { toast(e.message ?: "تعذر تجهيز صورة الغلاف") }
                }
            }
            dialog.setOnDismissListener {
                try { retriever.release() } catch (_: Exception) {}
                frames.forEach { if (!it.isRecycled) it.recycle() }
            }
            dialog.show()
        } catch (e: Exception) {
            try { retriever.release() } catch (_: Exception) {}
            frames.forEach { if (!it.isRecycled) it.recycle() }
            toast("تعذر تجهيز صور الغلاف: " + (e.message ?: "خطأ في الفيديو"))
        }
    }

    private fun save() {
        if (publishingStory) return
        val uid = auth.currentUser?.uid ?: return
        if (mediaUri == null && mediaUrl.isNullOrBlank()) { toast("اختار صورة أو فيديو"); return }
        if (mediaType == "video" && coverUri == null && coverUrl.isNullOrBlank()) { showVideoPublishDialog(); return }
        publishingStory = true
        showPublishLoading("جاري تجهيز الستوري للنشر…")
        val local = mediaUri
        val tone = storyTone
        if (mediaType == "image" && local != null && tone != null) {
            io.execute {
                try {
                    val file = StudioEnhancer.exportImage(this, local, tone)
                    runOnUiThread {
                        storyEnhancementFile?.delete()
                        storyEnhancementFile = file
                        publishStoryMedia(Uri.fromFile(file))
                    }
                } catch (e: Exception) {
                    runOnUiThread { recoverAfterPublishFailure("تعذر تحسين الصورة: " + (e.message ?: "خطأ")) }
                }
            }
        } else publishStoryMedia(local ?: mediaUrl?.let { Uri.parse(it) })
    }

    private fun publishStoryMedia(sourceOverride: Uri?) {
        val captionText = caption?.text?.toString()?.trim().orEmpty().take(1500)
        val overlayText = overlay?.getText()?.toString()?.trim().orEmpty().take(120)
        val visibility = when (privacy?.selectedItemPosition ?: 0) { 1 -> "friends"; 2 -> "private"; else -> "public" }
        val hasMusic = musicUri != null || !musicUrl.isNullOrBlank()
        if (hasMusic) {
            val sourceMedia = sourceOverride ?: run { recoverAfterPublishFailure("الوسائط غير متاحة"); return }
            val sourceAudio = musicUri ?: Uri.parse(musicUrl!!)
            updatePublishLoading("جاري تحويل الصورة والأغنية إلى فيديو…")
            exportStoryVideo(sourceMedia, mediaType, sourceAudio) { output ->
                io.execute {
                    try {
                        if (coverUri != null) coverUrl = upload(coverUri!!, "image")
                        val uploaded = upload(Uri.fromFile(output), "video")
                        runOnUiThread { persistStory(uploaded, "video", captionText, overlayText, visibility, true) }
                    } catch (e: Exception) {
                        runOnUiThread { recoverAfterPublishFailure("فشل رفع فيديو الستوري: " + (e.message ?: "خطأ اتصال")) }
                    }
                }
            }
            return
        }
        if (mediaType == "video" && mediaUri != null) {
            exportStoryVideoForUpload(mediaUri!!) { compressedClip ->
                io.execute {
                    try {
                        if (coverUri != null) coverUrl = upload(coverUri!!, "image")
                        val uploadedMedia = upload(Uri.fromFile(compressedClip), "video")
                        runOnUiThread {
                            compressedClip.delete()
                            persistStory(uploadedMedia, "video", captionText, overlayText, visibility, false)
                        }
                    } catch (e: Exception) {
                        compressedClip.delete()
                        runOnUiThread { recoverAfterPublishFailure("فشل رفع فيديو الستوري بعد ضغطه: " + (e.message ?: "خطأ اتصال")) }
                    }
                }
            }
            return
        }
        updatePublishLoading("جاري رفع الصورة أو الفيديو وصورة الغلاف…")
        io.execute {
            try {
                if (coverUri != null) coverUrl = upload(coverUri!!, "image")
                val uploadedMedia = if (sourceOverride != null) upload(sourceOverride, mediaType) else mediaUrl!!
                runOnUiThread { persistStory(uploadedMedia, mediaType, captionText, overlayText, visibility, false) }
            } catch (e: Exception) {
                runOnUiThread { recoverAfterPublishFailure("فشل الرفع: " + (e.message ?: "خطأ اتصال")) }
            }
        }
    }

    @UnstableApi
    private fun exportStoryVideoForUpload(source: Uri, onReady: (File) -> Unit) {
        try {
            val clipDuration = videoDurationMs.coerceIn(1000, 30000)
            val item = MediaItem.Builder().setUri(source)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(videoStartMs.toLong().coerceAtLeast(0L))
                        .setEndPositionMs((videoStartMs + clipDuration).toLong())
                        .build()
                ).build()
            val edited = EditedMediaItem.Builder(item).setEffects(StudioEnhancer.effects(storyTone)).build()
            val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(edited))
            val composition = Composition.Builder(sequence).build()
            val output = File(cacheDir, "dooshat_story_compressed_${System.currentTimeMillis()}.mp4")
            toast("جاري قص وضغط الفيديو لتقليل حجمه قبل الرفع…")
            val encoderFactory = androidx.media3.transformer.DefaultEncoderFactory.Builder(this)
                .setRequestedVideoEncoderSettings(
                    androidx.media3.transformer.VideoEncoderSettings.Builder()
                        .setBitrate(2_500_000)
                        .build()
                ).build()
            storyTransformer = Transformer.Builder(this)
                .setEncoderFactory(encoderFactory)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        storyTransformer = null
                        if (output.exists() && output.length() > 0L) onReady(output)
                        else recoverAfterPublishFailure("ملف الفيديو المضغوط فارغ؛ جرّب فيديو آخر")
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult,
                        exportException: androidx.media3.transformer.ExportException) {
                        storyTransformer = null
                        output.delete()
                        recoverAfterPublishFailure("فشل قص وضغط الفيديو: " + (exportException.message ?: "صيغة غير مدعومة"))
                    }
                }).build()
            storyTransformer?.start(composition, output.absolutePath)
        } catch (e: Exception) {
            storyTransformer = null
            recoverAfterPublishFailure("تعذر تجهيز الفيديو للرفع: " + (e.message ?: "خطأ في الفيديو"))
        }
    }

    @UnstableApi
    private fun exportStoryVideo(imageOrVideo: Uri, sourceType: String, audio: Uri, onReady: (File) -> Unit) {
        try {
            val durationMs = selectedStoryDurationMs.coerceIn(15000, 30000)
            val audioDurationMs = musicDurationMs.coerceIn(1000, durationMs)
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
                .apply {
                    if (sourceType == "image") setFrameRate(30)
                    else setEffects(StudioEnhancer.effects(storyTone))
                }.build()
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
                        .setEndPositionMs((musicStartMs + audioDurationMs).toLong())
                        .build()
                )
                .build()
            val editedAudio = EditedMediaItem.Builder(audioMediaItem).build()
            val audioSequence = EditedMediaItemSequence.withAudioFrom(listOf(editedAudio))
            val composition = Composition.Builder(videoSequence, audioSequence).build()
            val output = File(cacheDir, "dooshat_story_${System.currentTimeMillis()}.mp4")
            val encoderFactory = androidx.media3.transformer.DefaultEncoderFactory.Builder(this)
                .setRequestedVideoEncoderSettings(
                    androidx.media3.transformer.VideoEncoderSettings.Builder()
                        .setBitrate(2_500_000)
                        .build()
                ).build()
            storyTransformer = Transformer.Builder(this)
                .setEncoderFactory(encoderFactory)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        storyTransformer = null
                        if (output.exists() && output.length() > 0L) onReady(output)
                        else recoverAfterPublishFailure("تعذر تجهيز ملف فيديو الستوري")
                    }

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: androidx.media3.transformer.ExportException) {
                        storyTransformer = null
                        output.delete()
                        recoverAfterPublishFailure("فشل تحويل الستوري إلى MP4: " + (exportException.message ?: "صيغة الوسائط غير مدعومة"))
                    }
                })
                .build()
            storyTransformer?.start(composition, output.absolutePath)
        } catch (e: Exception) {
            storyTransformer = null
            recoverAfterPublishFailure("تعذر تجهيز فيديو الستوري: " + (e.message ?: "خطأ في الوسائط"))
        }
    }

    private fun recoverAfterPublishFailure(message: String) {
        publishingStory = false
        hidePublishLoading()
        saveStudioDraft()
        if (mediaType == "video" && mediaUri != null) {
            showPreview(mediaUri!!, true)
            mediaStatus?.text = "الفيديو ما زال محفوظًا في الاستوديو — عدّل أو أعد المحاولة"
        }
        toast(message)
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
            updatePublishLoading("تم الرفع — جاري حفظ الستوري على السيرفر…")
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
                "visibility" to visibility, "durationMs" to selectedStoryDurationMs, "createdAt" to FieldValue.serverTimestamp(),
                "expiresAt" to Timestamp(Date(now.toDate().time + 12L * 60L * 60L * 1000L)),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (hasMuxedAudio && musicName.isNotBlank()) payload["musicName"] = musicName
            if (!coverUrl.isNullOrBlank()) payload["thumbnailUrl"] = coverUrl!!
            if (editingId == null) {
                payload["likesCount"] = 0L; payload["viewsCount"] = 0L
                db.collection("stories").add(payload).addOnSuccessListener { created ->
                    hidePublishLoading()
                    getSharedPreferences("story_studio_draft", MODE_PRIVATE).edit().clear().apply()
                    closeAfterStoryViewer = false
                    playUiSound("send")
                    toast("تم نشر الستوري")
                    finish()
                }.addOnFailureListener { e ->
                    val detail = e.message ?: "Missing or insufficient permissions"
                    recoverAfterPublishFailure(
                        if (detail.contains("PERMISSION_DENIED", true) || detail.contains("insufficient permissions", true))
                            "فشل النشر بسبب صلاحيات Firestore. الفيديو محفوظ في الاستوديو؛ راجع نشر ملف firestore.rules ثم أعد المحاولة."
                        else "فشل نشر الستوري: $detail"
                    )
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
                    "musicStartMs" to musicStartMs, "musicDurationMs" to musicDurationMs, "durationMs" to selectedStoryDurationMs, "visibility" to visibility,
                    "expiresAt" to Timestamp(Date(now.toDate().time + 12L * 60L * 60L * 1000L)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (hasMuxedAudio && musicName.isNotBlank()) changes["musicName"] = musicName
                if (!coverUrl.isNullOrBlank()) changes["thumbnailUrl"] = coverUrl!!
                changes["musicUrl"] = FieldValue.delete()
                db.collection("stories").document(editingId!!).update(changes)
                    .addOnSuccessListener { hidePublishLoading(); playUiSound("send"); getSharedPreferences("story_studio_draft", MODE_PRIVATE).edit().clear().apply(); toast("تم حفظ التعديلات"); finish() }
                    .addOnFailureListener { e ->
                        recoverAfterPublishFailure("تعذر حفظ التعديلات بسبب صلاحيات Firestore أو الاتصال: " + (e.message ?: ""))
                    }
            }
        }.addOnFailureListener { e ->
            recoverAfterPublishFailure("تعذر قراءة بيانات الحساب: " + (e.message ?: ""))
        }
    }

    private fun upload(uri: Uri, kind: String): String {
        val mime = contentResolver.getType(uri) ?: when (kind) {
            "image" -> if (uri.path?.endsWith(".png", true) == true) "image/png" else "image/jpeg"
            "video" -> "video/mp4"
            else -> if (uri.toString().endsWith(".m4a", true)) "audio/mp4" else "audio/mpeg"
        }
        val resource = when (kind) { "image" -> "image"; "audio" -> "raw"; else -> "video" }
        var temporary: File? = null
        val source = if (uri.scheme == "file") {
            File(uri.path.orEmpty())
        } else {
            val extension = when (kind) { "image" -> ".jpg"; "video" -> ".mp4"; else -> ".bin" }
            File(cacheDir, "dooshat_upload_${System.currentTimeMillis()}$extension").also { target ->
                temporary = target
                val input = contentResolver.openInputStream(uri) ?: throw Exception("تعذر قراءة ملف الوسائط من المعرض")
                input.use { stream ->
                    FileOutputStream(target).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val count = stream.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 100L * 1024L * 1024L) throw Exception("حجم الملف أكبر من الحد المسموح (100 ميجابايت)")
                            output.write(buffer, 0, count)
                        }
                    }
                }
            }
        }
        try {
            if (!source.exists() || source.length() <= 0L) throw Exception("ملف الوسائط فارغ؛ اختار الملف مرة أخرى")
            if (source.length() > 100L * 1024L * 1024L) throw Exception("حجم الملف أكبر من الحد المسموح (100 ميجابايت)")
            return uploadFileToCloudinary(source, resource, mime)
        } finally {
            try { temporary?.delete() } catch (_: Exception) {}
        }
    }

    private fun uploadFileToCloudinary(file: File, resource: String, mime: String): String {
        val boundary = "----DOOSHAT" + System.currentTimeMillis()
        val prefix = ("--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"upload_preset\"\r\n\r\n" +
            "dooshat_stories\r\n" +
            "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"story_upload\"\r\n" +
            "Content-Type: $mime\r\n\r\n").toByteArray(Charsets.UTF_8)
        val suffix = ("\r\n--$boundary--\r\n").toByteArray(Charsets.UTF_8)
        val totalLength = prefix.size.toLong() + file.length() + suffix.size.toLong()
        var lastError: Exception? = null

        for (attempt in 0..2) {
            val conn = URL("https://api.cloudinary.com/v1_1/udivymfz/$resource/upload")
                .openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 45000
                conn.readTimeout = 300000
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                conn.setRequestProperty("Accept", "application/json")
                conn.setFixedLengthStreamingMode(totalLength)
                conn.outputStream.buffered(64 * 1024).use { out ->
                    out.write(prefix)
                    file.inputStream().buffered(64 * 1024).use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                        }
                    }
                    out.write(suffix)
                    out.flush()
                }
                val code = conn.responseCode
                val response = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val detail = try {
                        org.json.JSONObject(response).optJSONObject("error")?.optString("message")
                            ?.takeIf { it.isNotBlank() } ?: response.take(220)
                    } catch (_: Exception) { response.take(220) }
                    val failure = Exception("Cloudinary HTTP $code: " + if (detail.isBlank()) "رفض التخزين الطلب" else detail)
                    if ((code == 408 || code == 429 || code >= 500) && attempt < 2) {
                        lastError = failure
                        Thread.sleep(900L * (attempt + 1))
                        continue
                    }
                    throw failure
                }
                return org.json.JSONObject(response).optString("secure_url")
                    .takeIf { it.startsWith("https://") }
                    ?: throw Exception("Cloudinary لم يرجع رابطًا صالحًا للملف")
            } catch (e: java.io.IOException) {
                lastError = e
                if (attempt >= 2) throw Exception("تعذر الاتصال بـ Cloudinary بعد 3 محاولات: " + (e.message ?: "انقطع الاتصال"), e)
                Thread.sleep(900L * (attempt + 1))
            } finally {
                conn.disconnect()
            }
        }
        throw lastError ?: Exception("فشل رفع الملف إلى Cloudinary")
    }

    private fun viewer(
        id: String,
        data: Map<String, Any>,
        queue: List<Pair<String, Map<String, Any>>> = emptyList()
    ) {
        val visibleStories = (queue.ifEmpty { listOf(id to data) }).filter { (storyId, story) ->
            storyId == id || story["ownerUid"] == auth.currentUser?.uid || (story["visibility"] != "private")
        }
        val selectedOwner = data["ownerUid"] as? String ?: ""
        val ownerOrder = visibleStories.groupBy { it.second["ownerUid"] as? String ?: "" }
            .entries.sortedWith(compareBy<Map.Entry<String, List<Pair<String, Map<String, Any>>>>> {
                if (it.key == selectedOwner) 0 else 1
            }.thenBy { group ->
                group.value.minOfOrNull { item ->
                    (item.second["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: Long.MAX_VALUE
                } ?: Long.MAX_VALUE
            })
        val stories = ownerOrder.flatMap { group ->
            group.value.sortedBy { item ->
                (item.second["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L
            }
        }
        var currentIndex = stories.indexOfFirst { it.first == id }.coerceAtLeast(0)
        val dialog = Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        dialog.setOnDismissListener { if (closeAfterStoryViewer) finish() }
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val white = Color.WHITE
        val mutedWhite = 0xBFFFFFFF.toInt()
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val vertical = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(30), dp(12), dp(4))
            isClickable = false
        }

        val progressRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        val progressBars = mutableListOf<ProgressBar>()
        var progressOwnerUid = ""
        fun rebuildOwnerProgress(ownerUid: String, activeStoryId: String) {
            progressRow.removeAllViews()
            progressBars.clear()
            progressOwnerUid = ownerUid
            val ownerStories = stories.filter { (it.second["ownerUid"] as? String ?: "") == ownerUid }
            val activeLocalIndex = ownerStories.indexOfFirst { it.first == activeStoryId }.coerceAtLeast(0)
            ownerStories.forEachIndexed { index, _ ->
                val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                    max = 1000
                    progress = if (index < activeLocalIndex) 1000 else 0
                    progressTintList = android.content.res.ColorStateList.valueOf(white)
                    progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0x66FFFFFF)
                }
                progressBars.add(progress)
                progressRow.addView(progress, LinearLayout.LayoutParams(0, dp(3), 1f).apply {
                    if (index > 0) marginStart = dp(4)
                })
            }
        }
        vertical.addView(progressRow, LinearLayout.LayoutParams(-1, dp(8)))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(10))
        }
        val author = TextView(this).apply {
            setTextColor(white); textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
        }
        top.addView(author, LinearLayout.LayoutParams(0, dp(40), 1f))
        val closeTop = TextView(this).apply {
            text = "×"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(white)
            setOnClickListener { dialog.dismiss() }
        }
        top.addView(closeTop, LinearLayout.LayoutParams(dp(42), dp(42)))
        vertical.addView(top)

        val stage = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        val caption = TextView(this).apply {
            setTextColor(white); textSize = 14f; setShadowLayer(4f, 1f, 2f, Color.BLACK)
            setPadding(dp(8), dp(8), dp(8), dp(8)); maxLines = 3
        }
        val overlayText = TextView(this).apply {
            setTextColor(white); textSize = 22f; gravity = Gravity.CENTER
            setShadowLayer(5f, 1f, 2f, Color.BLACK)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        val stats = TextView(this).apply {
            setTextColor(mutedWhite); textSize = 11f; gravity = Gravity.CENTER
        }
        val playerView = PlayerView(this).apply {
            useController = false
            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            setShutterBackgroundColor(Color.BLACK)
            setBackgroundColor(Color.BLACK)
        }
        val imageView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
        }
        stage.addView(imageView, FrameLayout.LayoutParams(-1, -1))
        stage.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        stage.addView(overlayText, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        }
        fun outlineButton(text: String, action: () -> Unit): TextView =
            TextView(this).apply {
                this.text = text
                textSize = 14f
                setTextColor(white)
                gravity = Gravity.CENTER
                setPadding(dp(20), 0, dp(20), 0)
                background = GradientDrawable().apply {
                    setColor(0x22000000)
                    cornerRadius = dp(28).toFloat()
                    setStroke(dp(1), white)
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
        val likeButton = TextView(this).apply {
            text = "♡"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(white)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x22000000)
                setStroke(dp(1), white)
            }
            contentDescription = "إعجاب بالقلب"
            isClickable = true; isFocusable = true
        }
        controls.addView(likeButton, LinearLayout.LayoutParams(dp(54), dp(54)).apply { marginEnd = dp(12) })
        val replyButton = outlineButton("تعليق  ·  رد") { reply(stories[currentIndex].first) }
        controls.addView(replyButton, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(8) })
        val closeButton = outlineButton("إغلاق") { dialog.dismiss() }
        controls.addView(closeButton, LinearLayout.LayoutParams(0, dp(46), 1f))
        vertical.addView(View(this), LinearLayout.LayoutParams(-1, 0, 1f))
        vertical.addView(caption, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(8); bottomMargin = dp(8)
        })
        vertical.addView(stats, LinearLayout.LayoutParams(-1, dp(22)))
        vertical.addView(controls, LinearLayout.LayoutParams(-1, dp(56)))
        root.addView(vertical, FrameLayout.LayoutParams(-1, -1))

        var player: ExoPlayer? = null
        var progressTask: Runnable? = null
        var imageStartedAt = 0L
        var holding = false
        var liked = false
        var likeInFlight = false

        fun refreshStats(storyId: String) {
            val ref = db.collection("stories").document(storyId)
            ref.collection("likes").get().addOnSuccessListener { likes ->
                ref.collection("views").get().addOnSuccessListener { views ->
                    if (!dialog.isShowing) return@addOnSuccessListener
                    stats.text = "♥ ${likes.size()}     ◉ ${views.size()}"
                    val isOwner = stories.firstOrNull { it.first == storyId }?.second?.get("ownerUid") == auth.currentUser?.uid
                    stats.isClickable = isOwner
                    stats.isFocusable = isOwner
                    stats.setOnClickListener { if (isOwner) showStoryInsights(storyId) }
                }
            }
        }

        fun animateLikeHeart() {
            val heart = TextView(this).apply {
                text = "♥"; textSize = 68f; gravity = Gravity.CENTER
                setTextColor(0xFFFF5277.toInt())
                setShadowLayer(dp(10).toFloat(), 0f, 0f, 0xAAFF1744.toInt())
            }
            val location = IntArray(2)
            likeButton.getLocationOnScreen(location)
            val rootLocation = IntArray(2)
            root.getLocationOnScreen(rootLocation)
            val size = dp(92)
            val params = FrameLayout.LayoutParams(size, size).apply {
                leftMargin = location[0] - rootLocation[0] + likeButton.width / 2 - size / 2
                topMargin = location[1] - rootLocation[1] + likeButton.height / 2 - size / 2
            }
            root.addView(heart, params)
            heart.scaleX = 0.35f; heart.scaleY = 0.35f; heart.alpha = 0f
            heart.animate().alpha(1f).scaleX(1.18f).scaleY(1.18f).setDuration(170)
                .withEndAction {
                    heart.animate().alpha(0f).scaleX(1.65f).scaleY(1.65f).setDuration(430)
                        .withEndAction { root.removeView(heart) }.start()
                }.start()
        }

        fun setLikedVisual(value: Boolean) {
            liked = value
            likeButton.text = if (value) "♥" else "♡"
            likeButton.setTextColor(if (value) 0xFFFF5577.toInt() else white)
            likeButton.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (value) 0x44FF5577 else 0x22000000)
                setStroke(dp(1), if (value) 0xFFFF8DA5.toInt() else white)
            }
        }

        fun toggleLike(doubleTap: Boolean = false) {
            if (likeInFlight) return
            val storyId = stories[currentIndex].first
            val uid = auth.currentUser?.uid ?: return
            likeInFlight = true
            val likeRef = db.collection("stories").document(storyId).collection("likes").document(uid)
            likeRef.get().addOnSuccessListener { existing ->
                if (existing.exists() && doubleTap) {
                    setLikedVisual(true)
                    likeInFlight = false
                    refreshStats(storyId)
                } else {
                    val operation = if (existing.exists()) likeRef.delete() else
                        likeRef.set(mapOf("uid" to uid, "createdAt" to FieldValue.serverTimestamp()))
                    operation.addOnSuccessListener {
                        setLikedVisual(!existing.exists())
                        likeInFlight = false
                        if (!existing.exists()) playUiSound("like")
                        refreshStats(storyId)
                    }.addOnFailureListener {
                        likeInFlight = false
                        toast("تعذر تسجيل الإعجاب")
                    }
                }
                if (doubleTap) animateLikeHeart()
            }.addOnFailureListener {
                likeInFlight = false
                toast("تعذر تحميل حالة الإعجاب")
            }
        }

        fun showStory(index: Int) {
            if (index !in stories.indices) return
            currentIndex = index
            progressTask?.let { audioHandler.removeCallbacks(it) }
            player?.release(); player = null
            val (storyId, story) = stories[index]
            author.text = story["authorName"] as? String ?: "مستخدم DOOSHAT"
            caption.text = story["caption"] as? String ?: ""
            overlayText.text = story["overlayText"] as? String ?: ""
            setLikedVisual(false)
            val ownerUid = story["ownerUid"] as? String ?: ""
            if (progressOwnerUid != ownerUid) rebuildOwnerProgress(ownerUid, storyId)
            else progressBars.forEach { it.progress = 0 }
            val uid = auth.currentUser?.uid ?: return
            val likeRef = db.collection("stories").document(storyId).collection("likes").document(uid)
            likeRef.get().addOnSuccessListener { if (dialog.isShowing && currentIndex == index) setLikedVisual(it.exists()) }
            refreshStats(storyId)
            db.collection("stories").document(storyId).collection("views").document(uid).get()
                .addOnSuccessListener { viewed ->
                    if (!viewed.exists()) db.collection("stories").document(storyId).collection("views")
                        .document(uid).set(mapOf("uid" to uid, "viewedAt" to FieldValue.serverTimestamp()))
                }

            val mediaUrl = story["mediaUrl"] as? String ?: ""
            if (story["mediaType"] == "video" && mediaUrl.isNotBlank()) {
                imageView.visibility = View.GONE
                playerView.visibility = View.VISIBLE
                val exo = ExoPlayer.Builder(this).build()
                player = exo
                playerView.player = exo
                exo.setMediaItem(MediaItem.fromUri(Uri.parse(mediaUrl)))
                exo.repeatMode = Player.REPEAT_MODE_OFF
                exo.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(state: Int) {
                        if (state == Player.STATE_READY) exo.playWhenReady = !holding
                        if (state == Player.STATE_ENDED && currentIndex < stories.lastIndex) showStory(currentIndex + 1)
                    }
                })
                exo.prepare()
            } else {
                playerView.player = null
                playerView.visibility = View.GONE
                imageView.visibility = View.VISIBLE
                io.execute {
                    try {
                        val bitmap = URL(mediaUrl).openStream().use { BitmapFactory.decodeStream(it) }
                        runOnUiThread {
                            if (dialog.isShowing && currentIndex == index) {
                                imageView.setImageBitmap(bitmap)
                                imageStartedAt = System.currentTimeMillis()
                            }
                        }
                    } catch (_: Exception) { runOnUiThread { if (dialog.isShowing) toast("تعذر تحميل صورة الستوري") } }
                }
            }
            progressTask = object : Runnable {
                override fun run() {
                    if (!dialog.isShowing) return
                    val duration = if (story["mediaType"] == "video") {
                        (player?.duration ?: 0L).takeIf { it > 0L } ?: 15000L
                    } else ((story["durationMs"] as? Number)?.toLong()?.takeIf { it > 0L } ?: 15000L)
                    val elapsed = if (story["mediaType"] == "video") player?.currentPosition ?: 0L
                        else (System.currentTimeMillis() - imageStartedAt).coerceAtLeast(0L)
                    val ownerStories = stories.filter { (it.second["ownerUid"] as? String ?: "") == (story["ownerUid"] as? String ?: "") }
                    val localIndex = ownerStories.indexOfFirst { it.first == storyId }.coerceAtLeast(0)
                    progressBars.forEachIndexed { i, bar ->
                        bar.progress = when { i < localIndex -> 1000; i > localIndex -> 0; else -> (elapsed * 1000L / duration.coerceAtLeast(1L)).toInt().coerceIn(0, 1000) }
                    }
                    if (story["mediaType"] != "video" && imageStartedAt > 0L && elapsed >= duration && currentIndex < stories.lastIndex) showStory(currentIndex + 1)
                    audioHandler.postDelayed(this, 50)
                }
            }
            audioHandler.post(progressTask!!)
        }

        likeButton.setOnClickListener {
            animateLikeHeart()
            playUiSound("like")
            toggleLike(false)
        }
        val gesture = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(event: MotionEvent): Boolean = true
            override fun onDoubleTap(event: MotionEvent): Boolean { toggleLike(true); return true }
            override fun onLongPress(event: MotionEvent) {
                holding = true
                player?.playWhenReady = false
            }
            override fun onSingleTapConfirmed(event: MotionEvent): Boolean {
                val width = stage.width.toFloat().coerceAtLeast(1f)
                if (event.x < width * 0.32f) showStory((currentIndex - 1).coerceAtLeast(0))
                else if (event.x > width * 0.68f) {
                    if (currentIndex < stories.lastIndex) showStory(currentIndex + 1)
                    else dialog.dismiss()
                } else {
                    if (player?.isPlaying == true) player?.pause() else player?.play()
                }
                return true
            }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
                val delta = (e2.x - (e1?.x ?: e2.x))
                if (kotlin.math.abs(delta) > dp(60)) {
                    if (delta < 0 && currentIndex < stories.lastIndex) showStory(currentIndex + 1)
                    else if (delta > 0 && currentIndex > 0) showStory(currentIndex - 1)
                    return true
                }
                return false
            }
        })
        var touchDownY = 0f
        var touchDownX = 0f
        stage.setOnTouchListener { _, event ->
            gesture.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchDownY = event.rawY
                    touchDownX = event.rawX
                }
                MotionEvent.ACTION_UP -> {
                    val deltaY = event.rawY - touchDownY
                    val deltaX = kotlin.math.abs(event.rawX - touchDownX)
                    if (deltaY > dp(110) && deltaY > deltaX * 1.25f) {
                        holding = false
                        dialog.dismiss()
                        return@setOnTouchListener true
                    }
                    if (holding) {
                        holding = false
                        player?.playWhenReady = true
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (holding) {
                        holding = false
                        player?.playWhenReady = true
                    }
                }
            }
            true
        }

        dialog.setContentView(root)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(false)
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.window?.decorView?.setBackgroundColor(Color.TRANSPARENT)
        dialog.window?.setDimAmount(0f)
        dialog.window?.setWindowAnimations(0)
        dialog.window?.setLayout(-1, -1)
        dialog.show()
        dialog.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        dialog.window?.decorView?.setBackgroundColor(Color.TRANSPARENT)
        dialog.window?.setDimAmount(0f)
        showStory(currentIndex)

        var swipeStartY = 0f
        var swipeStartX = 0f
        var draggingToHome = false
        var draggingAcrossStories = false
        var swipeTargetIndex = -1
        var neighborPreview: ImageView? = null
        var swipeWidth = 1f

        fun clearNeighborPreview() {
            neighborPreview?.let { root.removeView(it) }
            neighborPreview = null
            stage.translationX = 0f
            vertical.translationX = 0f
        }

        fun prepareNeighborPreview(index: Int, direction: Int) {
            if (index !in stories.indices || neighborPreview != null) return
            val preview = ImageView(this).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setBackgroundColor(Color.BLACK)
            }
            neighborPreview = preview
            root.addView(preview, 0, FrameLayout.LayoutParams(-1, -1))
            preview.translationX = if (direction < 0) swipeWidth else -swipeWidth
            val media = stories[index].second
            val url = media["mediaUrl"] as? String ?: return
            io.execute {
                var bitmap: Bitmap? = null
                try {
                    if (media["mediaType"] == "video") {
                        val retriever = MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(url, HashMap())
                            bitmap = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                        } finally { retriever.release() }
                    } else {
                        bitmap = URL(url).openStream().use { BitmapFactory.decodeStream(it) }
                    }
                } catch (_: Exception) { }
                val loaded = bitmap
                if (loaded != null) runOnUiThread {
                    if (neighborPreview === preview && dialog.isShowing) preview.setImageBitmap(loaded)
                    else if (!loaded.isRecycled) loaded.recycle()
                }
            }
        }

        stage.setOnTouchListener { _, event ->
            val dx = event.rawX - swipeStartX
            val dy = event.rawY - swipeStartY
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    swipeStartY = event.rawY
                    swipeStartX = event.rawX
                    swipeWidth = root.width.toFloat().coerceAtLeast(1f)
                    draggingToHome = false
                    draggingAcrossStories = false
                    swipeTargetIndex = -1
                    gesture.onTouchEvent(event)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val horizontal = kotlin.math.abs(dx) > dp(12) && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.15f
                    if (!draggingToHome && !draggingAcrossStories && dy < -dp(12) && -dy > kotlin.math.abs(dx) * 1.15f) {
                        draggingToHome = true
                    }
                    if (!draggingToHome && horizontal && !draggingAcrossStories) {
                        val target = if (dx < 0) currentIndex + 1 else currentIndex - 1
                        if (target in stories.indices) {
                            draggingAcrossStories = true
                            swipeTargetIndex = target
                            prepareNeighborPreview(target, if (dx < 0) -1 else 1)
                        }
                    }
                    when {
                        draggingToHome -> {
                            root.translationY = dy.coerceAtMost(0f)
                            holding = true
                            player?.playWhenReady = false
                        }
                        draggingAcrossStories -> {
                            val bounded = dx.coerceIn(-swipeWidth, swipeWidth)
                            stage.translationX = bounded
                            vertical.translationX = bounded
                            neighborPreview?.translationX = (if (dx < 0) swipeWidth else -swipeWidth) + bounded
                            holding = true
                            player?.playWhenReady = false
                        }
                        else -> gesture.onTouchEvent(event)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (draggingToHome) {
                        holding = false
                        val threshold = root.height * 0.5f
                        if (-dy >= threshold) {
                            root.animate().translationY(-root.height.toFloat()).setDuration(230)
                                .withEndAction { if (dialog.isShowing) dialog.dismiss() }.start()
                        } else {
                            root.animate().translationY(0f).setDuration(210).start()
                            player?.playWhenReady = true
                        }
                    } else if (draggingAcrossStories) {
                        val commit = kotlin.math.abs(dx) >= swipeWidth * 0.24f
                        if (commit && swipeTargetIndex in stories.indices) {
                            val target = swipeTargetIndex
                            val destination = if (dx < 0) -swipeWidth else swipeWidth
                            stage.animate().translationX(destination).setDuration(170).start()
                            vertical.animate().translationX(destination).setDuration(170).start()
                            neighborPreview?.animate()?.translationX(0f)?.setDuration(170)?.withEndAction {
                                showStory(target)
                                clearNeighborPreview()
                                player?.playWhenReady = true
                            }?.start()
                        } else {
                            stage.animate().translationX(0f).setDuration(170).start()
                            vertical.animate().translationX(0f).setDuration(170).start()
                            neighborPreview?.animate()?.translationX(if (dx < 0) swipeWidth else -swipeWidth)?.setDuration(170)?.withEndAction {
                                clearNeighborPreview()
                                player?.playWhenReady = true
                            }?.start()
                            if (neighborPreview == null) player?.playWhenReady = true
                        }
                        holding = false
                    } else {
                        gesture.onTouchEvent(event)
                        if (holding) { holding = false; player?.playWhenReady = true }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (draggingToHome) root.animate().translationY(0f).setDuration(180).start()
                    if (draggingAcrossStories) {
                        stage.animate().translationX(0f).setDuration(160).start()
                        vertical.animate().translationX(0f).setDuration(160).start()
                        clearNeighborPreview()
                    }
                    if (holding) { holding = false; player?.playWhenReady = true }
                    true
                }
                else -> true
            }
        }
        dialog.setOnDismissListener {
            progressTask?.let { audioHandler.removeCallbacks(it) }
            playerView.player = null
            player?.release(); player = null
            if (!isFinishing) finish()
        }
    }

    override fun finish() {
        super.finish()
        overridePendingTransition(0, 0)
    }

    private fun reply(id: String) {
        val input = EditText(this).apply {
            typeface = dooshatSymbolTypeface; hint = "اكتب ردك" }
        AlertDialog.Builder(this).setTitle("رد على الستوري").setView(input)
            .setNegativeButton("إلغاء", null).setPositiveButton("إرسال") { _, _ ->
                val message = input.text.toString().trim()
                if (message.isNotBlank()) db.collection("stories").document(id).collection("replies")
                    .add(mapOf("uid" to auth.currentUser!!.uid, "text" to message.take(500), "createdAt" to FieldValue.serverTimestamp()))
                    .addOnSuccessListener { playUiSound("comment"); toast("تم إرسال الرد") }
            }.show()
    }

    private fun showStoryInsights(storyId: String) {
        val storyRef = db.collection("stories").document(storyId)
        com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.QuerySnapshot>(
            listOf(storyRef.collection("views").get(), storyRef.collection("likes").get())
        ).addOnSuccessListener { snapshots ->
            val views = snapshots.getOrNull(0)?.documents.orEmpty()
            val likes = snapshots.getOrNull(1)?.documents.orEmpty()
            val uids = (views + likes).mapNotNull { it.getString("uid") ?: it.id }.distinct()
            val userTasks = uids.map { userId -> db.collection("users").document(userId).get() }
            com.google.android.gms.tasks.Tasks.whenAllSuccess<com.google.firebase.firestore.DocumentSnapshot>(userTasks)
                .addOnSuccessListener { profiles ->
                    val names = profiles.mapIndexed { index, profile ->
                        val userId = uids.getOrNull(index).orEmpty()
                        userId to (profile.getString("displayName") ?: profile.getString("name") ?: "مستخدم")
                    }.toMap()
                    fun section(title: String, docs: List<com.google.firebase.firestore.DocumentSnapshot>): String {
                        if (docs.isEmpty()) return title + ": لا يوجد حتى الآن"
                        return title + " (" + docs.size + ")\n" + docs.mapIndexed { index, doc ->
                            val userId = doc.getString("uid") ?: doc.id
                            (index + 1).toString() + ". " + (names[userId] ?: "مستخدم")
                        }.joinToString("\n")
                    }
                    val message = section("المشاهدات", views) + "\n\n" + section("الإعجابات", likes)
                    AlertDialog.Builder(this).setTitle("تفاعل الناس مع الستوري")
                        .setMessage(message).setPositiveButton("إغلاق", null).show()
                }.addOnFailureListener {
                    toast("تعذر تحميل أسماء أصحاب التفاعلات")
                }
        }.addOnFailureListener {
            toast("تعذر تحميل المشاهدات والإعجابات")
        }
    }

    private fun ownerOptions(id: String) {
        val dialog = Dialog(this)
        val density = resources.displayMetrics.density
        fun d(value: Int) = (value * density).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(d(18), d(16), d(18), d(16))
            background = GradientDrawable().apply {
                setColor(0xFF172B3B.toInt())
                cornerRadius = d(26).toFloat()
                setStroke(d(1), 0xFF42627A.toInt())
            }
            elevation = d(20).toFloat()
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val mark = TextView(this).apply {
            text = "⋯"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(0xFFFFD66B.toInt())
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0xFF29465C.toInt()) }
        }
        header.addView(mark, LinearLayout.LayoutParams(d(46), d(46)))
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(10), 0, 0, 0) }
        heading.addView(label("إدارة الستوري", 17f, Color.WHITE, true))
        heading.addView(label("اختار الإجراء اللي محتاجه", 11f, 0xFFB8CBD9.toInt()))
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        val close = TextView(this).apply {
            text = "×"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(0xFFD5E2EC.toInt())
            setOnClickListener { dialog.dismiss() }
        }
        header.addView(close, LinearLayout.LayoutParams(d(36), d(42)))
        card.addView(header)
        val divider = View(this).apply { setBackgroundColor(0xFF35536A.toInt()) }
        card.addView(divider, LinearLayout.LayoutParams(-1, d(1)).apply { topMargin = d(14); bottomMargin = d(10) })
        fun option(icon: String, title: String, subtitle: String, danger: Boolean = false, action: () -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(d(10), d(9), d(10), d(9))
                background = GradientDrawable().apply {
                    setColor(if (danger) 0xFF3B2930.toInt() else 0xFF213B4E.toInt())
                    cornerRadius = d(16).toFloat()
                    setStroke(d(1), if (danger) 0xFF74434B.toInt() else 0xFF34566E.toInt())
                }
                isClickable = true; isFocusable = true; setOnClickListener { dialog.dismiss(); action() }
            }
            val glyph = TextView(this).apply {
                text = icon; textSize = 20f; gravity = Gravity.CENTER
                setTextColor(if (danger) 0xFFFF9292.toInt() else 0xFF8CCBFF.toInt())
                background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(if (danger) 0xFF57333A.toInt() else 0xFF294D65.toInt()) }
            }
            item.addView(glyph, LinearLayout.LayoutParams(d(42), d(42)))
            val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(11), 0, 0, 0) }
            texts.addView(label(title, 14f, if (danger) 0xFFFFB5B5.toInt() else Color.WHITE, true))
            texts.addView(label(subtitle, 10f, 0xFFB8CBD9.toInt()))
            item.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
            item.addView(label("‹", 22f, 0xFF91AFC3.toInt(), true))
            card.addView(item, LinearLayout.LayoutParams(-1, d(62)).apply { bottomMargin = d(8) })
        }
        option("✎", "تعديل الستوري", "غيّر الصورة أو النص أو الموسيقى") { editor(id) }
        option("◉", "المشاهدات والإعجابات", "اعرف مين شاف الستوري ومين عمل لايك") {
            showStoryInsights(id)
        }
        option("⌫", "حذف الستوري", "حذف نهائي من حسابك", true) {
            AlertDialog.Builder(this).setTitle("حذف الستوري")
                .setMessage("هل أنت متأكد إنك عايز تحذف الستوري نهائيًا؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف") { _, _ ->
                    db.collection("stories").document(id).delete()
                        .addOnSuccessListener { toast("تم الحذف"); dashboard() }
                        .addOnFailureListener { toast("تعذر حذف الستوري") }
                }.show()
        }
        dialog.setContentView(card)
        dialog.setCancelable(true)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - d(36)).coerceAtMost(d(390)), -2)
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
        try { storyEnhancementFile?.delete() } catch (_: Exception) {}
        releaseStudioVideo()
        try { previewMusicPlayer?.release() } catch (_: Exception) {}
        previewMusicPlayer = null
        try { storyRecorder?.stop(); storyRecorder?.release() } catch (_: Exception) {}
        storyRecorder = null
        audioHandler.removeCallbacksAndMessages(null)
        io.shutdownNow()
        super.onDestroy()
    }

}


private class StoryCropView(
    context: android.content.Context,
    private val source: Bitmap,
    private var cropAspect: Float
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var zoom = 1f
    private var offsetX = 0f
    private var offsetY = 0f
    private var baseScale = 1f
    private var initialized = false
    private var lastX = 0f
    private var lastY = 0f
    private val cropRect = android.graphics.RectF()
    private val scaleDetector = android.view.ScaleGestureDetector(context, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
            zoom = (zoom * detector.scaleFactor).coerceIn(1f, 6f)
            clampOffsets(); invalidate(); return true
        }
    })
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    fun setCropAspectRatio(value: Float) { cropAspect = value.coerceIn(0.45f, 2.6f); initialized = false; invalidate() }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(0xFF101A25.toInt())
        val availableWidth = (width - dp(20)).toFloat()
        val availableHeight = (height - dp(24)).toFloat()
        val rectWidth = minOf(availableWidth, availableHeight * cropAspect)
        val rectHeight = rectWidth / cropAspect
        cropRect.set((width - rectWidth) / 2f, (height - rectHeight) / 2f,
            (width + rectWidth) / 2f, (height + rectHeight) / 2f)
        if (!initialized && cropRect.width() > 0 && cropRect.height() > 0) {
            baseScale = maxOf(cropRect.width() / source.width, cropRect.height() / source.height)
            offsetX = cropRect.centerX() - source.width * baseScale / 2f
            offsetY = cropRect.centerY() - source.height * baseScale / 2f
            initialized = true
        }
        val scale = baseScale * zoom
        val matrix = android.graphics.Matrix().apply { setScale(scale, scale); postTranslate(offsetX, offsetY) }
        val save = canvas.save()
        canvas.clipRect(cropRect)
        canvas.drawBitmap(source, matrix, paint)
        canvas.restoreToCount(save)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = dp(2).toFloat(); paint.color = 0xFF72D3A0.toInt()
        canvas.drawRoundRect(cropRect, dp(14).toFloat(), dp(14).toFloat(), paint)
        paint.style = Paint.Style.FILL
    }
    private fun clampOffsets() {
        if (!initialized) return
        val scale = baseScale * zoom
        val minX = cropRect.right - source.width * scale; val maxX = cropRect.left
        val minY = cropRect.bottom - source.height * scale; val maxY = cropRect.top
        offsetX = if (minX > maxX) (minX + maxX) / 2f else offsetX.coerceIn(minX, maxX)
        offsetY = if (minY > maxY) (minY + maxY) / 2f else offsetY.coerceIn(minY, maxY)
    }
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = event.x; lastY = event.y; return true }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    offsetX += event.x - lastX; offsetY += event.y - lastY; clampOffsets(); invalidate()
                }
                lastX = event.x; lastY = event.y; return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> return true
        }
        return true
    }
    fun getCroppedBitmap(): Bitmap {
        if (!initialized) throw IllegalStateException("الصورة لم تجهز بعد")
        val scale = baseScale * zoom
        val left = ((cropRect.left - offsetX) / scale).toInt().coerceIn(0, source.width - 1)
        val top = ((cropRect.top - offsetY) / scale).toInt().coerceIn(0, source.height - 1)
        val right = ((cropRect.right - offsetX) / scale).toInt().coerceIn(left + 1, source.width)
        val bottom = ((cropRect.bottom - offsetY) / scale).toInt().coerceIn(top + 1, source.height)
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top)
    }
}
