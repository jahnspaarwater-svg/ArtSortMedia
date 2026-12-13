package com.example.data

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

enum class WebCanvasBlockType(val label: String) {
    IMAGE("Bild"),
    VIDEO("Video"),
    AUDIO("Audio"),
    TEXT("Text")
}

enum class WebCanvasTheme(
    val id: String,
    val label: String,
    val bgHex: String,
    val surfaceHex: String,
    val textHex: String,
    val accentHex: String
) {
    OBSIDIAN("obsidian", "Obsidian Dunkel", "#0B0F19", "#151C2C", "#F1F5F9", "#38BDF8"),
    RECIPE_PAPER("paper", "Rezept-Papier Hell", "#FAF6EE", "#FFFFFF", "#1E293B", "#D97706"),
    SLATE("slate", "Studio Schiefer", "#131822", "#1F2937", "#F8FAFC", "#818CF8"),
    FOREST("forest", "Botanik Grün", "#0E1A16", "#162923", "#ECFDF5", "#34D399"),
    MIDNIGHT("midnight", "Mitternacht Violett", "#120E20", "#1E1833", "#F5F3FF", "#C084FC");

    companion object {
        fun fromId(id: String?): WebCanvasTheme =
            entries.firstOrNull { it.id == id } ?: OBSIDIAN
    }
}

data class WebCanvasBlock(
    val id: String = UUID.randomUUID().toString().take(8),
    val type: WebCanvasBlockType,
    val title: String,
    val workspaceRelativePath: String = "",
    val uriString: String = "",
    val textContent: String = "",
    val xDp: Float = 16f,
    val yDp: Float = 16f,
    val widthDp: Float = 328f,
    val heightDp: Float = 180f,
    val zIndex: Int = 1,
    val cardBgHex: String = "#151C2C",
    val textColorHex: String = "#F1F5F9",
    val fontSizeSp: Float = 15f,
    val cornerRadiusDp: Float = 16f,
    val sourceMediaId: Long? = null
)

