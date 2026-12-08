package org.pstouch.core

fun main() {
    val original = 0xff228844.toInt()
    val layer = PixelLayer(8, 8, IntArray(64) { original })
    val history = PixelStrokeHistory(layer)
    history.begin()
    PixelBrush(layer).segment(4f, 4f, 4f, 4f, 0xffff0000.toInt(), BrushSettings(size=4f, softness=0f), false)
    history.end()
    check(layer.pixel(4, 4) != original) { "Paint did not modify imported pixels" }
    check(layer.pixel(0, 0) == original) { "Unpainted pixels changed" }
    check(history.undo() && layer.pixel(4, 4) == original) { "Undo did not restore imported pixel" }
    check(history.redo() && layer.pixel(4, 4) != original) { "Redo did not restore stroke" }
    println("PASS: imported pixels, paint, unaffected region, undo, redo")
}
