package com.example.androidapp.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

// =========================================================================
// SECTION 1: MODEL & ENUM SISTEM OS
// =========================================================================
enum class AppId {
    SETTINGS,
    CAMERA,
    PHOTOS,
    CALCULATOR,
    CLOCK,
    NOTES,
    FILES
}

enum class AppCategory(val title: String) {
    SYSTEM("Sistem"),
    UTILITIES("Utilitas"),
    MEDIA("Media & Kreativitas"),
    PRODUCTIVITY("Catatan & Berkas")
}

enum class OsScreenState {
    LOCK_SCREEN,
    HOME_SCREEN,
    APP_LIBRARY,
    CONTROL_CENTER,
    NOTIFICATION_CENTER,
    INTERNAL_APP
}

enum class WallpaperStyle(val label: String, val topHex: String, val bottomHex: String) {
    MIDNIGHT_BLUE("Midnight Blue", "#0B132B", "#1C2541"),
    AURORA_PURPLE("Aurora Purple", "#1A103C", "#4C1D95"),
    DEEP_OCEAN("Deep Ocean", "#042F2E", "#0F766E"),
    GRAPHITE("Graphite Dark", "#111827", "#374151")
}

data class AppItem(
    val id: AppId,
    val name: String,
    val iconEmoji: String,
    val accentHex: String,
    val category: AppCategory,
    val isInDock: Boolean = false
)

data class NotificationItem(
    val id: Long,
    val appName: String,
    val title: String,
    val message: String,
    val timeLabel: String
)

data class DynamicIslandState(
    val icon: String = "●",
    val text: String = "iOS 26",
    val accentHex: String = "#30D158"
)

data class ControlState(
    val isTorchOn: Boolean = false,
    val isDndOn: Boolean = false,
    val brightnessPercent: Int = 70,
    val volumePercent: Int = 50,
    val networkLabel: String = "Wi-Fi",
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false
)

data class NoteEntry(
    val id: Long,
    val title: String,
    val body: String,
    val updatedAt: String
)

data class OsUiState(
    val screen: OsScreenState = OsScreenState.LOCK_SCREEN,
    val activeApp: AppId? = null,
    val wallpaper: WallpaperStyle = WallpaperStyle.MIDNIGHT_BLUE,
    val island: DynamicIslandState = DynamicIslandState(),
    val controls: ControlState = ControlState(),
    val notifications: List<NotificationItem> = emptyList(),
    val notes: List<NoteEntry> = emptyList(),
    val recentPhotoUris: List<String> = emptyList(),
    val recentFileNames: List<String> = emptyList()
)

// =========================================================================
// SECTION 2: KATALOG APLIKASI & HELPER FILTER (Dapat Diuji Unit Test)
// =========================================================================
object OsCatalog {
    val defaultApps: List<AppItem> = listOf(
        AppItem(AppId.SETTINGS, "Settings", "⚙️", "#636366", AppCategory.SYSTEM, isInDock = true),
        AppItem(AppId.CAMERA, "Camera", "📷", "#48484A", AppCategory.MEDIA, isInDock = true),
        AppItem(AppId.PHOTOS, "Photos", "🖼️", "#FF9F0A", AppCategory.MEDIA, isInDock = true),
        AppItem(AppId.NOTES, "Notes", "📝", "#FFD60A", AppCategory.PRODUCTIVITY, isInDock = true),
        AppItem(AppId.CALCULATOR, "Calculator", "🧮", "#FF9F0A", AppCategory.UTILITIES, isInDock = false),
        AppItem(AppId.CLOCK, "Clock", "⏱️", "#0A84FF", AppCategory.UTILITIES, isInDock = false),
        AppItem(AppId.FILES, "Files", "📁", "#0A84FF", AppCategory.PRODUCTIVITY, isInDock = false)
    )

    fun filterApps(query: String, apps: List<AppItem> = defaultApps): List<AppItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return apps
        return apps.filter {
            it.name.contains(trimmed, ignoreCase = true) ||
                it.category.title.contains(trimmed, ignoreCase = true)
        }
    }

    fun groupByCategory(apps: List<AppItem> = defaultApps): Map<AppCategory, List<AppItem>> {
        return apps.groupBy { it.category }
    }
}

