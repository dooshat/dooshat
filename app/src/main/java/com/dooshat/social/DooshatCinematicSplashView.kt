package com.dooshat.social

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.*
import kotlin.random.Random

/**
 * A lightweight, fully native cinematic intro. All effects are drawn on one
 * hardware-accelerated canvas so startup stays self-contained and dependency-free.
 */
internal class DooshatCinematicSplashView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        letterSpacingCompat = 0f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val camera = Camera()
    private val matrix = Matrix()
    private val logo: Bitmap? = BitmapFactory.decodeResource(resources, R.drawable.dooshat_logo_white,
        BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 })
    private val random = Random(260126)
    private val stars = Array(76) {
        Star(random.nextFloat(), random.nextFloat(), 0.5f + random.nextFloat() * 1.8f,
            random.nextFloat() * (PI.toFloat() * 2f), 0.25f + random.nextFloat() * 0.65f)
    }
    private data class Star(val x: Float, val y: Float, val radius: Float, val phase: Float, val alpha: Float)

    private var progress = 0f
    private var completion: (() -> Unit)? = null
    private var started = false
    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 5900L
        interpolator = DecelerateInterpolator(0.72f)
        addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
        addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                val callback = completion
                completion = null
                callback?.invoke()
            }
        })
    }

    init {
        setLayerType(View.LAYER_TYPE_HARDWARE, null)
        isFocusable = false
        contentDescription = "DOOSHAT — جاري تشغيل التطبيق"
    }

    fun play(onFinished: () -> Unit) {
        if (started) return
        started = true
        completion = onFinished
        animator.start()
    }

    private fun dp(v: Float) = v * density
    private fun smooth(a: Float, b: Float, x: Float): Float {
        val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val cx = w * 0.5f
        val landscape = w > h
        val cy = if (landscape) h * 0.39f else h * 0.405f
        val unit = min(w, h)
        val entrance = smooth(0.05f, 0.62f, progress)
        val settle = smooth(0.58f, 0.88f, progress)

        // Deep midnight atmosphere with a subtle blue-violet horizon.
        bgPaint.shader = LinearGradient(0f, 0f, w, h,
            intArrayOf(0xFF07111F.toInt(), 0xFF101C35.toInt(), 0xFF080F1D.toInt()),
            null, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, bgPaint)
        bgPaint.shader = null

        glowPaint.shader = RadialGradient(cx, cy, unit * 0.58f,
            intArrayOf(0x5547BFFF, 0x222A78B8, 0x00101C35), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, unit * 0.58f, glowPaint)
        glowPaint.shader = null

        // Tiny stars drift outward as the identity comes into focus.
        stars.forEachIndexed { index, star ->
            val drift = progress * (0.018f + (index % 5) * 0.004f)
            val x = ((star.x + (star.x - 0.5f) * drift + 1f) % 1f) * w
            val y = ((star.y + (star.y - 0.5f) * drift + 1f) % 1f) * h
            val twinkle = (0.55f + 0.45f * sin(progress * 13f + star.phase)).coerceIn(0f, 1f)
            glowPaint.color = if (index % 7 == 0) 0xFFFFD68A.toInt() else 0xFFB9E8FF.toInt()
            glowPaint.alpha = (star.alpha * twinkle * 180f).toInt()
            canvas.drawCircle(x, y, dp(star.radius), glowPaint)
        }
        glowPaint.alpha = 255

        // Two tilted orbital rings create a dimensional gyroscope around the logo.
        val orbitX = min(if (landscape) w * 0.19f else w * 0.34f, dp(if (landscape) 156f else 132f)) * (0.72f + 0.28f * entrance)
        val orbitY = min(if (landscape) h * 0.17f else h * 0.105f, dp(if (landscape) 66f else 48f)) * (0.72f + 0.28f * entrance)
        val tilt = -24f + 9f * sin(progress * PI.toFloat())
        canvas.save()
        canvas.rotate(tilt, cx, cy)
        ringPaint.strokeWidth = dp(1.35f)
        ringPaint.color = 0x668BDFFF
        ringPaint.shader = LinearGradient(cx - orbitX, cy, cx + orbitX, cy,
            intArrayOf(0x0049BFFF, 0xCC73D5FF.toInt(), 0xFFFFD58B.toInt(), 0x0073D5FF),
            null, Shader.TileMode.CLAMP)
        canvas.drawOval(cx - orbitX, cy - orbitY, cx + orbitX, cy + orbitY, ringPaint)
        ringPaint.shader = null
        ringPaint.strokeWidth = dp(0.8f)
        ringPaint.color = 0x5579BCEB
        canvas.drawOval(cx - orbitX * 0.84f, cy - orbitY * 0.68f, cx + orbitX * 0.84f, cy + orbitY * 0.68f, ringPaint)
        canvas.restore()

        // A small luminous satellite travels around the orbit.
        val angle = progress * PI.toFloat() * 4.6f - 1.2f
        val satelliteX = cx + cos(angle) * orbitX
        val satelliteY = cy + sin(angle) * orbitY
        glowPaint.shader = RadialGradient(satelliteX, satelliteY, dp(15f),
            intArrayOf(0xFFFFF0C8.toInt(), 0x99FFD58B.toInt(), 0x00FFD58B), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(satelliteX, satelliteY, dp(15f), glowPaint)
        glowPaint.shader = null
        glowPaint.color = 0xFFFFE1A8.toInt()
        canvas.drawCircle(satelliteX, satelliteY, dp(2.6f), glowPaint)

        // Logo enters with a 3D Y-axis reveal, then settles with a soft scale pulse.
        val logoBitmap = logo
        if (logoBitmap != null && !logoBitmap.isRecycled) {
            val logoSize = min(unit * if (landscape) 0.27f else 0.32f, dp(if (landscape) 126f else 148f))
            val scale = (0.58f + 0.42f * entrance) * (1f + 0.025f * sin(settle * PI.toFloat()))
            val rotationY = 78f * (1f - entrance)
            camera.save()
            camera.rotateY(rotationY)
            camera.translate(0f, 0f, dp(10f) * entrance)
            camera.getMatrix(matrix)
            camera.restore()
            matrix.preTranslate(-logoBitmap.width / 2f, -logoBitmap.height / 2f)
            matrix.postScale((logoSize * scale) / logoBitmap.width, (logoSize * scale) / logoBitmap.height)
            matrix.postTranslate(cx, cy)
            glowPaint.color = Color.WHITE
            glowPaint.alpha = (225f * entrance).toInt()
            canvas.drawBitmap(logoBitmap, matrix, glowPaint)
        }

        // Brand typography fades in after the mark locks into place.
        val titleAlpha = (smooth(0.36f, 0.66f, progress) * 255f).toInt()
        val titleSize = if (landscape) dp(25f) else dp(29f)
        val titleY = cy + if (landscape) dp(91f) else dp(112f)
        textPaint.color = Color.WHITE
        textPaint.alpha = titleAlpha
        textPaint.textSize = titleSize
        textPaint.letterSpacingCompat = 0.18f
        canvas.drawText("DOOSHAT", cx, titleY, textPaint)
        textPaint.textSize = dp(if (landscape) 9f else 10f)
        textPaint.color = 0xFFD1E6F5.toInt()
        textPaint.alpha = (titleAlpha * 0.82f).toInt()
        textPaint.letterSpacingCompat = 0.24f
        canvas.drawText("YOUR WORLD. YOUR MOMENT.", cx, titleY + dp(22f), textPaint)

        textPaint.textSize = dp(if (landscape) 10f else 11f)
        textPaint.color = 0xFFE7F4FF.toInt()
        textPaint.alpha = (smooth(0.64f, 0.82f, progress) * 210f).toInt()
        textPaint.letterSpacingCompat = 0f
        canvas.drawText("عالمك.. على مزاجك", cx, titleY + dp(47f), textPaint)

        // Premium loading rail with a moving highlight.
        val railW = min(w * if (landscape) 0.38f else 0.54f, dp(236f))
        val railY = if (landscape) h * 0.86f else h * 0.84f
        linePaint.color = 0x447DA5C8
        linePaint.strokeWidth = dp(3f)
        canvas.drawLine(cx - railW / 2f, railY, cx + railW / 2f, railY, linePaint)
        linePaint.shader = LinearGradient(cx - railW / 2f, railY, cx + railW / 2f, railY,
            intArrayOf(0xFF3B8FC8.toInt(), 0xFFB5E7FF.toInt(), 0xFFFFD58B.toInt()),
            null, Shader.TileMode.CLAMP)
        linePaint.strokeWidth = dp(3f)
        canvas.drawLine(cx - railW / 2f, railY, cx - railW / 2f + railW * progress, railY, linePaint)
        linePaint.shader = null
        textPaint.textSize = dp(9f)
        textPaint.color = 0xFFB6CDE0.toInt()
        textPaint.alpha = 190
        textPaint.letterSpacingCompat = 0.12f
        canvas.drawText(if (progress < 0.98f) "PREPARING YOUR EXPERIENCE" else "WELCOME TO DOOSHAT",
            cx, railY + dp(25f), textPaint)
    }

    // Paint has no letterSpacing property; keep this helper a harmless compatibility shim.
    private var Paint.letterSpacingCompat: Float
        get() = 0f
        set(@Suppress("UNUSED_PARAMETER") value) {}
}
