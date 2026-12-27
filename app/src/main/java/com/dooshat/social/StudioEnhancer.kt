package com.dooshat.social

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.*
import androidx.exifinterface.media.ExifInterface
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.transformer.Effects
import java.io.File
import kotlin.math.sqrt

/** Local exposure and contrast correction. The original media is never overwritten. */
data class StudioTone(val brightness: Float, val contrast: Float) {
    fun scaled(amount: Float) = StudioTone(brightness * amount, contrast * amount)
    fun isEmpty() = brightness == 0f && contrast == 0f
}

@UnstableApi
object StudioEnhancer {
    fun analyze(bitmap: Bitmap): StudioTone {
        val small = Bitmap.createScaledBitmap(bitmap, 64, 64, true)
        val pixels = IntArray(64 * 64)
        small.getPixels(pixels, 0, 64, 0, 0, 64, 64)
        if (small !== bitmap) small.recycle()
        var sum = 0.0
        var squares = 0.0
        for (p in pixels) {
            val y = (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0
            sum += y
            squares += y * y
        }
        val mean = sum / pixels.size
        val deviation = sqrt((squares / pixels.size - mean * mean).coerceAtLeast(0.0))
        return StudioTone(((0.48 - mean) * 0.55).toFloat().coerceIn(-0.16f, 0.16f),
            ((0.20 - deviation) * 0.65 + 0.025).toFloat().coerceIn(-0.06f, 0.13f))
    }

    fun effects(tone: StudioTone?): Effects {
        if (tone == null || tone.isEmpty()) return Effects(emptyList(), emptyList())
        return Effects(emptyList(), listOf(Contrast(tone.contrast), Brightness(tone.brightness)))
    }

    fun filter(tone: StudioTone?): ColorMatrixColorFilter? {
        if (tone == null || tone.isEmpty()) return null
        val c = (1f + tone.contrast) / (1f - tone.contrast)
        val offset = 128f * (1f - c) + 255f * tone.brightness
        return ColorMatrixColorFilter(floatArrayOf(
            c, 0f, 0f, 0f, offset,
            0f, c, 0f, 0f, offset,
            0f, 0f, c, 0f, offset,
            0f, 0f, 0f, 1f, 0f))
    }

    private fun decode(context: Context, uri: Uri, limit: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "تعذر قراءة الصورة" }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > limit) sample *= 2
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("تعذر فتح الصورة")
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        }
        if (matrix.isIdentity) return bitmap
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    fun preview(context: Context, uri: Uri, video: Boolean, timeMs: Long = 0): Bitmap {
        if (!video) return decode(context, uri, 900)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            return retriever.getFrameAtTime(timeMs.coerceAtLeast(0) * 1000,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: error("تعذر قراءة إطار الفيديو")
        } finally { try { retriever.release() } catch (_: Exception) {} }
    }

    fun exportImage(context: Context, uri: Uri, tone: StudioTone): File {
        val original = decode(context, uri, 4096)
        val result = Bitmap.createBitmap(original.width, original.height, Bitmap.Config.ARGB_8888)
        val output = File.createTempFile("dooshat_enhanced_", ".png", context.cacheDir)
        try {
            Canvas(result).drawBitmap(original, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply { colorFilter = filter(tone) })
            output.outputStream().use { check(result.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            return output
        } catch (e: Exception) {
            output.delete()
            throw e
        } finally {
            original.recycle()
            result.recycle()
        }
    }

    fun show(activity: Activity, bitmap: Bitmap, video: Boolean, initial: StudioTone?,
             onApply: (StudioTone?) -> Unit, onSave: ((StudioTone?) -> Unit)? = null) {
        fun dp(n: Int) = (n * activity.resources.displayMetrics.density).toInt()
        val base = initial ?: analyze(bitmap)
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val body = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(12), dp(18), dp(20))
            background = GradientDrawable().apply {
                setColor(0xFF152638.toInt())
                val r = dp(24).toFloat()
                cornerRadii = floatArrayOf(r,r,r,r,0f,0f,0f,0f)
            }
        }
        fun labelText(value: String, size: Float) = TextView(activity).apply {
            text = value; textSize = size; setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        fun button(value: String, action: () -> Unit) = Button(activity).apply {
            text = value; isAllCaps = false; setOnClickListener { action() }
        }
        body.addView(labelText("DOOSHAT · تحسين الفيديو والصور", 20f))
        body.addView(labelText(if (video) "معاينة إطار من الفيديو" else "معاينة الصورة", 13f))
        val preview = ImageView(activity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.BLACK)
            setImageBitmap(bitmap)
        }
        body.addView(preview, LinearLayout.LayoutParams(-1, dp(180)).apply { topMargin = dp(8) })
        var amount = 1f
        var before = false
        fun selected(): StudioTone? = base.scaled(amount).takeUnless { it.isEmpty() }
        fun refresh() { preview.colorFilter = if (before) null else filter(selected()) }
        val compare = button("عرض الأصل") {
            before = !before
            refresh()
        }
        compare.setOnClickListener {
            before = !before
            compare.text = if (before) "عرض التحسين" else "عرض الأصل"
            refresh()
        }
        body.addView(compare)
        val strength = labelText("قوة التحسين 100٪", 14f)
        body.addView(strength)
        val seek = SeekBar(activity).apply {
            max = 100; progress = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    amount = value / 100f
                    strength.text = "قوة التحسين " + value + "٪"
                    refresh()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }
        body.addView(seek)
        val row = LinearLayout(activity).apply { gravity = Gravity.CENTER }
        row.addView(button("تطبيق") { onApply(selected()); dialog.dismiss() }, LinearLayout.LayoutParams(0, -2, 1f))
        if (onSave != null) row.addView(button("حفظ نسخة") { onApply(selected()); dialog.dismiss(); onSave(selected()) },
            LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(button("إلغاء") { dialog.dismiss() }, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(row)
        DooshatBranding.apply(body, activity)
        refresh()
        dialog.setContentView(body)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.BOTTOM)
            setLayout(-1, -2)
        }
        dialog.show()
    }
}
