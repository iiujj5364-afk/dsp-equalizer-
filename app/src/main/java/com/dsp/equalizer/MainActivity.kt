package com.dsp.equalizer

import android.graphics.Color
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import kotlin.random.Random

class MainActivity : AppCompatActivity() {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var bassBoost: BassBoost? = null
    private val faderViews = mutableListOf<StudioFaderView>()
    private lateinit var vuLeft: SideVuChannelView
    private lateinit var vuRight: SideVuChannelView
    private lateinit var spectrumView: LiveSpectrumView
    private val handler = Handler(Looper.getMainLooper())
    private var isEngineOn = true

    private val bandFrequencies = floatArrayOf(
        20f, 31f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f,
        250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f, 2000f,
        2500f, 3200f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
    )
    private val bandLabels = arrayOf(
        "20", "31", "40", "50", "63", "80", "100", "125", "160", "200",
        "250", "315", "400", "500", "630", "800", "1k", "1.3k", "1.6k", "2k",
        "2.5k", "3.2k", "4k", "5k", "6.3k", "8k", "10k", "12.5k", "16k", "20k"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        initAudioEngine()
        buildConsoleUI()
        setupTabsAndPresets()
        startVisualLoop()
    }

    private fun initAudioEngine() {
        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                1, true, 30, false, 0, true, 30, true
            ).build()
            dynamicsProcessing = DynamicsProcessing(0, 0, config).apply {
                enabled = true
                for (i in bandFrequencies.indices) setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], 0f))
                setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 50f, 4f, -1.5f, 0f))
            }
            bassBoost = BassBoost(0, 0).apply { enabled = true; setStrength(400) }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun buildConsoleUI() {
        vuLeft = SideVuChannelView(this, "L VOL")
        vuRight = SideVuChannelView(this, "R VOL")
        findViewById<FrameLayout>(R.id.vuLeftHolder).addView(vuLeft)
        findViewById<FrameLayout>(R.id.vuRightHolder).addView(vuRight)

        spectrumView = LiveSpectrumView(this)
        findViewById<FrameLayout>(R.id.spectrumHolder).addView(spectrumView)

        val rack = findViewById<LinearLayout>(R.id.eqRackContainer)
        for (i in bandLabels.indices) {
            val fader = StudioFaderView(this, bandLabels[i]) { db ->
                try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], db)) } catch (_: Exception) {}
            }
            fader.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            faderViews.add(fader)
            rack.addView(fader)
        }

        val knobRow = findViewById<LinearLayout>(R.id.knobRowContainer)
        val knobs = listOf(
            RotaryKnobView(this, "SUBSONIC", "%", 0.30f) { v -> applyBandRange(0, 2, (v * 12).toInt()) },
            RotaryKnobView(this, "SUB BASS", "%", 0.45f) { v -> try { bassBoost?.setStrength((v * 1000).toInt().toShort()) } catch (_: Exception) {} },
            RotaryKnobView(this, "WIDENER", "%", 0.25f) { v -> applyBandRange(22, 27, (v * 8).toInt()) },
            RotaryKnobView(this, "TUBE DRIVE", "%", 0.50f) { v -> try { dynamicsProcessing?.setInputGainAllChannelsTo((v * 20f) - 10f) } catch (_: Exception) {} },
            RotaryKnobView(this, "BASS CTRL", "%", 0.40f) { v -> applyBandRange(3, 6, (v * 10).toInt()) },
            RotaryKnobView(this, "LIMITER", "%", 0.80f) { v -> try { dynamicsProcessing?.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, v > 0.1f, 0, 1f, 50f, 4f, -6f + (v * 5f), 0f)) } catch (_: Exception) {} }
        )
        knobs.forEach { k ->
            k.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(3, 2, 3, 2) }
            knobRow.addView(k)
        }
    }

    private fun applyBandRange(startIdx: Int, endIdx: Int, dbVal: Int) {
        for (i in startIdx..endIdx) {
            if (i in faderViews.indices) {
                faderViews[i].valueDb = dbVal.toFloat()
                faderViews[i].invalidate()
                try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], dbVal.toFloat())) } catch (_: Exception) {}
            }
        }
    }

    private fun applyFullPreset(gains: IntArray, bassStrength: Short) {
        for (i in faderViews.indices) {
            val g = gains.getOrElse(i) { 0 }.toFloat()
            faderViews[i].valueDb = g
            faderViews[i].invalidate()
            try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], g)) } catch (_: Exception) {}
        }
        try { bassBoost?.setStrength(bassStrength) } catch (_: Exception) {}
    }

    private fun setupTabsAndPresets() {
        val pageEq = findViewById<View>(R.id.pageEq)
        val pageFx = findViewById<View>(R.id.pageFx)
        val pagePresets = findViewById<View>(R.id.pagePresets)
        val tabEq = findViewById<Button>(R.id.tabEq)
        val tabFx = findViewById<Button>(R.id.tabFx)
        val tabPresets = findViewById<Button>(R.id.tabPresets)

        fun selectTab(active: Button, page: View) {
            listOf(pageEq, pageFx, pagePresets).forEach { it.visibility = View.GONE }
            listOf(tabEq, tabFx, tabPresets).forEach { it.setTextColor(Color.parseColor("#90A4AE")) }
            page.visibility = View.VISIBLE
            active.setTextColor(Color.parseColor("#FF5252"))
        }

        tabEq.setOnClickListener { selectTab(tabEq, pageEq) }
        tabFx.setOnClickListener { selectTab(tabFx, pageFx) }
        tabPresets.setOnClickListener { selectTab(tabPresets, pagePresets) }

        val btnPower = findViewById<Button>(R.id.btnPower)
        val txtStatus = findViewById<TextView>(R.id.txtDspStatus)
        btnPower.setOnClickListener {
            isEngineOn = !isEngineOn
            dynamicsProcessing?.enabled = isEngineOn
            bassBoost?.enabled = isEngineOn
            btnPower.text = if (isEngineOn) "● DSP ON" else "○ DSP OFF"
            btnPower.setTextColor(if (isEngineOn) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
            txtStatus.text = if (isEngineOn) "ACTIVE" else "BYPASS"
            txtStatus.setTextColor(if (isEngineOn) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
        }

        findViewById<Button>(R.id.btnFlat).setOnClickListener { applyFullPreset(IntArray(30) { 0 }, 0); selectTab(tabEq, pageEq) }
        findViewById<Button>(R.id.btnHoreg).setOnClickListener { applyFullPreset(intArrayOf(8,10,11,10,9,7,5,3,1,-1,-2,-2,-1,0,1,2,3,4,5,6,6,7,7,8,8,7,6,5,4,3), 650); selectTab(tabEq, pageEq) }
        findViewById<Button>(R.id.btnKoplo).setOnClickListener { applyFullPreset(intArrayOf(5,6,7,8,7,5,3,1,0,-1,0,1,2,3,4,4,3,2,2,3,4,5,5,6,6,5,4,3,2,2), 450); selectTab(tabEq, pageEq) }
        findViewById<Button>(R.id.btnVocal).setOnClickListener { applyFullPreset(intArrayOf(-4,-3,-2,-1,0,0,0,1,2,3,4,5,6,6,6,5,5,4,4,3,3,4,4,5,4,3,2,1,0,0), 200); selectTab(tabEq, pageEq) }
    }

    private fun startVisualLoop() {
        handler.post(object : Runnable {
            override fun run() {
                if (isEngineOn) {
                    val bassFactor = ((faderViews.getOrNull(2)?.valueDb ?: 0f) + 15f) / 30f
                    vuLeft.level = (0.35f + bassFactor * 0.45f + Random.nextFloat() * 0.25f).coerceIn(0.1f, 1f)
                    vuRight.level = (0.35f + bassFactor * 0.45f + Random.nextFloat() * 0.25f).coerceIn(0.1f, 1f)
                    for (i in spectrumView.levels.indices) {
                        val bandBoost = ((faderViews.getOrNull(i.coerceAtMost(29))?.valueDb ?: 0f) + 15f) / 30f
                        spectrumView.levels[i] = (0.15f + bandBoost * 0.55f + Random.nextFloat() * 0.3f).coerceIn(0.05f, 0.98f)
                    }
                } else {
                    vuLeft.level = 0f; vuRight.level = 0f
                    for (i in spectrumView.levels.indices) spectrumView.levels[i] = 0.03f
                }
                vuLeft.invalidate(); vuRight.invalidate(); spectrumView.invalidate()
                handler.postDelayed(this, 85)
            }
        })
    }

    override fun onDestroy() { super.onDestroy(); handler.removeCallbacksAndMessages(null); dynamicsProcessing?.release(); bassBoost?.release() }
}
