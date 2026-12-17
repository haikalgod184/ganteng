package com.omnivision.core

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.util.Locale

private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

class MainActivity : ComponentActivity() {

    private val green = Color.parseColor("#39FF14")
    private val cyan = Color.parseColor("#00E5FF")
    private val graphite = Color.parseColor("#E6151918")
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var previewView: PreviewView
    private lateinit var hud: HudView
    private lateinit var engine: CameraEngine
    private lateinit var btnFlip: Button
    private lateinit var btnTorch: Button
    private lateinit var zoomBar: SeekBar
    private lateinit var permissionPanel: LinearLayout

    private var cameraStarted = false
    private var torchWanted = false
    private var lastMemMs = 0L
    private var memLine = "RAM     : --"
    private var appLine = "APP     : --"

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                startCamera()
            } else {
                permissionPanel.visibility = View.VISIBLE
            }
        }

    private val ticker = object : Runnable {
        override fun run() {
            updateHud()
            handler.postDelayed(this, 250L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        engine = CameraEngine(this, previewView) { refreshControls() }
        if (hasCameraPermission()) {
            startCamera()
        } else {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
        if (!cameraStarted && hasCameraPermission()) {
            startCamera()
        }
        if (cameraStarted) {
            refreshControls()
        }
    }

    override fun onPause() {
        // Kamera ditutup saat layar tidak aktif, jadi senter pasti mati.
        handler.removeCallbacks(ticker)
        torchWanted = false
        super.onPause()
    }

    override fun onDestroy() {
        engine.shutdown()
        super.onDestroy()
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun startCamera() {
        if (cameraStarted) return
        cameraStarted = true
        permissionPanel.visibility = View.GONE
        engine.start()
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        startActivity(intent)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    private fun panelBackground(): GradientDrawable {
        val bg = GradientDrawable()
        bg.setColor(graphite)
        bg.setStroke(dp(1), green)
        bg.setCornerRadius(dp(12).toFloat())
        return bg
    }

    private fun styledButton(label: String): Button {
        val b = Button(this)
        b.text = label
        b.setAllCaps(false)
        b.setTextColor(green)
        b.typeface = Typeface.MONOSPACE
        b.textSize = 12f
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#CC0B0E0D"))
        bg.setStroke(dp(1), green)
        bg.setCornerRadius(dp(10).toFloat())
        b.background = bg
        b.setPadding(dp(10), dp(8), dp(10), dp(8))
        return b
    }

    private fun buildUi(): View {
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        previewView = PreviewView(this)
        previewView.scaleType = PreviewView.ScaleType.FIT_CENTER
        root.addView(previewView, FrameLayout.LayoutParams(MATCH, MATCH))

        // Semua yang tampil di atas preview dijaga dari bilah sistem.
        val overlay = FrameLayout(this)
        root.addView(overlay, FrameLayout.LayoutParams(MATCH, MATCH))
        ViewCompat.setOnApplyWindowInsetsListener(overlay) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        hud = HudView(this)
        overlay.addView(hud, FrameLayout.LayoutParams(MATCH, MATCH))

        // Panel kontrol bawah
        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.VERTICAL
        bar.background = panelBackground()
        bar.setPadding(dp(12), dp(10), dp(12), dp(10))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL

        btnFlip = styledButton("BALIK KAMERA")
        btnFlip.setOnClickListener {
            torchWanted = false
            engine.flip()
        }
        btnTorch = styledButton("SENTER: MATI")
        btnTorch.setOnClickListener {
            torchWanted = !torchWanted
            engine.setTorch(torchWanted)
            btnTorch.text = if (torchWanted) "SENTER: NYALA" else "SENTER: MATI"
        }
        val lpFlip = LinearLayout.LayoutParams(0, WRAP, 1f)
        lpFlip.rightMargin = dp(8)
        row.addView(btnFlip, lpFlip)
        row.addView(btnTorch, LinearLayout.LayoutParams(0, WRAP, 1f))
        bar.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))

        val zoomRow = LinearLayout(this)
        zoomRow.orientation = LinearLayout.HORIZONTAL
        zoomRow.gravity = Gravity.CENTER_VERTICAL
        val zoomLabel = TextView(this)
        zoomLabel.text = "ZOOM"
        zoomLabel.setTextColor(green)
        zoomLabel.typeface = Typeface.MONOSPACE
        zoomLabel.textSize = 12f
        zoomBar = SeekBar(this)
        zoomBar.max = 100
        zoomBar.progressTintList = ColorStateList.valueOf(green)
        zoomBar.thumbTintList = ColorStateList.valueOf(cyan)
        zoomBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    engine.setLinearZoom(progress / 100f)
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) {}

            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        zoomRow.addView(zoomLabel, LinearLayout.LayoutParams(WRAP, WRAP))
        zoomRow.addView(zoomBar, LinearLayout.LayoutParams(0, WRAP, 1f))
        val lpZoom = LinearLayout.LayoutParams(MATCH, WRAP)
        lpZoom.topMargin = dp(8)
        bar.addView(zoomRow, lpZoom)

        val lpBar = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM)
        lpBar.setMargins(dp(8), dp(8), dp(8), dp(8))
        overlay.addView(bar, lpBar)

        // Panel izin kamera (tampil hanya jika izin ditolak)
        permissionPanel = LinearLayout(this)
        permissionPanel.orientation = LinearLayout.VERTICAL
        permissionPanel.background = panelBackground()
        permissionPanel.setPadding(dp(20), dp(20), dp(20), dp(20))
        permissionPanel.visibility = View.GONE

        val msg = TextView(this)
        msg.text = "IZIN KAMERA DIPERLUKAN\n\n" +
            "OMNIVISION CORE memakai kamera hanya saat layar ini terbuka. " +
            "Tidak merekam diam-diam dan tidak mengirim gambar ke mana pun."
        msg.setTextColor(green)
        msg.typeface = Typeface.MONOSPACE
        msg.textSize = 13f
        permissionPanel.addView(msg, LinearLayout.LayoutParams(MATCH, WRAP))

        val grant = styledButton("BERI IZIN")
        grant.setOnClickListener { permissionLauncher.launch(Manifest.permission.CAMERA) }
        val lpGrant = LinearLayout.LayoutParams(MATCH, WRAP)
        lpGrant.topMargin = dp(16)
        permissionPanel.addView(grant, lpGrant)

        val openSettings = styledButton("BUKA PENGATURAN")
        openSettings.setOnClickListener { openAppSettings() }
        val lpSettings = LinearLayout.LayoutParams(MATCH, WRAP)
        lpSettings.topMargin = dp(8)
        permissionPanel.addView(openSettings, lpSettings)

        val lpPanel = FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER)
        lpPanel.setMargins(dp(24), 0, dp(24), 0)
        overlay.addView(permissionPanel, lpPanel)

        return root
    }

    private fun refreshControls() {
        val flash = engine.hasFlash
        btnTorch.isEnabled = flash
        btnTorch.alpha = if (flash) 1f else 0.4f
        btnTorch.text = if (!flash) {
            "SENTER: N/A"
        } else if (torchWanted) {
            "SENTER: NYALA"
        } else {
            "SENTER: MATI"
        }
        zoomBar.progress = 0
    }

    /** Semua angka di HUD dibaca dari pengukuran nyata, bukan data contoh. */
    private fun updateHud() {
        val now = System.currentTimeMillis()
        if (now - lastMemMs >= 1000L) {
            lastMemMs = now
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am.getMemoryInfo(mi)
            val mb = 1024L * 1024L
            memLine = "RAM     : ${mi.availMem / mb} dari ${mi.totalMem / mb} MB bebas"
            appLine = "APP     : ${Debug.getPss() / 1024L} MB"
        }

        val s = engine.stats
        val live = s.fps > 0f
        val res = if (s.width > 0) "${s.width}x${s.height}" else "--"
        val fps = if (live) String.format(Locale.US, "%.1f", s.fps) else "--"
        val lat = if (live) String.format(Locale.US, "%.2f ms", s.latencyMs) else "--"
        val luma = if (s.luma >= 0) s.luma.toString() else "--"
        val zoom = String.format(Locale.US, "%.1fx", engine.zoomRatio)
        val camName = if (engine.useFront) "DEPAN" else "BELAKANG"
        val torchName = if (!engine.hasFlash) "N/A" else if (torchWanted) "NYALA" else "MATI"

        val err = engine.errorMessage
        if (err != null) {
            hud.lines = listOf("OMNIVISION CORE", err)
            hud.status = "[ SIAGA ]"
        } else {
            hud.lines = listOf(
                "OMNIVISION CORE v${BuildConfig.VERSION_NAME}",
                "KAMERA  : $camName",
                "ANALISIS: $res",
                "FPS     : $fps",
                "LATENSI : $lat",
                "LUMA    : $luma",
                "ZOOM    : $zoom",
                "SENTER  : $torchName",
                memLine,
                appLine
            )
            hud.status = if (live) "[ LIVE ]" else "[ MENUNGGU ]"
        }
        hud.invalidate()
    }
}
