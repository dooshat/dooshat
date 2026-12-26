package com.dooshat.social

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import java.util.concurrent.Executors

class DooshatMediaPickerActivity : Activity() {
    private data class MediaItem(val uri: Uri, val name: String, val mime: String, val kind: String)
    private val items = mutableListOf<MediaItem>()
    private val visibleItems = mutableListOf<MediaItem>()
    private var searchText = ""
    private var searchBox: EditText? = null
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var grid: GridView
    private lateinit var status: TextView
    private lateinit var tabs: LinearLayout
    private var currentKind = "all"
    private var visualOnly = false
    private val green = 0xFF65D6A0.toInt()
    private val dark = 0xFF101820.toInt()
    private val panel = 0xFF1B2936.toInt()
    private val permissions: Array<String>
        get() = when {
            Build.VERSION.SDK_INT >= 33 && currentKind == "audio" -> arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
            Build.VERSION.SDK_INT >= 33 && currentKind == "video" -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            Build.VERSION.SDK_INT >= 34 && currentKind == "visual" -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 && currentKind == "visual" -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            Build.VERSION.SDK_INT >= 34 && currentKind == "image" -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 && currentKind == "image" -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
            Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentKind = intent.getStringExtra("kind") ?: "visual"
        visualOnly = currentKind == "visual"
        buildUi()
        if (hasAccess()) loadItems() else requestPermissions(permissions, 8010)
    }

    private fun hasAccess(): Boolean {
        if (Build.VERSION.SDK_INT < 23) return true
        val required = if (currentKind == "audio") Manifest.permission.READ_MEDIA_AUDIO else if (currentKind == "image") Manifest.permission.READ_MEDIA_IMAGES else if (currentKind == "video") Manifest.permission.READ_MEDIA_VIDEO else null
        return if (required != null && Build.VERSION.SDK_INT >= 33) checkSelfPermission(required) == PackageManager.PERMISSION_GRANTED
        else if (Build.VERSION.SDK_INT >= 33 && (currentKind == "all" || currentKind == "visual")) {
            checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        } else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(10))
            setBackgroundColor(dark)
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val title = TextView(this).apply {
            text = if (currentKind == "audio") "اختيار أغنية من الجهاز" else "معرض DOOSHAT"; textSize = 21f; setTextColor(Color.WHITE)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        header.addView(title, LinearLayout.LayoutParams(0, dp(48), 1f))
        val close = TextView(this).apply {
            text = "✕"; textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            setOnClickListener { setResult(RESULT_CANCELED); finish() }
        }
        header.addView(close, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(header)
        tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; }
        root.addView(tabs, LinearLayout.LayoutParams(-1, dp(48)))
        searchBox = EditText(this).apply {
            hint = "ابحث عن أغنية بالاسم أو الفنان…"
            setTextColor(Color.WHITE); setHintTextColor(0xFF9FB4C5.toInt()); textSize = 14f
            background = GradientDrawable().apply { setColor(panel); cornerRadius = dp(22).toFloat(); setStroke(dp(1), 0xFF34536B.toInt()) }
            setPadding(dp(14), 0, dp(14), 0); visibility = if (currentKind == "audio") View.VISIBLE else View.GONE
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { searchText = s?.toString().orEmpty(); filterItems() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        root.addView(searchBox, LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(6); bottomMargin = dp(6) })
        tabs.visibility = if (currentKind == "audio") View.GONE else View.VISIBLE
        status = TextView(this).apply {
            text = "جاري تحميل الوسائط…"; textSize = 13f; setTextColor(0xFFB9C9C2.toInt())
            gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(status, LinearLayout.LayoutParams(-1, dp(42)))
        grid = GridView(this).apply {
            numColumns = if (currentKind == "audio") 1 else 3; horizontalSpacing = dp(6); verticalSpacing = dp(6)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH; selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }
        root.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        renderTabs()
    }

    private fun renderTabs() {
        tabs.visibility = if (currentKind == "audio") View.GONE else View.VISIBLE
        searchBox?.visibility = if (currentKind == "audio") View.VISIBLE else View.GONE
        grid.numColumns = if (currentKind == "audio") 1 else 3
        tabs.removeAllViews()
        (if (visualOnly) listOf("visual" to "الكل", "image" to "الصور", "video" to "الفيديو") else listOf("all" to "الكل", "image" to "الصور", "video" to "الفيديو", "audio" to "الصوت")).forEach { pair ->
            val selected = currentKind == pair.first
            val b = TextView(this).apply {
                text = pair.second; textSize = 13f; gravity = Gravity.CENTER
                setTextColor(if (selected) Color.WHITE else 0xFFB9C9C2.toInt())
                background = GradientDrawable().apply {
                    setColor(if (selected) 0xFF287A5A.toInt() else panel)
                    cornerRadius = dp(22).toFloat()
                }
                setOnClickListener { currentKind = pair.first; renderTabs(); if (hasAccess()) loadItems() else requestPermissions(permissions, 8010) }
            }
            tabs.addView(b, LinearLayout.LayoutParams(0, dp(40), 1f).apply {
                marginStart = dp(3); marginEnd = dp(3)
            })
        }
    }

    private fun loadItems() {
        status.text = "جاري تحميل الوسائط…"
        grid.adapter = null
        worker.execute {
            val found = mutableListOf<MediaItem>()
            if (currentKind == "all" || currentKind == "visual" || currentKind == "image") { try { queryCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "image", found) } catch (_: SecurityException) { } }
            if (currentKind == "all" || currentKind == "visual" || currentKind == "video") { try { queryCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "video", found) } catch (_: SecurityException) { } }
            if (currentKind == "all" || currentKind == "audio") { try { queryCollection(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, "audio", found) } catch (_: SecurityException) { } }
            found.sortByDescending { it.uri.toString() }
            runOnUiThread {
                items.clear(); items.addAll(found); filterItems()
                status.text = if (found.isEmpty()) {
                    if (currentKind == "audio") "مفيش ملفات صوت ظاهرة. اسمح للتطبيق بالوصول إلى الصوت."
                    else "مفيش وسائط ظاهرة. راجع أذونات الوسائط."
                } else if (currentKind == "audio") "اختار الأغنية اللي عايز تضيفها للستوري" else "اختار ملفًا لفتحه"
                grid.adapter = MediaAdapter()
            }
        }
    }

