package org.pstouch.core

import java.nio.file.Files

fun main() {
    val lower = Layer(id="base", name="Background", blendMode=BlendMode.NORMAL)
    val upper = Layer(id="top", name="Paint", opacity=0.5f, blendMode=BlendMode.MULTIPLY)
    val doc = Document(2, 2, listOf(lower,upper), "top")
    val original = SavedProject(doc, mapOf(
        "base" to PixelLayer(2,2,intArrayOf(-1,-1,-1,-1)),
        "top" to PixelLayer(2,2,intArrayOf(0xffff0000.toInt(),0,0,0))))
    val path = Files.createTempFile("pstmx-test", ".pstmx")
    try {
        ProjectStorage.save(path,original)
        val loaded = ProjectStorage.load(path)
        check(loaded.document == doc)
        check(loaded.pixels.getValue("base").pixels().contentEquals(original.pixels.getValue("base").pixels()))
        check(loaded.pixels.getValue("top").pixels().contentEquals(original.pixels.getValue("top").pixels()))
        val composite = ProjectCompositor.flatten(loaded)
        check(composite[0] != composite[1])
        check(composite[1] == 0xffffffff.toInt())
        val hidden = loaded.copy(document=doc.copy(layers=doc.layers.map { if(it.id=="top") it.copy(visible=false) else it }))
        check(ProjectCompositor.flatten(hidden).all { it == -1 })
        println("PASS: project round-trip, pixels, composite, visibility")
    } finally { Files.deleteIfExists(path) }
}
