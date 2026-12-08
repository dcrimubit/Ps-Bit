package org.pstouch.core

fun main() {
    val base = Document(800, 600)
    val history = DocumentHistory(base)
    val a = Layer(id = "a", name = "Background")
    val b = Layer(id = "b", name = "Foreground")
    history.execute(AddLayer(a)); history.execute(AddLayer(b))
    check(history.current.layers.map { it.id } == listOf("a", "b"))
    history.execute(SetLayerVisibility("a", false))
    check(!history.current.layers.first().visible)
    history.execute(SetLayerOpacity("b", .35f))
    check(history.current.layers.last().opacity == .35f)
    history.execute(SetLayerBlendMode("b", BlendMode.MULTIPLY))
    check(history.current.layers.last().blendMode == BlendMode.MULTIPLY)
    history.execute(SelectLayer("a"))
    check(history.current.activeLayerId == "a")
    check(history.undo()); check(history.current.activeLayerId == "b")
    check(history.redo()); check(history.current.activeLayerId == "a")
    history.undo(); history.execute(SetLayerVisibility("b", false))
    check(!history.redo())
    println("PASS: layer commands, visibility, opacity, blend mode, selection, undo/redo")
}
