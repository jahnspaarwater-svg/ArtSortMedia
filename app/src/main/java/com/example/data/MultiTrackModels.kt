package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToLong

enum class TrackType(val prefix: String, val label: String) {
    VIDEO("V", "Video / Bild"),
    TEXT("T", "Text / Titel"),
    AUDIO("A", "Audio")
}

data class StudioTrack(
    val id: String,
    val type: TrackType,
    val label: String,
    val isMuted: Boolean = false,
    val isHidden: Boolean = false,
    val isLocked: Boolean = false,
    val isSolo: Boolean = false,
    val volume: Float = 1.0f
)

data class StudioClip(
    val id: String,
    val trackId: String,
    val mediaFileId: Long? = null,
    val mediaType: MediaType,
    val name: String,
    val uriString: String = "",
    val previewUriString: String? = null,
    val startMs: Long,
    val durationMs: Long,
    val sourceOffsetMs: Long = 0L,
    val opacity: Float = 1.0f,
    val pipScale: Float = 1.0f,
    val pipOffsetX: Float = 0f,
    val pipOffsetY: Float = 0f,
    val textContent: String = "",
    val textSizeSp: Float = 20f,
    val textBgAlpha: Float = 0.65f,
    val textColorHex: Long = 0xFFFFFFFFL,
    val textPositionY: String = "BOTTOM",
    val volume: Float = 1.0f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val speed: Float = 1.0f,
    val colorFilter: EditFilter = EditFilter.NONE
) {
    val endMs: Long get() = startMs + durationMs
}

data class StudioProject(
    val id: String = "default_studio",
    val title: String = "Mein Studio-Projekt",
    val tracks: List<StudioTrack> = defaultTracks(),
    val clips: List<StudioClip> = emptyList(),
    val selectedFolderFilter: String = "ALL"
) {
    val totalDurationMs: Long
        get() = max(15_000L, (clips.maxOfOrNull { it.endMs } ?: 0L) + 3_000L)

    companion object {
        fun defaultTracks(): List<StudioTrack> = listOf(
            StudioTrack(id = "v2", type = TrackType.VIDEO, label = "V2 · Overlay / PiP"),
            StudioTrack(id = "v1", type = TrackType.VIDEO, label = "V1 · Hauptvideo"),
            StudioTrack(id = "t1", type = TrackType.TEXT, label = "T1 · Text / Titel"),
            StudioTrack(id = "a1", type = TrackType.AUDIO, label = "A1 · Musik"),
            StudioTrack(id = "a2", type = TrackType.AUDIO, label = "A2 · Sprache / FX")
        )
    }
}

data class SmartInsertResult(
    val project: StudioProject,
    val insertedClip: StudioClip,
    val targetTrackLabel: String,
    val createdNewTrack: Boolean
)

/**
 * Pure functional Multi-Track Studio Engine:
 * - Smart Auto-Track Router (picks the right track automatically by file type & playhead occupancy)
 * - Dynamic track creation (+ Video, + Audio, + Text)
 * - Split at Playhead, Move with 100ms snap, Trim Edges, Duplicate, Delete, Property edits
 */
object MultiTrackEngine {

    /**
     * Predicts which track label a file will automatically be routed to at [playheadMs]
     * so the Smart-Medien-Ordner can display live badges like "→ V1" or "→ V2 (PiP)".
     */
    fun predictTargetTrackLabel(
        project: StudioProject,
        mediaType: MediaType,
        playheadMs: Long,
        durationMs: Long
    ): String {
        val (track, isNew, isPip) = resolveTargetTrack(project, mediaType, playheadMs, durationMs)
        return when {
            isNew -> "+ ${track.label.substringBefore(' ')}"
            isPip -> "${track.label.substringBefore(' ')} (PiP)"
            else -> track.label.substringBefore(' ')
        }
    }