// =========================================================================
// SECTION 3: STATE MANAGER & PERSISTENSI LOKAL
// =========================================================================
class OsStateManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<OsUiState> = _state.asStateFlow()

    private fun loadInitialState(): OsUiState {
        val savedWallpaper = prefs.getString(KEY_WALLPAPER, WallpaperStyle.MIDNIGHT_BLUE.name)
        val wallpaper = WallpaperStyle.entries.firstOrNull { it.name == savedWallpaper }
            ?: WallpaperStyle.MIDNIGHT_BLUE

        val initialNotifs = listOf(
            NotificationItem(
                id = 1L,
                appName = "iOS 26 System",
                title = "Selamat Datang",
                message = "Geser atau ketuk status bar kanan untuk Control Center, kiri untuk Notifikasi.",
                timeLabel = "Sekarang"
            )
        )

        return OsUiState(
            screen = OsScreenState.LOCK_SCREEN,
            wallpaper = wallpaper,
            notifications = initialNotifs,
            notes = loadNotes(),
            recentPhotoUris = loadStringList(KEY_PHOTOS),
            recentFileNames = loadStringList(KEY_FILES)
        )
    }

    fun navigateTo(screen: OsScreenState, appId: AppId? = null) {
        _state.update {
            it.copy(
                screen = screen,
                activeApp = if (screen == OsScreenState.INTERNAL_APP) appId else null
            )
        }
    }

    fun openApp(appId: AppId) {
        navigateTo(OsScreenState.INTERNAL_APP, appId)
    }

    fun goHome() {
        navigateTo(OsScreenState.HOME_SCREEN, null)
    }

    fun lockDevice() {
        navigateTo(OsScreenState.LOCK_SCREEN, null)
    }

    fun setWallpaper(style: WallpaperStyle) {
        prefs.edit().putString(KEY_WALLPAPER, style.name).apply()
        _state.update { it.copy(wallpaper = style) }
    }

    fun updateDynamicIsland(icon: String, text: String, accentHex: String = "#30D158") {
        _state.update {
            it.copy(island = DynamicIslandState(icon, text, accentHex))
        }
    }

    fun resetDynamicIsland() {
        _state.update { it.copy(island = DynamicIslandState()) }
    }

    fun updateControls(transform: (ControlState) -> ControlState) {
        _state.update { it.copy(controls = transform(it.controls)) }
    }

    fun pushNotification(appName: String, title: String, message: String, timeLabel: String) {
        if (_state.value.controls.isDndOn) return
        val item = NotificationItem(
            id = System.currentTimeMillis(),
            appName = appName,
            title = title,
            message = message,
            timeLabel = timeLabel
        )
        _state.update { it.copy(notifications = listOf(item) + it.notifications) }
    }

    fun clearNotifications() {
        _state.update { it.copy(notifications = emptyList()) }
    }

    fun addNote(title: String, body: String, updatedAt: String) {
        val entry = NoteEntry(System.currentTimeMillis(), title, body, updatedAt)
        val updated = listOf(entry) + _state.value.notes
        saveNotes(updated)
        _state.update { it.copy(notes = updated) }
    }

    fun deleteNote(noteId: Long) {
        val updated = _state.value.notes.filterNot { it.id == noteId }
        saveNotes(updated)
        _state.update { it.copy(notes = updated) }
    }

    fun addPhotoUri(uriString: String) {
        val updated = (listOf(uriString) + _state.value.recentPhotoUris).distinct().take(20)
        saveStringList(KEY_PHOTOS, updated)
        _state.update { it.copy(recentPhotoUris = updated) }
    }

    fun addFileName(name: String) {
        val updated = (listOf(name) + _state.value.recentFileNames).distinct().take(20)
        saveStringList(KEY_FILES, updated)
        _state.update { it.copy(recentFileNames = updated) }
    }

    private fun saveNotes(notes: List<NoteEntry>) {
        val array = JSONArray()
        notes.forEach { n ->
            array.put(
                JSONObject().apply {
                    put("id", n.id)
                    put("title", n.title)
                    put("body", n.body)
                    put("updatedAt", n.updatedAt)
                }
            )
        }
        prefs.edit().putString(KEY_NOTES, array.toString()).apply()
    }

    private fun loadNotes(): List<NoteEntry> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val obj = array.getJSONObject(index)
                NoteEntry(
                    id = obj.optLong("id", index.toLong()),
                    title = obj.optString("title", "Catatan"),
                    body = obj.optString("body", ""),
                    updatedAt = obj.optString("updatedAt", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveStringList(key: String, list: List<String>) {
        val array = JSONArray()
        list.forEach { array.put(it) }
        prefs.edit().putString(key, array.toString()).apply()
    }

    private fun loadStringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            List(array.length()) { i -> array.optString(i, "") }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val PREFS_NAME = "ios26_simulator_prefs"
        private const val KEY_WALLPAPER = "wallpaper_style"
        private const val KEY_NOTES = "internal_notes_json"
        private const val KEY_PHOTOS = "recent_photos_json"
        private const val KEY_FILES = "recent_files_json"
    }
}
