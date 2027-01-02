package com.dsp.equalizer

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

class StudioFaderView(context: Context, val freqLabel: String, val onValueChange: (Float) -> Unit) : View(context) {
    var valueDb = 0f; var isLocked = false
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val capPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.MONOSPACE }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val trackTop = 24f; val trackBot = h - 24f; val trackH = trackBot - trackTop; val cx = w / 2f
        bgPaint.color = Color.parseColor("#13171D"); canvas.drawRect(1f, 1f, w - 1f, h - 1f, bgPaint)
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
        bgPaint.color = Color.parseColor("#07090C"); canvas.drawRoundRect(cx - 3.5f, trackTop, cx + 3.5f, trackBot, 2f, 2f, bgPaint)
        val norm = (15f - valueDb) / 30f; val capY = trackTop + norm * trackH; val capW = (w * 0.82f).coerceAtMost(28f); val capH = 16f
        capPaint.shader = LinearGradient(0f, capY - capH / 2, 0f, capY + capH / 2, Color.parseColor("#607D8B"), Color.parseColor("#263238"), Shader.TileMode.CLAMP)
        canvas.drawRoundRect(cx - capW / 2, capY - capH / 2, cx + capW / 2, capY + capH / 2, 3f, 3f, capPaint); capPaint.shader = null
        linePaint.color = Color.parseColor("#00E5FF"); linePaint.strokeWidth = 2.5f; canvas.drawLine(cx - capW / 2 + 2f, capY, cx + capW / 2 - 2f, capY, linePaint)
        textPaint.textSize = 14f; textPaint.color = Color.parseColor("#CFD8DC"); canvas.drawText(freqLabel, cx, h - 6f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        if (!isLocked && (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE)) {
            val norm = ((event.y - 24f) / (height - 48f)).coerceIn(0f, 1f)
            valueDb = ((1f - norm) * 30f - 15f).roundToInt().toFloat()
            onValueChange(valueDb); invalidate()
        }
        return true
    }
}

class SideVuChannelView(context: Context, val sideLabel: String) : View(context) {
    var level = 0f; var peak = 0f; var clipHold = 0
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (level > peak) peak = level else peak = (peak - 0.015f).coerceAtLeast(level)
        if (level > 0.90f) clipHold = 22 else if (clipHold > 0) clipHold--
        paint.color = Color.parseColor("#161B22"); cv.drawRect(0f, 0f, w, h, paint)
        tp.textSize = 15f; tp.color = Color.parseColor("#90A4AE"); cv.drawText(sideLabel, w / 2f, 20f, tp)
        val segs = 22; val topY = 30f; val botY = h - 24f; val segH = (botY - topY) / segs
        val act = (level * segs).toInt(); val pkIdx = (peak * segs).toInt().coerceIn(0, segs - 1)
        for (i in 0 until segs) {
            val y1 = botY - (i + 1) * segH + 1.5f; val y2 = botY - i * segH - 1.5f
            paint.color = if (i < act || (i == pkIdx && peak > 0.05f)) (if (i < 14) Color.parseColor("#00E676") else if (i < 19) Color.parseColor("#FFEA00") else Color.parseColor("#FF1744")) else Color.parseColor("#212832")
            cv.drawRoundRect(7f, y1, w - 7f, y2, 2f, 2f, paint)
        }
        if (clipHold > 0) { paint.color = Color.parseColor("#D50000"); cv.drawRoundRect(4f, h - 21f, w - 4f, h - 3f, 3f, 3f, paint) }
        tp.textSize = 14f; tp.color = if (clipHold > 0) Color.WHITE else Color.parseColor("#00E5FF")
        cv.drawText(if (clipHold > 0) "CLIP!" else "+0 dB", w / 2f, h - 7f, tp)
    }
}

