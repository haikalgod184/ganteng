package com.omnivision.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

/** Lapisan HUD transparan: braket sudut, reticle tengah, dan panel data nyata. */
class HudView(context: Context) : View(context) {

    var lines: List<String> = emptyList()
    var status: String = ""

    private val green = Color.parseColor("#39FF14")
    private val cyan = Color.parseColor("#00E5FF")
    private val density = resources.displayMetrics.density

    private val bracketPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = green
    }
    private val reticlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = cyan
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = green
        typeface = Typeface.MONOSPACE
        textSize = 12f * density
    }
    private val statusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cyan
        typeface = Typeface.MONOSPACE
        textSize = 12f * density
    }
    private val panelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.parseColor("#B3101412")
    }
    private val panelRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val m = 12f * density
        val len = 28f * density

        // Braket sudut
        canvas.drawLine(m, m, m + len, m, bracketPaint)
        canvas.drawLine(m, m, m, m + len, bracketPaint)
        canvas.drawLine(w - m, m, w - m - len, m, bracketPaint)
        canvas.drawLine(w - m, m, w - m, m + len, bracketPaint)
        canvas.drawLine(m, h - m, m + len, h - m, bracketPaint)
        canvas.drawLine(m, h - m, m, h - m - len, bracketPaint)
        canvas.drawLine(w - m, h - m, w - m - len, h - m, bracketPaint)
        canvas.drawLine(w - m, h - m, w - m, h - m - len, bracketPaint)

        // Reticle tengah
        val cx = w / 2f
        val cy = h / 2f
        val r = 26f * density
        val gap = 8f * density
        canvas.drawCircle(cx, cy, r, reticlePaint)
        canvas.drawLine(cx - r - gap, cy, cx - gap, cy, reticlePaint)
        canvas.drawLine(cx + gap, cy, cx + r + gap, cy, reticlePaint)
        canvas.drawLine(cx, cy - r - gap, cx, cy - gap, reticlePaint)
        canvas.drawLine(cx, cy + gap, cx, cy + r + gap, reticlePaint)

        val fm = textPaint.fontMetrics
        val lineHeight = fm.descent - fm.ascent + 3f * density

        // Panel data
        if (lines.isNotEmpty()) {
            val pad = 8f * density
            var maxW = 0f
            for (s in lines) {
                maxW = maxOf(maxW, textPaint.measureText(s))
            }
            val panelLeft = m * 2f
            val panelTop = m * 2f
            panelRect.set(
                panelLeft,
                panelTop,
                panelLeft + maxW + pad * 2f,
                panelTop + lineHeight * lines.size + pad * 2f
            )
            canvas.drawRoundRect(panelRect, 8f * density, 8f * density, panelPaint)
            var y = panelTop + pad - fm.ascent
            for (s in lines) {
                canvas.drawText(s, panelLeft + pad, y, textPaint)
                y += lineHeight
            }
        }

        // Status kanan atas
        if (status.isNotEmpty()) {
            val sw = statusPaint.measureText(status)
            canvas.drawText(status, w - m * 2f - sw, m * 2f - fm.ascent, statusPaint)
        }
    }
}
