package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class DropItemKind(val label: String, val accentHex: Long) {
    FILE("Datei / Medien", 0xFF38BDF8L),
    TEXT("Text / Notiz", 0xFF818CF8L),
    COLOR("Farbe (HEX)", 0xFF34D399L),
    CAD_REF("3D-CAD Teil", 0xFF2DD4BFL),
    RECIPE_REF("Rezept", 0xFF10B981L)
}

/**
 * Ultra-lightweight reference item stored in the shared Universal Drop Bridge.
 * Holds ONLY tiny strings/paths/hex values — NEVER raw bitmaps or large file buffers!
 */
data class UniversalDropItem(
    val id: String = UUID.randomUUID().toString().take(8),
    val kind: DropItemKind,
    val title: String,
    val payload: String,
    val sourceMiniApp: MiniAppId,
    val createdAt: Long = System.currentTimeMillis()
)

data class CrossLinkNode(
    val routeKey: String,
    val itemId: String,
    val title: String
)

data class CrossLinkEdge(
    val id: String = UUID.randomUUID().toString().take(8),
    val from: CrossLinkNode,
    val to: CrossLinkNode,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Shared Lightweight Multitool Drop Bridge & Cross-App Project Link Graph.
 * Instantly accessible from ALL open Mini-Apps and standalone Split-Screen Android windows!
 */
object UniversalDropAndCrossLinkEngine {

    private const val DROP_FILE = "swipedeck_drop_bridge.json"
    private const val LINKS_FILE = "swipedeck_cross_links.json"
    private const val MAX_DROP_ITEMS = 24

    @Volatile
    private var filesDir: File? = null

    private val _dropItems = MutableStateFlow<List<UniversalDropItem>>(emptyList())
    val dropItems: StateFlow<List<UniversalDropItem>> = _dropItems.asStateFlow()

    private val _crossLinks = MutableStateFlow<List<CrossLinkEdge>>(emptyList())
    val crossLinks: StateFlow<List<CrossLinkEdge>> = _crossLinks.asStateFlow()

    fun init(context: Context) {
        if (filesDir != null) return
        filesDir = context.applicationContext.filesDir
        loadDropItems()
        loadCrossLinks()
    }

    // =========================================================================
    // 1. UNIVERSAL DROP BRIDGE (SHARED MULTI-WINDOW CLIPBOARD / TRAY)
    // =========================================================================

    fun pushDropItem(
        kind: DropItemKind,
        title: String,
        payload: String,
        source: MiniAppId
    ): UniversalDropItem {
        val item = UniversalDropItem(
            kind = kind,
            title = title.trim().ifBlank { kind.label },
            payload = payload,
            sourceMiniApp = source
        )
        val dedup = _dropItems.value.filterNot { it.kind == kind && it.payload == payload }
        _dropItems.value = (listOf(item) + dedup).take(MAX_DROP_ITEMS)
        saveDropItems()
        return item
    }

    fun removeDropItem(id: String) {
        _dropItems.value = _dropItems.value.filterNot { it.id == id }
        saveDropItems()
    }

    fun clearDropItems() {
        _dropItems.value = emptyList()
        saveDropItems()
    }

    private fun loadDropItems() {
        val dir = filesDir ?: return
        runCatching {
            val f = File(dir, DROP_FILE)
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = mutableListOf<UniversalDropItem>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val kind = DropItemKind.entries.firstOrNull { it.name == o.optString("kind") } ?: DropItemKind.TEXT
                out.add(
                    UniversalDropItem(
                        id = o.optString("id", UUID.randomUUID().toString().take(8)),
                        kind = kind,
                        title = o.optString("title"),
                        payload = o.optString("payload"),
                        sourceMiniApp = MiniAppId.fromRouteKey(o.optString("source")),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            _dropItems.value = out.take(MAX_DROP_ITEMS)
        }
    }

    private fun saveDropItems() {
        val dir = filesDir ?: return
        runCatching {
            val arr = JSONArray()
            _dropItems.value.forEach { it ->
                arr.put(
                    JSONObject().apply {
                        put("id", it.id)
                        put("kind", it.kind.name)
                        put("title", it.title)
                        put("payload", it.payload)
                        put("source", it.sourceMiniApp.routeKey)
                        put("createdAt", it.createdAt)
                    }
                )
            }
            File(dir, DROP_FILE).writeText(arr.toString())
        }
    }

    // =========================================================================
    // 2. CROSS-APP PROJECT & FILE KNOWLEDGE GRAPH
    // =========================================================================

    fun addCrossLink(from: CrossLinkNode, to: CrossLinkNode, note: String = ""): CrossLinkEdge {
        val edge = CrossLinkEdge(from = from, to = to, note = note.trim())
        val dedup = _crossLinks.value.filterNot {
            (it.from.routeKey == from.routeKey && it.from.title == from.title && it.to.routeKey == to.routeKey && it.to.title == to.title)
        }
        _crossLinks.value = (listOf(edge) + dedup).take(120)
        saveCrossLinks()
        return edge
    }

    fun removeCrossLink(edgeId: String) {
        _crossLinks.value = _crossLinks.value.filterNot { it.id == edgeId }
        saveCrossLinks()
    }

    fun linksTouchingRoute(routeKey: String): List<CrossLinkEdge> {
        val norm = MiniAppId.fromRouteKey(routeKey).routeKey
        return _crossLinks.value.filter {
            MiniAppId.fromRouteKey(it.from.routeKey).routeKey == norm ||
                MiniAppId.fromRouteKey(it.to.routeKey).routeKey == norm
        }
    }

    private fun loadCrossLinks() {
        val dir = filesDir ?: return
        runCatching {
            val f = File(dir, LINKS_FILE)
            if (!f.exists()) return
            val arr = JSONArray(f.readText())
            val out = mutableListOf<CrossLinkEdge>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val fObj = o.optJSONObject("from") ?: continue
                val tObj = o.optJSONObject("to") ?: continue
                out.add(
                    CrossLinkEdge(
                        id = o.optString("id", UUID.randomUUID().toString().take(8)),
                        from = CrossLinkNode(fObj.optString("routeKey"), fObj.optString("itemId"), fObj.optString("title")),
                        to = CrossLinkNode(tObj.optString("routeKey"), tObj.optString("itemId"), tObj.optString("title")),
                        note = o.optString("note"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            _crossLinks.value = out
        }
    }

    private fun saveCrossLinks() {
        val dir = filesDir ?: return
        runCatching {
            val arr = JSONArray()
            _crossLinks.value.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("from", JSONObject().apply {
                            put("routeKey", e.from.routeKey)
                            put("itemId", e.from.itemId)
                            put("title", e.from.title)
                        })
                        put("to", JSONObject().apply {
                            put("routeKey", e.to.routeKey)
                            put("itemId", e.to.itemId)
                            put("title", e.to.title)
                        })
                        put("note", e.note)
                        put("createdAt", e.createdAt)
                    }
                )
            }
            File(dir, LINKS_FILE).writeText(arr.toString())
        }
    }
}