class RotaryKnobView(context: Context, val title: String, val unit: String, var progress: Float = 0.35f, val isGold: Boolean = false, val minVal: Float = 0f, val maxVal: Float = 100f, val onRotate: (Float) -> Unit) : View(context) {
    private var lastY = 0f
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val cx = w / 2f; val cy = h * 0.52f; val radius = min(w, h) * 0.27f
        paint.style = Paint.Style.FILL; paint.color = Color.parseColor("#161B22"); canvas.drawRoundRect(3f, 3f, w - 3f, h - 3f, 8f, 8f, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.parseColor("#2A323D"); canvas.drawRoundRect(3f, 3f, w - 3f, h - 3f, 8f, 8f, paint)
        textPaint.textSize = 18f; textPaint.color = Color.parseColor("#ECEFF1"); canvas.drawText(title, cx, 24f, textPaint)

        val arcRect = RectF(cx - radius - 8f, cy - radius - 8f, cx + radius + 8f, cy + radius + 8f)
        paint.strokeWidth = 5f; paint.color = Color.parseColor("#0D1117"); canvas.drawArc(arcRect, 135f, 270f, false, paint)
        paint.color = Color.parseColor(if (isGold) "#FFD54F" else "#00E5FF"); canvas.drawArc(arcRect, 135f, 270f * progress, false, paint)

        paint.style = Paint.Style.FILL
        paint.shader = if (isGold) RadialGradient(cx - radius * 0.3f, cy - radius * 0.3f, radius * 1.4f, Color.parseColor("#D7CCC8"), Color.parseColor("#5D4037"), Shader.TileMode.CLAMP)
                       else RadialGradient(cx - radius * 0.3f, cy - radius * 0.3f, radius * 1.4f, Color.parseColor("#455A64"), Color.parseColor("#101418"), Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint); paint.shader = null

        val angleRad = Math.toRadians((135.0 + 270.0 * progress))
        paint.strokeWidth = 4.5f; paint.color = Color.parseColor(if (isGold) "#3E2723" else "#FF5252")
        canvas.drawLine(cx, cy, cx + cos(angleRad).toFloat() * (radius * 0.78f), cy + sin(angleRad).toFloat() * (radius * 0.78f), paint)

        val displayVal = minVal + (maxVal - minVal) * progress
        val labelStr = if (unit == " dB") String.format("%.1f dB", displayVal) else "${displayVal.toInt()}$unit"
        textPaint.textSize = 18f; textPaint.color = Color.parseColor(if (isGold) "#FFD54F" else "#00E676"); canvas.drawText(labelStr, cx, h - 10f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> lastY = event.y
            MotionEvent.ACTION_MOVE -> {
                val dy = lastY - event.y; lastY = event.y
                progress = (progress + dy / 180f).coerceIn(0f, 1f)
                onRotate(progress); invalidate()
            }
        }
        return true
    }
}

class XoverCurveView(context: Context) : View(context) {
    var hpfHz = 25f
    var lowEndDb = 6.3f
    var cutoffHz = 80f
    var slopeOrder = 2

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D2530"); strokeWidth = 1.5f }
    private val curvePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#69F0AE"); strokeWidth = 4.5f; style = Paint.Style.STROKE }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#B0BEC5"); textSize = 17f; typeface = Typeface.DEFAULT_BOLD }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val left = 46f; val right = w - 16f; val top = 30f; val bot = h - 28f
        val cw = right - left; val ch = bot - top

        bgPaint.color = Color.parseColor("#0B0E13"); canvas.drawRoundRect(4f, 4f, w - 4f, h - 4f, 8f, 8f, bgPaint)
        canvas.drawText("FIR / dB", 8f, 22f, textPaint)
        textPaint.color = Color.parseColor("#40C4FF"); canvas.drawText("SET • 48k", right - 82f, 22f, textPaint)

        textPaint.color = Color.parseColor("#90A4AE")
        val yLabels = arrayOf("12", "0", "-12")
        for (i in 0..2) {
            val y = top + ch * i / 2f
            canvas.drawLine(left, y, right, y, gridPaint)
            canvas.drawText(yLabels[i], 10f, y + 6f, textPaint)
        }
        for (i in 0..4) {
            val x = left + cw * i / 4f
            canvas.drawLine(x, top, x, bot, gridPaint)
        }
        canvas.drawText("10 Hz", left, h - 8f, textPaint)
        canvas.drawText("500 Hz", right - 56f, h - 8f, textPaint)

