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
    CONTEXT_MENU,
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
    VIVID("Lebendig"),
    WARM("Warm"),
    COOL("Kühl"),
    VINTAGE("Vintage"),
    GRAYSCALE("S/W"),
    NOIR("Noir"),
    SEPIA("Sepia"),
    INVERT("Invert")
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Frei", null),
    SQUARE_1_1("1:1", 1f),
    CLASSIC_4_3("4:3", 4f / 3f),
    WIDE_16_9("16:9", 16f / 9f),
    PORTRAIT_9_16("9:16", 9f / 16f)
}

enum class ImageExportFormat(val label: String, val ext: String, val mime: String) {
    JPG("JPG", ".jpg", "image/jpeg"),
    PNG("PNG", ".png", "image/png")
}

data class ImageEditOptions(
    val rotation: Float = 0f,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    val cropAspect: CropAspect = CropAspect.FREE,
    val filter: EditFilter = EditFilter.NONE,
    val brightness: Float = 1.0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val warmth: Float = 0.0f,
    val vignette: Float = 0.0f,
    val overlayText: String = "",
    val overlayTextColorHex: Long = 0xFFFFFFFFL,
    val exportFormat: ImageExportFormat = ImageExportFormat.JPG
)

/**
 * Shared 4x5 Android/Compose ColorMatrix builder so live preview and exported Bitmap match cleanly.
 */
