package com.dsp.equalizer

import android.graphics.Color
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat

class MainActivity : AppCompatActivity() {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var bassBoost: BassBoost? = null
    private val bandFrequencies = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    private val bandLabels = arrayOf("31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        initAudioEngine()
        setupEqualizerUI()
        setupControls()
    }

    private fun initAudioEngine() {
        try {
            val config = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                1, true, 10, false, 0, true, 10, true
            ).build()
            dynamicsProcessing = DynamicsProcessing(0, 0, config).apply {
                enabled = true
                for (i in bandFrequencies.indices) {
                    setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], 0f))
                }
            }
            bassBoost = BassBoost(0, 0).apply {
                enabled = true
                setStrength(300)
            }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun setupEqualizerUI() {
        val container = findViewById<LinearLayout>(R.id.eqContainer)
        for (i in bandLabels.indices) {
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            }
            val dbText = TextView(this).apply {
                text = "0dB"
                setTextColor(Color.parseColor("#00E676"))
                textSize = 10f
                gravity = Gravity.CENTER
            }
            val slider = SeekBar(this).apply {
                max = 30
                progress = 15
                rotation = 270f
                layoutParams = LinearLayout.LayoutParams(200, 70).apply { topMargin = 60; bottomMargin = 60 }
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                        val gainDb = (progress - 15).toFloat()
                        dbText.text = "${gainDb.toInt()}dB"
                        try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], gainDb)) } catch (_: Exception) {}
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            val freqText = TextView(this).apply {
                text = bandLabels[i]
                setTextColor(Color.LTGRAY)
                textSize = 11f
                gravity = Gravity.CENTER
            }
            col.addView(dbText); col.addView(slider); col.addView(freqText); container.addView(col)
        }
    }

    private fun setupControls() {
        findViewById<SwitchCompat>(R.id.switchPower).setOnCheckedChangeListener { _, isChecked ->
            dynamicsProcessing?.enabled = isChecked
            bassBoost?.enabled = isChecked
        }
        findViewById<SeekBar>(R.id.seekBass).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                try { bassBoost?.setStrength(progress.toShort()) } catch (_: Exception) {}
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        findViewById<SeekBar>(R.id.seekPreamp).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                try { dynamicsProcessing?.setInputGainAllChannelsTo((progress - 15).toFloat()) } catch (_: Exception) {}
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
    }

    override fun onDestroy() { super.onDestroy(); dynamicsProcessing?.release(); bassBoost?.release() }
}
