package org.pstouch.core

fun main() {
    val doc = Document(128, 128)
    val h = UnifiedEditorHistory(doc, tileSize = 16, budgetBytes = 128_000)
    h.execute(AddLayer(Layer(id="a", name="Photo")))
    val layer = PixelLayer(128,128, IntArray(128*128) { 0xff123456.toInt() })
    h.attachLayer("a",layer)
    h.beginStroke("a")
    PixelBrush(layer).segment(10f,10f,10f,10f,0xffff0000.toInt(),BrushSettings(size=5f, softness=0f))
    check(h.endStroke())
    val changed = layer.pixel(10,10)
    check(changed != 0xff123456.toInt())
    check(h.historyBytes() < 128L*128*4*2) { "History should retain changed tiles, not full image" }
    h.execute(SetLayerOpacity("a",0.4f))
    check(h.undo() && h.document.layers.single().opacity == 1f)
    check(h.undo() && layer.pixel(10,10) == 0xff123456.toInt())
    check(h.redo() && layer.pixel(10,10) == changed)
    check(h.redo() && h.document.layers.single().opacity == 0.4f)
    check(h.undo())
    h.execute(SetLayerVisibility("a",false))
    check(!h.redo())
    h.beginStroke("a")
    PixelBrush(layer).segment(30f,30f,30f,30f,0xff00ff00.toInt(),BrushSettings(size=5f))
    h.cancelStroke()
    check(layer.pixel(30,30) == 0xff123456.toInt())
    println("PASS: chronological metadata/pixel undo-redo, tile history, redo invalidation, cancel")
}