        val path = Path()
        val fillPath = Path()
        val midY = top + ch / 2f
        val normCut = ((cutoffHz - 30f) / 220f).coerceIn(0.1f, 0.9f)
        val cutX = left + cw * normCut
        val boostPx = (lowEndDb / 12f) * (ch / 2f)

        path.moveTo(left, midY - boostPx)
        fillPath.moveTo(left, midY)
        fillPath.lineTo(left, midY - boostPx)

        val steps = 80
        for (s in 1..steps) {
            val t = s / steps.toFloat()
            val x = left + cw * t
            val ratio = (x - left) / (cutX - left).coerceAtLeast(10f)
            val rolloff = 1f / (1f + ratio.pow(2f + slopeOrder * 2f))
            val dbAtX = lowEndDb * rolloff
            val y = (midY - (dbAtX / 12f) * (ch / 2f)).coerceIn(top, bot)
            path.lineTo(x, y)
            fillPath.lineTo(x, y)
        }
        fillPath.lineTo(right, midY); fillPath.close()

        fillPaint.shader = LinearGradient(0f, top, 0f, bot, Color.parseColor("#4469F0AE"), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawPath(fillPath, fillPaint); fillPaint.shader = null
        canvas.drawPath(path, curvePaint)
    }
}

class RtaAnalyzerView(context: Context) : View(context) {
    val bandCount = 48; val levels = FloatArray(bandCount) { 0.05f }; val peaks = FloatArray(bandCount) { 0.05f }
    var showPeak = true; var isLineMode = false; var maxFreqStr = "20Hz"; var maxDbStr = "-48dB"
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1C242E"); strokeWidth = 1.5f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#90A4AE"); textSize = 15f; typeface = Typeface.MONOSPACE }
    private val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF5252") }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#00E5FF"); strokeWidth = 4f; style = Paint.Style.STROKE }

    fun updateFft(fftBytes: ByteArray?) {
        var maxIdx = 0; var maxVal = 0f
        if (fftBytes != null && fftBytes.size >= 128) {
            val maxBin = (fftBytes.size / 2) - 1
            for (i in 0 until bandCount) {
                val frac = i / (bandCount - 1f); val bin = (1 + (maxBin - 1) * frac.pow(1.85f)).toInt().coerceIn(1, maxBin)
                val mag = hypot(fftBytes[bin * 2].toFloat(), fftBytes[bin * 2 + 1].toFloat())
                val norm = ((ln(1f + mag) / 5.4f) * (0.72f + frac * 0.55f)).coerceIn(0.03f, 0.96f)
                levels[i] = levels[i] * 0.45f + norm * 0.55f; peaks[i] = if (levels[i] > peaks[i]) levels[i] else (peaks[i] - 0.015f).coerceAtLeast(levels[i])
                if (levels[i] > maxVal) { maxVal = levels[i]; maxIdx = i }
            }
            val hz = (20.0 * (1000.0).pow(maxIdx / (bandCount - 1.0))).toInt()
            maxFreqStr = if (hz >= 1000) String.format("%.1fkHz", hz / 1000f) else "${hz}Hz"
            maxDbStr = "${((maxVal - 1f) * 48f).toInt()}dB"
        } else {
            for (i in 0 until bandCount) { levels[i] = (levels[i] * 0.85f).coerceAtLeast(0.03f); peaks[i] = (peaks[i] - 0.01f).coerceAtLeast(levels[i]) }
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val leftPad = 46f; val botPad = 26f; val topPad = 36f; val chartH = h - topPad - botPad; val chartW = w - leftPad - 12f
        bgPaint.color = Color.parseColor("#090C10"); canvas.drawRoundRect(4f, 4f, w - 4f, h - 4f, 8f, 8f, bgPaint)
        textPaint.textSize = 15f; textPaint.color = Color.parseColor("#00E676"); canvas.drawText("MAX: $maxFreqStr ($maxDbStr)", leftPad, 24f, textPaint)
        bgPaint.color = Color.parseColor("#1E2631")
        canvas.drawRoundRect(w - 255f, 6f, w - 175f, 30f, 4f, 4f, bgPaint); textPaint.color = Color.parseColor("#00E5FF"); canvas.drawText(if (isLineMode) "LINE" else "BAR", w - 236f, 23f, textPaint)
        canvas.drawRoundRect(w - 168f, 6f, w - 82f, 30f, 4f, 4f, bgPaint); textPaint.color = Color.parseColor(if (showPeak) "#FFD54F" else "#78909C"); canvas.drawText(if (showPeak) "PK:ON" else "PK:OFF", w - 154f, 23f, textPaint)
        canvas.drawRoundRect(w - 75f, 6f, w - 12f, 30f, 4f, 4f, bgPaint); textPaint.color = Color.parseColor("#FF5252"); canvas.drawText("RST", w - 58f, 23f, textPaint)
        val dbMarks = arrayOf("0dB", "-12", "-24", "-36", "-48"); textPaint.color = Color.parseColor("#90A4AE")
        for (i in dbMarks.indices) { val y = topPad + (chartH * i / 4f); canvas.drawLine(leftPad, y, w - 12f, y, gridPaint); canvas.drawText(dbMarks[i], 6f, y + 5f, textPaint) }
        val freqMarks = arrayOf("20Hz", "60Hz", "150Hz", "400Hz", "1kHz", "3kHz", "8kHz", "20kHz")
        for (i in freqMarks.indices) { val x = leftPad + (chartW * i / (freqMarks.size - 1f)); canvas.drawLine(x, topPad, x, topPad + chartH, gridPaint); canvas.drawText(freqMarks[i], (x - 16f).coerceAtLeast(leftPad), h - 6f, textPaint) }
        val barW = chartW / bandCount; val path = Path()
        bgPaint.shader = LinearGradient(0f, topPad, 0f, topPad + chartH, intArrayOf(Color.parseColor("#FF1744"), Color.parseColor("#FFEA00"), Color.parseColor("#00E676"), Color.parseColor("#00B0FF")), floatArrayOf(0f, 0.25f, 0.55f, 1f), Shader.TileMode.CLAMP)
        for (i in 0 until bandCount) {
            val x1 = leftPad + i * barW + 1.5f; val x2 = x1 + barW - 3f; val bh = levels[i] * chartH; val yTop = topPad + chartH - bh
            if (!isLineMode) canvas.drawRect(x1, yTop, x2, topPad + chartH, bgPaint) else if (i == 0) path.moveTo((x1 + x2) / 2f, yTop) else path.lineTo((x1 + x2) / 2f, yTop)
            if (showPeak) { val py = topPad + chartH - (peaks[i] * chartH); canvas.drawRect(x1, py - 3f, x2, py, peakPaint) }
        }
        bgPaint.shader = null; if (isLineMode) canvas.drawPath(path, linePaint)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN && e.y < 36f) {
            when { e.x > width - 78f -> { for (i in 0 until bandCount) peaks[i] = levels[i] }; e.x > width - 170f -> showPeak = !showPeak; e.x > width - 258f -> isLineMode = !isLineMode }
            invalidate(); return true
        }
        return true
    }
}

