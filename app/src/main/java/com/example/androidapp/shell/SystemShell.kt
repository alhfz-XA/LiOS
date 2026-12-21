package com.example.androidapp.shell

import android.app.Activity
import android.graphics.Color
import android.view.MotionEvent
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import com.example.androidapp.core.DeviceBridge
import com.example.androidapp.core.SystemCore
import com.example.androidapp.data.AppId
import com.example.androidapp.data.OsScreenState
import com.example.androidapp.data.OsStateManager
import com.example.androidapp.data.OsUiState
import com.example.androidapp.databinding.ActivityMainBinding

class SystemShell(
    private val activity: Activity,
    private val binding: ActivityMainBinding,
    private val deviceBridge: DeviceBridge,
    private val stateManager: OsStateManager
) {

    private var homeIndicatorStartY = 0f

    fun setup() {
        applyGlassStyling()
        setupStatusBarTriggers()
        setupControlCenterActions()
        setupNotificationCenterActions()
        setupHomeIndicatorGesture()
    }

    private fun applyGlassStyling() {
        binding.dynamicIslandPill.background =
            SystemCore.createRoundedDrawable(Color.BLACK, 20f, activity)
        binding.homeIndicator.background =
            SystemCore.createRoundedDrawable(Color.parseColor("#CCFFFFFF"), 4f, activity)

        val tileBg = { SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 18f, activity) }
        binding.btnCcWifi.background = tileBg()
        binding.btnCcTorch.background = tileBg()
        binding.btnCcDnd.background = tileBg()
        binding.btnCcLock.background = tileBg()
        binding.btnCcCalc.background = tileBg()
        binding.btnCcClock.background = tileBg()
        binding.btnCcCamera.background = tileBg()
        binding.btnCcSettings.background = tileBg()
    }

    private fun setupStatusBarTriggers() {
        binding.tvStatusTime.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.navigateTo(OsScreenState.NOTIFICATION_CENTER)
        }

        binding.tvStatusRight.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            syncDeviceControls()
            stateManager.navigateTo(OsScreenState.CONTROL_CENTER)
        }

        binding.dynamicIslandPill.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            SystemCore.pulseDynamicIsland(binding.dynamicIslandPill)
            val battery = deviceBridge.getBatteryInfo()
            val net = deviceBridge.getNetworkLabel()
            stateManager.updateDynamicIsland(
                icon = if (battery.isCharging) "⚡" else "●",
                text = "$net • ${battery.percent}%",
                accentHex = if (battery.isCharging) "#30D158" else "#0A84FF"
            )
        }
    }

    private fun setupControlCenterActions() {
        binding.btnCloseControlCenter.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.goHome()
        }

        binding.btnCcWifi.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            deviceBridge.openAndroidWifiSettings(activity)
        }

        binding.btnCcTorch.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            toggleTorch()
        }

        binding.btnCcDnd.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            val nextDnd = !stateManager.state.value.controls.isDndOn
            stateManager.updateControls { it.copy(isDndOn = nextDnd) }
            if (nextDnd) {
                stateManager.updateDynamicIsland("🌙", "Fokus Aktif", "#BF5AF2")
            } else {
                stateManager.resetDynamicIsland()
            }
        }

        binding.btnCcLock.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.lockDevice()
        }

        binding.seekBrightness.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val safe = progress.coerceAtLeast(5)
                    deviceBridge.applyWindowBrightness(activity, safe)
                    stateManager.updateControls { it.copy(brightnessPercent = safe) }
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.seekVolume.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    deviceBridge.setMediaVolumePercent(progress)
                    stateManager.updateControls { it.copy(volumePercent = progress) }
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        binding.btnCcCalc.setOnClickListener { stateManager.openApp(AppId.CALCULATOR) }
        binding.btnCcClock.setOnClickListener { stateManager.openApp(AppId.CLOCK) }
        binding.btnCcCamera.setOnClickListener { stateManager.openApp(AppId.CAMERA) }
        binding.btnCcSettings.setOnClickListener { stateManager.openApp(AppId.SETTINGS) }
    }

    private fun setupNotificationCenterActions() {
        binding.btnCloseNotifCenter.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.goHome()
        }

        binding.btnClearNotifs.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.clearNotifications()
        }
    }

    private fun setupHomeIndicatorGesture() {
        binding.homeIndicatorArea.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    homeIndicatorStartY = event.rawY
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val deltaY = homeIndicatorStartY - event.rawY
                    if (deltaY > 35f || deltaY < 10f) {
                        SystemCore.triggerHaptic(activity)
                        stateManager.goHome()
                    }
                    true
                }
                else -> false
            }
        }
    }

    fun toggleTorch() {
        val next = !deviceBridge.isTorchEnabled()
        val result = deviceBridge.setTorchEnabled(next)
        result.onSuccess { active ->
            stateManager.updateControls { it.copy(isTorchOn = active) }
            if (active) {
                stateManager.updateDynamicIsland("🔦", "Senter Aktif", "#FF9F0A")
            } else {
                stateManager.resetDynamicIsland()
            }
        }.onFailure { err ->
            Toast.makeText(activity, err.message ?: "Senter tidak tersedia.", Toast.LENGTH_SHORT).show()
        }
    }

    fun syncDeviceControls() {
        val battery = deviceBridge.getBatteryInfo()
        val net = deviceBridge.getNetworkLabel()
        val vol = deviceBridge.getMediaVolumePercent()
        stateManager.updateControls {
            it.copy(
                batteryPercent = battery.percent,
                isCharging = battery.isCharging,
                networkLabel = net,
                volumePercent = vol,
                isTorchOn = deviceBridge.isTorchEnabled()
            )
        }
    }

    fun render(state: OsUiState) {
        val nowTime = SystemCore.formatClockTime()
        binding.tvStatusTime.text = nowTime
        binding.tvStatusRight.text =
            "${state.controls.networkLabel}  ${SystemCore.formatBatteryStatus(state.controls.batteryPercent, state.controls.isCharging)}"

        binding.tvIslandIcon.text = state.island.icon
        binding.tvIslandIcon.setTextColor(Color.parseColor(state.island.accentHex))
        binding.tvIslandText.text = state.island.text

        // Control Center state
        binding.btnCcWifi.text = "📶 ${state.controls.networkLabel}"
        binding.btnCcTorch.text = if (state.controls.isTorchOn) "🔦 Senter: ON" else "🔦 Senter: OFF"
        binding.btnCcTorch.background = SystemCore.createRoundedDrawable(
            Color.parseColor(if (state.controls.isTorchOn) "#FF9F0A" else "#CC1E2430"),
            18f,
            activity
        )

        binding.btnCcDnd.text = if (state.controls.isDndOn) "🌙 Fokus: ON" else "🌙 Fokus: OFF"
        binding.btnCcDnd.background = SystemCore.createRoundedDrawable(
            Color.parseColor(if (state.controls.isDndOn) "#BF5AF2" else "#CC1E2430"),
            18f,
            activity
        )

        binding.tvBrightnessValue.text = "☀️ Kecerahan Layar: ${state.controls.brightnessPercent}%"
        if (binding.seekBrightness.progress != state.controls.brightnessPercent) {
            binding.seekBrightness.progress = state.controls.brightnessPercent
        }

        binding.tvVolumeValue.text = "🔊 Volume Media: ${state.controls.volumePercent}%"
        if (binding.seekVolume.progress != state.controls.volumePercent) {
            binding.seekVolume.progress = state.controls.volumePercent
        }

        // Notification Center list
        renderNotifications(state)

        // Visibilitas overlay sistem
        if (state.screen == OsScreenState.CONTROL_CENTER) {
            SystemCore.showOverlayWithSpring(binding.controlCenterOverlay)
        } else {
            SystemCore.hideOverlaySmooth(binding.controlCenterOverlay)
        }

        if (state.screen == OsScreenState.NOTIFICATION_CENTER) {
            SystemCore.showOverlayWithSpring(binding.notificationCenterOverlay)
        } else {
            SystemCore.hideOverlaySmooth(binding.notificationCenterOverlay)
        }
    }

    private fun renderNotifications(state: OsUiState) {
        val container = binding.notifListContainer
        container.removeAllViews()

        if (state.notifications.isEmpty()) {
            val emptyTv = TextView(activity).apply {
                text = "Tidak ada notifikasi."
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 15f
                setPadding(16, 32, 16, 32)
            }
            container.addView(emptyTv)
            return
        }

        state.notifications.forEach { item ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 16f, activity)
                setPadding(32, 24, 32, 24)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 20 }
            }

            val header = TextView(activity).apply {
                text = "${item.appName}  •  ${item.timeLabel}"
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 12f
            }
            val title = TextView(activity).apply {
                text = item.title
                setTextColor(Color.WHITE)
                textSize = 15f
                paint.isFakeBoldText = true
            }
            val msg = TextView(activity).apply {
                text = item.message
                setTextColor(Color.parseColor("#E6FFFFFF"))
                textSize = 13f
            }

            card.addView(header)
            card.addView(title)
            card.addView(msg)
            container.addView(card)
        }
    }
}
