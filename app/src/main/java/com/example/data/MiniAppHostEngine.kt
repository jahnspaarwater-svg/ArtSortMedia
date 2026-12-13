package com.example.data

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MiniAppWindowActivity
import com.example.media.MemoryPressureGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Built-in independent Mini-Apps hosted inside SwipeDeck's shared lightweight Multitool Engine.
 * Just like WebApps sharing one browser, all Mini-Apps share SwipeDeck's core media/RAM/file
 * engines while remaining independently openable in tabs, as separate Android OS windows,
 * OR pinned as standalone Homescreen icons!
 */
enum class MiniAppId(
    val routeKey: String,
    val title: String,
    val shortLabel: String,
    val monogram: String,
    val subtitle: String,
    val accentHex: Long
) {
    FILES("FILES", "Dateiexplorer", "Explorer", "EX", "Galerie, Ordner & Tresor", 0xFFFBBF24L),
    CAD("CAD", "Infinity 3D-CAD", "3D-CAD", "3D", "Plasticity, CSG, Foto-Scan & PDF", 0xFF2DD4BFL),
    STUDIO("STUDIO", "Multi-Track Studio", "Studio", "MT", "Video-, Bild-, Text- & Audio-Schnitt", 0xFFEC4899L),
    DECK("DECK", "4× Sortier-Deck", "Deck", "4×", "4-Wege Swipe-Sortierer", 0xFFF97316L),
    MD("MD", "Markdown-Editor", "Notizen", "MD", "Dokumente, Listen & Querverweise", 0xFF818CF8L),
    INFINITY_CANVAS("INFINITY_CANVAS", "Infinity Canvas ∞", "Canvas", "∞", "Endlos-Zeichenbrett & Zeitraffer", 0xFFC084FCL),
    AUDIO_TOOLBOX("AUDIO_TOOLBOX", "3D/8D Audio-Toolbox", "Audio-FX", "8D", "Spatial Audio, Slowed & Looper", 0xFF8B5CF6L),
    QR_COLOR("QR_COLOR", "QR & Farb-Studio", "QR & Farbe", "QR", "Scanner, 3D-Relief & Pipette", 0xFF34D399L),
    TOOLS("TOOLS_SHOPPING", "Alltags-Hub", "Alltag", "AL", "Einkauf, Budget, Rechner & Sensoren", 0xFF38BDF8L),
    KITCHEN("KITCHEN_RECIPE", "Küche & Timer", "Küche", "KT", "Rezepte, Food-Prep & Multi-Timer", 0xFF10B981L),
    WEB("WEB", "Web-Canvas", "Web-App", "WB", "Offline HTML-Baukasten", 0xFF06B6D4L),
    IMAGE("IMAGE", "Bilder-Viewer", "Bilder", "IM", "Vollbild-Galerie & Diashow", 0xFF38BDF8L),
    VIDEO("VIDEO", "Video-Player", "Videos", "VD", "Hardware-Player & Schnitt", 0xFFA855F7L),
    AUDIO("AUDIO", "Musik-Player", "Musik", "AU", "Playlist & Hintergrund-Audio", 0xFF34D399L);

    companion object {
        fun fromRouteKey(key: String?): MiniAppId {
            if (key.isNullOrBlank()) return IMAGE
            val upper = key.uppercase()
            return when {
                upper == "CAD" -> CAD
                upper == "STUDIO" -> STUDIO
                upper == "FILES" -> FILES
                upper == "DECK" -> DECK
                upper == "MD" || upper == "TEXT" -> MD
                upper == "INFINITY_CANVAS" -> INFINITY_CANVAS
                upper == "AUDIO_TOOLBOX" -> AUDIO_TOOLBOX
                upper == "QR_COLOR" -> QR_COLOR
                upper.startsWith("TOOLS") -> TOOLS
                upper.startsWith("KITCHEN") -> KITCHEN
                upper.startsWith("WEB") -> WEB
                upper == "VIDEO" -> VIDEO
                upper == "AUDIO" -> AUDIO
                else -> IMAGE
            }
        }
    }
}