class DlmsChannelView(context: Context, val chName: String, val freqPresets: List<Pair<String, IntRange>>, val accentHex: String, val onStateChange: (Float, Boolean, Int, Boolean, Boolean) -> Unit) : View(context) {
    var gainDb = 0f; var isMuted = false; var dly = 0; var ph = false; var limOn = true; var meterLevel = 0f; var rngIdx = 1
    var customHpf = -1; var customLpf = -1; var slopeDb = 24
    var onHeaderClick: (() -> Unit)? = null
    val activeRange: IntRange get() = if (customHpf > 0 && customLpf > customHpf) (customHpf..customLpf) else freqPresets[rngIdx].second
    val rangeLabel: String get() = if (customHpf > 0 && customLpf > customHpf) "${customHpf}-${customLpf}Hz (${slopeDb}dB)" else freqPresets[rngIdx].first
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG); private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.style = Paint.Style.FILL; paint.color = Color.parseColor("#131820"); cv.drawRoundRect(4f,4f,w-4f,h-4f,8f,8f,paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.parseColor(if(isMuted)"#37474F" else accentHex); cv.drawRoundRect(4f,4f,w-4f,h-4f,8f,8f,paint)
        paint.style = Paint.Style.FILL; tp.typeface = Typeface.DEFAULT_BOLD; tp.textSize = 18f; tp.color = Color.parseColor(accentHex); cv.drawText(chName, w/2f, 25f, tp)
        tp.typeface = Typeface.DEFAULT; tp.textSize = 12f; tp.color = Color.parseColor("#90A4AE"); tp.color = Color.parseColor("#40C4FF"); cv.drawText(rangeLabel + " ▾", w/2f, 41f, tp)
        val bw = (w - 28f) / 3f; val by1 = 48f; val by2 = 72f; tp.typeface = Typeface.DEFAULT_BOLD; tp.textSize = 12f
        paint.color = Color.parseColor(if(ph)"#FF6D00" else "#1E2631"); cv.drawRoundRect(10f,by1,10f+bw,by2,4f,4f,paint)
        tp.color = Color.WHITE; cv.drawText(if(ph)"180°" else "0°", 10f+bw/2f, by2-7f, tp)
        paint.color = Color.parseColor(if(dly>0)"#0288D1" else "#1E2631"); cv.drawRoundRect(14f+bw,by1,14f+bw*2f,by2,4f,4f,paint)
        cv.drawText("${dly}ms", 14f+bw*1.5f, by2-7f, tp)
        paint.color = Color.parseColor(if(limOn)"#00C853" else "#1E2631"); cv.drawRoundRect(18f+bw*2f,by1,w-10f,by2,4f,4f,paint)
        cv.drawText("LIM", 18f+bw*2.5f, by2-7f, tp)
        paint.color = Color.parseColor(if(isMuted)"#D50000" else "#1E2631"); cv.drawRoundRect(12f,78f,w-12f,102f,5f,5f,paint)
        tp.textSize = 14f; cv.drawText(if(isMuted)"MUTED" else "ACTIVE", w/2f, 95f, tp)
        val tTop = 114f; val tBot = h - 38f; val tH = tBot - tTop; val fx = w * 0.36f; val mx = w * 0.68f
        paint.color = Color.parseColor("#080A0E"); cv.drawRoundRect(fx-5f,tTop,fx+5f,tBot,3f,3f,paint)
        val cy = tTop + ((15f - gainDb) / 30f) * tH
        paint.color = Color.parseColor("#546E7A"); cv.drawRoundRect(fx-18f,cy-10f,fx+18f,cy+10f,4f,4f,paint)
        paint.color = Color.parseColor(accentHex); cv.drawRect(fx-16f,cy-2f,fx+16f,cy+2f,paint)
        val segs = 14; val sh = tH / segs; val act = if(isMuted) 0 else (meterLevel * segs).toInt()
        for (i in 0 until segs) {
            paint.color = if(i < act) (if(i<9) Color.parseColor("#00E676") else if(i<12) Color.parseColor("#FFEA00") else Color.parseColor("#FF1744")) else Color.parseColor("#1D242E")
            cv.drawRoundRect(mx-9f, tBot-(i+1)*sh+2f, mx+9f, tBot-i*sh-2f, 2f, 2f, paint)
        }
        tp.textSize = 16f; tp.color = if(isMuted) Color.parseColor("#FF5252") else Color.parseColor("#00E676")
        cv.drawText(if(isMuted)"MUTE" else "${if(gainDb>0)"+" else ""}${gainDb.toInt()} dB", w/2f, h-12f, tp)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        if (e.action == MotionEvent.ACTION_DOWN && e.y in 28f..45f) { rngIdx = (rngIdx + 1) % freqPresets.size; onStateChange(gainDb, isMuted, dly, ph, limOn); invalidate(); return true }
        if (e.action == MotionEvent.ACTION_DOWN && e.y in 44f..76f) {
            val th = width / 3f; when { e.x < th -> ph = !ph; e.x < th*2f -> dly = (dly + 2) % 22; else -> limOn = !limOn }
            onStateChange(gainDb, isMuted, dly, ph, limOn); invalidate(); return true
        }
        if (e.action == MotionEvent.ACTION_DOWN && e.y in 77f..106f) { isMuted = !isMuted; onStateChange(gainDb, isMuted, dly, ph, limOn); invalidate(); return true }
        if (e.y > 108f && (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE)) {
            gainDb = ((1f - ((e.y - 114f) / (height - 152f)).coerceIn(0f, 1f)) * 30f - 15f).roundToInt().toFloat()
            onStateChange(gainDb, isMuted, dly, ph, limOn); invalidate()
        }
        return true
    }
}

