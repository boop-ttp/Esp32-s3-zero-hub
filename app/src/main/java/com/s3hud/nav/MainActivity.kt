package com.s3hud.nav

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var oledPreview: OledPreviewView
    private lateinit var tvStatus: TextView
    private lateinit var tvMapsBadge: TextView
    private lateinit var tvActiveLayoutName: TextView
    private var currentTestManeuver = Maneuver.RIGHT
    private var currentTestSpeed = 0
    private var selectedLayoutMode = 0

    private val layoutNames = listOf(
        "Chuẩn Chốt",
        "Tốc Độ Lớn",
        "Dẫn Đường",
        "Buồng Lái",
        "Đồng Hồ Tâm",
        "Chữ Lớn"
    )

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { startHudService() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        HudRepository.loadConfig(this)
        oledPreview = findViewById(R.id.oledPreview)
        tvStatus = findViewById(R.id.tvStatus)
        tvMapsBadge = findViewById(R.id.tvMapsBadge)
        tvActiveLayoutName = findViewById(R.id.tvActiveLayoutName)

        bindControls()
        observeFlows()
        requestEssentialPermissions()
    }

    private fun bindControls() {
        findViewById<Button>(R.id.btnNotifPerm).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        findViewById<Button>(R.id.btnLocationPerm).setOnClickListener {
            requestEssentialPermissions()
            requestBatteryExemption()
        }
        findViewById<Button>(R.id.btnConnect).setOnClickListener {
            val intent = Intent(this, HudForegroundService::class.java).apply {
                action = HudForegroundService.ACTION_RECONNECT
            }
            ContextCompat.startForegroundService(this, intent)
        }
        findViewById<Button>(R.id.btnTestStraight).setOnClickListener {
            currentTestManeuver = Maneuver.STRAIGHT
            HudRepository.applyTestState(currentTestManeuver, currentTestSpeed)
        }
        findViewById<Button>(R.id.btnTestLeft).setOnClickListener {
            currentTestManeuver = Maneuver.LEFT
            HudRepository.applyTestState(currentTestManeuver, currentTestSpeed)
        }
        findViewById<Button>(R.id.btnTestRight).setOnClickListener {
            currentTestManeuver = Maneuver.RIGHT
            HudRepository.applyTestState(currentTestManeuver, currentTestSpeed)
        }
        findViewById<Button>(R.id.btnTestRound).setOnClickListener {
            currentTestManeuver = Maneuver.ROUNDABOUT
            HudRepository.applyTestState(currentTestManeuver, currentTestSpeed)
        }
        findViewById<Button>(R.id.btnTestStop).setOnClickListener {
            HudRepository.clearTestState()
        }

        val tvTestSpeed = findViewById<TextView>(R.id.tvTestSpeedVal)
        findViewById<SeekBar>(R.id.seekTestSpeed).setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                currentTestSpeed = progress
                tvTestSpeed.text = "Tốc độ test: $progress"
                if (fromUser) HudRepository.applyTestState(currentTestManeuver, currentTestSpeed)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        val cfg = HudRepository.configState.value
        selectedLayoutMode = cfg.layoutMode.coerceIn(0, 5)

        val layoutCards = listOf(
            findViewById<LinearLayout>(R.id.cardLayout0),
            findViewById<LinearLayout>(R.id.cardLayout1),
            findViewById<LinearLayout>(R.id.cardLayout2),
            findViewById<LinearLayout>(R.id.cardLayout3),
            findViewById<LinearLayout>(R.id.cardLayout4),
            findViewById<LinearLayout>(R.id.cardLayout5)
        )

        fun updateLayoutCardUI(activeIdx: Int) {
            selectedLayoutMode = activeIdx
            tvActiveLayoutName.text = "Giao diện: ${layoutNames.getOrElse(activeIdx) { "Chuẩn Chốt" }}"
            layoutCards.forEachIndexed { idx, card ->
                card.setBackgroundResource(
                    if (idx == activeIdx) R.drawable.bg_layout_selected else R.drawable.bg_layout_normal
                )
            }
        }

        val rgArrow = findViewById<RadioGroup>(R.id.rgArrow)
        val swBtIcon = findViewById<SwitchCompat>(R.id.swBtIcon)
        val swGpsIcon = findViewById<SwitchCompat>(R.id.swGpsIcon)
        val swDivider = findViewById<SwitchCompat>(R.id.swDivider)
        val swProgress = findViewById<SwitchCompat>(R.id.swProgress)
        val swFlip180 = findViewById<SwitchCompat>(R.id.swFlip180)
        val swInvert = findViewById<SwitchCompat>(R.id.swInvert)
        val swIdleMode = findViewById<SwitchCompat>(R.id.swIdleMode)
        val seekBrightness = findViewById<SeekBar>(R.id.seekBrightness)
        val tvBrightness = findViewById<TextView>(R.id.tvBrightnessVal)
        val seekScroll = findViewById<SeekBar>(R.id.seekScroll)
        val tvScroll = findViewById<TextView>(R.id.tvScrollVal)

        updateLayoutCardUI(selectedLayoutMode)
        when (cfg.arrowStyle) {
            1 -> rgArrow.check(R.id.rbArrow1)
            2 -> rgArrow.check(R.id.rbArrow2)
            else -> rgArrow.check(R.id.rbArrow0)
        }
        swBtIcon.isChecked = cfg.showBtIcon
        swGpsIcon.isChecked = cfg.showGpsIcon
        swDivider.isChecked = cfg.showDivider
        swProgress.isChecked = cfg.showProgressBar
        swFlip180.isChecked = cfg.flip180
        swInvert.isChecked = cfg.invertColor
        swIdleMode.isChecked = cfg.idleMode == 1
        seekBrightness.progress = (cfg.brightness - 10).coerceIn(0, 245)
        tvBrightness.text = "Độ sáng: ${cfg.brightness}"
        seekScroll.progress = (cfg.scrollSpeed - 1).coerceIn(0, 4)
        tvScroll.text = "Tốc độ chữ: ${cfg.scrollSpeed}"

        fun pushUpdatedConfig() {
            val arrowStyle = when (rgArrow.checkedRadioButtonId) {
                R.id.rbArrow1 -> 1; R.id.rbArrow2 -> 2; else -> 0
            }
            val brightness = seekBrightness.progress + 10
            val scroll = seekScroll.progress + 1
            tvBrightness.text = "Độ sáng: $brightness"
            tvScroll.text = "Tốc độ chữ: $scroll"

            HudRepository.updateConfig(
                this,
                HudConfig(
                    layoutMode = selectedLayoutMode, arrowStyle = arrowStyle,
                    showBtIcon = swBtIcon.isChecked, showGpsIcon = swGpsIcon.isChecked,
                    showDivider = swDivider.isChecked, showProgressBar = swProgress.isChecked,
                    brightness = brightness, flip180 = swFlip180.isChecked,
                    invertColor = swInvert.isChecked, scrollSpeed = scroll,
                    idleMode = if (swIdleMode.isChecked) 1 else 0
                )
            )
        }

        layoutCards.forEachIndexed { idx, card ->
            card.setOnClickListener {
                updateLayoutCardUI(idx)
                pushUpdatedConfig()
            }
        }

        rgArrow.setOnCheckedChangeListener { _, _ -> pushUpdatedConfig() }
        listOf(swBtIcon, swGpsIcon, swDivider, swProgress, swFlip180, swInvert, swIdleMode)
            .forEach { it.setOnCheckedChangeListener { _, _ -> pushUpdatedConfig() } }

        val sliderListener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                if (fromUser) pushUpdatedConfig()
            }
            override fun onStartTrackingTouch(s: SeekBar?) {}
            override fun onStopTrackingTouch(s: SeekBar?) {}
        }
        seekBrightness.setOnSeekBarChangeListener(sliderListener)
        seekScroll.setOnSeekBarChangeListener(sliderListener)
    }

    private fun observeFlows() {
        lifecycleScope.launch {
            HudRepository.navState.collect { nav -> oledPreview.render(nav, HudRepository.configState.value) }
        }
        lifecycleScope.launch {
            HudRepository.configState.collect { cfg -> oledPreview.render(HudRepository.navState.value, cfg) }
        }
        lifecycleScope.launch {
            HudRepository.statusText.collect { status ->
                tvStatus.text = status
                val notifOk = isNotificationListenerEnabled()
                tvMapsBadge.text = if (notifOk) "MAPS: OK" else "BẬT MAPS"
                tvMapsBadge.setTextColor(if (notifOk) 0xFF38B6FF.toInt() else 0xFFFCA5A5.toInt())
            }
        }
    }

    private fun requestEssentialPermissions() {
        val needed = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            needed.add(Manifest.permission.BLUETOOTH_SCAN)
            needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) permLauncher.launch(missing.toTypedArray()) else startHudService()
    }

    private fun requestBatteryExemption() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                })
            } catch (_: Exception) {
                Toast.makeText(this, "Vui lòng tắt tiết kiệm pin cho app trong Cài đặt", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun startHudService() {
        ContextCompat.startForegroundService(this, Intent(this, HudForegroundService::class.java).apply {
            action = HudForegroundService.ACTION_START
        })
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":").any { ComponentName.unflattenFromString(it)?.packageName == packageName }
    }
}
