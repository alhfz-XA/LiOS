package com.example.androidapp.apps

import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.androidapp.core.DeviceBridge
import com.example.androidapp.core.SystemCore
import com.example.androidapp.data.AppId
import com.example.androidapp.data.OsStateManager
import com.example.androidapp.data.WallpaperStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class InternalAppsHost(
    private val activity: Activity,
    private val scope: CoroutineScope,
    private val deviceBridge: DeviceBridge,
    private val stateManager: OsStateManager,
    private val onLaunchCamera: () -> Unit,
    private val onPickPhoto: () -> Unit,
    private val onPickFile: () -> Unit
) {

    private var clockJob: Job? = null
    private val calcEngine = SystemCore.CalculatorEngine()

    fun releaseActiveApp() {
        clockJob?.cancel()
        clockJob = null
    }

    fun buildAppView(appId: AppId): View {
        releaseActiveApp()
        return when (appId) {
            AppId.SETTINGS -> buildSettingsView()
            AppId.CALCULATOR -> buildCalculatorView()
            AppId.CLOCK -> buildClockView()
            AppId.NOTES -> buildNotesView()
            AppId.FILES -> buildFilesView()
            AppId.CAMERA -> buildCameraView()
            AppId.PHOTOS -> buildPhotosView()
        }
    }

    // =========================================================================
    // SECTION 1: SETTINGS APP
    // =========================================================================
    private fun buildSettingsView(): View {
        val root = createScrollColumn()

        root.addView(sectionTitle("Informasi Perangkat (Android API)"))
        root.addView(infoCard(deviceBridge.getDeviceSummary()))

        root.addView(sectionTitle("Wallpaper iOS 26"))
        WallpaperStyle.entries.forEach { style ->
            val btn = actionButton("Gunakan: ${style.label}", style.bottomHex) {
                stateManager.setWallpaper(style)
                Toast.makeText(activity, "Wallpaper diubah ke ${style.label}", Toast.LENGTH_SHORT).show()
            }
            root.addView(btn)
        }

        root.addView(sectionTitle("Pintasan Sistem Android"))
        root.addView(actionButton("Buka Pengaturan Wi-Fi / Internet", "#0A84FF") {
            deviceBridge.openAndroidWifiSettings(activity)
        })
        root.addView(actionButton("Buka Pengaturan Sistem Android", "#636366") {
            deviceBridge.openAndroidSystemSettings(activity)
        })

        return wrapScroll(root)
    }

    // =========================================================================
    // SECTION 2: CALCULATOR APP
    // =========================================================================
    private fun buildCalculatorView(): View {
        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 16, 24, 24)
        }

        val display = TextView(activity).apply {
            text = calcEngine.displayText()
            setTextColor(Color.WHITE)
            textSize = 48f
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(16, 40, 16, 40)
        }
        root.addView(display)

        val grid = GridLayout(activity).apply {
            columnCount = 4
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        val keys = listOf(
            "AC", "+/-", "%", "÷",
            "7", "8", "9", "×",
            "4", "5", "6", "-",
            "1", "2", "3", "+",
            "0", ".", "=", "C"
        )

        keys.forEach { key ->
            val bgColor = when (key) {
                "÷", "×", "-", "+", "=" -> "#FF9F0A"
                "AC", "+/-", "%", "C" -> "#636366"
                else -> "#2C2C2E"
            }
            val btn = TextView(activity).apply {
                text = key
                setTextColor(Color.WHITE)
                textSize = 22f
                gravity = Gravity.CENTER
                background = SystemCore.createRoundedDrawable(Color.parseColor(bgColor), 28f, activity)
                setPadding(0, 34, 0, 34)
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    height = GridLayout.LayoutParams.WRAP_CONTENT
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(8, 8, 8, 8)
                }
                setOnClickListener {
                    SystemCore.triggerHaptic(activity, 12L)
                    display.text = when (key) {
                        "AC", "C" -> calcEngine.clear()
                        "+/-" -> calcEngine.toggleSign()
                        "%" -> calcEngine.percent()
                        "." -> calcEngine.inputDecimal()
                        "÷", "×", "-", "+" -> calcEngine.setOperator(key)
                        "=" -> calcEngine.evaluate()
                        else -> calcEngine.inputDigit(key)
                    }
                }
            }
            grid.addView(btn)
        }

        root.addView(grid)
        return root
    }

    // =========================================================================
    // SECTION 3: CLOCK APP (JAM, STOPWATCH, TIMER + DYNAMIC ISLAND)
    // =========================================================================
    private fun buildClockView(): View {
        val root = createScrollColumn()

        val tvNow = TextView(activity).apply {
            text = SystemCore.formatClockTime()
            setTextColor(Color.WHITE)
            textSize = 42f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        root.addView(tvNow)

        // Stopwatch section
        root.addView(sectionTitle("Stopwatch"))
        var swRunning = false
        var swElapsedMs = 0L
        val tvStopwatch = infoCard(SystemCore.formatStopwatch(0L))
        root.addView(tvStopwatch)

        val btnSwToggle = actionButton("Mulai Stopwatch", "#30D158") {}
        btnSwToggle.setOnClickListener {
            swRunning = !swRunning
            btnSwToggle.text = if (swRunning) "Jeda Stopwatch" else "Lanjut Stopwatch"
        }
        val btnSwReset = actionButton("Reset Stopwatch", "#636366") {
            swRunning = false
            swElapsedMs = 0L
            tvStopwatch.text = SystemCore.formatStopwatch(0L)
            btnSwToggle.text = "Mulai Stopwatch"
        }
        root.addView(btnSwToggle)
        root.addView(btnSwReset)

        // Timer section (terhubung ke Dynamic Island)
        root.addView(sectionTitle("Timer Cepat (1 Menit) + Dynamic Island"))
        var timerRunning = false
        var timerSec = 60
        val tvTimer = infoCard(SystemCore.formatCountdown(timerSec))
        root.addView(tvTimer)

        val btnTimerStart = actionButton("Mulai Timer 01:00", "#FF9F0A") {
            timerRunning = !timerRunning
            if (timerRunning) {
                stateManager.updateDynamicIsland("⏱️", SystemCore.formatCountdown(timerSec), "#FF9F0A")
            } else {
                stateManager.resetDynamicIsland()
            }
        }
        val btnTimerReset = actionButton("Reset Timer", "#636366") {
            timerRunning = false
            timerSec = 60
            tvTimer.text = SystemCore.formatCountdown(timerSec)
            stateManager.resetDynamicIsland()
        }
        root.addView(btnTimerStart)
        root.addView(btnTimerReset)

        clockJob = scope.launch {
            var tickCounter = 0
            while (isActive) {
                delay(100L)
                tickCounter++
                tvNow.text = SystemCore.formatClockTime()
                if (swRunning) {
                    swElapsedMs += 100L
                    tvStopwatch.text = SystemCore.formatStopwatch(swElapsedMs)
                }
                if (timerRunning && tickCounter % 10 == 0) {
                    if (timerSec > 0) {
                        timerSec--
                        val label = SystemCore.formatCountdown(timerSec)
                        tvTimer.text = label
                        stateManager.updateDynamicIsland("⏱️", label, "#FF9F0A")
                    } else {
                        timerRunning = false
                        stateManager.resetDynamicIsland()
                        stateManager.pushNotification(
                            "Clock",
                            "Timer Selesai",
                            "Hitungan mundur 1 menit telah selesai.",
                            SystemCore.formatClockTime()
                        )
                        Toast.makeText(activity, "Timer selesai!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        return wrapScroll(root)
    }

    // =========================================================================
    // SECTION 4: NOTES APP (APLIKASI INTERNAL)
    // =========================================================================
    private fun buildNotesView(): View {
        val root = createScrollColumn()

        val etTitle = EditText(activity).apply {
            hint = "Judul catatan..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#80FFFFFF"))
            background = SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 12f, activity)
            setPadding(24, 20, 24, 20)
        }
        val etBody = EditText(activity).apply {
            hint = "Tulis isi catatan..."
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#80FFFFFF"))
            background = SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 12f, activity)
            setPadding(24, 20, 24, 20)
            minLines = 3
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 }
        }

        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
        }

        fun renderNotes() {
            listContainer.removeAllViews()
            val notes = stateManager.state.value.notes
            if (notes.isEmpty()) {
                listContainer.addView(infoCard("Belum ada catatan tersimpan."))
                return
            }
            notes.forEach { note ->
                val card = LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 14f, activity)
                    setPadding(24, 18, 24, 18)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = 14 }
                }
                card.addView(TextView(activity).apply {
                    text = "${note.title}  (${note.updatedAt})"
                    setTextColor(Color.WHITE)
                    textSize = 15f
                    paint.isFakeBoldText = true
                })
                card.addView(TextView(activity).apply {
                    text = note.body
                    setTextColor(Color.parseColor("#CCFFFFFF"))
                    textSize = 13f
                })
                card.addView(TextView(activity).apply {
                    text = "Hapus"
                    setTextColor(Color.parseColor("#FF453A"))
                    textSize = 13f
                    setPadding(0, 12, 0, 0)
                    setOnClickListener {
                        stateManager.deleteNote(note.id)
                        renderNotes()
                    }
                })
                listContainer.addView(card)
            }
        }

        val btnSave = actionButton("Simpan Catatan", "#FFD60A") {
            val title = etTitle.text.toString().trim()
            val body = etBody.text.toString().trim()
            if (title.isEmpty()) {
                Toast.makeText(activity, "Judul tidak boleh kosong.", Toast.LENGTH_SHORT).show()
            } else {
                stateManager.addNote(title, body, SystemCore.formatClockTime())
                etTitle.setText("")
                etBody.setText("")
                renderNotes()
            }
        }

        root.addView(etTitle)
        root.addView(etBody)
        root.addView(btnSave)
        root.addView(sectionTitle("Catatan Tersimpan"))
        root.addView(listContainer)
        renderNotes()

        return wrapScroll(root)
    }

    // =========================================================================
    // SECTION 5: CAMERA, PHOTOS, & FILES (INTEGRASI API RESMI ANDROID)
    // =========================================================================
    private fun buildCameraView(): View {
        val root = createScrollColumn()
        root.addView(
            infoCard(
                "Kamera terintegrasi dengan API kamera resmi Android (ActivityResultContracts). " +
                    "Foto yang diambil akan dicatat dan dapat dilihat di aplikasi Photos."
            )
        )
        root.addView(actionButton("📷 Buka Kamera Perangkat", "#0A84FF") {
            onLaunchCamera()
        })
        return wrapScroll(root)
    }

    private fun buildPhotosView(): View {
        val root = createScrollColumn()
        root.addView(actionButton("🖼️ Pilih Foto dari Galeri Android", "#FF9F0A") {
            onPickPhoto()
        })

        val uris = stateManager.state.value.recentPhotoUris
        root.addView(sectionTitle("Foto Terbaru (${uris.size})"))

        if (uris.isEmpty()) {
            root.addView(infoCard("Belum ada foto dipilih. Ketuk tombol di atas untuk memilih foto."))
        } else {
            uris.forEach { uriStr ->
                val img = ImageView(activity).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        420
                    ).apply { bottomMargin = 16 }
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    try {
                        setImageURI(Uri.parse(uriStr))
                    } catch (_: Exception) {
                        setBackgroundColor(Color.DKGRAY)
                    }
                }
                root.addView(img)
            }
        }
        return wrapScroll(root)
    }

    private fun buildFilesView(): View {
        val root = createScrollColumn()
        root.addView(
            infoCard(
                "Menggunakan Storage Access Framework (SAF) resmi Android agar aman di API 29+ tanpa izin penyimpanan invasif."
            )
        )
        root.addView(actionButton("📁 Pilih Berkas Perangkat (SAF)", "#0A84FF") {
            onPickFile()
        })

        val files = stateManager.state.value.recentFileNames
        root.addView(sectionTitle("Riwayat Berkas Dibuka (${files.size})"))
        if (files.isEmpty()) {
            root.addView(infoCard("Belum ada berkas yang dipilih."))
        } else {
            files.forEach { name ->
                root.addView(infoCard("📄 $name"))
            }
        }
        return wrapScroll(root)
    }

    // =========================================================================
    // SECTION 6: HELPER KOMPONEN UI INTERNAL
    // =========================================================================
    private fun createScrollColumn(): LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(24, 16, 24, 32)
    }

    private fun wrapScroll(content: View): ScrollView = ScrollView(activity).apply {
        addView(content)
    }

    private fun sectionTitle(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.parseColor("#B3FFFFFF"))
        textSize = 13f
        paint.isFakeBoldText = true
        setPadding(4, 24, 4, 10)
    }

    private fun infoCard(text: String): TextView = TextView(activity).apply {
        this.text = text
        setTextColor(Color.WHITE)
        textSize = 14f
        background = SystemCore.createRoundedDrawable(Color.parseColor("#CC1E2430"), 14f, activity)
        setPadding(24, 20, 24, 20)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = 12 }
    }

    private fun actionButton(label: String, colorHex: String, onClick: () -> Unit): Button {
        return Button(activity).apply {
            text = label
            setTextColor(Color.WHITE)
            isAllCaps = false
            background = SystemCore.createRoundedDrawable(Color.parseColor(colorHex), 14f, activity)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 12 }
            setOnClickListener {
                SystemCore.triggerHaptic(activity)
                onClick()
            }
        }
    }
}