enum class RamProfileMode(val label: String, val thumbBudgetMb: Int, val summary: String) {
    ULTRA_LIGHT("Ultra-Leicht", 16, "Minimale Caches · ideal für ältere Geräte & Multitasking"),
    STANDARD("Standard", 36, "Ausgewogen zwischen Tempo & niedrigem RAM"),
    PRO("Pro", 72, "Größere Vorschau-Caches für große CAD/Video-Projekte")
}

data class MiniAppHostState(
    val openApps: List<MiniAppId> = listOf(MiniAppId.FILES),
    val activeApp: MiniAppId = MiniAppId.FILES,
    val detachedWindows: Set<MiniAppId> = emptySet(),
    val frozenTimestamps: Map<MiniAppId, Long> = emptyMap(),
    val taskbarEnabled: Boolean = true,
    val taskbarExpanded: Boolean = false,
    val ramProfile: RamProfileMode = RamProfileMode.ULTRA_LIGHT
)

/**
 * Lightweight Process-Shared Mini-App Host Registry.
 * - Tracks all open Mini-Apps across tabs & separate Android OS windows.
 * - Enforces single-foreground working RAM: switching Mini-Apps auto-freezes background
 *   Mini-Apps (persisting tiny <2 KB resume state while dropping heavy L1 bitmap caches).
 * - Supports launching any built-in Mini-App as a standalone Android Recents / Split-Screen window
 *   AND pinning any Mini-App directly as a standalone Android Homescreen Icon (PWA-style)!
 */
object MiniAppHostRegistry {
    const val EXTRA_MINI_APP_ROUTE = "swipedeck_miniapp_start_route"
    private const val FREEZE_FILE_NAME = "swipedeck_miniapp_host_state.json"

    private val _state = MutableStateFlow(MiniAppHostState())
    val state: StateFlow<MiniAppHostState> = _state.asStateFlow()

    @Volatile
    private var appFilesDir: File? = null

    fun init(context: Context) {
        val dir = context.applicationContext.filesDir
        if (appFilesDir != null) return
        appFilesDir = dir
        runCatching {
            val f = File(dir, FREEZE_FILE_NAME)
            if (!f.exists()) return
            val obj = JSONObject(f.readText())
            val openArr = obj.optJSONArray("open") ?: JSONArray()
            val openList = buildList {
                for (i in 0 until openArr.length()) {
                    val key = openArr.optString(i)
                    if (key.isNotBlank()) add(MiniAppId.fromRouteKey(key))
                }
            }.distinct().ifEmpty { listOf(MiniAppId.FILES) }
            val active = MiniAppId.fromRouteKey(obj.optString("active", openList.last().routeKey))
            val tbEnabled = obj.optBoolean("taskbarEnabled", true)
            val profileName = obj.optString("ramProfile", RamProfileMode.ULTRA_LIGHT.name)
            val profile = RamProfileMode.entries.firstOrNull { it.name == profileName } ?: RamProfileMode.ULTRA_LIGHT
            _state.value = _state.value.copy(
                openApps = openList,
                activeApp = active,
                taskbarEnabled = tbEnabled,
                ramProfile = profile
            )
        }
    }

    private fun persistLightweightState() {
        val dir = appFilesDir ?: return
        val cur = _state.value
        runCatching {
            val obj = JSONObject().apply {
                put("active", cur.activeApp.routeKey)
                put("taskbarEnabled", cur.taskbarEnabled)
                put("ramProfile", cur.ramProfile.name)
                put("open", JSONArray().apply { cur.openApps.forEach { put(it.routeKey) } })
            }
            File(dir, FREEZE_FILE_NAME).writeText(obj.toString())
        }
    }

    fun onMiniAppEntered(app: MiniAppId) {
        val cur = _state.value
        val nextOpen = if (app in cur.openApps) cur.openApps else (cur.openApps + app).takeLast(10)
        val nextFrozen = cur.frozenTimestamps.toMutableMap()
        if (cur.activeApp != app) {
            nextFrozen[cur.activeApp] = System.currentTimeMillis()
            nextFrozen.remove(app)
            MemoryPressureGuard.onStudioSwitched(app.routeKey)
        }
        _state.value = cur.copy(
            openApps = nextOpen,
            activeApp = app,
            frozenTimestamps = nextFrozen
        )
        persistLightweightState()
    }

