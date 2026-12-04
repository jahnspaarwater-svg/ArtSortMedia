package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Seeds a real local workspace under filesDir/SwipeDeckWorkspace with genuine
 * image, video-storyboard, WAV audio, and text/markdown files plus real
 * Playlist=Folder directories (including un-deletable Favoriten).
 */
object LocalWorkspaceInitializer {

    suspend fun ensureInitialized(context: Context, dao: SwipeDeckDao) = withContext(Dispatchers.IO) {
        FileOperations.workspaceRoot(context)
        FileOperations.playlistsRoot(context)

        if (dao.countCollections() == 0) {
            seedDefaultCollectionsAndBindings(context, dao)
        } else {
            // Ensure Favoriten always exists and at least one floating button is active
            val cols = dao.getCollectionsSync()
            if (cols.none { it.isFavorites }) {
                val favDir = FileOperations.playlistFolderFor(context, "Favoriten")
                dao.insertCollection(
                    MediaCollectionEntity(
                        name = "Favoriten",
                        kind = CollectionKind.PLAYLIST,
                        colorHex = 0xFFFF4D6DL,
                        iconKey = "heart",
                        folderPath = favDir.absolutePath,
                        assignmentAction = AssignmentAction.M3U,
                        isFavorites = true,
                        isPinnedFloating = true,
                        sortOrder = 0
                    )
                )
            }
        }
        if (dao.countFiles() == 0) {
            seedLocalWorkspaceFiles(context, dao)
        }
    }

    private suspend fun seedDefaultCollectionsAndBindings(context: Context, dao: SwipeDeckDao) {
        val favDir = FileOperations.playlistFolderFor(context, "Favoriten")
        val projDir = FileOperations.playlistFolderFor(context, "Projekt-Assets")
        val beatsDir = FileOperations.playlistFolderFor(context, "Beats & Synth")
        val videoDir = FileOperations.playlistFolderFor(context, "Video-Schnitt")
        val ideasDir = FileOperations.playlistFolderFor(context, "Ideen & Skripte")
        val archiveDir = FileOperations.playlistFolderFor(context, "Archiv")

        val favId = dao.insertCollection(
            MediaCollectionEntity(
                name = "Favoriten",
                kind = CollectionKind.PLAYLIST,
                colorHex = 0xFFFF4D6DL,
                iconKey = "heart",
                folderPath = favDir.absolutePath,
                assignmentAction = AssignmentAction.M3U,
                isFavorites = true,
                isPinnedFloating = true,
                sortOrder = 0
            )
        )
        val projectId = dao.insertCollection(
            MediaCollectionEntity(
                name = "Projekt-Assets",
                kind = CollectionKind.FOLDER,
                colorHex = 0xFF22D3EEL,
                iconKey = "folder",
                folderPath = projDir.absolutePath,
                assignmentAction = AssignmentAction.COPY,
                isFavorites = false,
                isPinnedFloating = true,
                sortOrder = 1
            )
        )
        dao.insertCollection(
            MediaCollectionEntity(
                name = "Beats & Synth",
                kind = CollectionKind.PLAYLIST,
                colorHex = 0xFF34D399L,
                iconKey = "music",
                folderPath = beatsDir.absolutePath,
                assignmentAction = AssignmentAction.M3U,
                isFavorites = false,
                isPinnedFloating = true,
                sortOrder = 2
            )
        )
        dao.insertCollection(
            MediaCollectionEntity(
                name = "Video-Schnitt",
                kind = CollectionKind.FOLDER,
                colorHex = 0xFFA78BFAL,
                iconKey = "movie",
                folderPath = videoDir.absolutePath,
                assignmentAction = AssignmentAction.UNSET, // Prompts on first assign (Z1)
                isFavorites = false,
                isPinnedFloating = true,
                sortOrder = 3
            )
        )
        dao.insertCollection(
            MediaCollectionEntity(
                name = "Ideen & Skripte",
                kind = CollectionKind.FOLDER,
                colorHex = 0xFFFBBF24L,
                iconKey = "notes",
                folderPath = ideasDir.absolutePath,
                assignmentAction = AssignmentAction.UNSET, // Prompts on first assign (Z1)
                isFavorites = false,
                isPinnedFloating = true,
                sortOrder = 4
            )
        )
        val archiveId = dao.insertCollection(
            MediaCollectionEntity(
                name = "Archiv",
                kind = CollectionKind.FOLDER,
                colorHex = 0xFF94A3B8L,
                iconKey = "archive",
                folderPath = archiveDir.absolutePath,
                assignmentAction = AssignmentAction.COPY,
                isFavorites = false,
                isPinnedFloating = false,
                sortOrder = 5
            )
        )

        dao.upsertSwipeBinding(SwipeBindingEntity(SwipeDirection.RIGHT, favId, "COLLECTION"))
        dao.upsertSwipeBinding(SwipeBindingEntity(SwipeDirection.LEFT, archiveId, "ARCHIVE"))
        dao.upsertSwipeBinding(SwipeBindingEntity(SwipeDirection.UP, projectId, "COLLECTION"))
        dao.upsertSwipeBinding(SwipeBindingEntity(SwipeDirection.DOWN, null, "REQUEUE"))
    }