    /**
     * Inserts any MediaFileEntity cleanly at [playheadMs], automatically choosing the optimal track
     * (or creating an additional track if all matching tracks are occupied at that timestamp).
     */
    fun insertFileSmart(
        project: StudioProject,
        file: MediaFileEntity,
        playheadMs: Long
    ): SmartInsertResult {
        val defaultDur = when (file.mediaType) {
            MediaType.IMAGE -> 4_000L
            MediaType.TEXT -> 5_000L
            MediaType.VIDEO -> file.durationMs.takeIf { it >= 800L } ?: 8_000L
            MediaType.AUDIO -> file.durationMs.takeIf { it >= 800L } ?: 10_000L
        }
        val snappedStart = snapToGrid(playheadMs.coerceAtLeast(0L))
        val (targetTrack, isNewTrack, asPipOverlay) = resolveTargetTrack(
            project = project,
            mediaType = file.mediaType,
            startMs = snappedStart,
            durationMs = defaultDur
        )

        val updatedTracks = if (isNewTrack) {
            insertTrackInVisualOrder(project.tracks, targetTrack)
        } else project.tracks

        val newClip = StudioClip(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            trackId = targetTrack.id,
            mediaFileId = file.id,
            mediaType = file.mediaType,
            name = file.name.substringBeforeLast('.'),
            uriString = file.uriString,
            previewUriString = file.previewUriString ?: if (file.mediaType == MediaType.IMAGE) file.uriString else null,
            startMs = snappedStart,
            durationMs = defaultDur,
            opacity = 1.0f,
            pipScale = if (asPipOverlay) 0.48f else 1.0f,
            pipOffsetX = if (asPipOverlay) 0.22f else 0f,
            pipOffsetY = if (asPipOverlay) -0.18f else 0f,
            textContent = if (file.mediaType == MediaType.TEXT) {
                file.textPreview.ifBlank { file.name.substringBeforeLast('.') }
            } else "",
            textSizeSp = 20f,
            textBgAlpha = 0.65f,
            volume = 1.0f
        )

        val updatedProject = project.copy(
            tracks = updatedTracks,
            clips = project.clips + newClip
        )
        return SmartInsertResult(
            project = updatedProject,
            insertedClip = newClip,
            targetTrackLabel = targetTrack.label.substringBefore(' '),
            createdNewTrack = isNewTrack
        )
    }

    /**
     * Quick helper to insert a fresh Text / Subtitle clip right at [playheadMs] without needing a file.
     */
    fun insertQuickText(
        project: StudioProject,
        text: String,
        playheadMs: Long
    ): SmartInsertResult {
        val snappedStart = snapToGrid(playheadMs.coerceAtLeast(0L))
        val dur = 4_500L
        val (targetTrack, isNew, _) = resolveTargetTrack(project, MediaType.TEXT, snappedStart, dur)
        val updatedTracks = if (isNew) insertTrackInVisualOrder(project.tracks, targetTrack) else project.tracks
        val clip = StudioClip(
            id = "txt_${UUID.randomUUID().toString().take(8)}",
            trackId = targetTrack.id,
            mediaType = MediaType.TEXT,
            name = text.lines().firstOrNull()?.take(22).orEmpty().ifBlank { "Titel" },
            startMs = snappedStart,
            durationMs = dur,
            textContent = text.ifBlank { "Neuer Titel" },
            textSizeSp = 22f,
            textBgAlpha = 0.68f
        )
        return SmartInsertResult(
            project = project.copy(tracks = updatedTracks, clips = project.clips + clip),
            insertedClip = clip,
            targetTrackLabel = targetTrack.label.substringBefore(' '),
            createdNewTrack = isNew
        )
    }

