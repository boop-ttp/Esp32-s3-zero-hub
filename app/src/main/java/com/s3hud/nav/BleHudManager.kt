package com.s3hud.nav

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@SuppressLint("MissingPermission")
class BleHudManager(private val context: Context) {

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E")
        val RX_CHAR_UUID: UUID = UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E")
        const val TARGET_NAME_PREFIX = "S3-HUD"
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager.adapter
    private val handler = Handler(Looper.getMainLooper())

    private var gatt: BluetoothGatt? = null
    private var rxCharacteristic: BluetoothGattCharacteristic? = null
    private var isScanning = false
    private var autoReconnect = true
    private val isWriting = AtomicBoolean(false)
    private var pendingPayload: String? = null

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val name = device.name ?: result.scanRecord?.deviceName ?: ""
            val hasNus = result.scanRecord?.serviceUuids?.contains(ParcelUuid(SERVICE_UUID)) == true
            if (name.startsWith(TARGET_NAME_PREFIX, ignoreCase = true) || hasNus) {
                stopScan()
                saveLastDevice(device.address)
                connectToDevice(device)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            HudRepository.updateBleState(false, "Lỗi quét BLE ($errorCode), thử lại...")
            scheduleReconnect(2000)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                HudRepository.updateBleState(false, "Đã nối GATT, đang tối ưu MTU...")
                gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                gatt.requestMtu(247)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                rxCharacteristic = null
                isWriting.set(false)
                try { gatt.close() } catch (_: Exception) {}
                this@BleHudManager.gatt = null
                HudRepository.updateBleState(false, "Mất kết nối S3-HUD, đang nối lại...")
                if (autoReconnect) scheduleReconnect(1000)
            }
        }

        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            gatt.discoverServices()
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val service = gatt.getService(SERVICE_UUID)
                val rx = service?.getCharacteristic(RX_CHAR_UUID)
                if (rx != null) {
                    rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    rxCharacteristic = rx
                    gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                    HudRepository.updateBleState(true, "Đã kết nối S3-HUD")
                } else {
                    HudRepository.updateBleState(false, "Không tìm thấy dịch vụ UART")
                }
            }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            isWriting.set(false)
            flushPending()
        }
    }

    fun startAutoConnect() {
        autoReconnect = true
        val bt = adapter ?: run {
            HudRepository.updateBleState(false, "Máy không hỗ trợ Bluetooth")
            return
        }
        if (!bt.isEnabled) {
            HudRepository.updateBleState(false, "Vui lòng bật Bluetooth")
            return
        }
        if (rxCharacteristic != null && gatt != null) return

        val savedMac = getLastDevice()
        if (!savedMac.isNullOrEmpty()) {
            try {
                val dev = bt.getRemoteDevice(savedMac)
                HudRepository.updateBleState(false, "Đang nối nhanh tới $savedMac...")
                connectToDevice(dev)
                handler.postDelayed({
                    if (rxCharacteristic == null && autoReconnect) startScan()
                }, 3000)
                return
            } catch (_: Exception) {}
        }
        startScan()
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        if (isScanning) return
        isScanning = true
        HudRepository.updateBleState(false, "Đang tìm ESP32-S3 (S3-HUD)...")

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val filters = listOf(
            ScanFilter.Builder().setServiceUuid(ParcelUuid(SERVICE_UUID)).build(),
            ScanFilter.Builder().setDeviceName(TARGET_NAME_PREFIX).build()
        )
        try {
            scanner.startScan(filters, settings, scanCallback)
            handler.postDelayed({
                if (isScanning) {
                    stopScan()
                    startFallbackScan()
                }
            }, 6000)
        } catch (_: Exception) {
            isScanning = false
        }
    }

    private fun startFallbackScan() {
        val scanner = adapter?.bluetoothLeScanner ?: return
        if (isScanning) return
        isScanning = true
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        try {
            scanner.startScan(null, settings, scanCallback)
            handler.postDelayed({
                if (isScanning) {
                    stopScan()
                    if (autoReconnect && rxCharacteristic == null) scheduleReconnect(2000)
                }
            }, 8000)
        } catch (_: Exception) {
            isScanning = false
        }
    }

    fun stopScan() {
        if (!isScanning) return
        isScanning = false
        try { adapter?.bluetoothLeScanner?.stopScan(scanCallback) } catch (_: Exception) {}
    }

    private fun connectToDevice(device: BluetoothDevice) {
        try { gatt?.close() } catch (_: Exception) {}
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun scheduleReconnect(delayMs: Long) {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (autoReconnect && rxCharacteristic == null) startScan()
        }, delayMs)
    }

    fun sendFast(payload: String) {
        val currentGatt = gatt ?: return
        val rx = rxCharacteristic ?: return

        if (!isWriting.compareAndSet(false, true)) {
            pendingPayload = payload
            return
        }

        val bytes = payload.toByteArray(StandardCharsets.UTF_8)
        rx.value = bytes
        rx.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        val ok = try { currentGatt.writeCharacteristic(rx) } catch (_: Exception) { false }

        handler.postDelayed({
            isWriting.set(false)
            flushPending()
        }, if (ok) 15L else 40L)
    }

    private fun flushPending() {
        val next = pendingPayload ?: return
        pendingPayload = null
        sendFast(next)
    }

    fun disconnect() {
        autoReconnect = false
        stopScan()
        try {
            gatt?.disconnect()
            gatt?.close()
        } catch (_: Exception) {}
        gatt = null
        rxCharacteristic = null
        HudRepository.updateBleState(false, "Đã ngắt kết nối")
    }

    private fun saveLastDevice(mac: String) {
        context.getSharedPreferences("s3_hud_prefs", Context.MODE_PRIVATE)
            .edit().putString("last_ble_mac", mac).apply()
    }

    private fun getLastDevice(): String? {
        return context.getSharedPreferences("s3_hud_prefs", Context.MODE_PRIVATE)
            .getString("last_ble_mac", null)
    }
}
