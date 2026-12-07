package com.s3hud.nav

import android.annotation.SuppressLint
import android.app.*
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.*
import androidx.core.app.NotificationCompat

class HudForegroundService : Service(), LocationListener {

    companion object {
        const val CHANNEL_ID = "s3_hud_live_channel"
        const val NOTIF_ID = 1001
        const val ACTION_START = "ACTION_START"
        const val ACTION_RECONNECT = "ACTION_RECONNECT"
        const val ACTION_STOP = "ACTION_STOP"
    }

    private lateinit var bleManager: BleHudManager
    private lateinit var locationManager: LocationManager
    private val handler = Handler(Looper.getMainLooper())
    private var wakeLock: PowerManager.WakeLock? = null
    private var smoothedSpeed = 0f

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            val cur = HudRepository.navState.value
            val updated = cur.copy(timeStr = HudRepository.currentTime())
            HudRepository.updateSpeedAndTime(updated.speedKmh, updated.gpsFixed)
            bleManager.sendFast(updated.toWirePayload())
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        HudRepository.loadConfig(this)
        bleManager = BleHudManager(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager

        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "S3Hud::BleGpsLock").apply {
            acquire(6 * 60 * 60 * 1000L)
        }

        HudRepository.onImmediateSendNav = { packet -> bleManager.sendFast(packet.toWirePayload()) }
        HudRepository.onImmediateSendConfig = { cfg -> bleManager.sendFast(cfg.toWirePayload()) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                bleManager.disconnect()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_RECONNECT -> bleManager.startAutoConnect()
            else -> {
                startForeground(NOTIF_ID, buildNotification("Đang chạy nền HUD dẫn đường..."))
                startGpsUpdates()
                bleManager.startAutoConnect()
                handler.removeCallbacks(heartbeatRunnable)
                handler.post(heartbeatRunnable)
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun startGpsUpdates() {
        try {
            locationManager.removeUpdates(this)
            locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 200L, 0f, this, Looper.getMainLooper())
        } catch (_: Exception) {}
    }

    override fun onLocationChanged(location: Location) {
        val rawKmh = if (location.hasSpeed()) location.speed * 3.6f else 0f
        smoothedSpeed = if (rawKmh < 1.8f) 0f else smoothedSpeed * 0.35f + rawKmh * 0.65f
        HudRepository.updateSpeedAndTime(smoothedSpeed.toInt(), true)
    }

    override fun onProviderDisabled(provider: String) {
        HudRepository.updateSpeedAndTime(0, false)
    }

    private fun buildNotification(content: String): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("S3 HUD 1.3\" Đang Hoạt Động")
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "S3 HUD Service", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(heartbeatRunnable)
        try { locationManager.removeUpdates(this) } catch (_: Exception) {}
        bleManager.disconnect()
        try { if (wakeLock?.isHeld == true) wakeLock?.release() } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