    private fun resolveTargetTrack(
        project: StudioProject,
        mediaType: MediaType,
        startMs: Long,
        durationMs: Long
    ): Triple<StudioTrack, Boolean, Boolean> {
        val endMs = startMs + durationMs

        fun isFree(trackId: String): Boolean {
            return project.clips
                .filter { it.trackId == trackId }
                .none { existing -> existing.startMs < endMs && existing.endMs > startMs }
        }

        return when (mediaType) {
            MediaType.VIDEO -> {
                // Visual order has V2 above V1; primary track is the lowest Video track (V1), overlays above it!
                val videoTracksBottomUp = project.tracks.filter { it.type == TrackType.VIDEO }.reversed()
                val primary = videoTracksBottomUp.firstOrNull()
                if (primary != null && !primary.isLocked && isFree(primary.id)) {
                    Triple(primary, false, false)
                } else {
                    val freeOverlay = videoTracksBottomUp.drop(1).firstOrNull { !it.isLocked && isFree(it.id) }
                    if (freeOverlay != null) {
                        Triple(freeOverlay, false, true)
                    } else {
                        val nextNum = videoTracksBottomUp.size + 1
                        val newTrack = StudioTrack(
                            id = "v${nextNum}_${System.nanoTime() % 10000}",
                            type = TrackType.VIDEO,
                            label = "V$nextNum · Overlay"
                        )
                        Triple(newTrack, true, true)
                    }
                }
            }

            MediaType.IMAGE -> {
                // Images prefer Overlay track (V2) when V1 already has video, or free overlay; otherwise V1!
                val videoTracksBottomUp = project.tracks.filter { it.type == TrackType.VIDEO }.reversed()
                val v1 = videoTracksBottomUp.firstOrNull()
                val v1HasAnyClipAtPlayhead = v1 != null && !isFree(v1.id)
                if (!v1HasAnyClipAtPlayhead && v1 != null && !v1.isLocked) {
                    // Clean image sequence directly on V1 full-frame if V1 is empty here
                    Triple(v1, false, false)
                } else {
                    val freeOverlay = videoTracksBottomUp.drop(1).firstOrNull { !it.isLocked && isFree(it.id) }
                    if (freeOverlay != null) {
                        Triple(freeOverlay, false, true)
                    } else {
                        val nextNum = videoTracksBottomUp.size + 1
                        val newTrack = StudioTrack(
                            id = "v${nextNum}_${System.nanoTime() % 10000}",
                            type = TrackType.VIDEO,
                            label = "V$nextNum · Bild-Overlay"
                        )
                        Triple(newTrack, true, true)
                    }
                }
            }

            MediaType.AUDIO -> {
                val audioTracks = project.tracks.filter { it.type == TrackType.AUDIO }
                val free = audioTracks.firstOrNull { !it.isLocked && isFree(it.id) }
                if (free != null) {
                    Triple(free, false, false)
                } else {
                    val nextNum = audioTracks.size + 1
                    val newTrack = StudioTrack(
                        id = "a${nextNum}_${System.nanoTime() % 10000}",
                        type = TrackType.AUDIO,
                        label = "A$nextNum · Audio"
                    )
                    Triple(newTrack, true, false)
                }
            }

            MediaType.TEXT -> {
                val textTracks = project.tracks.filter { it.type == TrackType.TEXT }
                val free = textTracks.firstOrNull { !it.isLocked && isFree(it.id) }
                if (free != null) {
                    Triple(free, false, false)
                } else {
                    val nextNum = textTracks.size + 1
                    val newTrack = StudioTrack(
                        id = "t${nextNum}_${System.nanoTime() % 10000}",
                        type = TrackType.TEXT,
                        label = "T$nextNum · Text"
                    )
                    Triple(newTrack, true, false)
                }
            }
        }
    }

    fun addTrack(project: StudioProject, type: TrackType): StudioProject {
        val existingCount = project.tracks.count { it.type == type }
        val nextNum = existingCount + 1
        val label = when (type) {
            TrackType.VIDEO -> "V$nextNum · Video / Overlay"
            TrackType.TEXT -> "T$nextNum · Text"
            TrackType.AUDIO -> "A$nextNum · Audio"
        }
        val track = StudioTrack(
            id = "${type.prefix.lowercase()}${nextNum}_${System.nanoTime() % 10000}",
            type = type,
            label = label
        )
        return project.copy(tracks = insertTrackInVisualOrder(project.tracks, track))
    }

    private fun insertTrackInVisualOrder(tracks: List<StudioTrack>, newTrack: StudioTrack): List<StudioTrack> {
        val videos = tracks.filter { it.type == TrackType.VIDEO }.toMutableList()
        val texts = tracks.filter { it.type == TrackType.TEXT }.toMutableList()
        val audios = tracks.filter { it.type == TrackType.AUDIO }.toMutableList()
        when (newTrack.type) {
            // Higher video overlay tracks appear at the top!
            TrackType.VIDEO -> videos.add(0, newTrack)
            TrackType.TEXT -> texts.add(newTrack)
            TrackType.AUDIO -> audios.add(newTrack)
        }
        return videos + texts + audios
    }

