package com.dooshat.social

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

class PostStudioActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val io = Executors.newSingleThreadExecutor()
    private var mediaUri: Uri? = null
    private var mediaKind = "image"
    private lateinit var preview: FrameLayout
    private lateinit var caption: EditText
    private lateinit var status: TextView
    private lateinit var publish: TextView
    private var video: VideoView? = null
    private var image: ImageView? = null
    private var visibility = "public"
    private val pickerRequest = 9311
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildStudio()
        caption.setText(intent.getStringExtra("initialText").orEmpty())
        if (intent.getBooleanExtra("openPicker", false)) chooseMedia()
    }

    private fun pill(color: Int, stroke: Int = color) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(22).toFloat(); setStroke(dp(1), stroke)
    }
    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun buildStudio() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(0xFF101820.toInt())
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val close = text("✕", 24f, Color.WHITE).apply { gravity = Gravity.CENTER; setOnClickListener { finish() } }
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(46)))
        header.addView(text("استوديو المنشورات", 20f, Color.WHITE, true), LinearLayout.LayoutParams(0, dp(46), 1f))
        publish = text("نشر", 15f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(20), 0, dp(20), 0); background = pill(0xFF2386CF.toInt())
            setOnClickListener { publishPost() }
        }
        header.addView(publish, LinearLayout.LayoutParams(-2, dp(42)))
        root.addView(header)
        root.addView(text("جهّز منشورك بصورة أو فيديو، واكتب وصفك قبل النشر.", 12f, 0xFFB9C9D5.toInt()).apply {
            setPadding(dp(4), dp(5), dp(4), dp(10))
        })
        preview = FrameLayout(this).apply {
            background = pill(0xFF1B2936.toInt(), 0xFF34536B.toInt())
        }
        image = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER; visibility = View.GONE }
        video = VideoView(this).apply { visibility = View.GONE; setBackgroundColor(Color.BLACK) }
        preview.addView(image, FrameLayout.LayoutParams(-1, -1))
        preview.addView(video, FrameLayout.LayoutParams(-1, -1))
        preview.addView(text("＋\nاختار صورة أو فيديو", 19f, 0xFFB9D5E8.toInt(), true).apply {
            gravity = Gravity.CENTER; setOnClickListener { chooseMedia() }
        }, FrameLayout.LayoutParams(-1, -1))
        root.addView(preview, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8); bottomMargin = dp(10) })
        val mediaActions = LinearLayout(this).apply { gravity = Gravity.CENTER; }
        fun tool(label: String, action: () -> Unit) {
            mediaActions.addView(text(label, 13f, Color.WHITE, true).apply {
                gravity = Gravity.CENTER; background = pill(0xFF20394D.toInt(), 0xFF42647C.toInt())
                setPadding(dp(12), dp(11), dp(12), dp(11)); setOnClickListener { action() }
            }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { marginEnd = dp(6) })
        }
        tool("＋ صورة / فيديو") { chooseMedia() }
        tool("إزالة الوسائط") { mediaUri = null; image?.visibility = View.GONE; video?.stopPlayback(); video?.visibility = View.GONE; status.text = "لم يتم اختيار وسائط" }
        root.addView(mediaActions)
        caption = EditText(this).apply {
            hint = "بماذا تفكر؟ اكتب وصف المنشور هنا…"
            setTextColor(Color.WHITE); setHintTextColor(0xFF9BAFBE.toInt())
            textSize = 15f; minLines = 3; maxLines = 6; gravity = Gravity.TOP
            background = pill(0xFF1B2936.toInt(), 0xFF34536B.toInt())
            setPadding(dp(15), dp(13), dp(15), dp(13))
        }
        root.addView(caption, LinearLayout.LayoutParams(-1, dp(112)).apply { topMargin = dp(12) })
        val privacy = Spinner(this).apply {
            adapter = ArrayAdapter(this@PostStudioActivity, android.R.layout.simple_spinner_dropdown_item, listOf("عام", "الأصدقاء فقط", "أنا فقط"))
            setOnItemSelectedListener(object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    this@PostStudioActivity.visibility = when(position) { 1 -> "friends"; 2 -> "private"; else -> "public" }
                }
            })
        }
        root.addView(text("خصوصية المنشور", 12f, 0xFFB9C9D5.toInt()).apply { setPadding(dp(4), dp(10), 0, dp(4)) })
        root.addView(privacy, LinearLayout.LayoutParams(-1, dp(42)))
        status = text("لم يتم اختيار وسائط بعد", 12f, 0xFF9BB4C6.toInt()).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) }
        root.addView(status)
        setContentView(root)
    }

    private fun chooseMedia() {
        startActivityForResult(Intent(this, DooshatMediaPickerActivity::class.java).putExtra("kind", "visual"), pickerRequest)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickerRequest || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        mediaUri = uri
        mediaKind = data.getStringExtra("kind") ?: if (contentResolver.getType(uri)?.startsWith("video/") == true) "video" else "image"
        if (mediaKind == "video") {
            image?.visibility = View.GONE
            video?.apply { visibility = View.VISIBLE; setVideoURI(uri); setOnPreparedListener { it.isLooping = true; start() } }
            status.text = "فيديو جاهز للمعاينة"
        } else {
            video?.stopPlayback(); video?.visibility = View.GONE
            val bitmap = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            image?.apply { setImageBitmap(bitmap); visibility = View.VISIBLE }
            status.text = "صورة جاهزة للمعاينة"
        }
    }

    private fun publishPost() {
        val user = auth.currentUser ?: run { status.text = "سجّل الدخول أولًا"; return }
        val uri = mediaUri
        val message = caption.text.toString().trim()
        if (uri == null && message.isBlank()) { status.text = "اكتب محتوى أو اختار صورة/فيديو"; return }
        publish.isEnabled = false; publish.text = "جاري النشر…"
        io.execute {
            try {
                val mediaUrl = uri?.let { upload(it, mediaKind) }
                db.collection("users").document(user.uid).get().addOnSuccessListener { profile ->
                    val safeVisibility = if (profile.getBoolean("privateAccount") == true && visibility == "public") "friends" else visibility
                    val data = hashMapOf<String, Any>(
                        "ownerUid" to user.uid,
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
                    db.collection("posts").add(data).addOnSuccessListener {
                        Toast.makeText(this, "تم نشر المنشور", Toast.LENGTH_LONG).show()
                        setResult(RESULT_OK); finish()
                    }.addOnFailureListener { error ->
                        publish.isEnabled = true; publish.text = "نشر"; status.text = "تعذر النشر: ${error.localizedMessage}"
                    }
                }.addOnFailureListener { error ->
                    runOnUiThread { publish.isEnabled = true; publish.text = "نشر"; status.text = "تعذر قراءة الحساب: ${error.localizedMessage}" }
                }
            } catch (e: Exception) {
                runOnUiThread { publish.isEnabled = true; publish.text = "نشر"; status.text = "فشل رفع الوسائط: ${e.localizedMessage}" }
            }
        }
    }

    private fun upload(uri: Uri, kind: String): String {
        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw Exception("تعذر قراءة الملف")
        if (bytes.isEmpty() || bytes.size > 80 * 1024 * 1024) throw Exception("الملف أكبر من 80 ميجابايت")
        val mime = contentResolver.getType(uri) ?: if (kind == "image") "image/jpeg" else "video/mp4"
        val resource = if (kind == "image") "image" else "video"
        val boundary = "----DOOSHAT" + System.currentTimeMillis()
        val conn = URL("https://api.cloudinary.com/v1_1/udivymfz/" + resource + "/upload").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"; conn.doOutput = true; conn.connectTimeout = 20000; conn.readTimeout = 120000
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary)
        conn.outputStream.use { out ->
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"upload_preset\"\r\n\r\ndooshat_stories\r\n").toByteArray())
            out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"dooshat_post\"\r\nContent-Type: " + mime + "\r\n\r\n").toByteArray())
            out.write(bytes); out.write(("\r\n--" + boundary + "--\r\n").toByteArray())
        }
        val code = conn.responseCode
        val response = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
        conn.disconnect()
        if (code !in 200..299) throw Exception("Cloudinary HTTP " + code)
        return JSONObject(response).optString("secure_url").takeIf { it.isNotBlank() } ?: throw Exception("لم يرجع رابط الملف")
    }

    override fun onDestroy() { video?.stopPlayback(); io.shutdownNow(); super.onDestroy() }
}
