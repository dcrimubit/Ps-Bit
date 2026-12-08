package org.pstouch.core

fun main() {
    val h = UnifiedEditorHistory(Document(512,512), tileSize=64)
    h.execute(AddLayer(Layer(id="paint",name="Paint")))
    val layer = PixelLayer(512,512)
    h.attachLayer("paint", layer)
    h.beginStroke("paint")
    PixelBrush(layer).segment(5f,5f,5f,5f,0xff123456.toInt(),BrushSettings(size=3f,softness=0f))
    check(h.endStroke())
    check(h.historyBytes() < 64L*64*8*2) { "Small stroke should not store full-image history" }
    val painted = layer.pixel(5,5)
    check(painted != 0)
    check(h.undo() && layer.pixel(5,5) == 0)
    check(h.redo() && layer.pixel(5,5) == painted)
    h.beginStroke("paint")
    check(!h.endStroke())
    h.beginStroke("paint")
    PixelBrush(layer).segment(80f,80f,80f,80f,0xff00ff00.toInt(),BrushSettings(size=4f))
    h.cancelStroke()
    check(layer.pixel(80,80) == 0)
    println("PASS: dirty-tile stroke, undo/redo, no-op stroke, cancel")
}