class SignalRouteView(context: Context) : View(context) {
    var isDspOn = true; var outputDevice = "Phone speaker"; var isBt = false; var isWired = false
    private val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.5f }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 3f }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        boxPaint.color = Color.parseColor("#0D1117"); canvas.drawRoundRect(6f, 6f, w - 6f, h - 6f, 10f, 10f, boxPaint)
        val midY = h * 0.36f; val boxW = w * 0.25f; val boxH = h * 0.28f; val xCenters = floatArrayOf(w * 0.18f, w * 0.50f, w * 0.82f)
        val titles = arrayOf("SOURCE APP", "SOUND ENGINE", "AUDIO OUTPUT")
        val subs = arrayOf("Global Audio Mix", if (isDspOn) "DSP active" else "Bypassed", outputDevice)

        linePaint.color = if (isDspOn) Color.parseColor("#00E676") else Color.parseColor("#546E7A")
        canvas.drawLine(xCenters[0] + boxW / 2, midY, xCenters[1] - boxW / 2, midY, linePaint)
        canvas.drawLine(xCenters[1] + boxW / 2, midY, xCenters[2] - boxW / 2, midY, linePaint)

        for (i in 0..2) {
            val rect = RectF(xCenters[i] - boxW / 2, midY - boxH / 2, xCenters[i] + boxW / 2, midY + boxH / 2)
            boxPaint.color = Color.parseColor("#161C24"); canvas.drawRoundRect(rect, 8f, 8f, boxPaint)
            strokePaint.color = if (i == 1 && isDspOn) Color.parseColor("#00E676") else Color.parseColor("#37474F"); canvas.drawRoundRect(rect, 8f, 8f, strokePaint)
            textPaint.textSize = 15f; textPaint.color = Color.parseColor("#90A4AE"); canvas.drawText(titles[i], xCenters[i], rect.top + 24f, textPaint)
            textPaint.textSize = 20f; textPaint.color = if (i == 1 && isDspOn) Color.parseColor("#00E676") else Color.parseColor("#ECEFF1"); canvas.drawText(subs[i], xCenters[i], rect.bottom - 20f, textPaint)
        }

        val botY = h * 0.78f; val cardW = w * 0.28f; val cardH = h * 0.22f
        val cardTitles = arrayOf("Bluetooth connected", "Wired / USB connected", "Reported output")
        val cardVals = arrayOf(if (isBt) "Connected" else "No device", if (isWired) "Connected" else "No wired device", outputDevice)
        val cardColors = arrayOf("#29B6F6", "#FFA726", "#00E676")

        for (i in 0..2) {
            val rect = RectF(xCenters[i] - cardW / 2, botY - cardH / 2, xCenters[i] + cardW / 2, botY + cardH / 2)
            boxPaint.color = Color.parseColor("#12171F"); canvas.drawRoundRect(rect, 6f, 6f, boxPaint)
            strokePaint.color = Color.parseColor(cardColors[i]); canvas.drawRoundRect(rect, 6f, 6f, strokePaint)
            textPaint.textAlign = Paint.Align.LEFT; textPaint.textSize = 15f; textPaint.color = Color.parseColor(cardColors[i]); canvas.drawText(cardTitles[i], rect.left + 12f, rect.top + 22f, textPaint)
            textPaint.textSize = 18f; textPaint.color = Color.parseColor("#ECEFF1"); canvas.drawText(cardVals[i], rect.left + 12f, rect.bottom - 14f, textPaint)
            textPaint.textAlign = Paint.Align.CENTER
        }
    }
}

