package com.dsp.equalizer

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class StudioFaderView(context: Context, val freqLabel: String, val onValueChange: (Float) -> Unit) : View(context) {
    var valueDb = 0f
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.MONOSPACE
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val trackTop = 24f
        val trackBot = h - 24f
        val trackH = trackBot - trackTop
        val cx = w / 2f

        bgPaint.color = Color.parseColor("#13171D")
        canvas.drawRect(1f, 1f, w - 1f, h - 1f, bgPaint)

        textPaint.textSize = 15f
        textPaint.color = if (valueDb > 0) Color.parseColor("#00E676") else if (valueDb < 0) Color.parseColor("#40C4FF") else Color.parseColor("#90A4AE")
        canvas.drawText("${valueDb.toInt()}", cx, 16f, textPaint)

        linePaint.strokeWidth = 1.5f
        for (i in 0..6) {
            val ty = trackTop + (trackH * i / 6f)
            linePaint.color = if (i == 3) Color.parseColor("#FF5252") else Color.parseColor("#37474F")
            val tickW = if (i == 3) w * 0.38f else w * 0.25f
            canvas.drawLine(cx - tickW, ty, cx + tickW, ty, linePaint)
        }

        bgPaint.color = Color.parseColor("#07090C")
        canvas.drawRoundRect(cx - 3.5f, trackTop, cx + 3.5f, trackBot, 2f, 2f, bgPaint)

        val norm = (15f - valueDb) / 30f
        val capY = trackTop + norm * trackH
        val capW = (w * 0.82f).coerceAtMost(28f)
        val capH = 16f

        capPaint.shader = LinearGradient(0f, capY - capH / 2, 0f, capY + capH / 2,
            Color.parseColor("#607D8B"), Color.parseColor("#263238"), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(cx - capW / 2, capY - capH / 2, cx + capW / 2, capY + capH / 2, 3f, 3f, capPaint)
        capPaint.shader = null

        linePaint.color = Color.parseColor("#00E5FF")
        linePaint.strokeWidth = 2.5f
        canvas.drawLine(cx - capW / 2 + 2f, capY, cx + capW / 2 - 2f, capY, linePaint)

        textPaint.textSize = 14f
        textPaint.color = Color.parseColor("#CFD8DC")
        canvas.drawText(freqLabel, cx, h - 6f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
            val norm = ((event.y - 24f) / (height - 48f)).coerceIn(0f, 1f)
            valueDb = ((1f - norm) * 30f - 15f).roundToInt().toFloat()
            onValueChange(valueDb)
            invalidate()
        }
        return true
    }
}

class RotaryKnobView(context: Context, val title: String, val unit: String, var progress: Float = 0.35f, val onRotate: (Float) -> Unit) : View(context) {
    private var lastY = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h * 0.52f
        val radius = min(w, h) * 0.27f

        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#161B22")
        canvas.drawRoundRect(3f, 3f, w - 3f, h - 3f, 8f, 8f, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.parseColor("#2A323D")
        canvas.drawRoundRect(3f, 3f, w - 3f, h - 3f, 8f, 8f, paint)

        textPaint.textSize = 18f
        textPaint.color = Color.parseColor("#ECEFF1")
        canvas.drawText(title, cx, 24f, textPaint)

        val arcRect = RectF(cx - radius - 8f, cy - radius - 8f, cx + radius + 8f, cy + radius + 8f)
        paint.strokeWidth = 5f
        paint.color = Color.parseColor("#0D1117")
        canvas.drawArc(arcRect, 135f, 270f, false, paint)
        paint.color = Color.parseColor("#00E5FF")
        canvas.drawArc(arcRect, 135f, 270f * progress, false, paint)

        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx - radius * 0.3f, cy - radius * 0.3f, radius * 1.4f,
            Color.parseColor("#455A64"), Color.parseColor("#101418"), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null

        val angleRad = Math.toRadians((135.0 + 270.0 * progress))
        paint.strokeWidth = 4.5f
        paint.color = Color.parseColor("#FF5252")
        canvas.drawLine(cx, cy, cx + cos(angleRad).toFloat() * (radius * 0.78f), cy + sin(angleRad).toFloat() * (radius * 0.78f), paint)

        textPaint.textSize = 18f
        textPaint.color = Color.parseColor("#00E676")
        canvas.drawText("${(progress * 100).toInt()}$unit", cx, h - 10f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> lastY = event.y
            MotionEvent.ACTION_MOVE -> {
                val dy = lastY - event.y
                lastY = event.y
                progress = (progress + dy / 180f).coerceIn(0f, 1f)
                onRotate(progress)
                invalidate()
            }
        }
        return true
    }
}

class SideVuChannelView(context: Context, val sideLabel: String) : View(context) {
    var level = 0.65f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = Color.parseColor("#161B22")
        canvas.drawRect(0f, 0f, w, h, paint)

        textPaint.textSize = 16f
        textPaint.color = Color.parseColor("#90A4AE")
        canvas.drawText(sideLabel, w / 2f, 20f, textPaint)

        val segments = 22
        val topY = 30f
        val botY = h - 24f
        val segH = (botY - topY) / segments
        val activeCount = (level * segments).toInt()

        for (i in 0 until segments) {
            val y1 = botY - (i + 1) * segH + 1.5f
            val y2 = botY - i * segH - 1.5f
            paint.color = if (i < activeCount) {
                when { i < 14 -> Color.parseColor("#00E676"); i < 19 -> Color.parseColor("#FFEA00"); else -> Color.parseColor("#FF1744") }
            } else Color.parseColor("#212832")
            canvas.drawRoundRect(7f, y1, w - 7f, y2, 2f, 2f, paint)
        }

        textPaint.textSize = 15f
        textPaint.color = Color.parseColor("#00E5FF")
        canvas.drawText("+0 dB", w / 2f, h - 6f, textPaint)
    }
}

class LiveSpectrumView(context: Context) : View(context) {
    var levels = FloatArray(32) { 0.25f }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E2631"); strokeWidth = 1.5f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#78909C"); textSize = 16f }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        paint.color = Color.parseColor("#0A0D12")
        canvas.drawRoundRect(0f, 0f, w, h, 8f, 8f, paint)

        for (r in 1..3) canvas.drawLine(36f, h * r / 4f, w - 10f, h * r / 4f, gridPaint)
        val labels = arrayOf("0", "-20", "-40", "-60")
        for (i in labels.indices) canvas.drawText(labels[i], 6f, 20f + i * (h / 4f), textPaint)

        val barW = (w - 48f) / levels.size
        paint.shader = LinearGradient(0f, 0f, 0f, h, Color.parseColor("#00E5FF"), Color.parseColor("#004D40"), Shader.TileMode.CLAMP)
        for (i in levels.indices) {
            val bh = levels[i] * (h - 22f)
            val x1 = 42f + i * barW + 2f
            canvas.drawRect(x1, h - 12f - bh, x1 + barW - 4f, h - 12f, paint)
        }
        paint.shader = null
    }
}
