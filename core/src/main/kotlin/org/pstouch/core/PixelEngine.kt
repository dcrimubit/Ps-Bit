package org.pstouch.core

import kotlin.math.*

/** Straight-alpha ARGB pixels. Independent of Android for JVM testing. */
class PixelLayer(val width: Int, val height: Int, initial: IntArray = IntArray(width * height)) {
    init { require(width > 0 && height > 0 && width.toLong() * height <= 32_000_000L); require(initial.size == width * height) }
    private val data = initial.copyOf()
    private var beforePixelWrite: ((Int, Int) -> Unit)? = null
    internal fun captureWrites(callback: ((Int, Int) -> Unit)?) { beforePixelWrite = callback }
    fun pixels(): IntArray = data.copyOf()
    fun pixel(x: Int, y: Int): Int = data[y * width + x]
    internal fun replace(pixels: IntArray) { require(pixels.size == data.size); pixels.copyInto(data) }
    internal fun writeRegion(x: Int, y: Int, w: Int, h: Int, values: IntArray) {
        require(x >= 0 && y >= 0 && w > 0 && h > 0 && x + w <= width && y + h <= height && values.size == w * h)
        for (dy in 0 until h) values.copyInto(data, (y + dy) * width + x, dy * w, (dy + 1) * w)
    }
    internal fun paint(x: Int, y: Int, color: Int, coverage: Float, erase: Boolean) {
        if (x !in 0 until width || y !in 0 until height || coverage <= 0f) return
        val i = y * width + x
        val dst = data[i]
        val da = (dst ushr 24) / 255f
        val sa = ((color ushr 24) / 255f * coverage).coerceIn(0f, 1f)
        beforePixelWrite?.invoke(x, y)
        if (erase) {
            data[i] = (dst and 0x00ffffff) or (((da * (1f - sa) * 255f).roundToInt().coerceIn(0,255)) shl 24)
            return
        }
        val oa = sa + da * (1f - sa)
        if (oa <= 0f) { data[i] = 0; return }
        fun channel(shift: Int): Int {
            val sc = (color ushr shift) and 255
            val dc = (dst ushr shift) and 255
            return ((sc * sa + dc * da * (1f - sa)) / oa).roundToInt().coerceIn(0,255)
        }
        data[i] = (oa.times(255).roundToInt().coerceIn(0,255) shl 24) or
            (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}

/** One undo entry per completed stroke; the current stroke is only committed on end(). */
@Deprecated("Legacy full-image snapshots; use UnifiedEditorHistory for new editing operations")
class PixelStrokeHistory(private val layer: PixelLayer, private val limit: Int = 12) {
    init { require(limit > 0) }
    private val undo = java.util.ArrayDeque<IntArray>()
    private val redo = java.util.ArrayDeque<IntArray>()
    private var before: IntArray? = null
    fun begin() { check(before == null) { "Stroke already active" }; before = layer.pixels() }
    fun end() {
        val snapshot = before ?: error("No active stroke")
        before = null
        if (!snapshot.contentEquals(layer.pixels())) {
            if (undo.size == limit) undo.removeFirst()
            undo.addLast(snapshot)
            redo.clear()
        }
    }
    fun cancel() { before?.let(layer::replace); before = null }
    fun undo(): Boolean {
        check(before == null)
        if (undo.isEmpty()) return false
        redo.addLast(layer.pixels()); layer.replace(undo.removeLast()); return true
    }
    fun redo(): Boolean {
        check(before == null)
        if (redo.isEmpty()) return false
        if (undo.size == limit) undo.removeFirst()
        undo.addLast(layer.pixels()); layer.replace(redo.removeLast()); return true
    }
}

class PixelBrush(private val layer: PixelLayer) {
    /** Coordinates are in document pixels. Softness 0 = hard edge, 1 = fully feathered. */
    fun segment(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, settings: BrushSettings, erase: Boolean = false) {
        require(x0.isFinite() && y0.isFinite() && x1.isFinite() && y1.isFinite())
        val distance = hypot(x1 - x0, y1 - y0)
        val steps = max(1, ceil(distance / max(0.5f, settings.size * 0.2f)).toInt())
        for (i in 0..steps) dab(x0 + (x1 - x0) * i / steps, y0 + (y1 - y0) * i / steps, color, settings, erase)
    }
    private fun dab(cx: Float, cy: Float, color: Int, s: BrushSettings, erase: Boolean) {
        val radius = s.size / 2f
        val inner = radius * (1f - s.softness)
        val left = max(0, floor(cx - radius).toInt())
        val right = min(layer.width - 1, ceil(cx + radius).toInt())
        val top = max(0, floor(cy - radius).toInt())
        val bottom = min(layer.height - 1, ceil(cy + radius).toInt())
        for (y in top..bottom) for (x in left..right) {
            val d = hypot(x + 0.5f - cx, y + 0.5f - cy)
            if (d > radius) continue
            val feather = if (d <= inner) 1f else ((radius - d) / max(0.0001f, radius - inner)).coerceIn(0f, 1f)
            layer.paint(x, y, color, feather * s.opacity * s.flow, erase)
        }
    }
}
