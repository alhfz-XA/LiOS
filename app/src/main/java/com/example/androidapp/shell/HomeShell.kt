package com.example.androidapp.shell

import android.app.Activity
import android.graphics.Color
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.MotionEvent
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.androidapp.core.SystemCore
import com.example.androidapp.data.AppId
import com.example.androidapp.data.AppItem
import com.example.androidapp.data.OsCatalog
import com.example.androidapp.data.OsScreenState
import com.example.androidapp.data.OsStateManager
import com.example.androidapp.data.OsUiState
import com.example.androidapp.databinding.ActivityMainBinding

class HomeShell(
    private val activity: Activity,
    private val binding: ActivityMainBinding,
    private val stateManager: OsStateManager,
    private val onToggleTorch: () -> Unit
) {

    private var lockStartY = 0f

    fun setup() {
        binding.dockContainer.background =
            SystemCore.createRoundedDrawable(Color.parseColor("#99252D3D"), 26f, activity)
        binding.spotlightTrigger.background =
            SystemCore.createRoundedDrawable(Color.parseColor("#99252D3D"), 18f, activity)
        binding.btnLockTorch.background =
            SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 26f, activity)
        binding.btnLockCamera.background =
            SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 26f, activity)
        binding.etSpotlightSearch.background =
            SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 14f, activity)

        setupLockScreenInteractions()
        setupAppLibraryInteractions()
        buildHomeGridAndDock()
    }

    private fun setupLockScreenInteractions() {
        binding.btnUnlockArea.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.goHome()
        }

        binding.lockScreenOverlay.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    lockStartY = event.rawY
                    false
                }
                MotionEvent.ACTION_UP -> {
                    val swipeUp = lockStartY - event.rawY
                    if (swipeUp > SystemCore.SWIPE_THRESHOLD_PX) {
                        SystemCore.triggerHaptic(activity)
                        stateManager.goHome()
                        true
                    } else {
                        false
                    }
                }
                else -> false
            }
        }

        binding.btnLockTorch.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            onToggleTorch()
        }

        binding.btnLockCamera.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.openApp(AppId.CAMERA)
        }
    }

    private fun setupAppLibraryInteractions() {
        binding.spotlightTrigger.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            binding.etSpotlightSearch.setText("")
            renderLibraryContent("")
            stateManager.navigateTo(OsScreenState.APP_LIBRARY)
        }

        binding.btnCloseLibrary.setOnClickListener {
            SystemCore.triggerHaptic(activity)
            stateManager.goHome()
        }

        binding.etSpotlightSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderLibraryContent(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }

    private fun buildHomeGridAndDock() {
        binding.appGridContainer.removeAllViews()
        binding.dockContainer.removeAllViews()

        val homeApps = OsCatalog.defaultApps.filterNot { it.isInDock }
        val dockApps = OsCatalog.defaultApps.filter { it.isInDock }

        homeApps.forEach { app ->
            val iconView = createAppIconView(app, showLabel = true)
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = GridLayout.LayoutParams.WRAP_CONTENT
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(10, 14, 10, 14)
            }
            iconView.layoutParams = params
            binding.appGridContainer.addView(iconView)
        }

        dockApps.forEach { app ->
            val iconView = createAppIconView(app, showLabel = false)
            val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            iconView.layoutParams = params
            binding.dockContainer.addView(iconView)
        }
    }

    private fun createAppIconView(app: AppItem, showLabel: Boolean): LinearLayout {
        val wrapper = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setOnClickListener {
                SystemCore.triggerHaptic(activity)
                stateManager.openApp(app.id)
            }
        }

        val density = activity.resources.displayMetrics.density
        val iconSize = (58 * density).toInt()
        val badge = TextView(activity).apply {
            text = app.iconEmoji
            textSize = 26f
            gravity = Gravity.CENTER
            background = SystemCore.createRoundedDrawable(Color.parseColor(app.accentHex), 16f, activity)
            layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
        }
        wrapper.addView(badge)

        if (showLabel) {
            val label = TextView(activity).apply {
                text = app.name
                setTextColor(Color.WHITE)
                textSize = 12f
                gravity = Gravity.CENTER
                setPadding(0, (6 * density).toInt(), 0, 0)
            }
            wrapper.addView(label)
        }

        return wrapper
    }

    private fun renderWidgets(state: OsUiState) {
        val container = binding.widgetContainer
        container.removeAllViews()

        val clockWidget = createWidgetCard(
            title = "Jam & Tanggal",
            value = SystemCore.formatClockTime(),
            subtitle = SystemCore.formatLockDate(),
            onClick = { stateManager.openApp(AppId.CLOCK) }
        )

        val deviceWidget = createWidgetCard(
            title = "Status Perangkat",
            value = SystemCore.formatBatteryStatus(state.controls.batteryPercent, state.controls.isCharging),
            subtitle = "${state.controls.networkLabel} • ${state.notes.size} Catatan",
            onClick = { stateManager.openApp(AppId.SETTINGS) }
        )

        val leftParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginEnd = 16
        }
        val rightParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

        clockWidget.layoutParams = leftParams
        deviceWidget.layoutParams = rightParams
        container.addView(clockWidget)
        container.addView(deviceWidget)
    }

    private fun createWidgetCard(
        title: String,
        value: String,
        subtitle: String,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            background = SystemCore.createRoundedDrawable(Color.parseColor("#B31E2430"), 20f, activity)
            setPadding(28, 24, 28, 24)
            setOnClickListener {
                SystemCore.triggerHaptic(activity)
                onClick()
            }

            addView(TextView(activity).apply {
                text = title
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 12f
            })
            addView(TextView(activity).apply {
                text = value
                setTextColor(Color.WHITE)
                textSize = 24f
                paint.isFakeBoldText = true
            })
            addView(TextView(activity).apply {
                text = subtitle
                setTextColor(Color.parseColor("#CCFFFFFF"))
                textSize = 12f
            })
        }
    }

    private fun renderLibraryContent(query: String) {
        val container = binding.libraryContentContainer
        container.removeAllViews()

        val filtered = OsCatalog.filterApps(query)
        if (filtered.isEmpty()) {
            container.addView(TextView(activity).apply {
                text = "Tidak ada aplikasi yang cocok dengan \"$query\"."
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 14f
                setPadding(16, 24, 16, 24)
            })
            return
        }

        val grouped = OsCatalog.groupByCategory(filtered)
        grouped.forEach { (category, apps) ->
            val header = TextView(activity).apply {
                text = category.title
                setTextColor(Color.parseColor("#B3FFFFFF"))
                textSize = 13f
                paint.isFakeBoldText = true
                setPadding(8, 20, 8, 10)
            }
            container.addView(header)

            apps.forEach { app ->
                val row = LinearLayout(activity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 14f, activity)
                    setPadding(24, 20, 24, 20)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 12 }
                    setOnClickListener {
                        SystemCore.triggerHaptic(activity)
                        stateManager.openApp(app.id)
                    }
                }

                row.addView(TextView(activity).apply {
                    text = app.iconEmoji
                    textSize = 22f
                    setPadding(0, 0, 24, 0)
                })
                row.addView(TextView(activity).apply {
                    text = app.name
                    setTextColor(Color.WHITE)
                    textSize = 16f
                    paint.isFakeBoldText = true
                })
                container.addView(row)
            }
        }
    }

    fun render(state: OsUiState) {
        binding.rootContainer.background =
            SystemCore.createWallpaperDrawable(state.wallpaper.topHex, state.wallpaper.bottomHex)

        // Lock Screen info
        binding.tvLockTime.text = SystemCore.formatClockTime()
        binding.tvLockDate.text = SystemCore.formatLockDate()
        binding.tvLockStatus.text =
            "${state.controls.networkLabel} • Baterai ${SystemCore.formatBatteryStatus(state.controls.batteryPercent, state.controls.isCharging)}"

        renderLockNotifPreview(state)
        renderWidgets(state)

        // Overlay visibility
        if (state.screen == OsScreenState.LOCK_SCREEN) {
            SystemCore.showOverlayWithSpring(binding.lockScreenOverlay)
        } else {
            SystemCore.hideOverlaySmooth(binding.lockScreenOverlay)
        }

        if (state.screen == OsScreenState.APP_LIBRARY) {
            SystemCore.showOverlayWithSpring(binding.appLibraryOverlay)
        } else {
            SystemCore.hideOverlaySmooth(binding.appLibraryOverlay)
        }
    }

    private fun renderLockNotifPreview(state: OsUiState) {
        val container = binding.lockNotifPreview
        container.removeAllViews()
        state.notifications.take(2).forEach { notif ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                background = SystemCore.createRoundedDrawable(Color.parseColor("#B31E2430"), 16f, activity)
                setPadding(24, 18, 24, 18)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 12 }
                setOnClickListener { stateManager.navigateTo(OsScreenState.NOTIFICATION_CENTER) }
            }
            card.addView(TextView(activity).apply {
                text = "${notif.appName} • ${notif.title}"
                setTextColor(Color.WHITE)
                textSize = 14f
                paint.isFakeBoldText = true
            })
            card.addView(TextView(activity).apply {
                text = notif.message
                setTextColor(Color.parseColor("#CCFFFFFF"))
                textSize = 12f
            })
            container.addView(card)
        }
    }
}