data class WebCanvasDocument(
    val id: String = UUID.randomUUID().toString().take(10),
    val title: String = "Neue Canvas-Seite",
    val sourceLabel: String = "",
    val htmlFilePath: String = "",
    val canvasWidthDp: Float = 360f,
    val canvasHeightDp: Float = 960f,
    val themeId: String = WebCanvasTheme.OBSIDIAN.id,
    val showGrid: Boolean = true,
    val blocks: List<WebCanvasBlock> = emptyList(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val theme: WebCanvasTheme
        get() = WebCanvasTheme.fromId(themeId)
}

enum class OfflineWebFileKind {
    SWIPEDECK_CANVAS_HTML,
    STANDARD_HTML,
    ZIM_ARCHIVE,
    TEXT_OR_MARKDOWN,
    UNSUPPORTED
}

data class ZimHeaderMetadata(
    val fileName: String,
    val fileSizeBytes: Long,
    val majorVersion: Int,
    val minorVersion: Int,
    val articleCount: Long,
    val clusterCount: Long,
    val mainPageIndex: Long,
    val validSignature: Boolean
)

/**
 * Standardized Offline Web-Canvas Engine:
 * - Always produces a single clean, portable, offline-ready HTML5 file.
 * - Embeds a safe JSON state block (`swipedeck-canvas-data`) inside the HTML so every generated
 *   website can be re-opened and edited anytime inside SwipeDeck's Drag & Drop Canvas.
 * - Enforces strict HTML escaping, hex color validation, and canonical workspace path confinement.
 */
object WebCanvasEngine {

    const val VIRTUAL_HOST = "swipedeck.offline"
    const val VIRTUAL_ORIGIN = "https://$VIRTUAL_HOST"
    const val WORKSPACE_PREFIX = "/workspace/"
    private const val EMBED_MARKER_START = "<script id=\"swipedeck-canvas-data\" type=\"application/json\">"
    private const val EMBED_MARKER_END = "</script>"

    private val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$")

    fun websitesDir(workspaceRoot: File): File =
        File(workspaceRoot, "Webseiten").apply { mkdirs() }

    fun slugify(name: String): String {
        val cleaned = name.trim()
            .replace(Regex("[^a-zA-Z0-9äöüÄÖÜß _-]"), "")
            .replace(Regex("\\s+"), "_")
            .trim('_')
            .take(48)
        return cleaned.ifBlank { "canvas_seite" }
    }

    fun sanitizeHexColor(hex: String?, fallback: String): String {
        val candidate = hex?.trim().orEmpty()
        return if (HEX_COLOR_REGEX.matches(candidate)) candidate else fallback
    }

    fun escapeHtml(input: String): String {
        val sb = StringBuilder(input.length + 16)
        for (ch in input) {
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&#39;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    /**
     * Resolves a relative path safely inside [workspaceRoot] and refuses path traversal (`..`).
     */
    fun resolveSafeWorkspaceFile(workspaceRoot: File, relativePath: String): File? {
        if (relativePath.isBlank()) return null
        val normalized = relativePath.replace('\\', '/').trimStart('/')
        if (normalized.contains('\u0000')) return null
        val rootCanonical = runCatching { workspaceRoot.canonicalFile }.getOrNull() ?: return null
        val targetCanonical = runCatching { File(rootCanonical, normalized).canonicalFile }.getOrNull() ?: return null
        val rootPrefix = rootCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        if (targetCanonical.path != rootCanonical.path && !targetCanonical.path.startsWith(rootPrefix)) {
            return null
        }
        return targetCanonical
    }

    /**
     * Computes a safe workspace-relative POSIX path if [file] resides inside [workspaceRoot].
     */
    fun toWorkspaceRelativePath(workspaceRoot: File, file: File): String? {
        val rootCanonical = runCatching { workspaceRoot.canonicalFile }.getOrNull() ?: return null
        val targetCanonical = runCatching { file.canonicalFile }.getOrNull() ?: return null
        val rootPrefix = rootCanonical.path.let { if (it.endsWith(File.separator)) it else it + File.separator }
        if (!targetCanonical.path.startsWith(rootPrefix)) return null
        return targetCanonical.path.removePrefix(rootPrefix).replace(File.separatorChar, '/')
    }

    /**
     * Converts a workspace-relative path to a virtual offline URL served via WebView's
     * path-confined `shouldInterceptRequest` handler.
     */
    fun toVirtualWorkspaceUrl(workspaceRelativePath: String): String {
        val clean = workspaceRelativePath.replace('\\', '/').trimStart('/')
        val encoded = clean.split('/').joinToString("/") { seg ->
            URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
        return "$VIRTUAL_ORIGIN$WORKSPACE_PREFIX$encoded"
    }

    fun decodeVirtualWorkspaceRelativePath(urlPath: String): String? {
        if (!urlPath.startsWith(WORKSPACE_PREFIX)) return null
        val raw = urlPath.removePrefix(WORKSPACE_PREFIX)
        return runCatching {
            raw.split('/').joinToString("/") { seg -> Uri.decode(seg) }
        }.getOrNull()
    }

    /**
     * Ensures a media item is stored inside [workspaceRoot] so the saved offline HTML page
     * remains 100% self-contained without requiring external permissions or network access.
     */
    fun ensureAssetInsideWorkspace(
        context: Context,
        workspaceRoot: File,
        canvasId: String,
        uriString: String,
        preferredName: String
    ): Pair<String, String> {
        if (uriString.isBlank()) return "" to ""
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return "" to uriString

        if (uri.scheme == "file" || uri.scheme.isNullOrBlank()) {
            val file = File(uri.path ?: uriString)
            if (file.exists() && file.isFile) {
                val existingRel = toWorkspaceRelativePath(workspaceRoot, file)
                if (existingRel != null) {
                    return existingRel to Uri.fromFile(file).toString()
                }
                // Copy external local file into Webseiten/assets/<canvasId>/
                val assetsDir = File(websitesDir(workspaceRoot), "assets/${slugify(canvasId)}").apply { mkdirs() }
                val safeName = sanitizeFileName(preferredName.ifBlank { file.name })
                val dest = uniqueFile(assetsDir, safeName)
                runCatching { file.copyTo(dest, overwrite = false) }
                if (dest.exists()) {
                    val rel = toWorkspaceRelativePath(workspaceRoot, dest) ?: ""
                    return rel to Uri.fromFile(dest).toString()
                }
            }
        }

        if (uri.scheme == "content") {
            val assetsDir = File(websitesDir(workspaceRoot), "assets/${slugify(canvasId)}").apply { mkdirs() }
            val safeName = sanitizeFileName(preferredName.ifBlank { "media_${System.currentTimeMillis()}" })
            val dest = uniqueFile(assetsDir, safeName)
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { out -> input.copyTo(out) }
                }
                dest.exists() && dest.length() > 0L
            }.getOrDefault(false)
            if (copied) {
                val rel = toWorkspaceRelativePath(workspaceRoot, dest) ?: ""
                return rel to Uri.fromFile(dest).toString()
            }
        }

        return "" to uriString
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^a-zA-Z0-9äöüÄÖÜß._-]"), "_")
            .trim('.')
        return base.ifBlank { "asset_${System.currentTimeMillis()}" }
    }

    private fun uniqueFile(dir: File, name: String): File {
        val direct = File(dir, name)
        if (!direct.exists()) return direct
        val stem = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "")
        var i = 2
        while (true) {
            val candidate = File(dir, if (ext.isNotEmpty()) "${stem}_$i.$ext" else "${stem}_$i")
            if (!candidate.exists()) return candidate
            i++
        }
    }

    /**
     * Checks if a standardized canvas `.html` already exists for a given playlist or folder.
     */
    fun findExistingCanvasHtml(workspaceRoot: File, title: String, preferredFolder: File? = null): File? {
        val slug = slugify(title)
        val candidates = buildList {
            if (preferredFolder != null && preferredFolder.isDirectory) {
                add(File(preferredFolder, "$slug.html"))
                add(File(preferredFolder, "index.html"))
            }
            add(File(websitesDir(workspaceRoot), "$slug.html"))
        }
        return candidates.firstOrNull { file ->
            file.isFile && detectFileKind(file) == OfflineWebFileKind.SWIPEDECK_CANVAS_HTML
        }
    }

    /**
     * Lists all saved offline `.html`, `.htm`, and `.zim` files across the workspace.
     */
    fun listOfflineWebFiles(workspaceRoot: File): List<File> {
        val results = mutableListOf<File>()
        val allowedExt = setOf("html", "htm", "xhtml", "svg", "zim")
        runCatching {
            workspaceRoot.walkTopDown()
                .maxDepth(4)
                .onEnter { dir -> !dir.name.startsWith(".") }
                .filter { it.isFile && it.extension.lowercase() in allowedExt }
                .forEach { results.add(it) }
        }
        return results.sortedByDescending { it.lastModified() }
    }

    /**
     * Auto-generates a clean, ready-to-edit standardized Web-Canvas from a mixed collection
     * of images, videos, audio tracks, and text files (e.g., from a Playlist or Folder).
     */
    fun createCanvasFromMedia(
        context: Context,
        workspaceRoot: File,
        title: String,
        sourceLabel: String,
        mediaFiles: List<MediaFileEntity>,
        preferredFolder: File? = null
    ): WebCanvasDocument {
        val canvasId = "${slugify(title)}_${UUID.randomUUID().toString().take(4)}"
        val theme = WebCanvasTheme.OBSIDIAN
        val targetDir = if (preferredFolder != null && preferredFolder.isDirectory &&
            toWorkspaceRelativePath(workspaceRoot, preferredFolder) != null
        ) {
            preferredFolder
        } else {
            websitesDir(workspaceRoot)
        }
        val htmlFile = File(targetDir, "${slugify(title)}.html")

        val blocks = mutableListOf<WebCanvasBlock>()
        var cursorY = 16f
        var z = 1

        // 1. Header Card
        blocks.add(
            WebCanvasBlock(
                type = WebCanvasBlockType.TEXT,
                title = title,
                textContent = if (mediaFiles.isEmpty()) {
                    "Ziehe hier Bilder, Videos, Audio & Texte frei an die gewünschte Position und skaliere jede Karte über die Ecke unten rechts."
                } else {
                    val imgC = mediaFiles.count { it.mediaType == MediaType.IMAGE }
                    val vidC = mediaFiles.count { it.mediaType == MediaType.VIDEO }
                    val audC = mediaFiles.count { it.mediaType == MediaType.AUDIO }
                    val txtC = mediaFiles.count { it.mediaType == MediaType.TEXT }
                    buildString {
                        append(sourceLabel.ifBlank { "SwipeDeck Offline-Canvas" })
                        append("  •  ")
                        val parts = mutableListOf<String>()
                        if (imgC > 0) parts.add("$imgC Bilder")
                        if (vidC > 0) parts.add("$vidC Videos")
                        if (audC > 0) parts.add("$audC Audio")
                        if (txtC > 0) parts.add("$txtC Texte")
                        append(parts.joinToString(" · "))
                    }
                },
                xDp = 16f,
                yDp = cursorY,
                widthDp = 328f,
                heightDp = 92f,
                zIndex = z++,
                cardBgHex = theme.surfaceHex,
                textColorHex = theme.textHex,
                fontSizeSp = 15f
            )
        )
        cursorY += 108f

        // 2. Group visual items (Images + Videos) cleanly in a balanced 1- or 2-column layout
        val visuals = mediaFiles.filter { it.mediaType == MediaType.IMAGE || it.mediaType == MediaType.VIDEO }
        visuals.forEachIndexed { index, entity ->
            val (relPath, resolvedUri) = ensureAssetInsideWorkspace(
                context, workspaceRoot, canvasId, entity.uriString, entity.name
            )
            val isHero = index == 0 && visuals.size % 2 == 1
            val blockType = if (entity.mediaType == MediaType.VIDEO) WebCanvasBlockType.VIDEO else WebCanvasBlockType.IMAGE
            if (isHero) {
                blocks.add(
                    WebCanvasBlock(
                        type = blockType,
                        title = entity.name.substringBeforeLast('.'),
                        workspaceRelativePath = relPath,
                        uriString = resolvedUri,
                        xDp = 16f,
                        yDp = cursorY,
                        widthDp = 328f,
                        heightDp = 210f,
                        zIndex = z++,
                        cardBgHex = theme.surfaceHex,
                        textColorHex = theme.textHex,
                        sourceMediaId = entity.id
                    )
                )
                cursorY += 226f
            } else {
                val adjIndex = if (visuals.size % 2 == 1) index - 1 else index
                val col = adjIndex % 2
                val x = if (col == 0) 16f else 186f
                blocks.add(
                    WebCanvasBlock(
                        type = blockType,
                        title = entity.name.substringBeforeLast('.'),
                        workspaceRelativePath = relPath,
                        uriString = resolvedUri,
                        xDp = x,
                        yDp = cursorY,
                        widthDp = 158f,
                        heightDp = 156f,
                        zIndex = z++,
                        cardBgHex = theme.surfaceHex,
                        textColorHex = theme.textHex,
                        sourceMediaId = entity.id
                    )
                )
                if (col == 1 || index == visuals.lastIndex) {
                    cursorY += 172f
                }
            }
        }

        // 3. Text & Recipe Cards
        val texts = mediaFiles.filter { it.mediaType == MediaType.TEXT }
        texts.forEach { entity ->
            val textBody = readTextContentSafely(context, entity)
            val (relPath, resolvedUri) = ensureAssetInsideWorkspace(
                context, workspaceRoot, canvasId, entity.uriString, entity.name
            )
            val linesEstimate = (textBody.lines().size + textBody.length / 40).coerceIn(4, 14)
            val h = (64f + linesEstimate * 18f).coerceIn(130f, 300f)
            blocks.add(
                WebCanvasBlock(
                    type = WebCanvasBlockType.TEXT,
                    title = entity.name.substringBeforeLast('.'),
                    workspaceRelativePath = relPath,
                    uriString = resolvedUri,
                    textContent = textBody,
                    xDp = 16f,
                    yDp = cursorY,
                    widthDp = 328f,
                    heightDp = h,
                    zIndex = z++,
                    cardBgHex = theme.surfaceHex,
                    textColorHex = theme.textHex,
                    fontSizeSp = 14f,
                    sourceMediaId = entity.id
                )
            )
            cursorY += h + 16f
        }

        // 4. Audio Player Bars
        val audios = mediaFiles.filter { it.mediaType == MediaType.AUDIO }
        audios.forEach { entity ->
            val (relPath, resolvedUri) = ensureAssetInsideWorkspace(
                context, workspaceRoot, canvasId, entity.uriString, entity.name
            )
            blocks.add(
                WebCanvasBlock(
                    type = WebCanvasBlockType.AUDIO,
                    title = entity.name.substringBeforeLast('.'),
                    workspaceRelativePath = relPath,
                    uriString = resolvedUri,
                    xDp = 16f,
                    yDp = cursorY,
                    widthDp = 328f,
                    heightDp = 96f,
                    zIndex = z++,
                    cardBgHex = theme.surfaceHex,
                    textColorHex = theme.textHex,
                    sourceMediaId = entity.id
                )
            )
            cursorY += 112f
        }

        return WebCanvasDocument(
            id = canvasId,
            title = title,
            sourceLabel = sourceLabel,
            htmlFilePath = htmlFile.absolutePath,
            canvasWidthDp = 360f,
            canvasHeightDp = (cursorY + 220f).coerceAtLeast(840f),
            themeId = theme.id,
            showGrid = true,
            blocks = blocks,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun readTextContentSafely(context: Context, entity: MediaFileEntity): String {
        val uri = runCatching { Uri.parse(entity.uriString) }.getOrNull()
        val raw = when (uri?.scheme) {
            "file", null -> runCatching {
                val f = File(uri?.path ?: entity.uriString)
                if (f.isFile && f.length() <= 512_000L) f.readText(Charsets.UTF_8) else ""
            }.getOrDefault("")
            "content" -> runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText().take(24_000) } ?: ""
            }.getOrDefault("")
            else -> ""
        }
        return raw.ifBlank { entity.textPreview.ifBlank { "Tippe auf Bearbeiten, um Text oder Zutaten einzutragen." } }
    }

    /**
     * Appends a single [MediaFileEntity] (e.g., freshly edited image, trimmed audio/video,
     * or Multi-Track Studio export) cleanly to an existing [WebCanvasDocument].
     */
    fun appendOrReplaceMediaBlock(
        context: Context,
        workspaceRoot: File,
        doc: WebCanvasDocument,
        entity: MediaFileEntity,
        replaceBlockId: String? = null
    ): WebCanvasDocument {
        val (relPath, resolvedUri) = ensureAssetInsideWorkspace(
            context, workspaceRoot, doc.id, entity.uriString, entity.name
        )
        val blockType = when (entity.mediaType) {
            MediaType.IMAGE -> WebCanvasBlockType.IMAGE
            MediaType.VIDEO -> WebCanvasBlockType.VIDEO
            MediaType.AUDIO -> WebCanvasBlockType.AUDIO
            MediaType.TEXT -> WebCanvasBlockType.TEXT
        }
        val textBody = if (blockType == WebCanvasBlockType.TEXT) readTextContentSafely(context, entity) else ""

        if (replaceBlockId != null) {
            val existing = doc.blocks.firstOrNull { it.id == replaceBlockId }
            if (existing != null) {
                val updated = existing.copy(
                    type = blockType,
                    title = entity.name.substringBeforeLast('.'),
                    workspaceRelativePath = relPath,
                    uriString = resolvedUri,
                    textContent = if (blockType == WebCanvasBlockType.TEXT) textBody else existing.textContent,
                    sourceMediaId = entity.id
                )
                return doc.copy(
                    blocks = doc.blocks.map { if (it.id == replaceBlockId) updated else it },
                    updatedAt = System.currentTimeMillis()
                )
            }
        }

        val maxBottom = doc.blocks.maxOfOrNull { it.yDp + it.heightDp } ?: 16f
        val maxZ = (doc.blocks.maxOfOrNull { it.zIndex } ?: 0) + 1
        val newHeight = when (blockType) {
            WebCanvasBlockType.IMAGE, WebCanvasBlockType.VIDEO -> 200f
            WebCanvasBlockType.AUDIO -> 96f
            WebCanvasBlockType.TEXT -> 150f
        }
        val newBlock = WebCanvasBlock(
            type = blockType,
            title = entity.name.substringBeforeLast('.'),
            workspaceRelativePath = relPath,
            uriString = resolvedUri,
            textContent = textBody,
            xDp = 16f,
            yDp = maxBottom + 18f,
            widthDp = 328f,
            heightDp = newHeight,
            zIndex = maxZ,
            cardBgHex = doc.theme.surfaceHex,
            textColorHex = doc.theme.textHex,
            sourceMediaId = entity.id
        )
        val nextCanvasHeight = maxOf(doc.canvasHeightDp, newBlock.yDp + newBlock.heightDp + 180f)
        return doc.copy(
            blocks = doc.blocks + newBlock,
            canvasHeightDp = nextCanvasHeight,
            updatedAt = System.currentTimeMillis()
        )
    }

    /**
     * Serializes [doc] to a standardized, portable, strictly-escaped offline HTML5 file on disk.
     * Uses relative links from the HTML file's folder so the website works both in SwipeDeck's
     * Offline Browser and when copied to any other device/browser.
     */
    fun saveDocumentAsOfflineHtml(
        workspaceRoot: File,
        doc: WebCanvasDocument
    ): Result<File> = runCatching {
        val targetFile = if (doc.htmlFilePath.isNotBlank()) {
            File(doc.htmlFilePath)
        } else {
            File(websitesDir(workspaceRoot), "${slugify(doc.title)}.html")
        }
        // Confinement check: ensure target is inside workspaceRoot
        val relTarget = toWorkspaceRelativePath(workspaceRoot, targetFile)
            ?: toWorkspaceRelativePath(workspaceRoot, File(websitesDir(workspaceRoot), "${slugify(doc.title)}.html"))
            ?: error("Ungültiger Speicherpfad außerhalb des Workspace")
        val confinedFile = resolveSafeWorkspaceFile(workspaceRoot, relTarget)
            ?: error("Speicherpfad konnte nicht verifiziert werden")
        confinedFile.parentFile?.mkdirs()

        val finalDoc = doc.copy(
            htmlFilePath = confinedFile.absolutePath,
            updatedAt = System.currentTimeMillis()
        )
        val html = buildOfflineHtml(workspaceRoot, confinedFile.parentFile ?: workspaceRoot, finalDoc)
        confinedFile.writeText(html, Charsets.UTF_8)
        confinedFile
    }

    private fun computeRelativeHref(htmlParentDir: File, workspaceRoot: File, workspaceRelativePath: String): String {
        if (workspaceRelativePath.isBlank()) return ""
        val target = resolveSafeWorkspaceFile(workspaceRoot, workspaceRelativePath) ?: return ""
        val rel = runCatching {
            target.relativeTo(htmlParentDir.canonicalFile).path.replace(File.separatorChar, '/')
        }.getOrNull() ?: return ""
        return rel.split('/').joinToString("/") { seg ->
            if (seg == ".." || seg == ".") seg else URLEncoder.encode(seg, "UTF-8").replace("+", "%20")
        }
    }

    private fun buildOfflineHtml(
        workspaceRoot: File,
        htmlParentDir: File,
        doc: WebCanvasDocument
    ): String {
        val theme = doc.theme
        val bg = sanitizeHexColor(theme.bgHex, "#0B0F19")
        val surf = sanitizeHexColor(theme.surfaceHex, "#151C2C")
        val txt = sanitizeHexColor(theme.textHex, "#F1F5F9")
        val acc = sanitizeHexColor(theme.accentHex, "#38BDF8")
        val canvasW = doc.canvasWidthDp.coerceIn(320f, 1200f)
        val maxBlockBottom = doc.blocks.maxOfOrNull { it.yDp + it.heightDp } ?: 420f
        val canvasH = maxOf(doc.canvasHeightDp, maxBlockBottom + 48f).coerceIn(480f, 12_000f)

        val blocksHtml = doc.blocks.sortedBy { it.zIndex }.joinToString("\n") { b ->
            val leftPct = ((b.xDp / canvasW) * 100f).coerceIn(0f, 96f)
            val widthPct = ((b.widthDp / canvasW) * 100f).coerceIn(8f, 100f - leftPct)
            val topPx = b.yDp.coerceAtLeast(0f).toInt()
            val heightPx = b.heightDp.coerceAtLeast(48f).toInt()
            val radiusPx = b.cornerRadiusDp.coerceIn(0f, 32f).toInt()
            val cardBg = sanitizeHexColor(b.cardBgHex, surf)
            val cardTxt = sanitizeHexColor(b.textColorHex, txt)
            val fontPx = b.fontSizeSp.coerceIn(11f, 34f).toInt()
            val safeTitle = escapeHtml(b.title)
            val relHref = computeRelativeHref(htmlParentDir, workspaceRoot, b.workspaceRelativePath)

            val inner = when (b.type) {
                WebCanvasBlockType.IMAGE -> {
                    if (relHref.isNotBlank()) {
                        """
                        <figure class="media-figure">
                          <img src="$relHref" alt="$safeTitle" loading="lazy" />
                          ${if (safeTitle.isNotBlank()) "<figcaption>$safeTitle</figcaption>" else ""}
                        </figure>
                        """.trimIndent()
                    } else {
                        "<div class=\"empty-slot\">Bild: $safeTitle</div>"
                    }
                }
                WebCanvasBlockType.VIDEO -> {
                    if (relHref.isNotBlank()) {
                        """
                        <div class="video-wrap">
                          <video controls playsinline preload="metadata" src="$relHref"></video>
                          ${if (safeTitle.isNotBlank()) "<div class=\"media-caption\">$safeTitle</div>" else ""}
                        </div>
                        """.trimIndent()
                    } else {
                        "<div class=\"empty-slot\">Video: $safeTitle</div>"
                    }
                }
                WebCanvasBlockType.AUDIO -> {
                    if (relHref.isNotBlank()) {
                        """
                        <div class="audio-card">
                          <div class="audio-title">$safeTitle</div>
                          <audio controls preload="metadata" src="$relHref"></audio>
                        </div>
                        """.trimIndent()
                    } else {
                        "<div class=\"empty-slot\">Audio: $safeTitle</div>"
                    }
                }
                WebCanvasBlockType.TEXT -> {
                    val formattedBody = formatSafeTextHtml(b.textContent)
                    """
                    <div class="text-card" style="font-size:${fontPx}px;color:$cardTxt;">
                      ${if (safeTitle.isNotBlank()) "<h2 class=\"card-heading\">$safeTitle</h2>" else ""}
                      <div class="card-body">$formattedBody</div>
                    </div>
                    """.trimIndent()
                }
            }

            """
            <section class="canvas-block block-${b.type.name.lowercase()}" style="left:${"%.2f".format(java.util.Locale.US, leftPct)}%;top:${topPx}px;width:${"%.2f".format(java.util.Locale.US, widthPct)}%;height:${heightPx}px;z-index:${b.zIndex};background:$cardBg;border-radius:${radiusPx}px;">
              $inner
            </section>
            """.trimIndent()
        }

        // Safe JSON manifest for lossless re-editing inside SwipeDeck
        val safeJsonManifest = encodeDocumentToJson(doc)
            .replace("</", "<\\/")

        return """
<!DOCTYPE html>
<html lang="de">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${escapeHtml(doc.title)}</title>
  <style>
    :root {
      --bg: $bg;
      --surface: $surf;
      --text: $txt;
      --accent: $acc;
    }
    * { box-sizing: border-box; }
    html, body {
      margin: 0;
      padding: 0;
      background: var(--bg);
      color: var(--text);
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      -webkit-font-smoothing: antialiased;
    }
    .page-shell {
      width: 100%;
      max-width: 780px;
      margin: 0 auto;
      padding: 10px 0 40px 0;
    }
    .canvas-stage {
      position: relative;
      width: 100%;
      min-height: ${canvasH.toInt()}px;
      background: var(--bg);
      overflow-x: hidden;
    }
    .canvas-block {
      position: absolute;
      overflow: hidden;
      border: 1px solid rgba(148, 163, 184, 0.22);
      box-shadow: 0 8px 24px rgba(0, 0, 0, 0.24);
      display: flex;
      flex-direction: column;
    }
    .media-figure {
      margin: 0;
      width: 100%;
      height: 100%;
      position: relative;
      display: flex;
      flex-direction: column;
    }
    .media-figure img {
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: block;
    }
    .media-figure figcaption, .media-caption {
      position: absolute;
      left: 8px;
      right: 8px;
      bottom: 8px;
      padding: 4px 10px;
      border-radius: 999px;
      background: rgba(11, 15, 25, 0.72);
      color: #F8FAFC;
      font-size: 12px;
      font-weight: 600;
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
      pointer-events: none;
    }
    .video-wrap {
      position: relative;
      width: 100%;
      height: 100%;
      background: #000;
    }
    .video-wrap video {
      width: 100%;
      height: 100%;
      object-fit: contain;
      display: block;
      background: #000;
    }
    .audio-card {
      width: 100%;
      height: 100%;
      padding: 12px 14px;
      display: flex;
      flex-direction: column;
      justify-content: center;
      gap: 8px;
    }
    .audio-title {
      font-size: 14px;
      font-weight: 700;
      color: var(--accent);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
    .audio-card audio {
      width: 100%;
      height: 36px;
    }
    .text-card {
      width: 100%;
      height: 100%;
      padding: 14px 16px;
      overflow-y: auto;
      line-height: 1.48;
    }
    .card-heading {
      margin: 0 0 8px 0;
      font-size: 1.15em;
      font-weight: 800;
      color: var(--accent);
    }
    .card-body p {
      margin: 0 0 8px 0;
    }
    .card-body ul {
      margin: 0 0 8px 0;
      padding-left: 18px;
    }
    .empty-slot {
      width: 100%;
      height: 100%;
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 12px;
      font-size: 13px;
      opacity: 0.75;
      text-align: center;
    }
  </style>
</head>
<body>
  <main class="page-shell">
    <div class="canvas-stage">
$blocksHtml
    </div>
  </main>
  $EMBED_MARKER_START
$safeJsonManifest
  $EMBED_MARKER_END
</body>
</html>
        """.trimIndent()
    }

    private fun formatSafeTextHtml(raw: String): String {
        val lines = raw.replace("\r\n", "\n").lines()
        val sb = StringBuilder()
        var inList = false
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                if (!inList) {
                    sb.append("<ul>")
                    inList = true
                }
                sb.append("<li>").append(escapeHtml(trimmed.drop(2))).append("</li>")
            } else {
                if (inList) {
                    sb.append("</ul>")
                    inList = false
                }
                if (trimmed.isNotEmpty()) {
                    sb.append("<p>").append(escapeHtml(trimmed)).append("</p>")
                }
            }
        }
        if (inList) sb.append("</ul>")
        return sb.toString()
    }

    fun encodeDocumentToJson(doc: WebCanvasDocument): String {
        val root = JSONObject().apply {
            put("version", 1)
            put("id", doc.id)
            put("title", doc.title)
            put("sourceLabel", doc.sourceLabel)
            put("canvasWidthDp", doc.canvasWidthDp.toDouble())
            put("canvasHeightDp", doc.canvasHeightDp.toDouble())
            put("themeId", doc.themeId)
            put("showGrid", doc.showGrid)
            put("updatedAt", doc.updatedAt)
            put("blocks", JSONArray().apply {
                doc.blocks.forEach { b ->
                    put(
                        JSONObject().apply {
                            put("id", b.id)
                            put("type", b.type.name)
                            put("title", b.title)
                            put("workspaceRelativePath", b.workspaceRelativePath)
                            put("uriString", b.uriString)
                            put("textContent", b.textContent)
                            put("xDp", b.xDp.toDouble())
                            put("yDp", b.yDp.toDouble())
                            put("widthDp", b.widthDp.toDouble())
                            put("heightDp", b.heightDp.toDouble())
                            put("zIndex", b.zIndex)
                            put("cardBgHex", b.cardBgHex)
                            put("textColorHex", b.textColorHex)
                            put("fontSizeSp", b.fontSizeSp.toDouble())
                            put("cornerRadiusDp", b.cornerRadiusDp.toDouble())
                            if (b.sourceMediaId != null) put("sourceMediaId", b.sourceMediaId)
                        }
                    )
                }
            })
        }
        return root.toString(2)
    }

    /**
     * Parses a SwipeDeck Canvas `.html` file back into an editable [WebCanvasDocument].
     */
    fun parseDocumentFromHtml(workspaceRoot: File, htmlFile: File): WebCanvasDocument? {
        if (!htmlFile.isFile) return null
        val content = runCatching { htmlFile.readText(Charsets.UTF_8) }.getOrNull() ?: return null
        val startIdx = content.indexOf(EMBED_MARKER_START)
        if (startIdx < 0) return null
        val jsonStart = startIdx + EMBED_MARKER_START.length
        val endIdx = content.indexOf(EMBED_MARKER_END, jsonStart)
        if (endIdx < 0) return null
        val jsonStr = content.substring(jsonStart, endIdx).trim().replace("<\\/", "</")
        return runCatching {
            val obj = JSONObject(jsonStr)
            val blocksJson = obj.optJSONArray("blocks") ?: JSONArray()
            val blocks = mutableListOf<WebCanvasBlock>()
            for (i in 0 until blocksJson.length()) {
                val b = blocksJson.getJSONObject(i)
                val type = runCatching { WebCanvasBlockType.valueOf(b.optString("type", "TEXT")) }
                    .getOrDefault(WebCanvasBlockType.TEXT)
                val relPath = b.optString("workspaceRelativePath", "")
                val resolvedUri = if (relPath.isNotBlank()) {
                    resolveSafeWorkspaceFile(workspaceRoot, relPath)?.takeIf { it.exists() }
                        ?.let { Uri.fromFile(it).toString() }
                        ?: b.optString("uriString", "")
                } else {
                    b.optString("uriString", "")
                }
                blocks.add(
                    WebCanvasBlock(
                        id = b.optString("id", UUID.randomUUID().toString().take(8)),
                        type = type,
                        title = b.optString("title", ""),
                        workspaceRelativePath = relPath,
                        uriString = resolvedUri,
                        textContent = b.optString("textContent", ""),
                        xDp = b.optDouble("xDp", 16.0).toFloat(),
                        yDp = b.optDouble("yDp", 16.0).toFloat(),
                        widthDp = b.optDouble("widthDp", 328.0).toFloat(),
                        heightDp = b.optDouble("heightDp", 160.0).toFloat(),
                        zIndex = b.optInt("zIndex", i + 1),
                        cardBgHex = sanitizeHexColor(b.optString("cardBgHex", ""), "#151C2C"),
                        textColorHex = sanitizeHexColor(b.optString("textColorHex", ""), "#F1F5F9"),
                        fontSizeSp = b.optDouble("fontSizeSp", 15.0).toFloat(),
                        cornerRadiusDp = b.optDouble("cornerRadiusDp", 16.0).toFloat(),
                        sourceMediaId = if (b.has("sourceMediaId")) b.optLong("sourceMediaId") else null
                    )
                )
            }
            WebCanvasDocument(
                id = obj.optString("id", UUID.randomUUID().toString().take(10)),
                title = obj.optString("title", htmlFile.nameWithoutExtension),
                sourceLabel = obj.optString("sourceLabel", ""),
                htmlFilePath = htmlFile.absolutePath,
                canvasWidthDp = obj.optDouble("canvasWidthDp", 360.0).toFloat(),
                canvasHeightDp = obj.optDouble("canvasHeightDp", 960.0).toFloat(),
                themeId = obj.optString("themeId", WebCanvasTheme.OBSIDIAN.id),
                showGrid = obj.optBoolean("showGrid", true),
                blocks = blocks,
                updatedAt = obj.optLong("updatedAt", htmlFile.lastModified())
            )
        }.getOrNull()
    }

    fun detectFileKind(file: File): OfflineWebFileKind {
        if (!file.isFile) return OfflineWebFileKind.UNSUPPORTED
        return when (file.extension.lowercase()) {
            "html", "htm", "xhtml" -> {
                val hasMarker = runCatching {
                    // Efficient tail/full scan (files are small local offline HTML)
                    file.length() <= 4_000_000L && file.readText(Charsets.UTF_8).contains(EMBED_MARKER_START)
                }.getOrDefault(false)
                if (hasMarker) OfflineWebFileKind.SWIPEDECK_CANVAS_HTML else OfflineWebFileKind.STANDARD_HTML
            }
            "svg" -> OfflineWebFileKind.STANDARD_HTML
            "zim" -> OfflineWebFileKind.ZIM_ARCHIVE
            "md", "txt" -> OfflineWebFileKind.TEXT_OR_MARKDOWN
            else -> OfflineWebFileKind.UNSUPPORTED
        }
    }

    /**
     * Reads the binary ZIM archive header (80 bytes, little-endian) cleanly without external native libs.
     */
    fun inspectZimHeader(file: File): ZimHeaderMetadata {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val header = ByteArray(80)
                val read = raf.read(header)
                if (read < 64) {
                    return@use ZimHeaderMetadata(file.name, file.length(), 0, 0, 0, 0, 0, false)
                }
                val buf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val magic = buf.int // Expected 72173914 (0x044D495A = "ZIM\u0004")
                val major = buf.short.toInt() and 0xFFFF
                val minor = buf.short.toInt() and 0xFFFF
                buf.position(24) // skip 16-byte UUID
                val articleCount = buf.int.toLong() and 0xFFFFFFFFL
                val clusterCount = buf.int.toLong() and 0xFFFFFFFFL
                buf.position(64)
                val mainPage = if (read >= 68) buf.int.toLong() and 0xFFFFFFFFL else 0L
                ZimHeaderMetadata(
                    fileName = file.name,
                    fileSizeBytes = file.length(),
                    majorVersion = major,
                    minorVersion = minor,
                    articleCount = articleCount,
                    clusterCount = clusterCount,
                    mainPageIndex = mainPage,
                    validSignature = magic == 0x044D495A
                )
            }
        }.getOrElse {
            ZimHeaderMetadata(file.name, file.length(), 0, 0, 0, 0, 0, false)
        }
    }

    fun renderZimOverviewHtml(meta: ZimHeaderMetadata): String {
        val sizeMb = "%.2f MB".format(java.util.Locale.GERMAN, meta.fileSizeBytes / (1024.0 * 1024.0))
        val statusText = if (meta.validSignature) {
            "Gültiger ZIM-Container (Version ${meta.majorVersion}.${meta.minorVersion})"
        } else {
            "ZIM-Header konnte nicht eindeutig verifiziert werden"
        }
        return """
<!DOCTYPE html>
<html lang="de">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>${escapeHtml(meta.fileName)}</title>
  <style>
    body { margin:0; padding:24px; background:#0B0F19; color:#F1F5F9; font-family:-apple-system,Roboto,sans-serif; }
    .card { max-width:560px; margin:0 auto; background:#151C2C; border:1px solid rgba(56,189,248,0.3); border-radius:18px; padding:22px; }
    h1 { margin:0 0 8px 0; font-size:20px; color:#38BDF8; word-break:break-word; }
    .badge { display:inline-block; padding:4px 10px; border-radius:999px; background:rgba(56,189,248,0.16); color:#7DD3FC; font-size:12px; font-weight:700; margin-bottom:16px; }
    table { width:100%; border-collapse:collapse; margin:12px 0; font-size:14px; }
    td { padding:8px 0; border-bottom:1px solid rgba(148,163,184,0.15); }
    td:last-child { text-align:right; font-weight:700; color:#E2E8F0; }
    .note { margin-top:16px; padding:12px 14px; border-radius:12px; background:rgba(245,158,11,0.12); color:#FDE68A; font-size:13px; line-height:1.45; }
  </style>
</head>
<body>
  <div class="card">
    <h1>${escapeHtml(meta.fileName)}</h1>
    <div class="badge">${escapeHtml(statusText)}</div>
    <table>
      <tr><td>Dateigröße</td><td>$sizeMb</td></tr>
      <tr><td>Einträge / Artikel</td><td>${meta.articleCount}</td></tr>
      <tr><td>Komprimierte Cluster</td><td>${meta.clusterCount}</td></tr>
      <tr><td>Startseiten-Index</td><td>${meta.mainPageIndex}</td></tr>
    </table>
    <div class="note">
      Hinweis: ZIM-Archive nutzen spezielle LZMA/Zstd-Cluster für Enzyklopädien (z.&nbsp;B. Kiwix). SwipeDeck liest den Header offline aus und nutzt als eigenen offenen Standard portable <strong>Offline-HTML5-Canvas-Dateien (.html)</strong>, die direkt im eingebauten Offline-Browser laufen und jederzeit bearbeitbar bleiben.
    </div>
  </div>
</body>
</html>
        """.trimIndent()
    }

    fun guessMimeType(file: File): String = when (file.extension.lowercase()) {
        "html", "htm", "xhtml" -> "text/html"
        "css" -> "text/css"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "ogg", "opus" -> "audio/ogg"
        "flac" -> "audio/flac"
        "txt", "md" -> "text/plain"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }
}