object ImageColorMath {
    fun buildColorMatrixArray(
        filter: EditFilter,
        brightness: Float = 1.0f,
        contrast: Float = 1.0f,
        saturation: Float = 1.0f,
        warmth: Float = 0.0f
    ): FloatArray {
        val cm = android.graphics.ColorMatrix()
        when (filter) {
            EditFilter.NONE -> Unit
            EditFilter.VIVID -> {
                val sat = android.graphics.ColorMatrix().apply { setSaturation(1.45f) }
                val c = 1.12f
                val t = (-0.5f * c + 0.5f) * 255f
                val con = android.graphics.ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
                cm.postConcat(sat)
                cm.postConcat(con)
            }
            EditFilter.WARM -> {
                cm.set(
                    floatArrayOf(
                        1.14f, 0f, 0f, 0f, 10f,
                        0f, 1.03f, 0f, 0f, 4f,
                        0f, 0f, 0.86f, 0f, -8f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            EditFilter.COOL -> {
                cm.set(
                    floatArrayOf(
                        0.88f, 0f, 0f, 0f, -6f,
                        0f, 1.02f, 0f, 0f, 4f,
                        0f, 0f, 1.16f, 0f, 12f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            EditFilter.VINTAGE -> {
                cm.set(
                    floatArrayOf(
                        0.92f, 0.16f, 0.08f, 0f, 12f,
                        0.06f, 0.88f, 0.08f, 0f, 8f,
                        0.04f, 0.10f, 0.76f, 0f, 16f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            EditFilter.GRAYSCALE -> cm.setSaturation(0f)
            EditFilter.NOIR -> {
                cm.setSaturation(0f)
                val c = 1.38f
                val t = (-0.5f * c + 0.5f) * 255f - 10f
                cm.postConcat(
                    android.graphics.ColorMatrix(
                        floatArrayOf(
                            c, 0f, 0f, 0f, t,
                            0f, c, 0f, 0f, t,
                            0f, 0f, c, 0f, t,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            EditFilter.SEPIA -> {
                cm.set(
                    floatArrayOf(
                        0.393f, 0.769f, 0.189f, 0f, 0f,
                        0.349f, 0.686f, 0.168f, 0f, 0f,
                        0.272f, 0.534f, 0.131f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            EditFilter.INVERT -> {
                cm.set(
                    floatArrayOf(
                        -1f, 0f, 0f, 0f, 255f,
                        0f, -1f, 0f, 0f, 255f,
                        0f, 0f, -1f, 0f, 255f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
        }

        val satVal = saturation.coerceIn(0f, 2.0f)
        if (kotlin.math.abs(satVal - 1.0f) > 0.01f && filter != EditFilter.GRAYSCALE && filter != EditFilter.NOIR) {
            cm.postConcat(android.graphics.ColorMatrix().apply { setSaturation(satVal) })
        }

        val c = contrast.coerceIn(0.5f, 1.6f)
        if (kotlin.math.abs(c - 1.0f) > 0.01f) {
            val t = (-0.5f * c + 0.5f) * 255f
            cm.postConcat(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        c, 0f, 0f, 0f, t,
                        0f, c, 0f, 0f, t,
                        0f, 0f, c, 0f, t,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        val w = warmth.coerceIn(-0.4f, 0.4f)
        if (kotlin.math.abs(w) > 0.01f) {
            cm.postConcat(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        1f + w * 0.35f, 0f, 0f, 0f, w * 24f,
                        0f, 1f + w * 0.08f, 0f, 0f, w * 6f,
                        0f, 0f, 1f - w * 0.35f, 0f, -w * 24f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        val b = brightness.coerceIn(0.4f, 1.6f)
        if (kotlin.math.abs(b - 1.0f) > 0.01f) {
            cm.postConcat(
                android.graphics.ColorMatrix(
                    floatArrayOf(
                        b, 0f, 0f, 0f, 0f,
                        0f, b, 0f, 0f, 0f,
                        0f, 0f, b, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }

        return cm.array.copyOf()
    }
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
    // Player Bars & Granular Auto-Hide
    val autoHideEnabled: Boolean = true,
    val autoHideSeconds: Int = 4,
    val autoHidePlayerBars: Boolean = true,
    val autoHideFloatingButtons: Boolean = true,
    val autoHideModeSwitcher: Boolean = true,
    val autoHideIdleOpacity: Float = 0.0f, // 0.0 = komplett ausblenden, 0.15..0.55 = transparent abdunkeln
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
    val showDragNameBadge: Boolean = true,
    val floatingButtonsLocked: Boolean = false,
    val floatingSnapToGrid: Boolean = false,
    val auraEnabled: Boolean = true,
    val auraIntensity: Float = 0.55f,
    val duplicatePolicy: DuplicatePolicy = DuplicatePolicy.SKIP,
    val m3uRelative: Boolean = true,
    // Gestures, Haptics & Navigation
    val swipeThresholdPx: Int = 115,
    val holdMarkMs: Int = 500,
    val showMediaSwitcherBar: Boolean = true,
    val textTwoFingerListGesture: Boolean = true,
    val twoFingerContextMenuEnabled: Boolean = true,
    // Customizable Right-Click / Two-Finger Context Menu (Minimal defaults: Rename + Hashtags/Metadata only!)
    val ctxShowRename: Boolean = true,
    val ctxShowMetadataTags: Boolean = true,
    val ctxShowQuickAssignStrip: Boolean = false,
    val ctxShowJumpToFolder: Boolean = false,
    val ctxShowOpenInEditor: Boolean = false,
    val ctxShowLinkedNote: Boolean = false,
    val ctxShowInsertStudio: Boolean = false,
    val ctxShowDuplicate: Boolean = false,
    val ctxShowCopyInfo: Boolean = false,
    val ctxShowShare: Boolean = false,
    val ctxShowProperties: Boolean = false,
    val ctxShowDelete: Boolean = false,
    val blockSystemBackEdge: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val confirmBeforeExit: Boolean = false,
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
    val fmGridColumns: Int = 3, // 2, 3, or 4
    val fmFoldersFirst: Boolean = true,
    val fmShowFileSize: Boolean = true,
    val fmShowFileDate: Boolean = false,
    val fmShowExtensions: Boolean = true,
    val fmConfirmDelete: Boolean = true,
    val fmUseTrash: Boolean = true,
    val fmAutoRepairSources: Boolean = true,
    val fmSplitScreen: Boolean = false,
    val fmSplitVertical: Boolean = false,
    val fmBookmarksCsv: String = "",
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
        val AUTO_HIDE_ENABLED = booleanPreferencesKey("auto_hide_enabled")
        val AUTO_HIDE_SEC = intPreferencesKey("auto_hide_seconds")
        val AUTO_HIDE_BARS = booleanPreferencesKey("auto_hide_player_bars")
        val AUTO_HIDE_FLOATING = booleanPreferencesKey("auto_hide_floating_buttons")
        val AUTO_HIDE_SWITCHER = booleanPreferencesKey("auto_hide_mode_switcher")
        val AUTO_HIDE_IDLE_OPACITY = floatPreferencesKey("auto_hide_idle_opacity")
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
        val SHOW_DRAG_NAME_BADGE = booleanPreferencesKey("show_drag_name_badge")
        val FLOATING_LOCKED = booleanPreferencesKey("floating_buttons_locked")
        val FLOATING_SNAP_GRID = booleanPreferencesKey("floating_snap_to_grid")
        val AURA_ENABLED = booleanPreferencesKey("aura_enabled")
        val AURA_INTENSITY = floatPreferencesKey("aura_intensity")
        val DUPLICATE_POLICY = intPreferencesKey("duplicate_policy")
        val M3U_RELATIVE = booleanPreferencesKey("m3u_relative")
        val SWIPE_THRESHOLD = intPreferencesKey("swipe_threshold_px")
        val HOLD_MARK_MS = intPreferencesKey("hold_mark_ms")
        val SHOW_SWITCHER = booleanPreferencesKey("show_media_switcher_bar")
        val TEXT_TWO_FINGER = booleanPreferencesKey("text_two_finger_list")
        val TWO_FINGER_CONTEXT_MENU = booleanPreferencesKey("two_finger_context_menu")
        val CTX_SHOW_RENAME = booleanPreferencesKey("ctx_show_rename")
        val CTX_SHOW_METADATA_TAGS = booleanPreferencesKey("ctx_show_metadata_tags")
        val CTX_SHOW_QUICK_ASSIGN = booleanPreferencesKey("ctx_show_quick_assign")
        val CTX_SHOW_JUMP_FOLDER = booleanPreferencesKey("ctx_show_jump_folder")
        val CTX_SHOW_OPEN_EDITOR = booleanPreferencesKey("ctx_show_open_editor")
        val CTX_SHOW_LINKED_NOTE = booleanPreferencesKey("ctx_show_linked_note")
        val CTX_SHOW_INSERT_STUDIO = booleanPreferencesKey("ctx_show_insert_studio")
        val CTX_SHOW_DUPLICATE = booleanPreferencesKey("ctx_show_duplicate")
        val CTX_SHOW_COPY_INFO = booleanPreferencesKey("ctx_show_copy_info")
        val CTX_SHOW_SHARE = booleanPreferencesKey("ctx_show_share")
        val CTX_SHOW_PROPERTIES = booleanPreferencesKey("ctx_show_properties")
        val CTX_SHOW_DELETE = booleanPreferencesKey("ctx_show_delete")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        val CONFIRM_EXIT = booleanPreferencesKey("confirm_before_exit")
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
        val FM_GRID_COLS = intPreferencesKey("fm_grid_columns")
        val FM_FOLDERS_FIRST = booleanPreferencesKey("fm_folders_first")
        val FM_SHOW_SIZE = booleanPreferencesKey("fm_show_file_size")
        val FM_SHOW_DATE = booleanPreferencesKey("fm_show_file_date")
        val FM_SHOW_EXT = booleanPreferencesKey("fm_show_extensions")
        val FM_CONFIRM_DELETE = booleanPreferencesKey("fm_confirm_delete")
        val FM_USE_TRASH = booleanPreferencesKey("fm_use_trash")
        val FM_AUTO_REPAIR = booleanPreferencesKey("fm_auto_repair_sources")
        val FM_SPLIT_SCREEN = booleanPreferencesKey("fm_split_screen")
        val FM_SPLIT_VERTICAL = booleanPreferencesKey("fm_split_vertical")
        val FM_BOOKMARKS = stringPreferencesKey("fm_bookmarks_csv")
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
            autoHideEnabled = p[K.AUTO_HIDE_ENABLED] ?: true,
            autoHideSeconds = (p[K.AUTO_HIDE_SEC] ?: 4).coerceIn(2, 30),
            autoHidePlayerBars = p[K.AUTO_HIDE_BARS] ?: true,
            autoHideFloatingButtons = p[K.AUTO_HIDE_FLOATING] ?: true,
            autoHideModeSwitcher = p[K.AUTO_HIDE_SWITCHER] ?: true,
            autoHideIdleOpacity = (p[K.AUTO_HIDE_IDLE_OPACITY] ?: 0.0f).coerceIn(0.0f, 0.6f),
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
            showDragNameBadge = p[K.SHOW_DRAG_NAME_BADGE] ?: true,
            floatingButtonsLocked = p[K.FLOATING_LOCKED] ?: false,
            floatingSnapToGrid = p[K.FLOATING_SNAP_GRID] ?: false,
            auraEnabled = p[K.AURA_ENABLED] ?: true,
            auraIntensity = (p[K.AURA_INTENSITY] ?: 0.55f).coerceIn(0.15f, 1.0f),
            duplicatePolicy = DuplicatePolicy.entries[dupOrdinal],
            m3uRelative = p[K.M3U_RELATIVE] ?: true,
            swipeThresholdPx = (p[K.SWIPE_THRESHOLD] ?: 115).coerceIn(60, 240),
            holdMarkMs = (p[K.HOLD_MARK_MS] ?: 500).coerceIn(250, 1500),
            showMediaSwitcherBar = p[K.SHOW_SWITCHER] ?: true,
            textTwoFingerListGesture = p[K.TEXT_TWO_FINGER] ?: true,
            twoFingerContextMenuEnabled = p[K.TWO_FINGER_CONTEXT_MENU] ?: true,
            ctxShowRename = p[K.CTX_SHOW_RENAME] ?: true,
            ctxShowMetadataTags = p[K.CTX_SHOW_METADATA_TAGS] ?: true,
            ctxShowQuickAssignStrip = p[K.CTX_SHOW_QUICK_ASSIGN] ?: false,
            ctxShowJumpToFolder = p[K.CTX_SHOW_JUMP_FOLDER] ?: false,
            ctxShowOpenInEditor = p[K.CTX_SHOW_OPEN_EDITOR] ?: false,
            ctxShowLinkedNote = p[K.CTX_SHOW_LINKED_NOTE] ?: false,
            ctxShowInsertStudio = p[K.CTX_SHOW_INSERT_STUDIO] ?: false,
            ctxShowDuplicate = p[K.CTX_SHOW_DUPLICATE] ?: false,
            ctxShowCopyInfo = p[K.CTX_SHOW_COPY_INFO] ?: false,
            ctxShowShare = p[K.CTX_SHOW_SHARE] ?: false,
            ctxShowProperties = p[K.CTX_SHOW_PROPERTIES] ?: false,
            ctxShowDelete = p[K.CTX_SHOW_DELETE] ?: false,
            blockSystemBackEdge = p[K.BLOCK_BACK_EDGE] ?: false,
            hapticFeedbackEnabled = p[K.HAPTIC_ENABLED] ?: true,
            confirmBeforeExit = p[K.CONFIRM_EXIT] ?: false,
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
            fmGridColumns = (p[K.FM_GRID_COLS] ?: 3).coerceIn(2, 4),
            fmFoldersFirst = p[K.FM_FOLDERS_FIRST] ?: true,
            fmShowFileSize = p[K.FM_SHOW_SIZE] ?: true,
            fmShowFileDate = p[K.FM_SHOW_DATE] ?: false,
            fmShowExtensions = p[K.FM_SHOW_EXT] ?: true,
            fmConfirmDelete = p[K.FM_CONFIRM_DELETE] ?: true,
            fmUseTrash = p[K.FM_USE_TRASH] ?: true,
            fmAutoRepairSources = p[K.FM_AUTO_REPAIR] ?: true,
            fmSplitScreen = p[K.FM_SPLIT_SCREEN] ?: false,
            fmSplitVertical = p[K.FM_SPLIT_VERTICAL] ?: false,
            fmBookmarksCsv = p[K.FM_BOOKMARKS] ?: "",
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
            p[K.AUTO_HIDE_ENABLED] = s.autoHideEnabled
            p[K.AUTO_HIDE_SEC] = s.autoHideSeconds.coerceIn(2, 30)
            p[K.AUTO_HIDE_BARS] = s.autoHidePlayerBars
            p[K.AUTO_HIDE_FLOATING] = s.autoHideFloatingButtons
            p[K.AUTO_HIDE_SWITCHER] = s.autoHideModeSwitcher
            p[K.AUTO_HIDE_IDLE_OPACITY] = s.autoHideIdleOpacity.coerceIn(0.0f, 0.6f)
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
            p[K.SHOW_DRAG_NAME_BADGE] = s.showDragNameBadge
            p[K.FLOATING_LOCKED] = s.floatingButtonsLocked
            p[K.FLOATING_SNAP_GRID] = s.floatingSnapToGrid
            p[K.AURA_ENABLED] = s.auraEnabled
            p[K.AURA_INTENSITY] = s.auraIntensity.coerceIn(0.15f, 1.0f)
            p[K.DUPLICATE_POLICY] = s.duplicatePolicy.ordinal
            p[K.M3U_RELATIVE] = s.m3uRelative
            p[K.SWIPE_THRESHOLD] = s.swipeThresholdPx.coerceIn(60, 240)
            p[K.HOLD_MARK_MS] = s.holdMarkMs.coerceIn(250, 1500)
            p[K.SHOW_SWITCHER] = s.showMediaSwitcherBar
            p[K.TEXT_TWO_FINGER] = s.textTwoFingerListGesture
            p[K.TWO_FINGER_CONTEXT_MENU] = s.twoFingerContextMenuEnabled
            p[K.CTX_SHOW_RENAME] = s.ctxShowRename
            p[K.CTX_SHOW_METADATA_TAGS] = s.ctxShowMetadataTags
            p[K.CTX_SHOW_QUICK_ASSIGN] = s.ctxShowQuickAssignStrip
            p[K.CTX_SHOW_JUMP_FOLDER] = s.ctxShowJumpToFolder
            p[K.CTX_SHOW_OPEN_EDITOR] = s.ctxShowOpenInEditor
            p[K.CTX_SHOW_LINKED_NOTE] = s.ctxShowLinkedNote
            p[K.CTX_SHOW_INSERT_STUDIO] = s.ctxShowInsertStudio
            p[K.CTX_SHOW_DUPLICATE] = s.ctxShowDuplicate
            p[K.CTX_SHOW_COPY_INFO] = s.ctxShowCopyInfo
            p[K.CTX_SHOW_SHARE] = s.ctxShowShare
            p[K.CTX_SHOW_PROPERTIES] = s.ctxShowProperties
            p[K.CTX_SHOW_DELETE] = s.ctxShowDelete
            p[K.HAPTIC_ENABLED] = s.hapticFeedbackEnabled
            p[K.CONFIRM_EXIT] = s.confirmBeforeExit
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
            p[K.FM_GRID_COLS] = s.fmGridColumns.coerceIn(2, 4)
            p[K.FM_FOLDERS_FIRST] = s.fmFoldersFirst
            p[K.FM_SHOW_SIZE] = s.fmShowFileSize
            p[K.FM_SHOW_DATE] = s.fmShowFileDate
            p[K.FM_SHOW_EXT] = s.fmShowExtensions
            p[K.FM_CONFIRM_DELETE] = s.fmConfirmDelete
            p[K.FM_USE_TRASH] = s.fmUseTrash
            p[K.FM_AUTO_REPAIR] = s.fmAutoRepairSources
            p[K.FM_SPLIT_SCREEN] = s.fmSplitScreen
            p[K.FM_SPLIT_VERTICAL] = s.fmSplitVertical
            p[K.FM_BOOKMARKS] = s.fmBookmarksCsv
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
            put("autoHideEnabled", s.autoHideEnabled)
            put("autoHideSeconds", s.autoHideSeconds)
            put("autoHidePlayerBars", s.autoHidePlayerBars)
            put("autoHideFloatingButtons", s.autoHideFloatingButtons)
            put("autoHideModeSwitcher", s.autoHideModeSwitcher)
            put("autoHideIdleOpacity", s.autoHideIdleOpacity.toDouble())
            put("barAlpha", s.barAlpha.toDouble())
            put("showDragHandle", s.showDragHandle)
            put("showTitleStrip", s.showTitleStrip)
            put("titleStripAlpha", s.titleStripAlpha.toDouble())
            put("mediaLoop", s.mediaLoop)
            put("playbackSpeed", s.playbackSpeed.toDouble())
            put("showAudioThumbnail", s.showAudioThumbnail)
            put("iconSizeDp", s.iconSizeDp)
            put("iconShowLabel", s.iconShowLabel)
            put("showDragNameBadge", s.showDragNameBadge)
            put("floatingButtonsLocked", s.floatingButtonsLocked)
            put("floatingSnapToGrid", s.floatingSnapToGrid)
            put("auraEnabled", s.auraEnabled)
            put("auraIntensity", s.auraIntensity.toDouble())
            put("duplicatePolicy", s.duplicatePolicy.ordinal)
            put("m3uRelative", s.m3uRelative)
            put("swipeThresholdPx", s.swipeThresholdPx)
            put("holdMarkMs", s.holdMarkMs)
            put("showMediaSwitcherBar", s.showMediaSwitcherBar)
            put("textTwoFingerListGesture", s.textTwoFingerListGesture)
            put("twoFingerContextMenuEnabled", s.twoFingerContextMenuEnabled)
            put("ctxShowRename", s.ctxShowRename)
            put("ctxShowMetadataTags", s.ctxShowMetadataTags)
            put("ctxShowQuickAssignStrip", s.ctxShowQuickAssignStrip)
            put("ctxShowJumpToFolder", s.ctxShowJumpToFolder)
            put("ctxShowOpenInEditor", s.ctxShowOpenInEditor)
            put("ctxShowLinkedNote", s.ctxShowLinkedNote)
            put("ctxShowInsertStudio", s.ctxShowInsertStudio)
            put("ctxShowDuplicate", s.ctxShowDuplicate)
            put("ctxShowCopyInfo", s.ctxShowCopyInfo)
            put("ctxShowShare", s.ctxShowShare)
            put("ctxShowProperties", s.ctxShowProperties)
            put("ctxShowDelete", s.ctxShowDelete)
            put("hapticFeedbackEnabled", s.hapticFeedbackEnabled)
            put("confirmBeforeExit", s.confirmBeforeExit)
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
            put("fmGridColumns", s.fmGridColumns)
            put("fmFoldersFirst", s.fmFoldersFirst)
            put("fmShowFileSize", s.fmShowFileSize)
            put("fmShowFileDate", s.fmShowFileDate)
            put("fmShowExtensions", s.fmShowExtensions)
            put("fmConfirmDelete", s.fmConfirmDelete)
            put("fmUseTrash", s.fmUseTrash)
            put("fmAutoRepairSources", s.fmAutoRepairSources)
            put("fmSplitScreen", s.fmSplitScreen)
            put("fmSplitVertical", s.fmSplitVertical)
            put("fmBookmarksCsv", s.fmBookmarksCsv)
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
                autoHideEnabled = obj.optBoolean("autoHideEnabled", current.autoHideEnabled),
                autoHideSeconds = obj.optInt("autoHideSeconds", current.autoHideSeconds),
                autoHidePlayerBars = obj.optBoolean("autoHidePlayerBars", current.autoHidePlayerBars),
                autoHideFloatingButtons = obj.optBoolean("autoHideFloatingButtons", current.autoHideFloatingButtons),
                autoHideModeSwitcher = obj.optBoolean("autoHideModeSwitcher", current.autoHideModeSwitcher),
                autoHideIdleOpacity = obj.optDouble("autoHideIdleOpacity", current.autoHideIdleOpacity.toDouble()).toFloat(),
                barAlpha = obj.optDouble("barAlpha", current.barAlpha.toDouble()).toFloat(),
                showDragHandle = obj.optBoolean("showDragHandle", current.showDragHandle),
                showTitleStrip = obj.optBoolean("showTitleStrip", current.showTitleStrip),
                titleStripAlpha = obj.optDouble("titleStripAlpha", current.titleStripAlpha.toDouble()).toFloat(),
                mediaLoop = obj.optBoolean("mediaLoop", current.mediaLoop),
                playbackSpeed = obj.optDouble("playbackSpeed", current.playbackSpeed.toDouble()).toFloat(),
                showAudioThumbnail = obj.optBoolean("showAudioThumbnail", current.showAudioThumbnail),
                iconSizeDp = obj.optInt("iconSizeDp", current.iconSizeDp),
                iconShowLabel = obj.optBoolean("iconShowLabel", current.iconShowLabel),
                showDragNameBadge = obj.optBoolean("showDragNameBadge", current.showDragNameBadge),
                floatingButtonsLocked = obj.optBoolean("floatingButtonsLocked", current.floatingButtonsLocked),
                floatingSnapToGrid = obj.optBoolean("floatingSnapToGrid", current.floatingSnapToGrid),
                auraEnabled = obj.optBoolean("auraEnabled", current.auraEnabled),
                auraIntensity = obj.optDouble("auraIntensity", current.auraIntensity.toDouble()).toFloat(),
                duplicatePolicy = DuplicatePolicy.entries.getOrElse(obj.optInt("duplicatePolicy", current.duplicatePolicy.ordinal)) { current.duplicatePolicy },
                m3uRelative = obj.optBoolean("m3uRelative", current.m3uRelative),
                swipeThresholdPx = obj.optInt("swipeThresholdPx", current.swipeThresholdPx),
                holdMarkMs = obj.optInt("holdMarkMs", current.holdMarkMs),
                showMediaSwitcherBar = obj.optBoolean("showMediaSwitcherBar", current.showMediaSwitcherBar),
                textTwoFingerListGesture = obj.optBoolean("textTwoFingerListGesture", current.textTwoFingerListGesture),
                twoFingerContextMenuEnabled = obj.optBoolean("twoFingerContextMenuEnabled", current.twoFingerContextMenuEnabled),
                ctxShowRename = obj.optBoolean("ctxShowRename", current.ctxShowRename),
                ctxShowMetadataTags = obj.optBoolean("ctxShowMetadataTags", current.ctxShowMetadataTags),
                ctxShowQuickAssignStrip = obj.optBoolean("ctxShowQuickAssignStrip", current.ctxShowQuickAssignStrip),
                ctxShowJumpToFolder = obj.optBoolean("ctxShowJumpToFolder", current.ctxShowJumpToFolder),
                ctxShowOpenInEditor = obj.optBoolean("ctxShowOpenInEditor", current.ctxShowOpenInEditor),
                ctxShowLinkedNote = obj.optBoolean("ctxShowLinkedNote", current.ctxShowLinkedNote),
                ctxShowInsertStudio = obj.optBoolean("ctxShowInsertStudio", current.ctxShowInsertStudio),
                ctxShowDuplicate = obj.optBoolean("ctxShowDuplicate", current.ctxShowDuplicate),
                ctxShowCopyInfo = obj.optBoolean("ctxShowCopyInfo", current.ctxShowCopyInfo),
                ctxShowShare = obj.optBoolean("ctxShowShare", current.ctxShowShare),
                ctxShowProperties = obj.optBoolean("ctxShowProperties", current.ctxShowProperties),
                ctxShowDelete = obj.optBoolean("ctxShowDelete", current.ctxShowDelete),
                hapticFeedbackEnabled = obj.optBoolean("hapticFeedbackEnabled", current.hapticFeedbackEnabled),
                confirmBeforeExit = obj.optBoolean("confirmBeforeExit", current.confirmBeforeExit),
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
                fmGridColumns = obj.optInt("fmGridColumns", current.fmGridColumns).coerceIn(2, 4),
                fmFoldersFirst = obj.optBoolean("fmFoldersFirst", current.fmFoldersFirst),
                fmShowFileSize = obj.optBoolean("fmShowFileSize", current.fmShowFileSize),
                fmShowFileDate = obj.optBoolean("fmShowFileDate", current.fmShowFileDate),
                fmShowExtensions = obj.optBoolean("fmShowExtensions", current.fmShowExtensions),
                fmConfirmDelete = obj.optBoolean("fmConfirmDelete", current.fmConfirmDelete),
                fmUseTrash = obj.optBoolean("fmUseTrash", current.fmUseTrash),
                fmAutoRepairSources = obj.optBoolean("fmAutoRepairSources", current.fmAutoRepairSources),
                fmSplitScreen = obj.optBoolean("fmSplitScreen", current.fmSplitScreen),
                fmSplitVertical = obj.optBoolean("fmSplitVertical", current.fmSplitVertical),
                fmBookmarksCsv = obj.optString("fmBookmarksCsv", current.fmBookmarksCsv)
            )
            saveAll(updated)
            true
        } catch (_: Exception) {
            false
        }
    }
}