class MixerChannelStripView(c: Context, val title: String, val accentHex: String = "#00E5FF", val onStateChange: (Float, Boolean, Boolean) -> Unit) : View(c) {
    var faderDb = 0f; var isMuted = false; var isSolo = false; var meterLevel = 0f
    private val paint = Paint(1); private val tp = Paint(1).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        paint.style = Paint.Style.FILL; paint.color = Color.parseColor("#131820"); cv.drawRoundRect(4f,4f,w-4f,h-4f,8f,8f,paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 2f; paint.color = Color.parseColor(if(isSolo)"#FFD54F" else if(isMuted)"#37474F" else accentHex); cv.drawRoundRect(4f,4f,w-4f,h-4f,8f,8f,paint)
        paint.style = Paint.Style.FILL; tp.textSize = 16f; tp.color = Color.parseColor(accentHex); cv.drawText(title, w/2f, 24f, tp)
        val bw = (w - 24f) / 2f
        paint.color = Color.parseColor(if(isMuted)"#D50000" else "#1E2631"); cv.drawRoundRect(10f,34f,10f+bw,62f,4f,4f,paint)
        tp.textSize = 14f; tp.color = Color.WHITE; cv.drawText("M", 10f+bw/2f, 54f, tp)
        paint.color = Color.parseColor(if(isSolo)"#FFB300" else "#1E2631"); cv.drawRoundRect(14f+bw,34f,w-10f,62f,4f,4f,paint)
        tp.color = if(isSolo) Color.BLACK else Color.WHITE; cv.drawText("S", 14f+bw+bw/2f, 54f, tp)
        val tTop = 76f; val tBot = h - 34f; val tH = tBot - tTop; val fx = w * 0.36f; val mx = w * 0.70f
        paint.color = Color.parseColor("#080A0E"); cv.drawRoundRect(fx-4f,tTop,fx+4f,tBot,3f,3f,paint)
        val cy = tTop + ((15f - faderDb) / 30f) * tH
        paint.color = Color.parseColor("#546E7A"); cv.drawRoundRect(fx-16f,cy-10f,fx+16f,cy+10f,4f,4f,paint)
        paint.color = Color.parseColor(if(isMuted)"#FF5252" else accentHex); cv.drawRect(fx-14f,cy-2f,fx+14f,cy+2f,paint)
        val segs = 14; val sh = tH / segs; val act = if(isMuted) 0 else (meterLevel * segs).toInt()
        for (i in 0 until segs) {
            paint.color = if(i < act) (if(i<9) Color.parseColor("#00E676") else if(i<12) Color.parseColor("#FFEA00") else Color.parseColor("#FF1744")) else Color.parseColor("#1D242E")
            cv.drawRoundRect(mx-8f, tBot-(i+1)*sh+2f, mx+8f, tBot-i*sh-2f, 2f, 2f, paint)
        }
        tp.textSize = 15f; tp.color = if(isMuted) Color.parseColor("#FF5252") else Color.parseColor("#00E676")
        cv.drawText(if(isMuted)"MUTE" else "${if(faderDb>0)"+" else ""}${faderDb.toInt()}dB", w/2f, h-10f, tp)
    }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        if (e.action == MotionEvent.ACTION_DOWN && e.y in 30f..68f) { if(e.x < width/2f) isMuted = !isMuted else isSolo = !isSolo; onStateChange(faderDb, isMuted, isSolo); invalidate(); return true }
        if (e.y > 70f && (e.action == MotionEvent.ACTION_DOWN || e.action == MotionEvent.ACTION_MOVE)) { faderDb = ((1f-((e.y-76f)/(height-110f)).coerceIn(0f,1f))*30f-15f).roundToInt().toFloat(); onStateChange(faderDb, isMuted, isSolo); invalidate() }
        return true
    }
}