package org.pstouch.core

import java.util.ArrayDeque

/** Unified chronological history for document metadata and pixel strokes.
 * Stroke capture and committed history use lazy changed-tile snapshots; no full-image stroke snapshot.
 * UI must route ALL edits through this controller, not the legacy independent histories.
 */
class UnifiedEditorHistory(initial: Document, private val tileSize: Int = 64, private val budgetBytes: Long = 16L * 1024 * 1024) {
    init { require(tileSize > 0 && budgetBytes > 0) }
    var document: Document = initial
        private set
    private val pixels = mutableMapOf<String, PixelLayer>()
    private sealed interface Change {
        val bytes: Long
        fun undo(h: UnifiedEditorHistory)
        fun redo(h: UnifiedEditorHistory)
    }
    private data class Metadata(val before: Document, val after: Document) : Change {
        override val bytes = 256L + (before.layers.size + after.layers.size) * 128L
        override fun undo(h: UnifiedEditorHistory) { h.document = before }
        override fun redo(h: UnifiedEditorHistory) { h.document = after }
    }
    private data class Tile(val x: Int, val y: Int, val width: Int, val height: Int, val before: IntArray, val after: IntArray)
    private data class PixelChange(val layerId: String, val tiles: List<Tile>) : Change {
        override val bytes: Long = tiles.sumOf { (it.before.size.toLong() + it.after.size) * 4L }
        private fun restore(h: UnifiedEditorHistory, after: Boolean) {
            val layer = h.pixels.getValue(layerId)
            for (tile in tiles) {
                val data = if (after) tile.after else tile.before
                layer.writeRegion(tile.x, tile.y, tile.width, tile.height, data)
            }
        }
        override fun undo(h: UnifiedEditorHistory) = restore(h, false)
        override fun redo(h: UnifiedEditorHistory) = restore(h, true)
    }
    private val undo = ArrayDeque<Change>()
    private val redo = ArrayDeque<Change>()
    private var usedBytes = 0L
    private data class ActiveStroke(val layerId: String, val beforeTiles: MutableMap<Pair<Int, Int>, Tile>)
    private var stroke: ActiveStroke? = null
    fun attachLayer(id: String, layer: PixelLayer) {
        check(stroke == null)
        require(document.layers.any { it.id == id })
        require(layer.width == document.width && layer.height == document.height)
        pixels[id] = layer
    }
    fun layer(id: String): PixelLayer? = pixels[id]
    fun ensureLayer(id: String): PixelLayer = pixels.getOrPut(id) {
        require(document.layers.any { it.id == id })
        PixelLayer(document.width, document.height)
    }
    fun canUndo(): Boolean = undo.isNotEmpty()
    fun canRedo(): Boolean = redo.isNotEmpty()
    fun execute(command: EditorCommand) {
        check(stroke == null)
        val after = command.apply(document)
        if (after != document) { val before = document; document = after; push(Metadata(before, after)) }
    }
    fun beginStroke(layerId: String) {
        check(stroke == null)
        require(document.layers.any { it.id == layerId })
        val layer = pixels.getValue(layerId)
        val captured = mutableMapOf<Pair<Int, Int>, Tile>()
        stroke = ActiveStroke(layerId, captured)
        layer.captureWrites { px, py ->
            val x = (px / tileSize) * tileSize
            val y = (py / tileSize) * tileSize
            val key = x to y
            if (!captured.containsKey(key)) {
                val w = minOf(tileSize, layer.width - x)
                val h = minOf(tileSize, layer.height - y)
                val original = IntArray(w * h)
                for (dy in 0 until h) for (dx in 0 until w)
                    original[dy * w + dx] = layer.pixel(x + dx, y + dy)
                captured[key] = Tile(x, y, w, h, original, IntArray(w * h))
            }
        }
    }
    fun endStroke(): Boolean {
        val active = stroke ?: error("No active stroke")
        val layer = pixels.getValue(active.layerId)
        layer.captureWrites(null)
        stroke = null
        val tiles = mutableListOf<Tile>()
        for (tile in active.beforeTiles.values) {
            val after = IntArray(tile.width * tile.height)
            for (dy in 0 until tile.height) for (dx in 0 until tile.width)
                after[dy * tile.width + dx] = layer.pixel(tile.x + dx, tile.y + dy)
            if (!tile.before.contentEquals(after)) tiles += tile.copy(after = after)
        }
        if (tiles.isEmpty()) return false
        push(PixelChange(active.layerId, tiles))
        return true
    }
    fun cancelStroke() {
        val active = stroke ?: return
        val layer = pixels.getValue(active.layerId)
        layer.captureWrites(null)
        for (tile in active.beforeTiles.values)
            layer.writeRegion(tile.x, tile.y, tile.width, tile.height, tile.before)
        stroke = null
    }
    private fun push(change: Change) {
        undo.addLast(change); usedBytes += change.bytes; redo.clear()
        while (historyBytes() > budgetBytes && undo.size > 1) usedBytes -= undo.removeFirst().bytes
    }
    fun undo(): Boolean {
        check(stroke == null)
        if (undo.isEmpty()) return false
        val c = undo.removeLast(); usedBytes -= c.bytes; c.undo(this); redo.addLast(c)
        while (historyBytes() > budgetBytes && redo.size > 1) redo.removeFirst()
        return true
    }
    fun redo(): Boolean {
        check(stroke == null)
        if (redo.isEmpty()) return false
        val c = redo.removeLast(); c.redo(this); undo.addLast(c); usedBytes += c.bytes
        while (historyBytes() > budgetBytes && undo.size > 1) usedBytes -= undo.removeFirst().bytes
        return true
    }
    fun historyBytes(): Long = usedBytes + redo.sumOf { it.bytes }
    fun undoCount(): Int = undo.size
}
