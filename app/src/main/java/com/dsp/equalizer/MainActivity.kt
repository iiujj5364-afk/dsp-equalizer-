package com.dsp.equalizer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Visualizer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.random.Random

class MainActivity : AppCompatActivity() {
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var bassBoost: BassBoost? = null
    private var visualizer: Visualizer? = null
    private val faderViews = mutableListOf<StudioFaderView>(); private val mixerViews = mutableListOf<MixerChannelStripView>()
    private val dlmsViews = mutableListOf<DlmsChannelView>()
    private lateinit var vuLeft: SideVuChannelView
    private lateinit var vuRight: SideVuChannelView
    private lateinit var xoverCurve: XoverCurveView
    private lateinit var rtaView: RtaAnalyzerView
    private lateinit var signalView: SignalRouteView
    private val handler = Handler(Looper.getMainLooper())
    private var isEngineOn = true
    private var isXoverActive = true
    private var latestFft: ByteArray? = null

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
        setupTabsAndControls()
        checkRtaPermission()
        startVisualLoop()
    }

    private fun checkRtaPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) initVisualizer()
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) initVisualizer()
    }

    private fun initVisualizer() {
        try {
            visualizer?.release()
            visualizer = Visualizer(0).apply {
                captureSize = Visualizer.getCaptureSizeRange()[1]
                setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, rate: Int) {}
                    override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) { latestFft = fft }
                }, Visualizer.getMaxCaptureRate() / 2, false, true)
                enabled = true
            }
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun initAudioEngine() {
        try {
            val config = DynamicsProcessing.Config.Builder(DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION, 2, true, 30, true, 3, true, 30, true).build()
            dynamicsProcessing = DynamicsProcessing(0, 0, config).apply {
                enabled = true
                for (i in bandFrequencies.indices) setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], 0f))
                setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, true, 0, 1f, 50f, 4f, -1.5f, 0f))
            }
            bassBoost = BassBoost(0, 0).apply { enabled = true; setStrength(650) }; try { LoudnessEnhancer(0).apply { enabled = true; setTargetGain(350) } } catch (_: Exception) {}
        } catch (e: Exception) { e.printStackTrace() }
    }

    private fun applyXoverCurve() { updateMasterDspChain() }
    private fun updateAudioRouteInfo() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        var bt = false; var wired = false; var activeName = "Phone speaker"
        for (d in am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            when (d.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> { bt = true; activeName = d.productName?.toString() ?: "Bluetooth Audio" }
                AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_DEVICE -> { wired = true; activeName = "Wired / USB Headset" }
            }
        }
        signalView.isDspOn = isEngineOn; signalView.isBt = bt; signalView.isWired = wired; signalView.outputDevice = activeName; signalView.invalidate()
    }
    private fun buildConsoleUI() {
        vuLeft = SideVuChannelView(this, "L VOL"); vuRight = SideVuChannelView(this, "R VOL")
        findViewById<FrameLayout>(R.id.vuLeftHolder).addView(vuLeft)
        findViewById<FrameLayout>(R.id.vuRightHolder).addView(vuRight)

        val rack = findViewById<LinearLayout>(R.id.eqRackContainer)
        for (i in bandLabels.indices) {
            val fader = StudioFaderView(this, bandLabels[i]) { db ->
                try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], db)) } catch (_: Exception) {}
            }
            fader.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
            faderViews.add(fader); rack.addView(fader)
        }

        val mBox = findViewById<LinearLayout>(R.id.pageMixer); listOf("SUB" to "#FF5252","LOW" to "#FFAB00","MID" to "#00E676","HIGH" to "#00E5FF","AUX" to "#B388FF","MASTER" to "#FF4081").forEach { (l,c) -> val s = MixerChannelStripView(this,l,c) { _,_,_ -> syncMixer() }; s.layoutParams = LinearLayout.LayoutParams(0,-1,1f); mixerViews.add(s); mBox.addView(s) }; val initC = intArrayOf(8,10,11,10,8,6,4,1,-2,-3,-2,0,1,2,3,3,4,4,5,5,6,6,7,7,6,5,5,4,3,3); for (i in 0..29) { faderViews[i].valueDb = initC[i].toFloat(); faderViews[i].invalidate(); try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, bandFrequencies[i], initC[i].toFloat())) } catch (_: Exception) {} }; val dlmsBox = findViewById<LinearLayout>(R.id.pageDlms)
        listOf(
            Triple("CH 1 • SUB", listOf("20Hz - 63Hz" to (0..4), "20Hz - 80Hz" to (0..5), "20Hz - 100Hz" to (0..6), "20Hz - 125Hz" to (0..7)), "#FF5252"),
            Triple("CH 2 • LOW", listOf("80Hz - 200Hz" to (5..9), "100Hz - 250Hz" to (6..10), "125Hz - 315Hz" to (7..11), "160Hz - 400Hz" to (8..12)), "#FFAB00"),
            Triple("CH 3 • MID", listOf("250Hz - 2kHz" to (10..19), "315Hz - 2.5kHz" to (11..20), "400Hz - 3.2kHz" to (12..21), "500Hz - 4kHz" to (13..22)), "#00E676"),
            Triple("CH 4 • HIGH", listOf("2.5kHz - 20kHz" to (20..29), "3.2kHz - 20kHz" to (21..29), "4kHz - 20kHz" to (22..29), "5kHz - 20kHz" to (23..29)), "#00E5FF")
        ).forEach { meta ->
            val ch = DlmsChannelView(this, meta.first, meta.second, meta.third) { _, _, dly, _, lim -> try { dynamicsProcessing?.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, lim, 0, 1f + dly.toFloat(), 50f, if (lim) 6f else 1f, if (lim) -1.5f else 0f, 0f)) } catch (_: Exception) {}; updateMasterDspChain() }
            ch.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(4, 2, 4, 2) }
            dlmsViews.add(ch); dlmsBox.addView(ch)
        }

        xoverCurve = XoverCurveView(this)
        findViewById<FrameLayout>(R.id.xoverCurveHolder).addView(xoverCurve)
        val xKnobs = findViewById<LinearLayout>(R.id.xoverKnobsHolder)
        val knobHpf = RotaryKnobView(this, "HPF CUT", " Hz", 0.22f, false, 15f, 60f) { p -> xoverCurve.hpfHz = 15f + p * 45f; xoverCurve.invalidate(); applyXoverCurve() }; val knobLowEnd = RotaryKnobView(this, "LOW END", " dB", 0.40f, true, 0f, 12f) { p -> xoverCurve.lowEndDb = p * 12f; xoverCurve.invalidate(); applyXoverCurve() }
        val knobCutoff = RotaryKnobView(this, "CUTOFF", " Hz", 0.25f, true, 30f, 230f) { p -> xoverCurve.cutoffHz = 30f + p * 200f; xoverCurve.invalidate(); applyXoverCurve() }
        listOf(knobHpf, knobLowEnd, knobCutoff).forEach { k -> k.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(3, 0, 3, 0) }; xKnobs.addView(k) }

        rtaView = RtaAnalyzerView(this); findViewById<FrameLayout>(R.id.pageRta).addView(rtaView)
        signalView = SignalRouteView(this); findViewById<FrameLayout>(R.id.pageSignal).addView(signalView); updateAudioRouteInfo()

        val knobRow = findViewById<LinearLayout>(R.id.knobRowContainer)
        listOf(
            RotaryKnobView(this, "SUBSONIC", "%", 0.30f) { v -> applyBandRange(0, 2, (v * 12).toInt()) },
            RotaryKnobView(this, "SUB BASS", "%", 0.45f) { v -> try { bassBoost?.setStrength((v * 1000).toInt().toShort()) } catch (_: Exception) {} },
            RotaryKnobView(this, "WIDENER", "%", 0.25f) { v -> applyBandRange(22, 27, (v * 8).toInt()) },
            RotaryKnobView(this, "TUBE DRIVE", "%", 0.50f) { v -> try { dynamicsProcessing?.setInputGainAllChannelsTo((v * 20f) - 10f) } catch (_: Exception) {} },
            RotaryKnobView(this, "BASS CTRL", "%", 0.40f) { v -> applyBandRange(3, 6, (v * 10).toInt()) },
            RotaryKnobView(this, "LIMITER", "%", 0.80f) { v -> try { dynamicsProcessing?.setLimiterAllChannelsTo(DynamicsProcessing.Limiter(true, v > 0.1f, 0, 1f, 50f, 4f, -6f + (v * 5f), 0f)) } catch (_: Exception) {} },
                RotaryKnobView(this, "SUB-SYNTH", "%", 0.0f) { v -> subSynthAmount = v }
        ).forEach { k -> k.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(3, 2, 3, 2) }; knobRow.addView(k) }
    }

    private fun oldSyncMixer() { val s=mixerViews.take(5).any{it.isSolo}; val r=listOf(0..4,5..10,11..20,21..29,14..24); mixerViews.getOrNull(5)?.let{m->try{dynamicsProcessing?.setInputGainAllChannelsTo(if(m.isMuted)-45f else m.faderDb)}catch(_:Exception){}}; val g=FloatArray(30){faderViews[it].valueDb}; val a=BooleanArray(30){true}; for(c in 0..4){val st=mixerViews.getOrNull(c)?:continue; val off=st.isMuted||(s&&!st.isSolo); for(b in r[c]){if(off)a[b]=false else if(a[b])g[b]=(g[b]+st.faderDb).coerceIn(-24f,18f)}}; for(i in 0..29)try{dynamicsProcessing?.setPreEqBandAllChannelsTo(i,DynamicsProcessing.EqBand(true,bandFrequencies[i],if(a[i])g[i] else -35f))}catch(_:Exception){} }
    private var compMode = 0
    @Volatile private var subSynthAmount = 0f
    private var subSynthEnv = 0f
    private var limEnabled = true
    private var limAttack = 1f
    private var limRelease = 50f
    private var limRatio = 4f
    private var limThresh = -1.5f
    private var limPostGain = 0f

    private var compCustom = false
    private var compAttack = 12f
    private var compRelease = 80f
    private var compRatio = 3f
    private var compThresh = -14f
    private var compPostGain = 2.5f

    private fun applyCustomLimiter() {
        try {
            dynamicsProcessing?.setLimiterAllChannelsTo(
                DynamicsProcessing.Limiter(true, limEnabled, 0, limAttack, limRelease, limRatio, limThresh, limPostGain)
            )
        } catch (_: Exception) {}
    }

    private fun applyCompressor(m: Int) {
        if (m == 0 && !compCustom) {
            val cuts = floatArrayOf(250f, 4000f, 20000f)
            for (b in 0..2) try { dynamicsProcessing?.setMbcBandAllChannelsTo(b, DynamicsProcessing.MbcBand(false, cuts[b], 12f, 80f, 1f, 0f, 6f, -35f, 1.5f, 0f, 0f)) } catch (_: Exception) {}
            return
        }
        if (!compCustom && m > 0) {
            compRatio = when(m){1->2.5f; 2->4f; 3->7f; else->1f}
            compThresh = when(m){1->-12f; 2->-16f; 3->-22f; else->0f}
            compPostGain = when(m){1->2f; 2->3.5f; 3->5f; else->0f}
            compAttack = 12f
            compRelease = 80f
        }
        val on = (m > 0) || compCustom
        val cuts = floatArrayOf(250f, 4000f, 20000f)
        for (b in 0..2) try { dynamicsProcessing?.setMbcBandAllChannelsTo(b, DynamicsProcessing.MbcBand(on, cuts[b], compAttack, compRelease, compRatio, compThresh, 6f, -35f, 1.5f, 0f, compPostGain)) } catch (_: Exception) {}
    }
    private fun updateMasterDspChain() {
        val solo = mixerViews.take(5).any { it.isSolo }
        val mxRng = listOf(0..4, 5..10, 11..20, 21..29, 14..24)
        val dlRng = dlmsViews.map { it.activeRange }
        mixerViews.getOrNull(5)?.let { m -> try { dynamicsProcessing?.setInputGainAllChannelsTo(if (m.isMuted) -45f else m.faderDb) } catch (_: Exception) {} }
        val cut = xoverCurve.cutoffHz; val hpf = xoverCurve.hpfHz; val xGain = if (isXoverActive) xoverCurve.lowEndDb else 0f
        for (i in 0..29) {
            val f = bandFrequencies[i]
            val xoDb = if (!isXoverActive) 0f else when { hpf > 16f && f < hpf * 0.8f -> -12f; hpf > 16f && f < hpf -> -4f; f <= cut -> xGain; f <= cut * 1.45f -> xGain * 0.35f; else -> 0f }
            val dl = dlmsViews.getOrNull(dlRng.indexOfFirst { i in it })
            var mxDb = 0f; var mxOff = false
            for (c in 0..4) { if (i in mxRng[c]) { val st = mixerViews.getOrNull(c); if (st != null) { if (st.isMuted || (solo && !st.isSolo)) mxOff = true else mxDb += st.faderDb } } }
            val finalDb = if (dl?.isMuted == true || mxOff) -35f else (faderViews[i].valueDb + xoDb + ((dl?.gainDb ?: 0f) + if (dl?.ph == true) -3f else 0f) + mxDb).coerceIn(-24f, 18f)
            try { dynamicsProcessing?.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, f, finalDb)) } catch (_: Exception) {}
        }
    }
    private fun syncMixer() { updateMasterDspChain() }
    private fun applyBandRange(s: Int, e: Int, db: Int) {
        for (i in s..e) { faderViews[i].valueDb = db.toFloat(); faderViews[i].invalidate() }
        updateMasterDspChain()
    }
    private fun applyFullPreset(gains: IntArray, bass: Short) {
        for (i in faderViews.indices) { val g = gains.getOrElse(i) { 0 }.toFloat(); faderViews[i].valueDb = g; faderViews[i].invalidate() }
        updateMasterDspChain()
        try { bassBoost?.setStrength(bass) } catch (_: Exception) {}
    }
    private fun setupTabsAndControls() {
        val pages = listOf<View>(findViewById(R.id.pageEq), findViewById(R.id.pageMixer), findViewById(R.id.pageDlms), findViewById(R.id.pageXover), findViewById(R.id.pageRta), findViewById(R.id.pageCon), findViewById(R.id.pageSignal))
        val tabs = listOf<Button>(findViewById(R.id.tabEq), findViewById(R.id.tabMixer), findViewById(R.id.tabDlms), findViewById(R.id.tabXover), findViewById(R.id.tabRta), findViewById(R.id.tabCon), findViewById(R.id.tabSignal))

        tabs[0].setOnLongClickListener { val lk = !(faderViews.firstOrNull()?.isLocked ?: false); faderViews.forEach { it.isLocked = lk; it.invalidate() }; tabs[0].text = if (lk) "EQ 30 🔒" else "EQ 30"; true }
        findViewById<TextView>(R.id.txtDspStatus).setOnClickListener { faderViews.forEach { it.valueDb = 0f; it.invalidate() }; updateMasterDspChain() }
        tabs.forEachIndexed { idx, btn ->
            btn.setOnClickListener {
                pages.forEach { it.visibility = View.GONE }
                tabs.forEach { it.setTextColor(Color.parseColor("#90A4AE")) }
                pages[idx].visibility = View.VISIBLE
                btn.setTextColor(Color.parseColor("#FF5252"))
                if (idx == 6) updateAudioRouteInfo()
            }
        }

        val btnTap512 = findViewById<Button>(R.id.btnTap512)
        val btnTap1024 = findViewById<Button>(R.id.btnTap1024)
        val btnTap2048 = findViewById<Button>(R.id.btnTap2048)
        listOf(btnTap512 to 1, btnTap1024 to 2, btnTap2048 to 4).forEach { (b, order) ->
            b.setOnClickListener {
                listOf(btnTap512, btnTap1024, btnTap2048).forEach { it.setTextColor(Color.parseColor("#B0BEC5")) }
                b.setTextColor(Color.parseColor("#40C4FF"))
                xoverCurve.slopeOrder = order; xoverCurve.invalidate(); applyXoverCurve()
            }
        }

        val btnXoverBypass = findViewById<Button>(R.id.btnXoverBypass)
        btnXoverBypass.setOnClickListener {
            isXoverActive = !isXoverActive
            btnXoverBypass.text = if (isXoverActive) "ACTIVE" else "BYPASS"
            btnXoverBypass.setTextColor(Color.parseColor(if (isXoverActive) "#00E5FF" else "#FF5252"))
            if (isXoverActive) applyXoverCurve() else applyFullPreset(IntArray(30) { 0 }, 0)
        }

        val btnPower = findViewById<Button>(R.id.btnPower)
        val txtStatus = findViewById<TextView>(R.id.txtDspStatus)
        val topBar = txtStatus.parent as LinearLayout
        val btnComp = Button(this).apply { text = "COMP: OFF"; textSize = 11f; setTextColor(Color.parseColor("#90A4AE")); setBackgroundColor(Color.parseColor("#161B22")) }
        val modes = arrayOf("COMP: OFF", "COMP: SOFT", "COMP: PUNCH", "COMP: HARD")
        val cols = arrayOf("#90A4AE", "#40C4FF", "#00E676", "#FFAB00")
        btnComp.tag = "btnComp"; btnComp.setOnClickListener { compMode = (compMode + 1) % 4; btnComp.text = modes[compMode]; btnComp.setTextColor(Color.parseColor(cols[compMode])); applyCompressor(compMode) }
        topBar.addView(btnComp, LinearLayout.LayoutParams(-2, -2).apply { setMargins(8, 0, 8, 0) })
        findViewById<Button>(R.id.btnSavePreset)?.setOnClickListener { showPresetDialog(true) }
        findViewById<Button>(R.id.btnLoadPreset)?.setOnClickListener { showPresetDialog(false) }
        dlmsViews.forEach { dv -> dv.onHeaderClick = { showDlmsXoverDialog(dv) } }
        val btnGen = Button(this).apply { text = "GEN"; textSize = 11f; setTextColor(Color.parseColor("#00E676")); setBackgroundColor(Color.parseColor("#161B22")) }
        btnGen.setOnClickListener { showToneGeneratorDialog() }
        findViewById<Button>(R.id.btnGenPreset)?.setOnClickListener { showToneGeneratorDialog() }
        findViewById<Button>(R.id.btnDynPreset)?.setOnClickListener { showDynamicsDialog() }
        val needPerms = mutableListOf<String>()
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            needPerms.add(android.Manifest.permission.RECORD_AUDIO)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            needPerms.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needPerms.isNotEmpty()) {
            requestPermissions(needPerms.toTypedArray(), 202)
        }
        try {
            val svcIntent = android.content.Intent(this, DspKeepAliveService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) startForegroundService(svcIntent) else startService(svcIntent)
        } catch (_: Exception) {}
        btnPower.setOnClickListener {
            isEngineOn = !isEngineOn; dynamicsProcessing?.enabled = isEngineOn; bassBoost?.enabled = isEngineOn
            btnPower.text = if (isEngineOn) "● DSP ON" else "○ DSP OFF"
            btnPower.setTextColor(if (isEngineOn) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
            txtStatus.text = if (isEngineOn) "GLOBAL • SESSION 0 • OK" else "DSP BYPASSED"
            txtStatus.setTextColor(if (isEngineOn) Color.parseColor("#00E676") else Color.parseColor("#FF5252"))
            try {
                val svcIntent = android.content.Intent(this, DspKeepAliveService::class.java)
                if (isEngineOn) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) startForegroundService(svcIntent) else startService(svcIntent)
                } else {
                    stopService(svcIntent)
                }
            } catch (_: Exception) {}
            updateAudioRouteInfo()
        }

        findViewById<Button>(R.id.btnFlat).setOnClickListener { applyFullPreset(IntArray(30) { 0 }, 0); tabs[0].performClick() }
        findViewById<Button>(R.id.btnHoreg).setOnClickListener { applyFullPreset(intArrayOf(8,10,11,10,9,7,5,3,1,-1,-2,-2,-1,0,1,2,3,4,5,6,6,7,7,8,8,7,6,5,4,3), 650); tabs[0].performClick() }
        findViewById<Button>(R.id.btnKoplo).setOnClickListener { applyFullPreset(intArrayOf(5,6,7,8,7,5,3,1,0,-1,0,1,2,3,4,4,3,2,2,3,4,5,5,6,6,5,4,3,2,2), 450); tabs[0].performClick() }
        findViewById<Button>(R.id.btnVocal).setOnClickListener { applyFullPreset(intArrayOf(-4,-3,-2,-1,0,0,0,1,2,3,4,5,6,6,6,5,5,4,4,3,3,4,4,5,4,3,2,1,0,0), 200); tabs[0].performClick() }
    }

    private fun startVisualLoop() {
        handler.post(object : Runnable {
            override fun run() {
                val rtaFft = latestFft?.copyOf(); if (rtaFft != null) { val mOff = mixerViews.getOrNull(5)?.isMuted == true; for (b in 0 until minOf(48, rtaFft.size / 2)) { val eqIdx = (b * 29 / 47); val boost = if (mOff) 0.05f else ((faderViews[eqIdx].valueDb + 15f) / 18f).coerceIn(0.2f, 2.2f); rtaFft[b * 2] = (rtaFft[b * 2] * boost).toInt().coerceIn(-127, 127).toByte() } }; if (isEngineOn && rtaFft != null && subSynthAmount > 0.02f) {
                    var midBassEnergy = 0f
                    for (bin in 3..minOf(6, rtaFft.size / 2 - 1)) {
                        midBassEnergy += kotlin.math.abs(rtaFft[bin * 2].toInt()) / 128f
                    }
                    val targetEnv = (midBassEnergy / 3.5f).coerceIn(0f, 1f)
                    subSynthEnv = if (targetEnv > subSynthEnv) (subSynthEnv * 0.4f + targetEnv * 0.6f) else (subSynthEnv * 0.85f + targetEnv * 0.15f)
                    val synthBoostDb = subSynthEnv * subSynthAmount * 14f
                    if (synthBoostDb > 0.2f) {
                        for (b in 0..2) {
                            val baseDb = faderViews.getOrNull(b)?.valueDb ?: 0f
                            try {
                                dynamicsProcessing?.setPreEqBandAllChannelsTo(
                                    b, DynamicsProcessing.EqBand(true, bandFrequencies[b], (baseDb + synthBoostDb).coerceIn(-24f, 22f))
                                )
                            } catch (_: Exception) {}
                        }
                        for (b in 0..1) {
                            rtaFft[b * 2] = (rtaFft[b * 2] * (1f + subSynthEnv * subSynthAmount * 0.8f)).toInt().coerceIn(-127, 127).toByte()
                        }
                    }
                }
                rtaView.updateFft(if (isEngineOn) rtaFft else null)
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager; val sig = if (latestFft != null) (latestFft!!.take(16).map { kotlin.math.abs(it.toInt()) }.average() / 70.0).toFloat().coerceIn(0f, 1f) else 0f; if (isEngineOn && (am.isMusicActive || sig > 0.08f)) {
                    val bassFactor = ((faderViews.getOrNull(2)?.valueDb ?: 0f) + 15f) / 30f
                    vuLeft.level = (0.35f + bassFactor * 0.45f + sig * 0.55f).coerceIn(0.1f, 1f)
                    vuRight.level = (0.35f + bassFactor * 0.45f + sig * 0.55f).coerceIn(0.1f, 1f)
                    dlmsViews.forEach { ch -> val gNorm = (ch.gainDb + 15f) / 30f; ch.meterLevel = (0.25f + gNorm * 0.5f + sig * 0.55f).coerceIn(0.05f, 1f); ch.invalidate() }; val anyS=mixerViews.take(5).any{it.isSolo}; val mOff=mixerViews.getOrNull(5)?.isMuted==true; mixerViews.forEachIndexed{idx,st->st.meterLevel=if(mOff||st.isMuted||(idx<5&&anyS&&!st.isSolo))0f else (0.22f+((st.faderDb+15f)/30f)*0.52f+sig*0.52f).coerceIn(0.05f,1f);st.invalidate()}
                } else {
                    vuLeft.level = 0f; vuRight.level = 0f; dlmsViews.forEach { it.meterLevel = 0f; it.invalidate() }
                }
                vuLeft.invalidate(); vuRight.invalidate()
                handler.postDelayed(this, 75)
            }
        })
    }

    private fun saveState(){val sp=getSharedPreferences("dsp_prefs",MODE_PRIVATE).edit();faderViews.forEachIndexed{i,v->sp.putFloat("eq_$i",v.valueDb)};mixerViews.forEachIndexed{i,m->sp.putFloat("mx_$i",m.faderDb);sp.putBoolean("mx_m_$i",m.isMuted);sp.putBoolean("mx_s_$i",m.isSolo)};sp.apply()}
    private fun loadState(){val sp=getSharedPreferences("dsp_prefs",MODE_PRIVATE);if(!sp.contains("eq_0"))return;faderViews.forEachIndexed{i,v->v.valueDb=sp.getFloat("eq_$i",0f);v.invalidate()};mixerViews.forEachIndexed{i,m->m.faderDb=sp.getFloat("mx_$i",0f);m.isMuted=sp.getBoolean("mx_m_$i",false);m.isSolo=sp.getBoolean("mx_s_$i",false);m.invalidate()};syncMixer()}
    override fun onPause(){super.onPause();saveState()}
    override fun onDestroy() { super.onDestroy(); handler.removeCallbacksAndMessages(null); visualizer?.release(); dynamicsProcessing?.release(); bassBoost?.release() }

    private fun showPresetDialog(isSave: Boolean) {
        val sp = getSharedPreferences("dsp_presets", MODE_PRIVATE)
        val slots = Array(5) { i ->
            val slot = i + 1
            val hasData = sp.contains("slot_${slot}_eq_0")
            if (hasData) "PRESET SLOT $slot  [Tersimpan]" else "PRESET SLOT $slot  [Kosong]"
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(if (isSave) "SIMPAN PRESET KE SLOT" else "MUAT PRESET DARI SLOT")
            .setItems(slots) { _, which ->
                val slot = which + 1
                if (isSave) {
                    savePresetSlot(slot)
                } else {
                    if (!sp.contains("slot_${slot}_eq_0")) {
                        android.widget.Toast.makeText(this, "Slot $slot masih kosong!", android.widget.Toast.LENGTH_SHORT).show()
                    } else {
                        loadPresetSlot(slot)
                    }
                }
            }
            .setNegativeButton("BATAL", null)
            .show()
    }

    private fun savePresetSlot(slot: Int) {
        val ed = getSharedPreferences("dsp_presets", MODE_PRIVATE).edit()
        faderViews.forEachIndexed { i, v -> ed.putFloat("slot_${slot}_eq_$i", v.valueDb) }
        mixerViews.forEachIndexed { i, m ->
            ed.putFloat("slot_${slot}_mx_$i", m.faderDb)
            ed.putBoolean("slot_${slot}_mx_m_$i", m.isMuted)
            ed.putBoolean("slot_${slot}_mx_s_$i", m.isSolo)
        }
        dlmsViews.forEachIndexed { i, d ->
            ed.putFloat("slot_${slot}_dl_g_$i", d.gainDb)
            ed.putBoolean("slot_${slot}_dl_m_$i", d.isMuted)
            ed.putInt("slot_${slot}_dl_r_$i", d.rngIdx)
            ed.putBoolean("slot_${slot}_dl_p_$i", d.ph)
            ed.putInt("slot_${slot}_dl_d_$i", d.dly)
            ed.putBoolean("slot_${slot}_dl_l_$i", d.limOn)
        }
        try {
            val kr = findViewById<android.widget.LinearLayout>(R.id.knobRowContainer)
            for (i in 0 until kr.childCount) {
                val child = kr.getChildAt(i)
                if (child is RotaryKnobView) {
                    ed.putFloat("slot_${slot}_kb_$i", child.progress)
                }
            }
        } catch (_: Exception) {}
        try {
            ed.putBoolean("slot_${slot}_xo_act", isXoverActive)
            ed.putFloat("slot_${slot}_xo_cut", xoverCurve.cutoffHz)
            ed.putFloat("slot_${slot}_xo_hpf", xoverCurve.hpfHz)
            ed.putFloat("slot_${slot}_xo_low", xoverCurve.lowEndDb)
            ed.putInt("slot_${slot}_xo_ord", xoverCurve.slopeOrder)
        } catch (_: Exception) {}
        ed.putInt("slot_${slot}_comp", compMode)
        ed.putBoolean("slot_${slot}_lim_en", limEnabled)
        ed.putFloat("slot_${slot}_lim_at", limAttack)
        ed.putFloat("slot_${slot}_lim_rl", limRelease)
        ed.putFloat("slot_${slot}_lim_rt", limRatio)
        ed.putFloat("slot_${slot}_lim_th", limThresh)
        ed.putFloat("slot_${slot}_lim_pg", limPostGain)
        ed.putBoolean("slot_${slot}_cmp_cu", compCustom)
        ed.putFloat("slot_${slot}_cmp_at", compAttack)
        ed.putFloat("slot_${slot}_cmp_rl", compRelease)
        ed.putFloat("slot_${slot}_cmp_rt", compRatio)
        ed.putFloat("slot_${slot}_cmp_th", compThresh)
        ed.putFloat("slot_${slot}_cmp_pg", compPostGain)
        ed.apply()
        android.widget.Toast.makeText(this, "Semua setting tersimpan ke Slot $slot!", android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun loadPresetSlot(slot: Int) {
        val sp = getSharedPreferences("dsp_presets", MODE_PRIVATE)
        faderViews.forEachIndexed { i, v ->
            v.valueDb = sp.getFloat("slot_${slot}_eq_$i", 0f)
            v.invalidate()
        }
        mixerViews.forEachIndexed { i, m ->
            m.faderDb = sp.getFloat("slot_${slot}_mx_$i", 0f)
            m.isMuted = sp.getBoolean("slot_${slot}_mx_m_$i", false)
            m.isSolo = sp.getBoolean("slot_${slot}_mx_s_$i", false)
            m.invalidate()
        }
        dlmsViews.forEachIndexed { i, d ->
            d.gainDb = sp.getFloat("slot_${slot}_dl_g_$i", 0f)
            d.isMuted = sp.getBoolean("slot_${slot}_dl_m_$i", false)
            val savedIdx = sp.getInt("slot_${slot}_dl_r_$i", d.rngIdx)
            d.rngIdx = savedIdx.coerceIn(0, d.freqPresets.lastIndex)
            d.ph = sp.getBoolean("slot_${slot}_dl_p_$i", false)
            d.dly = sp.getInt("slot_${slot}_dl_d_$i", 0)
            d.limOn = sp.getBoolean("slot_${slot}_dl_l_$i", true)
            d.invalidate()
        }
        try {
            val kr = findViewById<android.widget.LinearLayout>(R.id.knobRowContainer)
            for (i in 0 until kr.childCount) {
                val child = kr.getChildAt(i)
                if (child is RotaryKnobView && sp.contains("slot_${slot}_kb_$i")) {
                    val v = sp.getFloat("slot_${slot}_kb_$i", child.progress)
                    child.progress = v
                    child.onRotate(v)
                    child.invalidate()
                }
            }
        } catch (_: Exception) {}
        try {
            if (sp.contains("slot_${slot}_xo_act")) {
                isXoverActive = sp.getBoolean("slot_${slot}_xo_act", true)
                xoverCurve.cutoffHz = sp.getFloat("slot_${slot}_xo_cut", xoverCurve.cutoffHz)
                xoverCurve.hpfHz = sp.getFloat("slot_${slot}_xo_hpf", xoverCurve.hpfHz)
                xoverCurve.lowEndDb = sp.getFloat("slot_${slot}_xo_low", xoverCurve.lowEndDb)
                xoverCurve.slopeOrder = sp.getInt("slot_${slot}_xo_ord", xoverCurve.slopeOrder)
                xoverCurve.invalidate()
                findViewById<Button>(R.id.btnXoverBypass)?.apply {
                    text = if (isXoverActive) "ACTIVE" else "BYPASS"
                    setTextColor(android.graphics.Color.parseColor(if (isXoverActive) "#00E5FF" else "#FF5252"))
                }
            }
        } catch (_: Exception) {}
        compMode = sp.getInt("slot_${slot}_comp", 0).coerceIn(0, 3)
        limEnabled = sp.getBoolean("slot_${slot}_lim_en", true)
        limAttack = sp.getFloat("slot_${slot}_lim_at", 1f)
        limRelease = sp.getFloat("slot_${slot}_lim_rl", 50f)
        limRatio = sp.getFloat("slot_${slot}_lim_rt", 4f)
        limThresh = sp.getFloat("slot_${slot}_lim_th", -1.5f)
        limPostGain = sp.getFloat("slot_${slot}_lim_pg", 0f)
        compCustom = sp.getBoolean("slot_${slot}_cmp_cu", false)
        compAttack = sp.getFloat("slot_${slot}_cmp_at", 12f)
        compRelease = sp.getFloat("slot_${slot}_cmp_rl", 80f)
        compRatio = sp.getFloat("slot_${slot}_cmp_rt", 3f)
        compThresh = sp.getFloat("slot_${slot}_cmp_th", -14f)
        compPostGain = sp.getFloat("slot_${slot}_cmp_pg", 2.5f)
        applyCustomLimiter()
        applyCompressor(compMode)
        try {
            val modes = listOf("COMP: OFF", "COMP: SOFT", "COMP: PUNCH", "COMP: HARD")
            val cols = listOf("#78909C", "#00E5FF", "#FFAB00", "#FF5252")
            window.decorView.findViewWithTag<Button>("btnComp")?.apply {
                text = modes[compMode]
                setTextColor(android.graphics.Color.parseColor(cols[compMode]))
            }
        } catch (_: Exception) {}
        try { syncMixer() } catch (_: Exception) {}
        try { updateMasterDspChain() } catch (_: Exception) {}
        android.widget.Toast.makeText(this, "Preset Slot $slot berhasil dimuat!", android.widget.Toast.LENGTH_SHORT).show()
    }


    private var toneTrack: android.media.AudioTrack? = null
    @Volatile private var isTonePlaying = false
    @Volatile private var toneFreqHz = 45.0
    @Volatile private var isPinkNoise = false

    private fun showDlmsXoverDialog(dv: DlmsChannelView) {
        try {
            val ctx = this
            val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 28, 40, 20) }
            val curRange = dv.activeRange
            var tmpHpf = curRange.first.coerceIn(20, 5000)
            var tmpLpf = curRange.last.coerceIn(40, 20000)
            var tmpSlope = dv.slopeDb
            val tvHpf = android.widget.TextView(ctx).apply { text = "HPF (High-Pass): $tmpHpf Hz"; textSize = 14f }
            val sbHpf = android.widget.SeekBar(ctx).apply {
                max = 4980; progress = tmpHpf - 20
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, b: Boolean) {
                        tmpHpf = p + 20
                        if (tmpHpf >= tmpLpf) tmpLpf = (tmpHpf + 20).coerceAtMost(20000)
                        tvHpf.text = "HPF (High-Pass): $tmpHpf Hz"
                    }
                    override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                })
            }
            val tvLpf = android.widget.TextView(ctx).apply { text = "LPF (Low-Pass): $tmpLpf Hz"; textSize = 14f; setPadding(0, 24, 0, 0) }
            val sbLpf = android.widget.SeekBar(ctx).apply {
                max = 19960; progress = tmpLpf - 40
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, b: Boolean) {
                        tmpLpf = (p + 40).coerceAtLeast(tmpHpf + 10)
                        tvLpf.text = "LPF (Low-Pass): $tmpLpf Hz"
                    }
                    override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                })
            }
            val slopes = arrayOf(12, 24, 36, 48)
            val btnSlope = Button(ctx).apply {
                text = "SLOPE: ${tmpSlope} dB/oct"
                setOnClickListener {
                    tmpSlope = slopes[(slopes.indexOf(tmpSlope) + 1) % slopes.size]
                    text = "SLOPE: ${tmpSlope} dB/oct"
                }
            }
            root.addView(tvHpf); root.addView(sbHpf); root.addView(tvLpf); root.addView(sbLpf); root.addView(btnSlope)
            android.app.AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("DLMS XOVER • ${dv.chName}")
                .setView(root)
                .setPositiveButton("TERAPKAN") { _, _ ->
                    dv.customHpf = tmpHpf; dv.customLpf = tmpLpf; dv.slopeDb = tmpSlope; dv.invalidate()
                    try { updateMasterDspChain() } catch (_: Exception) {}
                }
                .setNeutralButton("PRESET DEFAULT") { _, _ ->
                    dv.customHpf = -1; dv.customLpf = -1; dv.rngIdx = (dv.rngIdx + 1) % dv.freqPresets.size; dv.invalidate()
                    try { updateMasterDspChain() } catch (_: Exception) {}
                }
                .setNegativeButton("BATAL", null)
                .show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "ERR: " + e.message, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun showToneGeneratorDialog() {
        try {
            val ctx = this
            val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 28, 40, 20) }
            val tvFreq = android.widget.TextView(ctx).apply {
                text = if (isPinkNoise) "MODE: PINK NOISE (RTA)" else "SINE WAVE: ${toneFreqHz.toInt()} Hz"; textSize = 15f
            }
            val sbFreq = android.widget.SeekBar(ctx).apply {
                max = 19980; progress = (toneFreqHz.toInt() - 20).coerceIn(0, 19980)
                setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, b: Boolean) {
                        toneFreqHz = (p + 20).toDouble()
                        if (!isPinkNoise) tvFreq.text = "SINE WAVE: ${toneFreqHz.toInt()} Hz"
                    }
                    override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                    override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                })
            }
            val quickRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, 16, 0, 16) }
            listOf(30, 40, 50, 60).forEach { hz ->
                val b = Button(ctx).apply {
                    text = "${hz}Hz"; textSize = 11f
                    setOnClickListener { isPinkNoise = false; toneFreqHz = hz.toDouble(); sbFreq.progress = hz - 20; tvFreq.text = "SINE WAVE: ${hz} Hz" }
                }
                quickRow.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
            }
            val btnMode = Button(ctx).apply {
                text = if (isPinkNoise) "GANTI KE SINE WAVE" else "GANTI KE PINK NOISE"
                setOnClickListener {
                    isPinkNoise = !isPinkNoise
                    text = if (isPinkNoise) "GANTI KE SINE WAVE" else "GANTI KE PINK NOISE"
                    tvFreq.text = if (isPinkNoise) "MODE: PINK NOISE (RTA)" else "SINE WAVE: ${toneFreqHz.toInt()} Hz"
                }
            }
            val btnPlay = Button(ctx).apply {
                text = if (isTonePlaying) "STOP GENERATOR" else "PLAY GENERATOR"
                setOnClickListener {
                    if (isTonePlaying) { stopToneGenerator(); text = "PLAY GENERATOR" }
                    else { startToneGenerator(); text = "STOP GENERATOR" }
                }
            }
            root.addView(tvFreq); root.addView(sbFreq); root.addView(quickRow); root.addView(btnMode); root.addView(btnPlay)
            android.app.AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("AUDIO TONE GENERATOR").setView(root).setPositiveButton("TUTUP", null).show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "ERR GEN: " + e.message, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private fun startToneGenerator() {
        if (isTonePlaying) return
        isTonePlaying = true
        Thread {
            val sr = 48000
            val bufSize = android.media.AudioTrack.getMinBufferSize(sr, android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT)
            val track = android.media.AudioTrack(android.media.AudioManager.STREAM_MUSIC, sr, android.media.AudioFormat.CHANNEL_OUT_MONO, android.media.AudioFormat.ENCODING_PCM_16BIT, bufSize, android.media.AudioTrack.MODE_STREAM)
            toneTrack = track; track.play()
            val buf = ShortArray(bufSize / 2)
            var phase = 0.0; var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
            val rnd = java.util.Random()
            while (isTonePlaying) {
                for (i in buf.indices) {
                    val sample = if (isPinkNoise) {
                        val w = rnd.nextDouble() * 2.0 - 1.0
                        b0 = 0.99765 * b0 + w * 0.0990460
                        b1 = 0.96300 * b1 + w * 0.2965164
                        b2 = 0.57000 * b2 + w * 1.0526913
                        ((b0 + b1 + b2 + w * 0.1848) * 0.18).coerceIn(-1.0, 1.0)
                    } else {
                        val s = Math.sin(phase) * 0.85
                        phase += 2.0 * Math.PI * toneFreqHz / sr
                        if (phase > 2.0 * Math.PI) phase -= 2.0 * Math.PI
                        s
                    }
                    buf[i] = (sample * Short.MAX_VALUE).toInt().toShort()
                }
                track.write(buf, 0, buf.size)
            }
            try { track.stop(); track.release() } catch (_: Exception) {}
        }.start()
    }

    private fun stopToneGenerator() { isTonePlaying = false }

    private fun showDynamicsDialog() {
        try {
            val ctx = this
            val scroll = android.widget.ScrollView(ctx)
            val root = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 24, 40, 20) }
            scroll.addView(root)

            fun addSlider(title: String, min: Float, max: Float, step: Float, initVal: Float, unit: String, onVal: (Float) -> Unit) {
                val tv = android.widget.TextView(ctx).apply {
                    text = "$title: ${String.format("%.1f", initVal)} $unit"
                    textSize = 13f
                    setPadding(0, 14, 0, 2)
                }
                val steps = ((max - min) / step).toInt()
                val sb = android.widget.SeekBar(ctx).apply {
                    this.max = steps
                    progress = ((initVal - min) / step).toInt().coerceIn(0, steps)
                    setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(s: android.widget.SeekBar?, p: Int, b: Boolean) {
                            val v = min + p * step
                            tv.text = "$title: ${String.format("%.1f", v)} $unit"
                            onVal(v)
                        }
                        override fun onStartTrackingTouch(s: android.widget.SeekBar?) {}
                        override fun onStopTrackingTouch(s: android.widget.SeekBar?) {}
                    })
                }
                root.addView(tv); root.addView(sb)
            }

            val hdrLim = android.widget.TextView(ctx).apply {
                text = "=== LIMITER MASTER ==="
                textSize = 14f; setTextColor(Color.parseColor("#00E5FF"))
            }
            root.addView(hdrLim)

            val btnLimToggle = Button(ctx).apply {
                text = if (limEnabled) "LIMITER STATUS: ON" else "LIMITER STATUS: OFF"
                setOnClickListener {
                    limEnabled = !limEnabled
                    text = if (limEnabled) "LIMITER STATUS: ON" else "LIMITER STATUS: OFF"
                    applyCustomLimiter()
                }
            }
            root.addView(btnLimToggle)

            addSlider("Limiter Threshold", -24f, 0f, 0.5f, limThresh, "dB") { limThresh = it; applyCustomLimiter() }
            addSlider("Limiter Ratio", 1f, 20f, 0.5f, limRatio, ":1") { limRatio = it; applyCustomLimiter() }
            addSlider("Limiter Attack", 0.5f, 50f, 0.5f, limAttack, "ms") { limAttack = it; applyCustomLimiter() }
            addSlider("Limiter Release", 10f, 500f, 5f, limRelease, "ms") { limRelease = it; applyCustomLimiter() }
            addSlider("Limiter Post-Gain", 0f, 12f, 0.5f, limPostGain, "dB") { limPostGain = it; applyCustomLimiter() }

            val hdrCmp = android.widget.TextView(ctx).apply {
                text = "=== COMPRESSOR (MBC) ==="
                textSize = 14f; setTextColor(Color.parseColor("#FFAB00")); setPadding(0, 24, 0, 4)
            }
            root.addView(hdrCmp)

            addSlider("Comp Threshold", -30f, 0f, 0.5f, compThresh, "dB") { compThresh = it; compCustom = true; applyCompressor(compMode) }
            addSlider("Comp Ratio", 1f, 12f, 0.5f, compRatio, ":1") { compRatio = it; compCustom = true; applyCompressor(compMode) }
            addSlider("Comp Attack", 1f, 100f, 1f, compAttack, "ms") { compAttack = it; compCustom = true; applyCompressor(compMode) }
            addSlider("Comp Release", 20f, 500f, 5f, compRelease, "ms") { compRelease = it; compCustom = true; applyCompressor(compMode) }
            addSlider("Comp Make-up Gain", 0f, 10f, 0.5f, compPostGain, "dB") { compPostGain = it; compCustom = true; applyCompressor(compMode) }

            android.app.AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("LIMITER & COMPRESSOR PRO")
                .setView(scroll)
                .setPositiveButton("SELESAI", null)
                .setNeutralButton("RESET DEFAULT") { _, _ ->
                    limEnabled = true; limAttack = 1f; limRelease = 50f; limRatio = 4f; limThresh = -1.5f; limPostGain = 0f
                    compCustom = false; compMode = 0
                    applyCustomLimiter(); applyCompressor(0)
                }
                .show()
        } catch (e: Exception) {
            android.widget.Toast.makeText(this, "ERR DYN: " + e.message, android.widget.Toast.LENGTH_LONG).show()
        }
    }

}
