package com.example.androidapp.ui

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.androidapp.apps.InternalAppsHost
import com.example.androidapp.core.DeviceBridge
import com.example.androidapp.core.SystemCore
import com.example.androidapp.data.AppCatalogHelper
import com.example.androidapp.data.AppId
import com.example.androidapp.data.OsCatalog
import com.example.androidapp.data.OsScreenState
import com.example.androidapp.data.OsStateManager
import com.example.androidapp.databinding.ActivityMainBinding
import com.example.androidapp.shell.HomeShell
import com.example.androidapp.shell.SystemShell
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var deviceBridge: DeviceBridge
    private lateinit var stateManager: OsStateManager
    private lateinit var systemShell: SystemShell
    private lateinit var homeShell: HomeShell
    private lateinit var internalAppsHost: InternalAppsHost

    private var lastRenderedApp: AppId? = null

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                takePicturePreviewLauncher.launch(null)
            } else {
                Toast.makeText(this, "Izin kamera ditolak.", Toast.LENGTH_SHORT).show()
            }
        }

    private val takePicturePreviewLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
            if (bitmap != null) {
                stateManager.pushNotification(
                    "Camera",
                    "Foto Diambil",
                    "Pratinjau foto berhasil ditangkap (${bitmap.width}x${bitmap.height}).",
                    SystemCore.formatClockTime()
                )
                Toast.makeText(this, "Foto berhasil diambil!", Toast.LENGTH_SHORT).show()
            }
        }

    private val pickPhotoLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: Exception) {
                    // Abaikan jika provider tidak mendukung persistable permission
                }
                stateManager.addPhotoUri(uri.toString())
                if (stateManager.state.value.activeApp == AppId.PHOTOS) {
                    mountInternalApp(AppId.PHOTOS)
                }
            }
        }

    private val pickFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            if (uri != null) {
                val fileName = resolveFileName(uri)
                stateManager.addFileName(fileName)
                if (stateManager.state.value.activeApp == AppId.FILES) {
                    mountInternalApp(AppId.FILES)
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        deviceBridge = DeviceBridge(this)
        stateManager = OsStateManager(this)

        systemShell = SystemShell(this, binding, deviceBridge, stateManager)
        homeShell = HomeShell(this, binding, stateManager) { systemShell.toggleTorch() }
        internalAppsHost = InternalAppsHost(
            activity = this,
            scope = lifecycleScope,
            deviceBridge = deviceBridge,
            stateManager = stateManager,
            onLaunchCamera = { launchCameraSafely() },
            onPickPhoto = { pickPhotoLauncher.launch(arrayOf("image/*")) },
            onPickFile = { pickFileLauncher.launch(arrayOf("*/*")) }
        )

        systemShell.setup()
        homeShell.setup()
        setupAppHostHeader()
        setupBackNavigation()
        observeOsState()
    }

    override fun onResume() {
        super.onResume()
        systemShell.syncDeviceControls()
    }

    override fun onDestroy() {
        internalAppsHost.releaseActiveApp()
        super.onDestroy()
    }

    private fun setupAppHostHeader() {
        binding.btnAppHostClose.setOnClickListener {
            SystemCore.triggerHaptic(this)
            stateManager.goHome()
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when (stateManager.state.value.screen) {
                    OsScreenState.HOME_SCREEN -> moveTaskToBack(true)
                    OsScreenState.LOCK_SCREEN -> moveTaskToBack(true)
                    else -> stateManager.goHome()
                }
            }
        })
    }

    private fun observeOsState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                stateManager.state.collect { state ->
                    systemShell.render(state)
                    homeShell.render(state)

                    if (state.screen == OsScreenState.INTERNAL_APP && state.activeApp != null) {
                        if (lastRenderedApp != state.activeApp) {
                            mountInternalApp(state.activeApp)
                        }
                        SystemCore.showOverlayWithSpring(binding.appHostOverlay)
                    } else {
                        if (lastRenderedApp != null) {
                            internalAppsHost.releaseActiveApp()
                            lastRenderedApp = null
                        }
                        SystemCore.hideOverlaySmooth(binding.appHostOverlay)
                    }
                }
            }
        }
    }

    private fun mountInternalApp(appId: AppId) {
        lastRenderedApp = appId
        val appMeta = OsCatalog.defaultApps.firstOrNull { it.id == appId }
        binding.tvAppHostTitle.text = "${appMeta?.iconEmoji.orEmpty()}  ${appMeta?.name ?: appId.name}"
        binding.appHostBody.removeAllViews()
        binding.appHostBody.addView(internalAppsHost.buildAppView(appId))
    }

    private fun launchCameraSafely() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            takePicturePreviewLauncher.launch(null)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun resolveFileName(uri: Uri): String {
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx) ?: uri.lastPathSegment ?: "Berkas"
            }
        }
        return uri.lastPathSegment ?: "Berkas"
    }
}
