package com.dooshat.social

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.*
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
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import android.os.Handler
import android.os.Looper

class PostStudioActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val io = Executors.newSingleThreadExecutor()
    @Volatile private var cancelRequested = false
    @Volatile private var activeConnection: HttpURLConnection? = null
    private var uploadFuture: Future<*>? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private lateinit var publishOverlay: FrameLayout
    private lateinit var publishMessage: TextView
    private var mediaUri: Uri? = null
    private var mediaKind = "image"
    private var durationMs = 0
    private var trimStartMs = 0
    private var trimEndMs = 0
    private var coverTimeMs = 0L
    private var frames = mutableListOf<Pair<Long, Bitmap>>()
    private var transformer: Transformer? = null
    private var outputFile: File? = null
    private var postVisibility = "public"
    private var publishing = false
    private lateinit var preview: FrameLayout
    private lateinit var placeholder: TextView
    private lateinit var caption: EditText
    private lateinit var status: TextView
    private lateinit var publish: TextView
    private lateinit var progress: ProgressBar
    private lateinit var timeline: ClipTimelineView
    private lateinit var rangeInfo: TextView
    private lateinit var frameStrip: LinearLayout
    private lateinit var playback: SeekBar
    private var video: VideoView? = null
    private var image: ImageView? = null
    private val pickerRequest = 9311
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildStudio()
        caption.setText(intent.getStringExtra("initialText").orEmpty())
        if (intent.getBooleanExtra("openPicker", false)) chooseMedia()
    }

    private fun panel(color: Int, stroke: Int = color, radius: Int = 18) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke)
    }

    private fun label(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun buildStudio() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(12))
            setBackgroundColor(0xFF0B1420.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("✕", 23f, Color.WHITE).apply {
            gravity = Gravity.CENTER; setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(42), dp(48)))
        header.addView(label("استوديو المنشورات", 20f, Color.WHITE, true),
            LinearLayout.LayoutParams(0, dp(48), 1f))
        publish = label("نشر", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(22), 0, dp(22), 0)
            background = panel(0xFF1686D9.toInt(), 0xFF4DB4FF.toInt(), 24)
            setOnClickListener { publishPost() }
        }
        header.addView(publish, LinearLayout.LayoutParams(-2, dp(42)))
        root.addView(header)
        root.addView(label("استوديو تحرير الصور والفيديو", 12f, 0xFF9EB4C8.toInt()).apply {
            setPadding(dp(4), 0, dp(4), dp(8))
        })

        preview = FrameLayout(this).apply {
            background = panel(0xFF03080E.toInt(), 0xFF29435A.toInt(), 20)
            clipToOutline = true
        }
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; visibility = View.GONE }
        video = VideoView(this).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        placeholder = label("＋\nاختار صورة أو فيديو", 19f, 0xFFB9D5E8.toInt(), true).apply {
            gravity = Gravity.CENTER; setOnClickListener { chooseMedia() }
        }
        preview.addView(image, FrameLayout.LayoutParams(-1, -1))
        preview.addView(video, FrameLayout.LayoutParams(-1, -1))
        preview.addView(placeholder, FrameLayout.LayoutParams(-1, -1))
        root.addView(preview, LinearLayout.LayoutParams(-1, dp(228)).apply { bottomMargin = dp(8) })

        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        actions.addView(tool("＋ إضافة وسائط") { chooseMedia() },
            LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(5) })
        actions.addView(tool("إزالة") { clearMedia() }, LinearLayout.LayoutParams(dp(90), dp(42)))
        root.addView(actions)

        val scroll = ScrollView(this)
        val editor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, dp(8))
        }
        editor.addView(label("المونتاج الزمني", 15f, Color.WHITE, true).apply {
            setPadding(dp(3), dp(5), dp(3), dp(6))
        })
        rangeInfo = label("اختار فيديو لعرض مسار المونتاج", 12f, 0xFF9EB4C8.toInt()).apply { gravity = Gravity.CENTER }
        editor.addView(rangeInfo, LinearLayout.LayoutParams(-1, dp(28)))
        timeline = ClipTimelineView(this).apply {
            onRangeChanged = { start, end ->
                trimStartMs = start; trimEndMs = end
                updateRangeInfo(); video?.seekTo(start)
            }
        }
        editor.addView(timeline, LinearLayout.LayoutParams(-1, dp(78)).apply { topMargin = dp(4); bottomMargin = dp(5) })
        val playRow = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        playRow.addView(tool("▶ تشغيل / إيقاف") {
            val player = video
            if (player != null) { if (player.isPlaying) player.pause() else player.start() }
        }, LinearLayout.LayoutParams(-2, dp(38)))
        playRow.addView(label("موضع التشغيل", 11f, 0xFF9EB4C8.toInt()).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(0, dp(38), 1f))
        editor.addView(playRow)
        playback = SeekBar(this).apply {
            max = 1000
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser && durationMs > 0) video?.seekTo(durationMs * value / 1000)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        editor.addView(playback, LinearLayout.LayoutParams(-1, dp(32)))
        editor.addView(label("اختيار غلاف الفيديو", 14f, Color.WHITE, true).apply {
            setPadding(dp(3), dp(8), dp(3), dp(4))
        })
        editor.addView(label("اختار اللقطة اللي هتظهر للناس قبل تشغيل الفيديو.", 11f, 0xFF9EB4C8.toInt()))
        frameStrip = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val frameScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(frameStrip, android.view.ViewGroup.LayoutParams(-2, dp(78)))
        }
        editor.addView(frameScroll, LinearLayout.LayoutParams(-1, dp(86)).apply { topMargin = dp(4) })
        editor.addView(label("وصف المنشور", 14f, Color.WHITE, true).apply {
            setPadding(dp(3), dp(8), dp(3), dp(5))
        })
        caption = EditText(this).apply {
            hint = "بماذا تفكر؟ اكتب وصف المنشور هنا…"
            setTextColor(Color.WHITE); setHintTextColor(0xFF91A9BD.toInt())
            textSize = 15f; minLines = 3; maxLines = 7; gravity = Gravity.TOP
            background = panel(0xFF142638.toInt(), 0xFF29435A.toInt(), 18)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        editor.addView(caption, LinearLayout.LayoutParams(-1, dp(108)).apply { topMargin = dp(4) })
        editor.addView(label("خصوصية المنشور", 12f, 0xFFB9C9D5.toInt()).apply {
            setPadding(dp(3), dp(9), dp(3), dp(4))
        })
        val privacy = Spinner(this).apply {
            adapter = ArrayAdapter(this@PostStudioActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("عام", "الأصدقاء فقط", "أنا فقط"))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    postVisibility = when (position) { 1 -> "friends"; 2 -> "private"; else -> "public" }
                }
            }
        }
        editor.addView(privacy, LinearLayout.LayoutParams(-1, dp(42)))
        status = label("لم يتم اختيار وسائط بعد", 12f, 0xFF9EB4C8.toInt()).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(7), 0, dp(3))
        }
        editor.addView(status)
        progress = ProgressBar(this).apply { visibility = View.GONE; isIndeterminate = true }
        editor.addView(progress, LinearLayout.LayoutParams(dp(34), dp(34)).apply { gravity = Gravity.CENTER })
        scroll.addView(editor)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val host = FrameLayout(this)
        host.addView(root, FrameLayout.LayoutParams(-1, -1))
        publishOverlay = FrameLayout(this).apply {
            setBackgroundColor(0x99000000.toInt())
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        val dialogCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(24), dp(22), dp(20))
            background = panel(0xFF142638.toInt(), 0xFF3A6688.toInt(), 26)
            elevation = dp(18).toFloat()
        }
        dialogCard.addView(ProgressBar(this).apply { isIndeterminate = true },
            LinearLayout.LayoutParams(dp(48), dp(48)).apply { gravity = Gravity.CENTER })
        dialogCard.addView(label("جاري نشر منشورك", 17f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(15), 0, dp(8))
        })
        publishMessage = label("جاري تجهيز الوسائط…", 12f, 0xFFB9D5E8.toInt()).apply {
            gravity = Gravity.CENTER
            maxLines = 3
        }
        dialogCard.addView(publishMessage, LinearLayout.LayoutParams(-1, -2))
        dialogCard.addView(label("يمكنك إلغاء العملية في أي وقت", 11f, 0xFF91A9BD.toInt()).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(12))
        })
        dialogCard.addView(label("إلغاء النشر", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = panel(0xFF263D52.toInt(), 0xFF54718A.toInt(), 20)
            setPadding(dp(24), dp(11), dp(24), dp(11))
            setOnClickListener { cancelPublishing() }
        }, LinearLayout.LayoutParams(-1, dp(46)))
        publishOverlay.addView(dialogCard, FrameLayout.LayoutParams(dp(280), -2, Gravity.CENTER))
        host.addView(publishOverlay, FrameLayout.LayoutParams(-1, -1))
        setContentView(host)
        DooshatBranding.apply(root, this)
    }

    private fun tool(title: String, action: () -> Unit) = label(title, 12f, Color.WHITE, true).apply {
        gravity = Gravity.CENTER
        background = panel(0xFF203A52.toInt(), 0xFF3D6687.toInt(), 20)
        setOnClickListener { action() }
    }

    private fun chooseMedia() {
        if (!publishing) startActivityForResult(
            Intent(this, DooshatMediaPickerActivity::class.java).putExtra("kind", "visual"), pickerRequest)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickerRequest || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
        mediaUri = uri
        mediaKind = data.getStringExtra("kind") ?: if (contentResolver.getType(uri)?.startsWith("video/") == true) "video" else "image"
        if (mediaKind == "video") prepareVideo(uri) else prepareImage(uri)
    }

    private fun prepareImage(uri: Uri) {
        clearFrames()
        timeline.visibility = View.GONE
        rangeInfo.text = "صورة ثابتة — جاهزة للمعاينة"
        video?.stopPlayback(); video?.visibility = View.GONE
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: throw IllegalStateException("تعذر قراءة الصورة")
            image?.setImageBitmap(bitmap); image?.visibility = View.VISIBLE
            placeholder.visibility = View.GONE
            durationMs = 0
            status.text = "الصورة ظاهرة في المعاينة وجاهزة للنشر"
        } catch (e: Exception) { status.text = "تعذر فتح الصورة: " + (e.localizedMessage ?: "ملف غير صالح") }
    }

    private fun prepareVideo(uri: Uri) {
        status.text = "جاري تجهيز الفيديو واستخراج الإطارات…"
        placeholder.visibility = View.VISIBLE; placeholder.text = "جاري تجهيز الفيديو…"
        image?.visibility = View.GONE
        video?.visibility = View.VISIBLE
        video?.setVideoURI(uri)
        video?.setOnPreparedListener { player ->
            player.isLooping = true
            video?.start()
            placeholder.visibility = View.GONE
        }
        io.execute {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(this, uri)
                val length = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.toInt() ?: 0
                if (length <= 0) throw IllegalStateException("تعذر قراءة مدة الفيديو")
                val generated = mutableListOf<Pair<Long, Bitmap>>()
                for (i in 0 until 8) {
                    val at = length.toLong() * i / 7
                    val frame = retriever.getFrameAtTime(at * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    if (frame != null) {
                        val scale = minOf(1f, 160f / maxOf(frame.width, frame.height).coerceAtLeast(1))
                        val thumb = if (scale < 1f) Bitmap.createScaledBitmap(frame,
                            (frame.width * scale).toInt().coerceAtLeast(1),
                            (frame.height * scale).toInt().coerceAtLeast(1), true) else frame
                        if (thumb !== frame) frame.recycle()
                        generated.add(at to thumb)
                    }
                }
                runOnUiThread {
                    durationMs = length; trimStartMs = 0; trimEndMs = length; coverTimeMs = 0
                    clearFrames(); frames = generated
                    timeline.visibility = View.VISIBLE
                    timeline.setDuration(length); timeline.setFrames(generated.map { it.second }); timeline.setRange(0, length)
                    renderFrameStrip(); updateRangeInfo()
                    status.text = "الفيديو جاهز — اسحب طرفي الشريط لتحديد المقطع"
                    video?.seekTo(0)
                }
            } catch (e: Exception) {
                generatedSafeRelease(retriever)
                runOnUiThread {
                    status.text = "تعذر تجهيز الفيديو: " + (e.localizedMessage ?: "صيغة غير مدعومة")
                    placeholder.visibility = View.VISIBLE
                    placeholder.text = "تعذر عرض الفيديو — جرّب ملف MP4 آخر"
                }
            } finally { generatedSafeRelease(retriever) }
        }
    }

    private fun generatedSafeRelease(retriever: MediaMetadataRetriever?) {
        try { retriever?.release() } catch (_: Exception) {}
    }

    private fun renderFrameStrip() {
        frameStrip.removeAllViews()
        frames.forEach { pair ->
            val box = FrameLayout(this).apply {
                background = panel(if (pair.first == coverTimeMs) 0xFF176BA5.toInt() else 0xFF142638.toInt(),
                    if (pair.first == coverTimeMs) 0xFF62C0FF.toInt() else 0xFF29435A.toInt(), 10)
                setPadding(dp(2), dp(2), dp(2), dp(2))
                setOnClickListener {
                    coverTimeMs = pair.first
                    video?.seekTo(pair.first.toInt())
                    renderFrameStrip()
                }
            }
            box.addView(ImageView(this).apply {
                setImageBitmap(pair.second); scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
            }, FrameLayout.LayoutParams(dp(70), dp(60)))
            frameStrip.addView(box, LinearLayout.LayoutParams(dp(76), dp(66)).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
    }

    private fun clearFrames() {
        frames.forEach { try { it.second.recycle() } catch (_: Exception) {} }
        frames.clear()
        if (::frameStrip.isInitialized) frameStrip.removeAllViews()
        if (::timeline.isInitialized) timeline.setFrames(emptyList())
    }

    private fun updateRangeInfo() {
        rangeInfo.text = "من " + formatTime(trimStartMs) + " إلى " + formatTime(trimEndMs) +
            "  •  المدة " + formatTime(trimEndMs - trimStartMs)
    }

    private fun formatTime(ms: Int): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        return "%02d:%02d".format(seconds / 60, seconds % 60)
    }

    private fun clearMedia() {
        if (publishing) return
        mediaUri = null; mediaKind = "image"; durationMs = 0; trimStartMs = 0; trimEndMs = 0
        image?.setImageDrawable(null); image?.visibility = View.GONE
        video?.stopPlayback(); video?.visibility = View.GONE
        placeholder.visibility = View.VISIBLE; placeholder.text = "＋\nاختار صورة أو فيديو"
        timeline.visibility = View.GONE
        clearFrames()
        rangeInfo.text = "اختار فيديو لعرض مسار المونتاج"
        status.text = "لم يتم اختيار وسائط بعد"
    }

    @UnstableApi
    private fun publishPost() {
        if (publishing) return
        val user = auth.currentUser ?: run { status.text = "سجّل الدخول أولًا"; return }
        val uri = mediaUri
        val message = caption.text.toString().trim()
        if (uri == null && message.isBlank()) { status.text = "اكتب محتوى أو اختار صورة/فيديو"; return }
        if (mediaKind == "video" && (durationMs <= 0 || trimEndMs - trimStartMs < 1000)) {
            status.text = "حدد مقطعًا مدته ثانية واحدة على الأقل"; return
        }
        publishing = true
        cancelRequested = false
        publish.isEnabled = false
        publish.text = "جاري التجهيز…"
        progress.visibility = View.VISIBLE
        status.text = "جاري تجهيز المنشور…"
        publishMessage.text = "جاري تجهيز الوسائط…"
        publishOverlay.visibility = View.VISIBLE
        uiHandler.postDelayed({
            if (publishing && !cancelRequested) {
                publishMessage.text = "العملية مستمرة وقد تستغرق وقتًا حسب حجم الفيديو وسرعة الإنترنت."
            }
        }, 45000L)
        if (uri != null && mediaKind == "video" && (trimStartMs > 0 || trimEndMs < durationMs)) {
            exportTrimmedVideo(uri) { file -> startUpload(user.uid, message, file, null) }
        } else startUpload(user.uid, message, null, uri)
    }

    @UnstableApi
    private fun exportTrimmedVideo(uri: Uri, ready: (File) -> Unit) {
        try {
            val item = MediaItem.Builder().setUri(uri).setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs.toLong())
                    .setEndPositionMs(trimEndMs.toLong()).build()
            ).build()
            val edited = EditedMediaItem.Builder(item).build()
            val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(edited))
            val composition = Composition.Builder(sequence).build()
            val output = File(cacheDir, "dooshat_post_" + System.currentTimeMillis() + ".mp4")
            outputFile = output
            status.text = "جاري تصدير المقطع المحدد…"
            transformer = Transformer.Builder(this)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        transformer = null
                        if (output.exists() && output.length() > 0L) ready(output)
                        else recoverPublish("تعذر تجهيز ملف الفيديو بعد القص")
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult,
                        exportException: androidx.media3.transformer.ExportException) {
                        transformer = null
                        recoverPublish("فشل قص الفيديو: " + (exportException.message ?: "صيغة غير مدعومة"))
                    }
                }).build()
            transformer?.start(composition, output.absolutePath)
        } catch (e: Exception) {
            transformer = null
            recoverPublish("تعذر بدء المونتاج: " + (e.localizedMessage ?: "خطأ في الفيديو"))
        }
    }

    private fun startUpload(uid: String, message: String, file: File?, uri: Uri?) {
        uploadFuture = io.submit {
            try {
                if (cancelRequested) throw InterruptedException("تم إلغاء النشر")
                runOnUiThread {
                    status.text = "جاري رفع الوسائط إلى التخزين…"
                    publishMessage.text = "جاري رفع الوسائط بأمان…"
                }
                val mediaUrl = when {
                    file != null -> uploadFile(file, "video")
                    uri != null && mediaKind == "image" -> uploadUri(uri, "image")
                    uri != null -> uploadUri(uri, "video")
                    else -> null
                }
                var coverUrl: String? = null
                if (mediaKind == "video") {
                    val selected = frames.minByOrNull { kotlin.math.abs(it.first - coverTimeMs) }?.second
                    if (selected != null) {
                        val cover = File(cacheDir, "dooshat_cover_" + System.currentTimeMillis() + ".jpg")
                        cover.outputStream().use { selected.compress(Bitmap.CompressFormat.JPEG, 86, it) }
                        coverUrl = uploadFile(cover, "image")
                        cover.delete()
                    }
                }
                if (cancelRequested) throw InterruptedException("تم إلغاء النشر")
                runOnUiThread { publishMessage.text = "تم رفع الوسائط. جاري حفظ المنشور…" }
                db.collection("users").document(uid).get()
                    .addOnSuccessListener { profile ->
                        if (cancelRequested) return@addOnSuccessListener
                        val safeVisibility = if (profile.getBoolean("privateAccount") == true && postVisibility == "public") "friends" else postVisibility
                        val data = hashMapOf<String, Any>(
                            "ownerUid" to uid,
                            "authorName" to (profile.getString("displayName") ?: "مستخدم DOOSHAT"),
                            "content" to message,
                            "visibility" to safeVisibility,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                        if (!mediaUrl.isNullOrBlank()) {
                            data["mediaUrl"] = mediaUrl
                            data["mediaType"] = mediaKind
                            if (mediaKind == "image") data["imageUrl"] = mediaUrl
                        }
                        if (!coverUrl.isNullOrBlank()) {
                            data["thumbnailUrl"] = coverUrl
                            data["coverUrl"] = coverUrl
                        }
                        db.collection("posts").add(data).addOnSuccessListener {
                            runOnUiThread {
                                Toast.makeText(this, "تم نشر المنشور", Toast.LENGTH_LONG).show()
                                setResult(RESULT_OK); finish()
                            }
                        }.addOnFailureListener { error ->
                            recoverPublish("تعذر حفظ المنشور: " + (error.localizedMessage ?: "راجع قواعد Firestore"))
                        }
                    }.addOnFailureListener { error ->
                        recoverPublish("تعذر قراءة الحساب: " + (error.localizedMessage ?: "خطأ"))
                    }
            } catch (e: Exception) {
                recoverPublish("فشل رفع الوسائط: " + (e.localizedMessage ?: "خطأ اتصال"))
            }
        }
    }

    private fun uploadUri(uri: Uri, resource: String): String {
        val mime = contentResolver.getType(uri) ?: if (resource == "image") "image/jpeg" else "video/mp4"
        val source = File(cacheDir, "dooshat_post_source_" + System.currentTimeMillis() + if (resource == "image") ".jpg" else ".mp4")
        try {
            contentResolver.openInputStream(uri)?.use { input ->
                source.outputStream().buffered().use { output -> input.copyTo(output, 64 * 1024) }
            } ?: throw IllegalStateException("تعذر قراءة ملف الوسائط من الهاتف")
            return uploadFile(source, resource, mime)
        } finally {
            try { source.delete() } catch (_: Exception) {}
        }
    }

    private fun uploadFile(file: File, resource: String, mime: String = if (resource == "image") "image/jpeg" else "video/mp4"): String {
        if (!file.exists() || file.length() <= 0L) throw IllegalStateException("ملف الوسائط فارغ")
        if (file.length() > 100L * 1024L * 1024L) throw IllegalStateException("حجم الملف أكبر من 100 ميجابايت")
        val boundary = "----DOOSHAT" + System.currentTimeMillis()
        val prefix = ("--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"upload_preset\"\r\n\r\n" +
            "dooshat_stories\r\n" +
            "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\""+ file.name +"\"\r\n" +
            "Content-Type: $mime\r\n\r\n").toByteArray(Charsets.UTF_8)
        val suffix = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)
        val totalLength = prefix.size.toLong() + file.length() + suffix.size
        var lastError: Exception? = null
        for (attempt in 0..2) {
            val connection = URL("https://api.cloudinary.com/v1_1/udivymfz/" + resource + "/upload")
                .openConnection() as HttpURLConnection
            try {
                if (cancelRequested || Thread.currentThread().isInterrupted) throw InterruptedException("تم إلغاء النشر")
                activeConnection = connection
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.connectTimeout = 45000
                connection.readTimeout = 300000
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
                connection.setFixedLengthStreamingMode(totalLength)
                BufferedOutputStream(connection.outputStream).use { out ->
                    out.write(prefix)
                    file.inputStream().buffered().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (cancelRequested || Thread.currentThread().isInterrupted) throw InterruptedException("تم إلغاء النشر")
                            val count = input.read(buffer)
                            if (count < 0) break
                            out.write(buffer, 0, count)
                        }
                    }
                    out.write(suffix)
                    out.flush()
                }
                val code = connection.responseCode
                val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val detail = try {
                        JSONObject(response).optJSONObject("error")?.optString("message")
                            ?.takeIf { it.isNotBlank() } ?: response.take(220)
                    } catch (_: Exception) { response.take(220) }
                    val failure = IllegalStateException("Cloudinary HTTP $code: " + if (detail.isBlank()) "رفض التخزين الطلب" else detail)
                    if ((code == 408 || code == 429 || code >= 500) && attempt < 2) {
                        lastError = failure
                        Thread.sleep(900L * (attempt + 1))
                        continue
                    }
                    throw failure
                }
                return JSONObject(response).optString("secure_url")
                    .takeIf { it.startsWith("https://") }
                    ?: throw IllegalStateException("Cloudinary لم يرجع رابطًا صالحًا للملف")
            } catch (e: java.io.IOException) {
                lastError = e
                if (attempt >= 2) throw IllegalStateException("تعذر الاتصال بالتخزين بعد 3 محاولات: " + (e.message ?: "انقطع الاتصال"), e)
                Thread.sleep(900L * (attempt + 1))
            } finally {
                connection.disconnect()
                if (activeConnection === connection) activeConnection = null
            }
        }
        throw lastError ?: IllegalStateException("فشل رفع الملف إلى التخزين")
    }

    private fun showBottomMessage(message: String) {
        val snack = TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = panel(0xFF263D52.toInt(), 0xFF54718A.toInt(), 22)
            elevation = dp(12).toFloat()
        }
        val host = window.decorView as? FrameLayout ?: return
        host.addView(snack, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            setMargins(dp(14), 0, dp(14), dp(18))
        })
        uiHandler.postDelayed({
            (snack.parent as? android.view.ViewGroup)?.removeView(snack)
        }, 4200L)
    }

    private fun recoverPublish(message: String) {
        runOnUiThread {
            if (cancelRequested) return@runOnUiThread
            publishing = false
            publish.isEnabled = true
            publish.text = "نشر"
            progress.visibility = View.GONE
            publishOverlay.visibility = View.GONE
            status.text = "تعذر النشر. يمكنك المحاولة مرة أخرى."
            showBottomMessage(message)
        }
    }

    private fun cancelPublishing() {
        if (!publishing) return
        cancelRequested = true
        try { transformer?.cancel() } catch (_: Exception) {}
        try { activeConnection?.disconnect() } catch (_: Exception) {}
        try { uploadFuture?.cancel(true) } catch (_: Exception) {}
        publishing = false
        publish.isEnabled = true
        publish.text = "نشر"
        progress.visibility = View.GONE
        publishOverlay.visibility = View.GONE
        status.text = "تم إلغاء النشر"
        showBottomMessage("تم إلغاء عملية النشر")
    }

    override fun onDestroy() {
        cancelRequested = true
        try { activeConnection?.disconnect() } catch (_: Exception) {}
        try { uploadFuture?.cancel(true) } catch (_: Exception) {}
        try { transformer?.cancel() } catch (_: Exception) {}
        transformer = null
        try { video?.stopPlayback() } catch (_: Exception) {}
        try { outputFile?.delete() } catch (_: Exception) {}
        clearFrames()
        io.shutdownNow()
        super.onDestroy()
    }

    private class ClipTimelineView(context: Context) : View(context) {
        private val density = resources.displayMetrics.density
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var duration = 0
        private var start = 0
        private var end = 0
        private var thumbs: List<Bitmap> = emptyList()
        private var dragging = 0
        var onRangeChanged: ((Int, Int) -> Unit)? = null
        fun setDuration(value: Int) { duration = value.coerceAtLeast(1); invalidate() }
        fun setFrames(value: List<Bitmap>) { thumbs = value; invalidate() }
        fun setRange(from: Int, to: Int) { start = from.coerceIn(0, duration); end = to.coerceIn(start, duration); invalidate() }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val l = 7f * density; val r = width - 7f * density
            val t = 7f * density; val b = height - 7f * density
            paint.color = 0xFF172B3D.toInt()
            canvas.drawRoundRect(RectF(l, t, r, b), 9f * density, 9f * density, paint)
            if (duration <= 0) return
            thumbs.forEachIndexed { index, bitmap ->
                val x0 = l + (r - l) * index / thumbs.size.coerceAtLeast(1)
                val x1 = l + (r - l) * (index + 1) / thumbs.size.coerceAtLeast(1)
                val rect = RectF(x0, t, x1 + 1, b)
                canvas.save()
                canvas.clipRect(rect)
                canvas.drawBitmap(bitmap, null, rect, paint)
                canvas.restore()
            }
            val sx = l + (r - l) * start / duration
            val ex = l + (r - l) * end / duration
            paint.color = 0xAA06101B.toInt()
            canvas.drawRect(l, t, sx, b, paint); canvas.drawRect(ex, t, r, b, paint)
            paint.color = 0xFF4CB9FF.toInt(); paint.style = Paint.Style.STROKE
            paint.strokeWidth = 3f * density
            canvas.drawRoundRect(RectF(sx, t, ex, b), 8f * density, 8f * density, paint)
            paint.style = Paint.Style.FILL; paint.color = Color.WHITE
            canvas.drawRoundRect(RectF(sx - 5 * density, t - 2, sx + 5 * density, b + 2), 4f, 4f, paint)
            canvas.drawRoundRect(RectF(ex - 5 * density, t - 2, ex + 5 * density, b + 2), 4f, 4f, paint)
        }
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (duration <= 0) return false
            val l = 7f * density; val r = width - 7f * density
            val x = event.x.coerceIn(l, r)
            val value = (((x - l) / (r - l).coerceAtLeast(1f)) * duration).toInt()
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    val sx = l + (r - l) * start / duration
                    val ex = l + (r - l) * end / duration
                    dragging = if (kotlin.math.abs(event.x - sx) <= kotlin.math.abs(event.x - ex)) 1 else 2
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging == 1) start = value.coerceIn(0, (end - 1000).coerceAtLeast(0))
                    if (dragging == 2) end = value.coerceIn((start + 1000).coerceAtMost(duration), duration)
                    invalidate(); onRangeChanged?.invoke(start, end); return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    dragging = 0; parent?.requestDisallowInterceptTouchEvent(false); performClick(); return true
                }
            }
            return true
        }
        override fun performClick(): Boolean { super.performClick(); return true }
    }
}
