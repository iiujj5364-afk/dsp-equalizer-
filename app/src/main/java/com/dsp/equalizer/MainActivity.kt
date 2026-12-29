package com.dsp.equalizer

import android.graphics.Color
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import kotlin.random.Random

class MainActivity : AppCompatActivity() {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var bassBoost: BassBoost? = null
    private val sliders = mutableListOf<SeekBar>()
    private val vuBars = mutableListOf<View>()
    private val handler = Handler(Looper.getMainLooper())
    private var isEngineOn = true

    private val bandFrequencies = floatArrayOf(
        25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f, 200f,
        250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f, 2000f,
        2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
    )
    private val bandLabels = arrayOf(
        "25", "31", "40", "50", "63", "80", "100", "125", "160", "200",
        "250", "315", "400", "500", "630", "800", "1K", "1.2K", "1.6K", "2K",
        "2.5K", "3.1K", "4K", "5K", "6.3K", "8K", "10K", "12.5K", "16K", "20K"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        initAudioEngine()
        setupVuMeter()
        setup30BandEqualizer()
        setupControlsAndPresets()
        startVuAnimation()
    }
    private fun initAudioEngine() {
        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                1, true, 30, false, 0, true, 30, true
            ).build()
            dynamicsProcessing = DynamicsProcessing(0, 0, config).apply {
                enabled = true
                for (i in bandFrequencies.indices) {
                    setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], 0f))
                }
                setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 50f, 4f, -1.5f, 0f))
            }
            bassBoost = BassBoost(0, 0).apply { enabled = true; setStrength(400) }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun setupVuMeter() {
        val vuContainer = findViewById<LinearLayout>(R.id.vuMeterContainer)
        for (i in 0 until 24) {
            val bar = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(2, 1, 2, 1) }
                setBackgroundColor(Color.parseColor("#1C222B"))
            }
            vuBars.add(bar); vuContainer.addView(bar)
        }
    }

    private fun startVuAnimation() {
        handler.post(object : Runnable {
            override fun run() {
                if (isEngineOn) {
                    val bassGain = (sliders.getOrNull(2)?.progress ?: 15) - 10
                    val baseLevel = (10 + bassGain / 2 + Random.nextInt(-4, 7)).coerceIn(2, 24)
                    for (i in vuBars.indices) {
                        if (i < baseLevel) {
                            val color = when { i < 15 -> "#00E676"; i < 20 -> "#FFEA00"; else -> "#FF1744" }
                            vuBars[i].setBackgroundColor(Color.parseColor(color))
                        } else { vuBars[i].setBackgroundColor(Color.parseColor("#1C222B")) }
                    }
                } else { vuBars.forEach { it.setBackgroundColor(Color.parseColor("#1C222B")) } }
                handler.postDelayed(this, 90)
            }
        })
    }
    private fun setup30BandEqualizer() {
        val container = findViewById<LinearLayout>(R.id.eqContainer)
        for (i in bandLabels.indices) {
            val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; layoutParams = LinearLayout.LayoutParams(62, LinearLayout.LayoutParams.MATCH_PARENT) }
            val dbText = TextView(this).apply { text = "0"; setTextColor(Color.parseColor("#00E676")); textSize = 9f; gravity = Gravity.CENTER }
            val slider = SeekBar(this).apply {
                max = 30; progress = 15; rotation = 270f
                layoutParams = LinearLayout.LayoutParams(195, 52).apply { topMargin = 58; bottomMargin = 58 }
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        val gainDb = (progress - 15).toFloat()
                        dbText.text = if (gainDb > 0) "+${gainDb.toInt()}" else "${gainDb.toInt()}"
                        try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], gainDb)) } catch (_: Exception) {}
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            val freqText = TextView(this).apply { text = bandLabels[i]; setTextColor(Color.parseColor("#B0BEC5")); textSize = 9f; gravity = Gravity.CENTER }
            sliders.add(slider); col.addView(dbText); col.addView(slider); col.addView(freqText); container.addView(col)
        }
    }

    private fun applyPreset(gains: IntArray, bassStrength: Int) {
        for (i in sliders.indices) { sliders[i].progress = gains.getOrElse(i) { 0 }.coerceIn(-15, 15) + 15 }
        findViewById<SeekBar>(R.id.seekBass).progress = bassStrength
    }

    private fun setupControlsAndPresets() {
        findViewById<SwitchCompat>(R.id.switchPower).setOnCheckedChangeListener { _, isChecked -> isEngineOn = isChecked; dynamicsProcessing?.enabled = isChecked; bassBoost?.enabled = isChecked }
        val txtBass = findViewById<TextView>(R.id.txtBassVal)
        findViewById<SeekBar>(R.id.seekBass).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) { txtBass.text = "SUB BASS: ${progress / 10}%"; try { bassBoost?.setStrength(progress.toShort()) } catch (_: Exception) {} }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        val txtPreamp = findViewById<TextView>(R.id.txtPreampVal)
        findViewById<SeekBar>(R.id.seekPreamp).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) { val gain = progress - 15; txtPreamp.text = "PRE-AMP: ${if (gain > 0) "+$gain" else "$gain"}dB"; try { dynamicsProcessing?.setInputGainAllChannelsTo(gain.toFloat()) } catch (_: Exception) {} }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        findViewById<SwitchCompat>(R.id.switchLimiter).setOnCheckedChangeListener { _, isChecked -> try { dynamicsProcessing?.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, isChecked, 0, 1f, 50f, 4f, -1.5f, 0f)) } catch (_: Exception) {} }
        findViewById<Button>(R.id.btnFlat).setOnClickListener { applyPreset(IntArray(30) { 0 }, 0) }
        findViewById<Button>(R.id.btnHoreg).setOnClickListener { applyPreset(intArrayOf(8,10,11,10,9,7,5,3,1,-1,-2,-2,-1,0,1,2,3,4,5,6,6,7,7,8,8,7,6,5,4,3), 650) }
        findViewById<Button>(R.id.btnKoplo).setOnClickListener { applyPreset(intArrayOf(5,6,7,8,7,5,3,1,0,-1,0,1,2,3,4,4,3,2,2,3,4,5,5,6,6,5,4,3,2,2), 450) }
        findViewById<Button>(R.id.btnVocal).setOnClickListener { applyPreset(intArrayOf(-4,-3,-2,-1,0,0,0,1,2,3,4,5,6,6,6,5,5,4,4,3,3,4,4,5,4,3,2,1,0,0), 200) }
    }

    override fun onDestroy() { super.onDestroy(); handler.removeCallbacksAndMessages(null); dynamicsProcessing?.release(); bassBoost?.release() }
}