    private fun filterItems() {
        visibleItems.clear()
        val q = searchText.trim().lowercase()
        visibleItems.addAll(items.filter { q.isBlank() || it.name.lowercase().contains(q) })
        (grid.adapter as? MediaAdapter)?.notifyDataSetChanged()
    }

    private fun queryCollection(collection: Uri, kind: String, output: MutableList<MediaItem>) {
        val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE)
        val sort = MediaStore.MediaColumns.DATE_ADDED + " DESC"
        contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "ملف"
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                output.add(MediaItem(ContentUris.withAppendedId(collection, id), name, mime, kind))
            }
        }
    }

    private inner class MediaAdapter : android.widget.BaseAdapter() {
        override fun getCount() = visibleItems.size
        override fun getItem(position: Int) = visibleItems[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val item = visibleItems[position]
            val frame = (convertView as? FrameLayout) ?: FrameLayout(this@DooshatMediaPickerActivity).apply {
                layoutParams = AbsListView.LayoutParams(-1, dp(if (currentKind == "audio") 72 else 126))
                background = GradientDrawable().apply { setColor(panel); cornerRadius = dp(12).toFloat() }
            }
            frame.removeAllViews()
            val preview = ImageView(this@DooshatMediaPickerActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(panel)
            }
            frame.addView(preview, FrameLayout.LayoutParams(-1, -1))
            val icon = when (item.kind) { "video" -> "▶"; "audio" -> "♫"; else -> "▧" }
            val fallback = TextView(this@DooshatMediaPickerActivity).apply {
                text = icon; textSize = 32f; gravity = Gravity.CENTER; setTextColor(green)
            }
            frame.addView(fallback, FrameLayout.LayoutParams(if (item.kind == "audio") dp(64) else -1, -1, if (item.kind == "audio") Gravity.START else Gravity.CENTER))
            if (item.kind == "audio") {
                worker.execute {
                    try {
                        val retriever = android.media.MediaMetadataRetriever()
                        retriever.setDataSource(this@DooshatMediaPickerActivity, item.uri)
                        val art = retriever.embeddedPicture
                        retriever.release()
                        val bitmap = art?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                        runOnUiThread { if (preview.parent != null && bitmap != null) { preview.setImageBitmap(bitmap); fallback.visibility = View.GONE } }
                    } catch (_: Exception) { }
                }
            }
            if (Build.VERSION.SDK_INT >= 29 && item.kind != "audio") {
                worker.execute {
                    try {
                        val bitmap = contentResolver.loadThumbnail(item.uri, android.util.Size(dp(140), dp(140)), null)
                        runOnUiThread {
                            if (preview.parent != null) {
                                preview.setImageBitmap(bitmap)
                                fallback.visibility = View.GONE
                            }
                        }
                    } catch (_: Exception) { }
                }
            }
            val name = TextView(this@DooshatMediaPickerActivity).apply {
                text = item.name; textSize = 10f; setTextColor(Color.WHITE)
                setPadding(dp(if (item.kind == "audio") 72 else 4), dp(4), dp(4), dp(4)); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                setBackgroundColor(if (item.kind == "audio") 0xFF223B52.toInt() else 0x99000000.toInt())
            }
            frame.addView(name, FrameLayout.LayoutParams(-1, dp(if (item.kind == "audio") 72 else 28), if (item.kind == "audio") Gravity.CENTER_VERTICAL else Gravity.BOTTOM))
            frame.setOnClickListener { returnItem(item) }
            return frame
        }
    }

    private fun returnItem(item: MediaItem) {
        setResult(RESULT_OK, Intent().setData(item.uri).putExtra("kind", item.kind).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        finish()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 8010) {
            if (hasAccess()) loadItems()
            else status.text = if (currentKind == "audio") "لازم تسمح بالوصول إلى ملفات الصوت لاختيار الأغنية." else "لازم تسمح بالوصول للوسائط عشان نعرضها داخل DOOSHAT."
        }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    override fun onDestroy() { super.onDestroy(); worker.shutdownNow() }
}