package org.pstouch.core

fun main() {
    val h = UnifiedEditorHistory(Document(2048,2048), tileSize=64)
    h.execute(AddLayer(Layer(id="paint",name="Paint")))
    val layer = PixelLayer(2048,2048)
    h.attachLayer("paint", layer)
    h.beginStroke("paint")
    PixelBrush(layer).segment(10f,10f,10f,10f,0xff445566.toInt(),BrushSettings(size=3f,softness=0f))
    check(h.endStroke())
    check(h.historyBytes() < 100_000L)
    check(h.undo() && layer.pixel(10,10) == 0)
    check(h.redo() && layer.pixel(10,10) != 0)
    h.beginStroke("paint")
    PixelBrush(layer).segment(100f,100f,100f,100f,0xffabcdef.toInt(),BrushSettings(size=3f,softness=0f))
    h.cancelStroke()
    check(layer.pixel(100,100) == 0)
    println("PASS: lazy snapshot, small history, undo, redo, cancel")
}
