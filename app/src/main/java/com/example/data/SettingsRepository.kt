package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hybrid_settings")

enum class SettingsAnchor {
    TOP,
    APPEARANCE,
    PLAYER_BARS,
    PLAYLISTS,
    GESTURES,
    VIEWERS,
    TEXT_OVERLAY,
    FILE_MANAGER
}

enum class DuplicatePolicy(val label: String) {
    SKIP("Überspringen"),
    OVERWRITE("Überschreiben"),
    KEEP_BOTH("Beide behalten")
}

enum class EditFilter(val label: String) {
    NONE("Original"),
    GRAYSCALE("Graustufen"),
    SEPIA("Sepia"),
    INVERT("Invertieren")
}

data class AppSettings(
    // Appearance (Dark-only studio with free accent color + OLED Pure Black toggle)
    val accentColorHex: Long = 0xFFFF8A3DL, // Vibrant Warm Orange default per spec
    val themeOledBlack: Boolean = false,
    val fontScale: Float = 1.0f,
    val cornerRadiusDp: Int = 24,
    val keepScreenOn: Boolean = false,
    val trackListMarginCm: Float = 0.6f,
    val showContextButtons: Boolean = false,
    // Player Bars
    val autoHideSeconds: Int = 4,
    val barAlpha: Float = 0.94f,
    val showDragHandle: Boolean = true,
    val showTitleStrip: Boolean = true,
    val titleStripAlpha: Float = 0.68f,
    // Audio & Playback
    val mediaLoop: Boolean = true,
    val playbackSpeed: Float = 1.0f,
    val showAudioThumbnail: Boolean = true,
    val defaultShuffle: Boolean = false,
    val defaultRepeatOne: Boolean = false,
    // Playlists & Floating Icons
    val iconSizeDp: Int = 52,
    val iconShowLabel: Boolean = false,
    val auraEnabled: Boolean = true,
    val auraIntensity: Float = 0.55f,
    val duplicatePolicy: DuplicatePolicy = DuplicatePolicy.SKIP,
    val m3uRelative: Boolean = true,
    // Gestures & Navigation
    val swipeThresholdPx: Int = 115,
    val holdMarkMs: Int = 500,
    val showMediaSwitcherBar: Boolean = true,
    val textTwoFingerListGesture: Boolean = true,
    val blockSystemBackEdge: Boolean = false,
    // Image / Slideshow / Video
    val imageMaxZoom: Float = 6f,
    val imageBgIndex: Int = 0, // 0=Schwarz, 1=Dunkel, 2=Weiß
    val slideshowIntervalSeconds: Int = 5,
    val slideshowAutostart: Boolean = false,
    val muteVideosDefault: Boolean = false,
    val videoLoopDefault: Boolean = true,
    val pauseMusicInVideo: Boolean = false,
    val pauseVideoOnTextOverlay: Boolean = false,
    val pauseVideoOnTrackList: Boolean = false,
    // Text Overlay
    val textFieldAlpha: Float = 0.50f,
    val textKeepBackground: Boolean = true,
    val textBgColorIndex: Int = 0, // 0=Obsidian, 1=Warm Paper Dark, 2=Sepia Glass, 3=Midnight Blue
    // File Manager
    val fmSortMode: Int = 0, // 0=Name, 1=Datum, 2=Größe, 3=Typ
    val fmSortDescending: Boolean = false,
    val fmShowHidden: Boolean = false,
    val fmGridView: Boolean = false,
    val fmConfirmDelete: Boolean = true,
    // Persisted paths & switcher offset
    val lastFolderPath: String = "",
    val switcherOffsetX: Float = 0f,
    val switcherOffsetY: Float = 0f
)

class SettingsRepository(private val context: Context) {

