package com.dooshat.social

import android.animation.ValueAnimator
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.*
import android.graphics.drawable.GradientDrawable
import com.google.firebase.FirebaseApp
import kotlin.math.cos
import kotlin.math.sin

private object C {
    const val bg = 0xFF071326.toInt()
    const val panel = 0xFF10223B.toInt()
    const val blue = 0xFF38A8FF.toInt()
    const val silver = 0xFFC8D5E5.toInt()
    const val muted = 0xFF91A5BF.toInt()
    const val white = 0xFFF5F8FC.toInt()
}

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = C.bg
        window.navigationBarColor = C.bg
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        try { FirebaseApp.initializeApp(this) } catch (_: Exception) {}
        splash()
    }

    private fun splash() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(C.bg)
        }
        root.addView(OrbitLogoView(this), LinearLayout.LayoutParams(dp(190), dp(190)))
        root.addView(txt("DOOSHAT", 30f, C.white, true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.18f
        }, LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(txt("مساحتك للتواصل", 16f, C.silver).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, dp(32)))
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(C.blue)
        }
        root.addView(progress, LinearLayout.LayoutParams(dp(112), dp(3)).apply { topMargin = dp(30) })
        setContentView(root)
        handler.postDelayed({ home() }, 2300)
    }

    private fun home() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(C.bg)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(8))
        }
        top.addView(txt("DOOSHAT", 23f, C.white, true).apply { letterSpacing = 0.10f },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        top.addView(topIcon("⌕") { toast("البحث هيتفعل في المرحلة القادمة") })
        top.addView(topIcon("♧") { toast("الإشعارات هتتربط قريبًا") })
        root.addView(top)

        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(4), dp(16), dp(20))
        }
        val intro = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), dp(12), dp(2), dp(16))
        }
        intro.addView(txt("أهلاً بيك في DOOSHAT", 21f, C.white, true))
        intro.addView(txt("مساحتك للتواصل والمشاركة", 13f, C.muted).apply { setPadding(0, dp(5), 0, 0) })
        body.addView(intro)
        body.addView(stories())
        body.addView(composer())
        body.addView(post("فريق DOOSHAT", "أهلاً بيك في مجتمع دوشات! ✨\nهنا هتقدر تشارك أفكارك وتتواصل مع أصحابك في مكان واحد."))
        body.addView(post("DOOSHAT Community", "قريبًا هتقدر تنشر صورك، تعمل قصص، وتبدأ محادثات خاصة مع أصدقائك."))
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(bottomBar())
        setContentView(root)
    }

    private fun stories(): View {
        val card = panel()
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        card.addView(txt("القصص", 16f, C.white, true))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        listOf("قصتك", "أصدقاء", "لحظات", "جديد").forEachIndexed { index, name ->
            val item = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            val circle = TextView(this).apply {
                text = if (index == 0) "+" else "D"
                textSize = 22f
                gravity = Gravity.CENTER
                setTextColor(C.white)
                background = shape(if (index == 0) 0xFF1A3658.toInt() else C.bg, C.blue, 2)
            }
            item.addView(circle, LinearLayout.LayoutParams(dp(54), dp(54)))
            item.addView(txt(name, 11f, C.silver).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(5), 0, 0)
            })
            row.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        card.addView(row)
        return card
    }

    private fun composer(): View {
        val card = panel()
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(14), dp(14), dp(14))
        card.addView(txt("شارك حاجة جديدة", 16f, C.white, true))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        val input = EditText(this).apply {
            hint = "بتفكر في إيه؟"
            textSize = 14f
            setTextColor(C.white)
            setHintTextColor(C.muted)
            background = shape(C.bg, 0xFF263D5A.toInt(), 1)
            setPadding(dp(12), 0, dp(12), 0)
            isSingleLine = true
        }
        row.addView(input, LinearLayout.LayoutParams(0, dp(46), 1f))
        row.addView(action("نشر") {
            if (input.text.toString().isBlank()) toast("اكتب حاجة الأول")
            else toast("النشر هيتربط بقاعدة البيانات في المرحلة القادمة")
        }, LinearLayout.LayoutParams(dp(76), dp(46)).apply { marginStart = dp(8) })
        card.addView(row)
        return card
    }

    private fun post(author: String, message: String): View {
        val card = panel()
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(14), dp(14), dp(14), dp(12))
        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val avatar = TextView(this).apply {
            text = "D"; gravity = Gravity.CENTER; textSize = 18f
            setTextColor(C.white); background = shape(0xFF1A3658.toInt(), C.blue, 2)
        }
        head.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)))
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
        names.addView(txt(author, 14f, C.white, true))
        names.addView(txt("منذ لحظات · عام", 11f, C.muted))
        head.addView(names)
        card.addView(head)
        card.addView(txt(message, 14f, C.silver).apply { setPadding(0, dp(14), 0, dp(14)) })
        card.addView(View(this).apply { setBackgroundColor(0xFF263D5A.toInt()) },
            LinearLayout.LayoutParams(-1, dp(1)))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        listOf("♡ إعجاب", "◯ تعليق", "↗ مشاركة").forEach { title ->
            actions.addView(TextView(this).apply {
                text = title; textSize = 12f; gravity = Gravity.CENTER; setTextColor(C.muted)
                setOnClickListener { toast("التفاعل هيتفعل بعد ربط قاعدة البيانات") }
            }, LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        card.addView(actions)
        return card
    }

    private fun bottomBar(): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), dp(8))
            setBackgroundColor(C.panel)
        }
        listOf("⌂\nالرئيسية", "♧\nالأصدقاء", "+\nإضافة", "✉\nالرسائل", "◉\nحسابي").forEachIndexed { index, title ->
            bar.addView(TextView(this).apply {
                text = title; gravity = Gravity.CENTER; textSize = 11f
                setTextColor(if (index == 0) C.blue else C.muted)
                setOnClickListener {
                    if (index == 0) toast("أنت في الرئيسية")
                    else toast("قسم " + title.substringAfter('\n') + " هيتنفذ في مرحلته")
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
        }
        return bar
    }

    private fun topIcon(symbol: String, click: () -> Unit): View =
        TextView(this).apply {
            text = symbol; textSize = 25f; gravity = Gravity.CENTER
            setTextColor(C.silver); setOnClickListener { click() }
        }.also { it.layoutParams = LinearLayout.LayoutParams(dp(42), dp(48)) }

    private fun action(text: String, click: () -> Unit): View =
        TextView(this).apply {
            this.text = text; textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = shape(C.blue, C.blue, 0); setOnClickListener { click() }
        }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        background = shape(C.panel, 0xFF203956.toInt(), 1)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) }
    }

    private fun txt(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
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
        super.onDestroy()
    }
}

private class OrbitLogoView(activity: Activity) : View(activity) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var angle = 0f
    private val animator = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 2600; repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener { angle = it.animatedValue as Float; invalidate() }
    }
    init { animator.start() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f; val cy = height / 2f
        val radius = width.coerceAtMost(height) * 0.34f
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2.5f; paint.color = 0x5538A8FF
        canvas.drawCircle(cx, cy, radius + 15f, paint)
        paint.strokeWidth = 1.5f; paint.color = 0x668FAAC8
        canvas.drawCircle(cx, cy, radius - 12f, paint)
        paint.style = Paint.Style.FILL; paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        paint.textSize = radius * 1.65f; paint.color = Color.WHITE
        canvas.drawText("D", cx, cy + radius * 0.55f, paint)
        for (i in 0 until 8) {
            val a = Math.toRadians(angle + i * 45.0)
            val orbit = radius + 15f
            val x = cx + cos(a).toFloat() * orbit
            val y = cy + sin(a).toFloat() * orbit
            paint.color = if (i % 2 == 0) 0xFF38A8FF.toInt() else 0xFFD2DFED.toInt()
            canvas.drawCircle(x, y, if (i % 2 == 0) 5.5f else 3.5f, paint)
        }
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
