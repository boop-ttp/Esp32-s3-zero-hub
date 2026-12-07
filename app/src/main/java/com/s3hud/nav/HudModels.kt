package com.s3hud.nav

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Maneuver(val code: Int, val labelVi: String) {
    NONE(0, "Sẵn sàng"),
    STRAIGHT(1, "Đi thẳng"),
    LEFT(2, "Rẽ Trái"),
    RIGHT(3, "Rẽ Phải"),
    SLIGHT_LEFT(4, "Chếch trái"),
    SLIGHT_RIGHT(5, "Chếch phải"),
    SHARP_LEFT(6, "Ngoặt trái"),
    SHARP_RIGHT(7, "Ngoặt phải"),
    UTURN_LEFT(8, "Quay đầu"),
    UTURN_RIGHT(9, "Quay đầu"),
    ROUNDABOUT(10, "Vòng xuyến"),
    MERGE(11, "Nhập làn"),
    DESTINATION(12, "Đích đến")
}

data class NavPacket(
    val active: Boolean = false,
    val maneuver: Maneuver = Maneuver.NONE,
    val distance: String = "--",
    val actionText: String = "Sẵn sàng",
    val street: String = "Chờ chỉ đường",
    val speedKmh: Int = 0,
    val timeStr: String = "00:00",
    val bleConnected: Boolean = false,
    val gpsFixed: Boolean = false
) {
    fun toWirePayload(): String {
        val nl = 10.toChar().toString()
        val cleanDist = distance.replace("|", " ").replace(nl, " ").trim()
        val cleanAct = actionText.replace("|", " ").replace(nl, " ").trim()
        val cleanSt = street.replace("|", " ").replace(nl, " ").trim()
        return "N|${if (active) 1 else 0}|${maneuver.code}|$cleanDist|$cleanAct|$cleanSt|$speedKmh|$timeStr$nl"
    }
}

data class HudConfig(
    val layoutMode: Int = 0,
    val arrowStyle: Int = 0,
    val showBtIcon: Boolean = true,
    val showGpsIcon: Boolean = true,
    val showDivider: Boolean = true,
    val showProgressBar: Boolean = false,
    val brightness: Int = 220,
    val flip180: Boolean = false,
    val invertColor: Boolean = false,
    val scrollSpeed: Int = 2,
    val idleMode: Int = 0
) {
    fun toWirePayload(): String {
        val nl = 10.toChar().toString()
        var flags = 0
        if (showBtIcon) flags = flags or 1
        if (showGpsIcon) flags = flags or 2
        if (showDivider) flags = flags or 4
        if (showProgressBar) flags = flags or 8
        if (flip180) flags = flags or 16
        if (invertColor) flags = flags or 32
        return "C|$layoutMode|$arrowStyle|$flags|$brightness|$scrollSpeed|$idleMode$nl"
    }
}

object HudRepository {
    private val _navState = MutableStateFlow(NavPacket(timeStr = currentTime()))
    val navState: StateFlow<NavPacket> = _navState.asStateFlow()

    private val _configState = MutableStateFlow(HudConfig())
    val configState: StateFlow<HudConfig> = _configState.asStateFlow()

    private val _statusText = MutableStateFlow("Chưa kết nối")
    val statusText: StateFlow<String> = _statusText.asStateFlow()

    private var isTestMode = false
    var onImmediateSendNav: ((NavPacket) -> Unit)? = null
    var onImmediateSendConfig: ((HudConfig) -> Unit)? = null

    fun currentTime(): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())

    fun updateBleState(connected: Boolean, status: String) {
        _statusText.value = status
        val updated = _navState.value.copy(bleConnected = connected, timeStr = currentTime())
        _navState.value = updated
        if (connected) {
            onImmediateSendConfig?.invoke(_configState.value)
            onImmediateSendNav?.invoke(updated)
        }
    }

    fun updateSpeedAndTime(speedKmh: Int, gpsFixed: Boolean) {
        val cur = _navState.value
        val finalSpeed = if (isTestMode) cur.speedKmh else speedKmh
        _navState.value = cur.copy(speedKmh = finalSpeed, gpsFixed = gpsFixed, timeStr = currentTime())
    }

    fun updateNavigationFromMaps(
        active: Boolean,
        maneuver: Maneuver,
        distance: String,
        actionText: String,
        street: String
    ) {
        if (isTestMode) return
        val updated = _navState.value.copy(
            active = active,
            maneuver = maneuver,
            distance = distance.ifEmpty { "--" },
            actionText = actionText.ifEmpty { maneuver.labelVi },
            street = street.ifEmpty { "Đang dẫn đường" },
            timeStr = currentTime()
        )
        _navState.value = updated
        onImmediateSendNav?.invoke(updated)
    }

    fun applyTestState(maneuver: Maneuver, speedKmh: Int) {
        isTestMode = true
        val updated = _navState.value.copy(
            active = true,
            maneuver = maneuver,
            distance = "250 m",
            actionText = maneuver.labelVi,
            street = "Nguyễn Ái Quốc",
            speedKmh = speedKmh,
            timeStr = currentTime()
        )
        _navState.value = updated
        onImmediateSendNav?.invoke(updated)
    }

    fun clearTestState() {
        isTestMode = false
        val updated = _navState.value.copy(
            active = false,
            maneuver = Maneuver.NONE,
            distance = "--",
            actionText = "Sẵn sàng",
            street = "Chờ chỉ đường",
            speedKmh = 0,
            timeStr = currentTime()
        )
        _navState.value = updated
        onImmediateSendNav?.invoke(updated)
    }

    fun loadConfig(context: Context) {
        val p = context.getSharedPreferences("s3_hud_prefs", Context.MODE_PRIVATE)
        _configState.value = HudConfig(
            layoutMode = p.getInt("layout", 0),
            arrowStyle = p.getInt("arrow", 0),
            showBtIcon = p.getBoolean("bt", true),
            showGpsIcon = p.getBoolean("gps", true),
            showDivider = p.getBoolean("div", true),
            showProgressBar = p.getBoolean("prog", false),
            brightness = p.getInt("bright", 220),
            flip180 = p.getBoolean("flip", false),
            invertColor = p.getBoolean("inv", false),
            scrollSpeed = p.getInt("scroll", 2),
            idleMode = p.getInt("idle", 0)
        )
    }

    fun updateConfig(context: Context, newConfig: HudConfig) {
        _configState.value = newConfig
        context.getSharedPreferences("s3_hud_prefs", Context.MODE_PRIVATE).edit()
            .putInt("layout", newConfig.layoutMode)
            .putInt("arrow", newConfig.arrowStyle)
            .putBoolean("bt", newConfig.showBtIcon)
            .putBoolean("gps", newConfig.showGpsIcon)
            .putBoolean("div", newConfig.showDivider)
            .putBoolean("prog", newConfig.showProgressBar)
            .putInt("bright", newConfig.brightness)
            .putBoolean("flip", newConfig.flip180)
            .putBoolean("inv", newConfig.invertColor)
            .putInt("scroll", newConfig.scrollSpeed)
            .putInt("idle", newConfig.idleMode)
            .apply()
        onImmediateSendConfig?.invoke(newConfig)
    }
}