    private object K {
        val ACCENT_COLOR = longPreferencesKey("accent_color_hex")
        val OLED_BLACK = booleanPreferencesKey("theme_oled_black")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val CORNER_RADIUS = intPreferencesKey("corner_radius_dp")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val TRACK_MARGIN_CM = floatPreferencesKey("track_list_margin_cm")
        val SHOW_CTX_BUTTONS = booleanPreferencesKey("show_context_buttons")
        val BLOCK_BACK_EDGE = booleanPreferencesKey("block_system_back_edge")
        val IMAGE_BG_INDEX = intPreferencesKey("image_bg_index")
        val AUTO_HIDE_SEC = intPreferencesKey("auto_hide_seconds")
        val BAR_ALPHA = floatPreferencesKey("bar_alpha")
        val SHOW_DRAG_HANDLE = booleanPreferencesKey("show_drag_handle")
        val SHOW_TITLE_STRIP = booleanPreferencesKey("show_title_strip")
        val TITLE_STRIP_ALPHA = floatPreferencesKey("title_strip_alpha")
        val MEDIA_LOOP = booleanPreferencesKey("media_loop")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val SHOW_AUDIO_THUMB = booleanPreferencesKey("show_audio_thumbnail")
        val DEFAULT_SHUFFLE = booleanPreferencesKey("default_shuffle")
        val DEFAULT_REPEAT = booleanPreferencesKey("default_repeat_one")
        val ICON_SIZE = intPreferencesKey("icon_size_dp")
        val ICON_SHOW_LABEL = booleanPreferencesKey("icon_show_label")
        val AURA_ENABLED = booleanPreferencesKey("aura_enabled")
        val AURA_INTENSITY = floatPreferencesKey("aura_intensity")
        val DUPLICATE_POLICY = intPreferencesKey("duplicate_policy")
        val M3U_RELATIVE = booleanPreferencesKey("m3u_relative")
        val SWIPE_THRESHOLD = intPreferencesKey("swipe_threshold_px")
        val HOLD_MARK_MS = intPreferencesKey("hold_mark_ms")
        val SHOW_SWITCHER = booleanPreferencesKey("show_media_switcher_bar")
        val TEXT_TWO_FINGER = booleanPreferencesKey("text_two_finger_list")
        val IMAGE_MAX_ZOOM = floatPreferencesKey("image_max_zoom")
        val SLIDESHOW_INTERVAL = intPreferencesKey("slideshow_interval_sec")
        val SLIDESHOW_AUTO = booleanPreferencesKey("slideshow_autostart")
        val MUTE_VIDEO_DEF = booleanPreferencesKey("mute_videos_default")
        val VIDEO_LOOP_DEF = booleanPreferencesKey("video_loop_default")
        val PAUSE_MUSIC_IN_VIDEO = booleanPreferencesKey("pause_music_in_video")
        val PAUSE_VIDEO_ON_TEXT = booleanPreferencesKey("pause_video_on_text")
        val PAUSE_VIDEO_ON_TRACKS = booleanPreferencesKey("pause_video_on_tracks")
        val TEXT_ALPHA = floatPreferencesKey("text_field_alpha")
        val TEXT_KEEP_BG = booleanPreferencesKey("text_keep_background")
        val TEXT_BG_INDEX = intPreferencesKey("text_bg_color_index")
        val FM_SORT_MODE = intPreferencesKey("fm_sort_mode")
        val FM_SORT_DESC = booleanPreferencesKey("fm_sort_desc")
        val FM_SHOW_HIDDEN = booleanPreferencesKey("fm_show_hidden")
        val FM_GRID_VIEW = booleanPreferencesKey("fm_grid_view")
        val FM_CONFIRM_DELETE = booleanPreferencesKey("fm_confirm_delete")
        val LAST_FOLDER = stringPreferencesKey("last_folder_path")
        val SWITCHER_X = floatPreferencesKey("switcher_offset_x")
        val SWITCHER_Y = floatPreferencesKey("switcher_offset_y")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { p ->
        val dupOrdinal = (p[K.DUPLICATE_POLICY] ?: 0).coerceIn(0, DuplicatePolicy.entries.lastIndex)
        AppSettings(
            accentColorHex = p[K.ACCENT_COLOR] ?: 0xFFFF8A3DL,
            themeOledBlack = p[K.OLED_BLACK] ?: false,
            fontScale = (p[K.FONT_SCALE] ?: 1.0f).coerceIn(0.8f, 1.4f),
            cornerRadiusDp = (p[K.CORNER_RADIUS] ?: 24).coerceIn(8, 36),
            keepScreenOn = p[K.KEEP_SCREEN_ON] ?: false,
            trackListMarginCm = (p[K.TRACK_MARGIN_CM] ?: 0.6f).coerceIn(0f, 2.0f),
            showContextButtons = p[K.SHOW_CTX_BUTTONS] ?: false,
            autoHideSeconds = (p[K.AUTO_HIDE_SEC] ?: 4).coerceIn(2, 15),
            barAlpha = (p[K.BAR_ALPHA] ?: 0.94f).coerceIn(0.35f, 1.0f),
            showDragHandle = p[K.SHOW_DRAG_HANDLE] ?: true,
            showTitleStrip = p[K.SHOW_TITLE_STRIP] ?: true,
            titleStripAlpha = (p[K.TITLE_STRIP_ALPHA] ?: 0.68f).coerceIn(0.25f, 1.0f),
            mediaLoop = p[K.MEDIA_LOOP] ?: true,
            playbackSpeed = (p[K.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            showAudioThumbnail = p[K.SHOW_AUDIO_THUMB] ?: true,
            defaultShuffle = p[K.DEFAULT_SHUFFLE] ?: false,
            defaultRepeatOne = p[K.DEFAULT_REPEAT] ?: false,
            iconSizeDp = (p[K.ICON_SIZE] ?: 52).coerceIn(40, 72),
            iconShowLabel = p[K.ICON_SHOW_LABEL] ?: false,
            auraEnabled = p[K.AURA_ENABLED] ?: true,
            auraIntensity = (p[K.AURA_INTENSITY] ?: 0.55f).coerceIn(0.15f, 1.0f),
            duplicatePolicy = DuplicatePolicy.entries[dupOrdinal],
            m3uRelative = p[K.M3U_RELATIVE] ?: true,
            swipeThresholdPx = (p[K.SWIPE_THRESHOLD] ?: 115).coerceIn(60, 240),
            holdMarkMs = (p[K.HOLD_MARK_MS] ?: 500).coerceIn(250, 1500),
            showMediaSwitcherBar = p[K.SHOW_SWITCHER] ?: true,
            textTwoFingerListGesture = p[K.TEXT_TWO_FINGER] ?: true,
            blockSystemBackEdge = p[K.BLOCK_BACK_EDGE] ?: false,
            imageMaxZoom = (p[K.IMAGE_MAX_ZOOM] ?: 6f).coerceIn(2f, 10f),
            imageBgIndex = (p[K.IMAGE_BG_INDEX] ?: 0).coerceIn(0, 2),
            slideshowIntervalSeconds = (p[K.SLIDESHOW_INTERVAL] ?: 5).coerceIn(2, 20),
            slideshowAutostart = p[K.SLIDESHOW_AUTO] ?: false,
            muteVideosDefault = p[K.MUTE_VIDEO_DEF] ?: false,
            videoLoopDefault = p[K.VIDEO_LOOP_DEF] ?: true,
            pauseMusicInVideo = p[K.PAUSE_MUSIC_IN_VIDEO] ?: false,
            pauseVideoOnTextOverlay = p[K.PAUSE_VIDEO_ON_TEXT] ?: false,
            pauseVideoOnTrackList = p[K.PAUSE_VIDEO_ON_TRACKS] ?: false,
            textFieldAlpha = (p[K.TEXT_ALPHA] ?: 0.50f).coerceIn(0.15f, 0.95f),
            textKeepBackground = p[K.TEXT_KEEP_BG] ?: true,
            textBgColorIndex = (p[K.TEXT_BG_INDEX] ?: 0).coerceIn(0, 3),
            fmSortMode = (p[K.FM_SORT_MODE] ?: 0).coerceIn(0, 3),
            fmSortDescending = p[K.FM_SORT_DESC] ?: false,
            fmShowHidden = p[K.FM_SHOW_HIDDEN] ?: false,
            fmGridView = p[K.FM_GRID_VIEW] ?: false,
            fmConfirmDelete = p[K.FM_CONFIRM_DELETE] ?: true,
            lastFolderPath = p[K.LAST_FOLDER] ?: "",
            switcherOffsetX = p[K.SWITCHER_X] ?: 0f,
            switcherOffsetY = p[K.SWITCHER_Y] ?: 0f
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings, current: AppSettings) {
        val next = transform(current)
        saveAll(next)
    }

    suspend fun saveAll(s: AppSettings) {
        context.settingsDataStore.edit { p ->
            p[K.ACCENT_COLOR] = s.accentColorHex
            p[K.OLED_BLACK] = s.themeOledBlack
            p[K.FONT_SCALE] = s.fontScale.coerceIn(0.8f, 1.4f)
            p[K.CORNER_RADIUS] = s.cornerRadiusDp.coerceIn(8, 36)
            p[K.KEEP_SCREEN_ON] = s.keepScreenOn
            p[K.TRACK_MARGIN_CM] = s.trackListMarginCm.coerceIn(0f, 2.0f)
            p[K.SHOW_CTX_BUTTONS] = s.showContextButtons
            p[K.BLOCK_BACK_EDGE] = s.blockSystemBackEdge
            p[K.IMAGE_BG_INDEX] = s.imageBgIndex.coerceIn(0, 2)
            p[K.AUTO_HIDE_SEC] = s.autoHideSeconds.coerceIn(2, 15)
            p[K.BAR_ALPHA] = s.barAlpha.coerceIn(0.35f, 1.0f)
            p[K.SHOW_DRAG_HANDLE] = s.showDragHandle
            p[K.SHOW_TITLE_STRIP] = s.showTitleStrip
            p[K.TITLE_STRIP_ALPHA] = s.titleStripAlpha.coerceIn(0.25f, 1.0f)
            p[K.MEDIA_LOOP] = s.mediaLoop
            p[K.PLAYBACK_SPEED] = s.playbackSpeed.coerceIn(0.5f, 2.0f)
            p[K.SHOW_AUDIO_THUMB] = s.showAudioThumbnail
            p[K.DEFAULT_SHUFFLE] = s.defaultShuffle
            p[K.DEFAULT_REPEAT] = s.defaultRepeatOne
            p[K.ICON_SIZE] = s.iconSizeDp.coerceIn(40, 72)
            p[K.ICON_SHOW_LABEL] = s.iconShowLabel
            p[K.AURA_ENABLED] = s.auraEnabled
            p[K.AURA_INTENSITY] = s.auraIntensity.coerceIn(0.15f, 1.0f)
            p[K.DUPLICATE_POLICY] = s.duplicatePolicy.ordinal
            p[K.M3U_RELATIVE] = s.m3uRelative
            p[K.SWIPE_THRESHOLD] = s.swipeThresholdPx.coerceIn(60, 240)
            p[K.HOLD_MARK_MS] = s.holdMarkMs.coerceIn(250, 1500)
            p[K.SHOW_SWITCHER] = s.showMediaSwitcherBar
            p[K.TEXT_TWO_FINGER] = s.textTwoFingerListGesture
            p[K.IMAGE_MAX_ZOOM] = s.imageMaxZoom.coerceIn(2f, 10f)
            p[K.SLIDESHOW_INTERVAL] = s.slideshowIntervalSeconds.coerceIn(2, 20)
            p[K.SLIDESHOW_AUTO] = s.slideshowAutostart
            p[K.MUTE_VIDEO_DEF] = s.muteVideosDefault
            p[K.VIDEO_LOOP_DEF] = s.videoLoopDefault
            p[K.PAUSE_MUSIC_IN_VIDEO] = s.pauseMusicInVideo
            p[K.PAUSE_VIDEO_ON_TEXT] = s.pauseVideoOnTextOverlay
            p[K.PAUSE_VIDEO_ON_TRACKS] = s.pauseVideoOnTrackList
            p[K.TEXT_ALPHA] = s.textFieldAlpha.coerceIn(0.15f, 0.95f)
            p[K.TEXT_KEEP_BG] = s.textKeepBackground
            p[K.TEXT_BG_INDEX] = s.textBgColorIndex.coerceIn(0, 3)
            p[K.FM_SORT_MODE] = s.fmSortMode.coerceIn(0, 3)
            p[K.FM_SORT_DESC] = s.fmSortDescending
            p[K.FM_SHOW_HIDDEN] = s.fmShowHidden
            p[K.FM_GRID_VIEW] = s.fmGridView
            p[K.FM_CONFIRM_DELETE] = s.fmConfirmDelete
            p[K.LAST_FOLDER] = s.lastFolderPath
            p[K.SWITCHER_X] = s.switcherOffsetX
            p[K.SWITCHER_Y] = s.switcherOffsetY
        }
    }

    fun exportToJson(s: AppSettings, playlists: List<MediaCollectionEntity>): String {
        val root = JSONObject()
        val settingsObj = JSONObject().apply {
            put("accentColorHex", s.accentColorHex)
            put("themeOledBlack", s.themeOledBlack)
            put("fontScale", s.fontScale.toDouble())
            put("cornerRadiusDp", s.cornerRadiusDp)
            put("keepScreenOn", s.keepScreenOn)
            put("trackListMarginCm", s.trackListMarginCm.toDouble())
            put("showContextButtons", s.showContextButtons)
            put("blockSystemBackEdge", s.blockSystemBackEdge)
            put("imageBgIndex", s.imageBgIndex)
            put("autoHideSeconds", s.autoHideSeconds)
            put("barAlpha", s.barAlpha.toDouble())
            put("showDragHandle", s.showDragHandle)
            put("showTitleStrip", s.showTitleStrip)
            put("titleStripAlpha", s.titleStripAlpha.toDouble())
            put("mediaLoop", s.mediaLoop)
            put("playbackSpeed", s.playbackSpeed.toDouble())
            put("showAudioThumbnail", s.showAudioThumbnail)
            put("iconSizeDp", s.iconSizeDp)
            put("iconShowLabel", s.iconShowLabel)
            put("auraEnabled", s.auraEnabled)
            put("auraIntensity", s.auraIntensity.toDouble())
            put("duplicatePolicy", s.duplicatePolicy.ordinal)
            put("m3uRelative", s.m3uRelative)
            put("swipeThresholdPx", s.swipeThresholdPx)
            put("holdMarkMs", s.holdMarkMs)
            put("showMediaSwitcherBar", s.showMediaSwitcherBar)
            put("textTwoFingerListGesture", s.textTwoFingerListGesture)
            put("imageMaxZoom", s.imageMaxZoom.toDouble())
            put("slideshowIntervalSeconds", s.slideshowIntervalSeconds)
            put("muteVideosDefault", s.muteVideosDefault)
            put("videoLoopDefault", s.videoLoopDefault)
            put("pauseMusicInVideo", s.pauseMusicInVideo)
            put("pauseVideoOnTextOverlay", s.pauseVideoOnTextOverlay)
            put("pauseVideoOnTrackList", s.pauseVideoOnTrackList)
            put("textFieldAlpha", s.textFieldAlpha.toDouble())
            put("textKeepBackground", s.textKeepBackground)
            put("textBgColorIndex", s.textBgColorIndex)
            put("fmSortMode", s.fmSortMode)
            put("fmSortDescending", s.fmSortDescending)
            put("fmShowHidden", s.fmShowHidden)
            put("fmGridView", s.fmGridView)
            put("fmConfirmDelete", s.fmConfirmDelete)
        }
        root.put("settings", settingsObj)
        val plArray = org.json.JSONArray()
        playlists.forEach { pl ->
            plArray.put(
                JSONObject().apply {
                    put("name", pl.name)
                    put("kind", pl.kind.name)
                    put("colorHex", pl.colorHex)
                    put("iconKey", pl.iconKey)
                    put("folderPath", pl.folderPath)
                    put("assignmentAction", pl.assignmentAction.name)
                    put("isPinnedFloating", pl.isPinnedFloating)
                }
            )
        }
        root.put("playlists", plArray)
        return root.toString(2)
    }

    suspend fun importFromJson(jsonText: String, current: AppSettings): Boolean {
        return try {
            val root = JSONObject(jsonText)
            val obj = root.optJSONObject("settings") ?: root
            val updated = current.copy(
                accentColorHex = obj.optLong("accentColorHex", current.accentColorHex),
                themeOledBlack = obj.optBoolean("themeOledBlack", current.themeOledBlack),
                fontScale = obj.optDouble("fontScale", current.fontScale.toDouble()).toFloat(),
                cornerRadiusDp = obj.optInt("cornerRadiusDp", current.cornerRadiusDp),
                keepScreenOn = obj.optBoolean("keepScreenOn", current.keepScreenOn),
                trackListMarginCm = obj.optDouble("trackListMarginCm", current.trackListMarginCm.toDouble()).toFloat(),
                showContextButtons = obj.optBoolean("showContextButtons", current.showContextButtons),
                blockSystemBackEdge = obj.optBoolean("blockSystemBackEdge", current.blockSystemBackEdge),
                imageBgIndex = obj.optInt("imageBgIndex", current.imageBgIndex),
                autoHideSeconds = obj.optInt("autoHideSeconds", current.autoHideSeconds),
                barAlpha = obj.optDouble("barAlpha", current.barAlpha.toDouble()).toFloat(),
                showDragHandle = obj.optBoolean("showDragHandle", current.showDragHandle),
                showTitleStrip = obj.optBoolean("showTitleStrip", current.showTitleStrip),
                titleStripAlpha = obj.optDouble("titleStripAlpha", current.titleStripAlpha.toDouble()).toFloat(),
                mediaLoop = obj.optBoolean("mediaLoop", current.mediaLoop),
                playbackSpeed = obj.optDouble("playbackSpeed", current.playbackSpeed.toDouble()).toFloat(),
                showAudioThumbnail = obj.optBoolean("showAudioThumbnail", current.showAudioThumbnail),
                iconSizeDp = obj.optInt("iconSizeDp", current.iconSizeDp),
                iconShowLabel = obj.optBoolean("iconShowLabel", current.iconShowLabel),
                auraEnabled = obj.optBoolean("auraEnabled", current.auraEnabled),
                auraIntensity = obj.optDouble("auraIntensity", current.auraIntensity.toDouble()).toFloat(),
                duplicatePolicy = DuplicatePolicy.entries.getOrElse(obj.optInt("duplicatePolicy", current.duplicatePolicy.ordinal)) { current.duplicatePolicy },
                m3uRelative = obj.optBoolean("m3uRelative", current.m3uRelative),
                swipeThresholdPx = obj.optInt("swipeThresholdPx", current.swipeThresholdPx),
                holdMarkMs = obj.optInt("holdMarkMs", current.holdMarkMs),
                showMediaSwitcherBar = obj.optBoolean("showMediaSwitcherBar", current.showMediaSwitcherBar),
                textTwoFingerListGesture = obj.optBoolean("textTwoFingerListGesture", current.textTwoFingerListGesture),
                imageMaxZoom = obj.optDouble("imageMaxZoom", current.imageMaxZoom.toDouble()).toFloat(),
                slideshowIntervalSeconds = obj.optInt("slideshowIntervalSeconds", current.slideshowIntervalSeconds),
                muteVideosDefault = obj.optBoolean("muteVideosDefault", current.muteVideosDefault),
                videoLoopDefault = obj.optBoolean("videoLoopDefault", current.videoLoopDefault),
                pauseMusicInVideo = obj.optBoolean("pauseMusicInVideo", current.pauseMusicInVideo),
                pauseVideoOnTextOverlay = obj.optBoolean("pauseVideoOnTextOverlay", current.pauseVideoOnTextOverlay),
                pauseVideoOnTrackList = obj.optBoolean("pauseVideoOnTrackList", current.pauseVideoOnTrackList),
                textFieldAlpha = obj.optDouble("textFieldAlpha", current.textFieldAlpha.toDouble()).toFloat(),
                textKeepBackground = obj.optBoolean("textKeepBackground", current.textKeepBackground),
                textBgColorIndex = obj.optInt("textBgColorIndex", current.textBgColorIndex),
                fmSortMode = obj.optInt("fmSortMode", current.fmSortMode),
                fmSortDescending = obj.optBoolean("fmSortDescending", current.fmSortDescending),
                fmShowHidden = obj.optBoolean("fmShowHidden", current.fmShowHidden),
                fmGridView = obj.optBoolean("fmGridView", current.fmGridView),
                fmConfirmDelete = obj.optBoolean("fmConfirmDelete", current.fmConfirmDelete)
            )
            saveAll(updated)
            true
        } catch (_: Exception) {
            false
        }
    }
}