    fun removeTrack(project: StudioProject, trackId: String): StudioProject {
        val target = project.tracks.firstOrNull { it.id == trackId } ?: return project
        val sameTypeCount = project.tracks.count { it.type == target.type }
        val minRequired = if (target.type == TrackType.VIDEO) 2 else 1
        if (sameTypeCount <= minRequired) return project
        return project.copy(
            tracks = project.tracks.filterNot { it.id == trackId },
            clips = project.clips.filterNot { it.trackId == trackId }
        )
    }

    fun toggleTrackMute(project: StudioProject, trackId: String): StudioProject =
        project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(isMuted = !it.isMuted) else it })

    fun toggleTrackHidden(project: StudioProject, trackId: String): StudioProject =
        project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(isHidden = !it.isHidden) else it })

    fun toggleTrackLock(project: StudioProject, trackId: String): StudioProject =
        project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(isLocked = !it.isLocked) else it })

    fun toggleTrackSolo(project: StudioProject, trackId: String): StudioProject =
        project.copy(tracks = project.tracks.map { if (it.id == trackId) it.copy(isSolo = !it.isSolo) else it })

    /**
     * Returns true if an audio track should be audible (respecting Solo & Mute states).
     */
    fun isAudioTrackAudible(project: StudioProject, track: StudioTrack): Boolean {
        if (track.type != TrackType.AUDIO || track.isMuted) return false
        val anySolo = project.tracks.any { it.type == TrackType.AUDIO && it.isSolo }
        return !anySolo || track.isSolo
    }

    /**
     * 1-Tap Auto-Ducking: detects clips on secondary speech/FX audio tracks (A2, A3…) and
     * smoothly lowers overlapping music clips on the primary audio track (A1) to 32% volume with 250ms fades.
     */
    fun applyAutoDucking(project: StudioProject): Pair<StudioProject, Int> {
        val audioTracks = project.tracks.filter { it.type == TrackType.AUDIO }
        if (audioTracks.size < 2) return project to 0
        val musicTrackId = audioTracks.first().id
        val speechTrackIds = audioTracks.drop(1).map { it.id }.toSet()
        val speechRanges = project.clips
            .filter { it.trackId in speechTrackIds }
            .map { it.startMs..it.endMs }
        if (speechRanges.isEmpty()) return project to 0

        var duckedCount = 0
        val updatedClips = project.clips.map { clip ->
            if (clip.trackId == musicTrackId && speechRanges.any { r -> clip.startMs < r.last && clip.endMs > r.first }) {
                duckedCount++
                clip.copy(
                    volume = 0.32f,
                    fadeInMs = clip.fadeInMs.coerceAtLeast(250L),
                    fadeOutMs = clip.fadeOutMs.coerceAtLeast(250L)
                )
            } else clip
        }
        return project.copy(clips = updatedClips) to duckedCount
    }

    fun splitClipAt(project: StudioProject, clipId: String, playheadMs: Long): StudioProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (track?.isLocked == true) return project
        val splitPoint = snapToGrid(playheadMs)
        if (splitPoint <= clip.startMs + 300L || splitPoint >= clip.endMs - 300L) return project
        val firstDur = splitPoint - clip.startMs
        val secondDur = clip.durationMs - firstDur
        val first = clip.copy(durationMs = firstDur, fadeOutMs = 0L)
        val second = clip.copy(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            startMs = splitPoint,
            durationMs = secondDur,
            sourceOffsetMs = clip.sourceOffsetMs + (firstDur * clip.speed).roundToLong(),
            fadeInMs = 0L
        )
        return project.copy(
            clips = project.clips.flatMap { if (it.id == clipId) listOf(first, second) else listOf(it) }
        )
    }

    fun duplicateClip(project: StudioProject, clipId: String): Pair<StudioProject, String?> {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project to null
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (track?.isLocked == true) return project to null
        val copy = clip.copy(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            startMs = clip.endMs + 200L
        )
        return project.copy(clips = project.clips + copy) to copy.id
    }

    fun deleteClip(project: StudioProject, clipId: String): StudioProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (track?.isLocked == true) return project
        return project.copy(clips = project.clips.filterNot { it.id == clipId })
    }

    fun moveClip(
        project: StudioProject,
        clipId: String,
        newStartMs: Long,
        targetTrackId: String? = null,
        magneticSnap: Boolean = true
    ): StudioProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (track?.isLocked == true) return project
        val snapped = snapToTargets(project, clipId, newStartMs.coerceAtLeast(0L), magneticSnap)
        return project.copy(
            clips = project.clips.map { c ->
                if (c.id == clipId) c.copy(startMs = snapped, trackId = targetTrackId ?: c.trackId) else c
            }
        )
    }

    fun trimClip(project: StudioProject, clipId: String, newStartMs: Long, newDurationMs: Long): StudioProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (track?.isLocked == true) return project
        val safeStart = snapToGrid(newStartMs.coerceAtLeast(0L))
        val safeDur = snapToGrid(newDurationMs.coerceAtLeast(400L))
        return project.copy(
            clips = project.clips.map { c ->
                if (c.id == clipId) {
                    val deltaStart = safeStart - c.startMs
                    c.copy(
                        startMs = safeStart,
                        durationMs = safeDur,
                        sourceOffsetMs = (c.sourceOffsetMs + deltaStart).coerceAtLeast(0L)
                    )
                } else c
            }
        )
    }

    fun updateClip(project: StudioProject, clipId: String, transform: (StudioClip) -> StudioClip): StudioProject =
        project.copy(clips = project.clips.map { if (it.id == clipId) transform(it) else it })

    fun snapToTargets(project: StudioProject, excludeClipId: String, rawMs: Long, magneticSnap: Boolean): Long {
        if (magneticSnap) {
            val edges = buildList {
                add(0L)
                project.clips.forEach { other ->
                    if (other.id != excludeClipId) {
                        add(other.startMs)
                        add(other.endMs)
                    }
                }
            }
            val nearest = edges.minByOrNull { kotlin.math.abs(it - rawMs) }
            if (nearest != null && kotlin.math.abs(nearest - rawMs) <= 240L) {
                return nearest
            }
        }
        return snapToGrid(rawMs)
    }

    fun snapToGrid(ms: Long, stepMs: Long = 100L): Long =
        ((ms.toDouble() / stepMs).roundToLong() * stepMs).coerceAtLeast(0L)

    fun saveProjectToDisk(workspaceRoot: File, project: StudioProject): File {
        val dir = File(workspaceRoot, "StudioProjekte").apply { mkdirs() }
        val safeName = project.title.replace(Regex("[^A-Za-z0-9äöüÄÖÜß _-]"), "_").trim().ifBlank { "Studio_Projekt" }
        val file = File(dir, "$safeName.studio.json")
        file.writeText(encodeProjectToJson(project))
        return file
    }

    fun listSavedProjects(workspaceRoot: File): List<File> {
        val dir = File(workspaceRoot, "StudioProjekte")
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".studio.json") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun loadProjectFile(file: File): StudioProject? =
        runCatching { decodeProjectFromJson(file.readText()) }.getOrNull()

    fun loadLatestProject(workspaceRoot: File): StudioProject {
        val latest = listSavedProjects(workspaceRoot).firstOrNull() ?: return StudioProject()
        return loadProjectFile(latest) ?: StudioProject()
    }

    private fun encodeProjectToJson(project: StudioProject): String {
        val root = JSONObject()
        root.put("id", project.id)
        root.put("title", project.title)
        root.put("selectedFolderFilter", project.selectedFolderFilter)

        val tracksArr = JSONArray()
        project.tracks.forEach { t ->
            tracksArr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("type", t.type.name)
                    put("label", t.label)
                    put("isMuted", t.isMuted)
                    put("isHidden", t.isHidden)
                    put("isLocked", t.isLocked)
                    put("isSolo", t.isSolo)
                    put("volume", t.volume.toDouble())
                }
            )
        }
        root.put("tracks", tracksArr)

        val clipsArr = JSONArray()
        project.clips.forEach { c ->
            clipsArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("trackId", c.trackId)
                    if (c.mediaFileId != null) put("mediaFileId", c.mediaFileId)
                    put("mediaType", c.mediaType.name)
                    put("name", c.name)
                    put("uriString", c.uriString)
                    if (c.previewUriString != null) put("previewUriString", c.previewUriString)
                    put("startMs", c.startMs)
                    put("durationMs", c.durationMs)
                    put("sourceOffsetMs", c.sourceOffsetMs)
                    put("opacity", c.opacity.toDouble())
                    put("pipScale", c.pipScale.toDouble())
                    put("pipOffsetX", c.pipOffsetX.toDouble())
                    put("pipOffsetY", c.pipOffsetY.toDouble())
                    put("textContent", c.textContent)
                    put("textSizeSp", c.textSizeSp.toDouble())
                    put("textBgAlpha", c.textBgAlpha.toDouble())
                    put("textColorHex", c.textColorHex)
                    put("textPositionY", c.textPositionY)
                    put("volume", c.volume.toDouble())
                    put("fadeInMs", c.fadeInMs)
                    put("fadeOutMs", c.fadeOutMs)
                    put("speed", c.speed.toDouble())
                    put("colorFilter", c.colorFilter.name)
                }
            )
        }
        root.put("clips", clipsArr)
        return root.toString(2)
    }

    private fun decodeProjectFromJson(raw: String): StudioProject {
        val root = JSONObject(raw)
        val tracks = mutableListOf<StudioTrack>()
        val tracksArr = root.optJSONArray("tracks")
        if (tracksArr != null) {
            for (i in 0 until tracksArr.length()) {
                val o = tracksArr.optJSONObject(i) ?: continue
                val type = runCatching { TrackType.valueOf(o.optString("type", "VIDEO")) }.getOrDefault(TrackType.VIDEO)
                tracks += StudioTrack(
                    id = o.optString("id", "t_$i"),
                    type = type,
                    label = o.optString("label", type.label),
                    isMuted = o.optBoolean("isMuted", false),
                    isHidden = o.optBoolean("isHidden", false),
                    isLocked = o.optBoolean("isLocked", false),
                    isSolo = o.optBoolean("isSolo", false),
                    volume = o.optDouble("volume", 1.0).toFloat()
                )
            }
        }
        val clips = mutableListOf<StudioClip>()
        val clipsArr = root.optJSONArray("clips")
        if (clipsArr != null) {
            for (i in 0 until clipsArr.length()) {
                val o = clipsArr.optJSONObject(i) ?: continue
                val mType = runCatching { MediaType.valueOf(o.optString("mediaType", "VIDEO")) }.getOrDefault(MediaType.VIDEO)
                val cf = runCatching { EditFilter.valueOf(o.optString("colorFilter", "NONE")) }.getOrDefault(EditFilter.NONE)
                clips += StudioClip(
                    id = o.optString("id", "c_$i"),
                    trackId = o.optString("trackId", "v1"),
                    mediaFileId = if (o.has("mediaFileId")) o.optLong("mediaFileId") else null,
                    mediaType = mType,
                    name = o.optString("name", "Clip"),
                    uriString = o.optString("uriString", ""),
                    previewUriString = if (o.has("previewUriString")) o.optString("previewUriString") else null,
                    startMs = o.optLong("startMs", 0L),
                    durationMs = o.optLong("durationMs", 4000L),
                    sourceOffsetMs = o.optLong("sourceOffsetMs", 0L),
                    opacity = o.optDouble("opacity", 1.0).toFloat(),
                    pipScale = o.optDouble("pipScale", 1.0).toFloat(),
                    pipOffsetX = o.optDouble("pipOffsetX", 0.0).toFloat(),
                    pipOffsetY = o.optDouble("pipOffsetY", 0.0).toFloat(),
                    textContent = o.optString("textContent", ""),
                    textSizeSp = o.optDouble("textSizeSp", 20.0).toFloat(),
                    textBgAlpha = o.optDouble("textBgAlpha", 0.65).toFloat(),
                    textColorHex = o.optLong("textColorHex", 0xFFFFFFFFL),
                    textPositionY = o.optString("textPositionY", "BOTTOM"),
                    volume = o.optDouble("volume", 1.0).toFloat(),
                    fadeInMs = o.optLong("fadeInMs", 0L),
                    fadeOutMs = o.optLong("fadeOutMs", 0L),
                    speed = o.optDouble("speed", 1.0).toFloat(),
                    colorFilter = cf
                )
            }
        }
        return StudioProject(
            id = root.optString("id", "default_studio"),
            title = root.optString("title", "Mein Studio-Projekt"),
            tracks = tracks.ifEmpty { StudioProject.defaultTracks() },
            clips = clips,
            selectedFolderFilter = root.optString("selectedFolderFilter", "ALL")
        )
    }
}