    fun closeMiniAppAndFreeRam(app: MiniAppId): MiniAppId {
        val cur = _state.value
        val remaining = cur.openApps.filterNot { it == app }.ifEmpty { listOf(MiniAppId.FILES) }
        val nextActive = if (cur.activeApp == app) remaining.last() else cur.activeApp
        _state.value = cur.copy(
            openApps = remaining,
            activeApp = nextActive,
            frozenTimestamps = cur.frozenTimestamps - app
        )
        MemoryPressureGuard.onStudioSwitched("CLOSED_${app.routeKey}->${nextActive.routeKey}")
        MemoryPressureGuard.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        persistLightweightState()
        return nextActive
    }

    fun setTaskbarEnabled(enabled: Boolean) {
        _state.value = _state.value.copy(taskbarEnabled = enabled)
        persistLightweightState()
    }

    fun setTaskbarExpanded(expanded: Boolean) {
        _state.value = _state.value.copy(taskbarExpanded = expanded)
    }

    fun setRamProfile(profile: RamProfileMode) {
        _state.value = _state.value.copy(ramProfile = profile)
        if (profile == RamProfileMode.ULTRA_LIGHT) {
            MemoryPressureGuard.onTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        }
        persistLightweightState()
    }

    fun markDetachedWindow(app: MiniAppId, open: Boolean) {
        val cur = _state.value
        val nextDetached = if (open) cur.detachedWindows + app else cur.detachedWindows - app
        val nextOpen = if (open && app !in cur.openApps) (cur.openApps + app).takeLast(10) else cur.openApps
        _state.value = cur.copy(openApps = nextOpen, detachedWindows = nextDetached)
    }

    /**
     * Launches any built-in Mini-App as a separate Android OS App Window in Recents & Split-Screen,
     * sharing the exact same single lightweight SwipeDeck APK & core engine!
     */
    fun launchInSeparateAndroidWindow(context: Context, app: MiniAppId) {
        val intent = buildStandaloneWindowIntent(context, app)
        markDetachedWindow(app, true)
        runCatching { context.startActivity(intent) }
    }

    /**
     * Pins any integrated Mini-App directly onto the Android Homescreen as its own standalone
     * App Icon (PWA-style — zero permissions, opens directly in its own Android OS window!).
     */
    fun pinMiniAppToHomeScreen(context: Context, app: MiniAppId): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val bmp = renderMiniAppIconBitmap(app)
        return try {
            val shortcut = ShortcutInfoCompat.Builder(context, "swipedeck_miniapp_${app.routeKey.lowercase()}")
                .setShortLabel(app.shortLabel)
                .setLongLabel("SwipeDeck · ${app.title}")
                .setIcon(IconCompat.createWithBitmap(bmp))
                .setIntent(buildStandaloneWindowIntent(context, app))
                .build()
            ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        } catch (_: Throwable) {
            false
        }
    }

    private fun buildStandaloneWindowIntent(context: Context, app: MiniAppId): Intent {
        return Intent(context, MiniAppWindowActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse("swipedeck://miniapp/${app.routeKey.lowercase()}")
            putExtra(EXTRA_MINI_APP_ROUTE, app.routeKey)
            addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    private fun renderMiniAppIconBitmap(app: MiniAppId): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val accentInt = app.accentHex.toInt()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, size.toFloat(), size.toFloat(),
                0xFF0D1526.toInt(), 0xFF182742.toInt(),
                Shader.TileMode.CLAMP
            )
        }
        val rect = RectF(6f, 6f, size - 6f, size - 6f)
        c.drawRoundRect(rect, 30f, 30f, bgPaint)

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 5f
            color = accentInt
        }
        c.drawRoundRect(rect, 30f, 30f, strokePaint)

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInt
            textSize = if (app.monogram.length == 1) 56f else 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val yPos = size * 0.5f - (textPaint.descent() + textPaint.ascent()) * 0.5f
        c.drawText(app.monogram, size * 0.5f, yPos, textPaint)
        return bmp
    }
}