    private suspend fun seedLocalWorkspaceFiles(context: Context, dao: SwipeDeckDao) {
        val root = FileOperations.workspaceRoot(context)
        val imagesDir = File(root, "Bilder").apply { mkdirs() }
        val videosDir = File(root, "Videos").apply { mkdirs() }
        val audioDir = File(root, "Audio").apply { mkdirs() }
        val textDir = File(root, "Texte").apply { mkdirs() }

        val now = System.currentTimeMillis()
        val filesToInsert = mutableListOf<MediaFileEntity>()

        // 1. Real Image files written to disk
        val alpineFile = writeDrawableToDisk(context, R.drawable.img_sample_alpine_1796346570641, File(imagesDir, "Alpen_Bergsee_GoldenHour.jpg"))
        val neonFile = writeDrawableToDisk(context, R.drawable.img_sample_neon_city_1796346571908, File(imagesDir, "Tokyo_Neon_Regen.jpg"))
        val archFile = writeDrawableToDisk(context, R.drawable.img_sample_architecture_1796346571606, File(imagesDir, "Beton_Architektur_Licht.jpg"))
        val cinemaFile = writeDrawableToDisk(context, R.drawable.img_sample_cinema_1796346571767, File(imagesDir, "Desert_Highway_Still.jpg"))

        filesToInsert += listOf(
            MediaFileEntity(
                uriString = Uri.fromFile(alpineFile).toString(),
                name = alpineFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                sizeBytes = alpineFile.length(),
                folderPath = imagesDir.absolutePath,
                textPreview = "Spiegelglatter Alpensee im Abendlicht · 4:3 RAW-Export",
                addedAt = now - 1000L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(neonFile).toString(),
                name = neonFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                sizeBytes = neonFile.length(),
                folderPath = imagesDir.absolutePath,
                textPreview = "Nachtfotografie Shinjuku · Neon-Reflexionen auf nassem Asphalt",
                addedAt = now - 2000L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(archFile).toString(),
                name = archFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                sizeBytes = archFile.length(),
                folderPath = imagesDir.absolutePath,
                textPreview = "Sichtbeton-Innenhof · Diagonaler Nachmittagsschatten",
                addedAt = now - 3000L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(cinemaFile).toString(),
                name = cinemaFile.name,
                mediaType = MediaType.IMAGE,
                mimeType = "image/jpeg",
                sizeBytes = cinemaFile.length(),
                folderPath = imagesDir.absolutePath,
                textPreview = "Wüstenhighway Dämmerung · Anamorphic Frame Grab",
                addedAt = now - 4000L
            )
        )

        // 2. Real synthesized WAV Audio files written to disk
        val synthFile = File(audioDir, "Midnight_Synth_Pad.wav")
        val synthDur = WavSynthGenerator.writeAmbientChordWav(
            synthFile, doubleArrayOf(220.0, 277.18, 329.63, 415.30), 8.0, pulseHz = 1.2
        )
        val arpFile = File(audioDir, "LoFi_Studio_Arpeggio.wav")
        val arpDur = WavSynthGenerator.writeArpeggioWav(
            arpFile, doubleArrayOf(261.63, 329.63, 392.0, 493.88, 523.25, 392.0), 0.24, repeats = 6
        )
        val droneFile = File(audioDir, "Deep_Focus_Atmosphere.wav")
        val droneDur = WavSynthGenerator.writeAmbientChordWav(
            droneFile, doubleArrayOf(174.61, 220.0, 261.63, 349.23), 8.5, pulseHz = 0.7
        )
        val chimeFile = File(audioDir, "Kalimba_Chime_Loop.wav")
        val chimeDur = WavSynthGenerator.writeArpeggioWav(
            chimeFile, doubleArrayOf(392.0, 440.0, 523.25, 659.25, 587.33, 523.25), 0.22, repeats = 6
        )

        filesToInsert += listOf(
            MediaFileEntity(
                uriString = Uri.fromFile(synthFile).toString(),
                name = synthFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/wav",
                sizeBytes = synthFile.length(),
                durationMs = synthDur,
                folderPath = audioDir.absolutePath,
                textPreview = "A-Major-7 Analog Pad · 22kHz PCM Stereo-Mix",
                previewUriString = Uri.fromFile(neonFile).toString(),
                addedAt = now - 1500L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(arpFile).toString(),
                name = arpFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/wav",
                sizeBytes = arpFile.length(),
                durationMs = arpDur,
                folderPath = audioDir.absolutePath,
                textPreview = "125 BPM C-Maj7 Sequencer-Loop · Rohaufnahme",
                previewUriString = Uri.fromFile(archFile).toString(),
                addedAt = now - 2500L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(droneFile).toString(),
                name = droneFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/wav",
                sizeBytes = droneFile.length(),
                durationMs = droneDur,
                folderPath = audioDir.absolutePath,
                textPreview = "F-Major Ambient Drone · Hintergrund-Layer für Video",
                previewUriString = Uri.fromFile(alpineFile).toString(),
                addedAt = now - 3500L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(chimeFile).toString(),
                name = chimeFile.name,
                mediaType = MediaType.AUDIO,
                mimeType = "audio/wav",
                sizeBytes = chimeFile.length(),
                durationMs = chimeDur,
                folderPath = audioDir.absolutePath,
                textPreview = "Akustische Glocken-Melodie · Intro-Jingle Entwurf",
                previewUriString = Uri.fromFile(cinemaFile).toString(),
                addedAt = now - 4500L
            )
        )

        // 3. Video preview clips backed by real local storyboard frames + companion audio
        val clip1File = File(videosDir, "Desert_Highway_Twilight.clip").apply {
            writeText("SWIPEDECK_CLIP|duration=14000|fps=24|res=3840x2160|title=Desert Highway Twilight")
        }
        val clip2File = File(videosDir, "Tokyo_Regen_Zeitraffer.clip").apply {
            writeText("SWIPEDECK_CLIP|duration=11000|fps=60|res=1920x1080|title=Tokyo Regen Zeitraffer")
        }
        val clip3File = File(videosDir, "Alpen_Drohne_Panorama.clip").apply {
            writeText("SWIPEDECK_CLIP|duration=16000|fps=30|res=3840x2160|title=Alpen Drohne Panorama")
        }

        filesToInsert += listOf(
            MediaFileEntity(
                uriString = Uri.fromFile(clip1File).toString(),
                name = "Desert_Highway_Twilight.mp4",
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                sizeBytes = 18_420_000L,
                durationMs = 14_000L,
                folderPath = videosDir.absolutePath,
                textPreview = "4K Anamorphic · 24fps · Dämmerungsfahrt mit Lichtspuren",
                previewUriString = Uri.fromFile(cinemaFile).toString(),
                companionAudioUri = Uri.fromFile(synthFile).toString(),
                addedAt = now - 1200L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(clip2File).toString(),
                name = "Tokyo_Regen_Zeitraffer.mp4",
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                sizeBytes = 12_150_000L,
                durationMs = 11_000L,
                folderPath = videosDir.absolutePath,
                textPreview = "1080p 60fps · B-Roll Stadtlichter & Reflexionen",
                previewUriString = Uri.fromFile(neonFile).toString(),
                companionAudioUri = Uri.fromFile(arpFile).toString(),
                addedAt = now - 2200L
            ),
            MediaFileEntity(
                uriString = Uri.fromFile(clip3File).toString(),
                name = "Alpen_Drohne_Panorama.mp4",
                mediaType = MediaType.VIDEO,
                mimeType = "video/mp4",
                sizeBytes = 24_800_000L,
                durationMs = 16_000L,
                folderPath = videosDir.absolutePath,
                textPreview = "4K 30fps · Luftaufnahme Bergsee & Gipfelkette",
                previewUriString = Uri.fromFile(alpineFile).toString(),
                companionAudioUri = Uri.fromFile(droneFile).toString(),
                addedAt = now - 3200L
            )
        )

        // 4. Real local Text & Markdown documents written to disk
        val textSamples = listOf(
            "Drehbuch_Szene_04.txt" to """
                SZENE 04 — NACHT / AUSSEN — WÜSTENHIGHWAY
                
                Die Kamera gleitet tief über den warmen Asphalt. In der Ferne ziehen rote Rücklichter lange Streifen durch die violette Dämmerung.
                
                OFF-STIMME (ruhig, nah):
                „Manche Momente passen nicht in einen einzigen Ordner — sie brauchen erst einen Schnitt, bevor sie eine Geschichte werden.“
                
                SCHNITT AUF: Nahaufnahme der Regenreflexionen in der Stadt, während der Synth-Pad im Hintergrund weiterläuft.
            """.trimIndent(),
            "Projekt_Roadmap_2026.md" to """
                # Chaos ordnen, Geschichten erfinden
                
                ## Arbeitsablauf heute
                - Rohmaterial aus Kamera & Recorder sichten
                - Musik unten durchlaufen lassen, Bilder & Clips parallel prüfen
                - Vom rechten/linken Rand wischen -> Text-Overlay transparent über das Bild legen
                - Favoriten (Herz) und Projekt-Ordner direkt über die Floating-Icons zuordnen
                
                ## Nächster Meilenstein
                Finaler Rohschnitt bis Freitag 18:00 Uhr inkl. Sound-Design und Untertitel.
            """.trimIndent(),
            "Sounddesign_Notizen.md" to """
                # Audio-Mix & Mastering Checkliste
                
                1. Midnight_Synth_Pad.wav -> Low-Cut bei 90 Hz, sanfter Hall (2.4s)
                2. LoFi_Studio_Arpeggio.wav -> Leicht nach links pannen (-18%)
                3. Deep_Focus_Atmosphere.wav -> Unter die Off-Stimme legen (-14 dB)
                4. Kalimba_Chime_Loop.wav -> Für Kapitel-Übergänge verwenden
                
                Ziel-Lautheit: -14 LUFS für Streaming-Export.
            """.trimIndent(),
            "Kamera_Setup_Checkliste.txt" to """
                PACKLISTE DREHTAG — ALPEN & ARCHITEKTUR
                
                [x] Hauptkamera + 24-70mm f/2.8
                [x] ND-Filter (Vario 2–5 Stops) für Golden Hour
                [x] 3x geladene Akkus + Dual-Lader
                [x] Field-Recorder + Windschutz für Atmo-Aufnahmen
                [ ] Ersatz-SD-Karten (V90, 128 GB) formatieren
                [ ] Drohnen-Genehmigung offline speichern
            """.trimIndent()
        )

        textSamples.forEachIndexed { index, (fileName, body) ->
            val docFile = File(textDir, fileName).apply { writeText(body) }
            filesToInsert += MediaFileEntity(
                uriString = Uri.fromFile(docFile).toString(),
                name = docFile.name,
                mediaType = MediaType.TEXT,
                mimeType = if (fileName.endsWith(".md")) "text/markdown" else "text/plain",
                sizeBytes = docFile.length(),
                folderPath = textDir.absolutePath,
                textPreview = body,
                addedAt = now - (1800L + index * 1000L)
            )
        }

        dao.insertFiles(filesToInsert)
    }

    private fun writeDrawableToDisk(context: Context, resId: Int, targetFile: File): File {
        if (!targetFile.exists() || targetFile.length() == 0L) {
            targetFile.parentFile?.mkdirs()
            val bmp = BitmapFactory.decodeResource(context.resources, resId)
            if (bmp != null) {
                FileOutputStream(targetFile).use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
                }
                bmp.recycle()
            }
        }
        return targetFile
    }
}
