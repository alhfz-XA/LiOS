package com.example.androidapp.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings

class DeviceBridge(private val context: Context) {

    data class BatteryInfo(val percent: Int, val isCharging: Boolean)

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private var backFlashCameraId: String? = null
    private var torchActive: Boolean = false

    init {
        backFlashCameraId = findFlashCameraId()
    }

    // =========================================================================
    // SECTION 1: SENTER (TORCH) VIA CAMERA2 API RESMI
    // =========================================================================
    private fun findFlashCameraId(): String? {
        val manager = cameraManager ?: return null
        return try {
            manager.cameraIdList.firstOrNull { id ->
                val chars = manager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = chars.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
                hasFlash && facingBack
            } ?: manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    fun setTorchEnabled(enabled: Boolean): Result<Boolean> {
        val manager = cameraManager
            ?: return Result.failure(IllegalStateException("CameraManager tidak tersedia."))
        val camId = backFlashCameraId ?: findFlashCameraId().also { backFlashCameraId = it }
            ?: return Result.failure(IllegalStateException("Perangkat tidak memiliki lampu flash."))

        return try {
            manager.setTorchMode(camId, enabled)
            torchActive = enabled
            Result.success(enabled)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isTorchEnabled(): Boolean = torchActive

    // =========================================================================
    // SECTION 2: VOLUME MEDIA VIA AUDIOMANAGER
    // =========================================================================
    fun getMediaVolumePercent(): Int {
        val manager = audioManager ?: return 50
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current.toFloat() / max.toFloat()) * 100f).toInt().coerceIn(0, 100)
    }

    fun setMediaVolumePercent(percent: Int) {
        val manager = audioManager ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val target = ((percent.coerceIn(0, 100) / 100f) * max).toInt()
        try {
            manager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (_: SecurityException) {
            // Dibatasi saat mode Do Not Disturb sistem aktif
        }
    }

    // =========================================================================
    // SECTION 3: KECERAHAN LAYAR (WINDOW BRIGHTNESS API RESMI)
    // Catatan: Mengubah kecerahan global Android memerlukan izin khusus WRITE_SETTINGS.
    // Window.attributes.screenBrightness adalah API resmi yang langsung bekerja di aplikasi.
    // =========================================================================
    fun applyWindowBrightness(activity: Activity, percent: Int) {
        val normalized = (percent.coerceIn(5, 100) / 100f)
        val params = activity.window.attributes
        params.screenBrightness = normalized
        activity.window.attributes = params
    }

    // =========================================================================
    // SECTION 4: BATERAI & STATUS JARINGAN NYATA
    // =========================================================================
    fun getBatteryInfo(): BatteryInfo {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1

        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
        }

        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatteryInfo(percent, isCharging)
    }

    fun getNetworkLabel(): String {
        val cm = connectivityManager ?: return "Offline"
        val activeNetwork = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "5G/LTE"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "LAN"
            else -> "Online"
        }
    }

    // =========================================================================
    // SECTION 5: INFORMASI PERANGKAT & PINTASAN PENGATURAN SISTEM
    // =========================================================================
    fun getDeviceSummary(): String {
        return "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
            "Arsitektur: ${Build.SUPPORTED_ABIS.firstOrNull() ?: "Unknown"}\n" +
            "Jaringan: ${getNetworkLabel()}\n" +
            "Baterai: ${getBatteryInfo().percent}%"
    }

    fun openAndroidWifiSettings(activity: Activity) {
        val action = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Settings.Panel.ACTION_INTERNET_CONNECTIVITY
        } else {
            Settings.ACTION_WIFI_SETTINGS
        }
        try {
            activity.startActivity(Intent(action))
        } catch (_: Exception) {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    fun openAndroidSystemSettings(activity: Activity) {
        try {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
            // Abaikan jika tidak ada handler settings
        }
    }
}
