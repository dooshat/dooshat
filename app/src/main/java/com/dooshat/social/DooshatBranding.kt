package com.dooshat.social

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Editable
import android.text.Spannable
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ReplacementSpan
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import java.util.WeakHashMap
import kotlin.math.ceil

internal object DooshatBranding {
    private class LogoDSpan(private val logoTypeface: Typeface) : ReplacementSpan() {
        private fun symbolPaint(base: Paint) = Paint(base).apply {
            typeface = logoTypeface
            textSize = base.textSize * 0.72f
        }
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            val symbol = symbolPaint(paint)
            val metrics = symbol.fontMetricsInt
            fm?.let {
                it.top = minOf(it.top, metrics.top)
                it.ascent = minOf(it.ascent, metrics.ascent)
                it.descent = maxOf(it.descent, metrics.descent)
                it.bottom = maxOf(it.bottom, metrics.bottom)
            }
            return ceil(symbol.measureText("\uE000").toDouble()).toInt().coerceAtLeast(1)
        }
        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val symbol = symbolPaint(paint)
            val baseMetrics = paint.fontMetrics
            val logoMetrics = symbol.fontMetrics
            val baseline = y + ((baseMetrics.ascent + baseMetrics.descent) - (logoMetrics.ascent + logoMetrics.descent)) * 0.5f
            canvas.drawText("\uE000", x, baseline, symbol)
        }
    }
    private class BrandAccentSpan : ForegroundColorSpan(0xFFE32636.toInt())

    private class TrailingBrandSpan(private val logoTypeface: Typeface) : ReplacementSpan() {
        private fun symbolPaint(base: Paint) = Paint(base).apply {
            typeface = logoTypeface
            textSize = base.textSize * 0.72f
            color = 0xFFE32636.toInt()
        }
        override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
            val symbol = symbolPaint(paint)
            val metrics = symbol.fontMetricsInt
            fm?.let {
                it.top = minOf(it.top, metrics.top)
                it.ascent = minOf(it.ascent, metrics.ascent)
                it.descent = maxOf(it.descent, metrics.descent)
                it.bottom = maxOf(it.bottom, metrics.bottom)
            }
            return ceil((paint.measureText(text.subSequence(start, end).toString()) +
                paint.textSize * 0.08f + symbol.measureText("\uE000")).toDouble()).toInt()
        }
        override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
            val letter = text.subSequence(start, end).toString()
            val symbol = symbolPaint(paint)
            val baseMetrics = paint.fontMetrics
            val symbolMetrics = symbol.fontMetrics
            val baseline = y + ((baseMetrics.ascent + baseMetrics.descent) -
                (symbolMetrics.ascent + symbolMetrics.descent)) * 0.5f
            canvas.drawText(letter, x, y.toFloat(), paint)
            canvas.drawText("\uE000", x + paint.measureText(letter) + paint.textSize * 0.08f, baseline, symbol)
        }
    }

    private val attachedInputs = WeakHashMap<EditText, Boolean>()
    fun apply(root: View, context: Context) {
        val logoTypeface = Typeface.createFromAsset(context.assets, "fonts/DOOSHAT-Symbol.ttf")
        applyRecursively(root, logoTypeface)
    }
    private fun applyRecursively(view: View, logoTypeface: Typeface) {
        when (view) {
            is EditText -> {
                if (attachedInputs.put(view, true) == null) {
                    view.addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) { s?.let { style(it, logoTypeface) } }
                    })
                }
                view.text?.let { style(it, logoTypeface) }
            }
            is TextView -> {
                val styled = android.text.SpannableStringBuilder(view.text)
                style(styled, logoTypeface)
                view.text = styled
            }
            is ViewGroup -> for (index in 0 until view.childCount) applyRecursively(view.getChildAt(index), logoTypeface)
        }
    }
    fun style(text: Spannable, logoTypeface: Typeface) {
        text.getSpans(0, text.length, LogoDSpan::class.java).forEach { text.removeSpan(it) }
        text.getSpans(0, text.length, BrandAccentSpan::class.java).forEach { text.removeSpan(it) }
        text.getSpans(0, text.length, TrailingBrandSpan::class.java).forEach { text.removeSpan(it) }
        val raw = text.toString()
        val brands = Regex("DOOSHAT", RegexOption.IGNORE_CASE).findAll(raw).toList()
        Regex("[Dd]").findAll(raw).forEach { match ->
            if (brands.none { match.range.first in it.range }) {
                text.setSpan(LogoDSpan(logoTypeface), match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        brands.forEach { match ->
            text.setSpan(BrandAccentSpan(), match.range.first, match.range.first + 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(TrailingBrandSpan(logoTypeface), match.range.last, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }
}
