package org.pstouch.core

import java.util.UUID
import java.util.ArrayDeque

/** Independent model; not copied from Adobe bytecode. */
data class BrushSettings(
    val size: Float = 20f,
    val softness: Float = 0.5f,
    val opacity: Float = 1f,
    val flow: Float = 1f
) {
    init {
        require(size > 0f && size.isFinite())
        require(softness in 0f..1f && opacity in 0f..1f && flow in 0f..1f)
    }
}

enum class BlendMode { NORMAL, MULTIPLY, SCREEN, OVERLAY }

data class Layer(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    val blendMode: BlendMode = BlendMode.NORMAL
) {
    init { require(opacity in 0f..1f) }
}

data class Document(
    val width: Int,
    val height: Int,
    val layers: List<Layer> = emptyList(),
    val activeLayerId: String? = null
) {
    init {
        require(width > 0 && height > 0)
        require(layers.map { it.id }.distinct().size == layers.size)
        require(activeLayerId == null || layers.any { it.id == activeLayerId })
    }
}

interface EditorCommand {
    fun apply(document: Document): Document
}

data class AddLayer(val layer: Layer) : EditorCommand {
    override fun apply(document: Document): Document {
        require(document.layers.none { it.id == layer.id })
        return document.copy(layers = document.layers + layer, activeLayerId = layer.id)
    }
}

data class SelectLayer(val id: String) : EditorCommand {
    override fun apply(document: Document): Document {
        require(document.layers.any { it.id == id })
        return document.copy(activeLayerId = id)
    }
}

data class SetLayerVisibility(val id: String, val visible: Boolean) : EditorCommand {
    override fun apply(document: Document): Document {
        require(document.layers.any { it.id == id })
        return document.copy(layers = document.layers.map { if (it.id == id) it.copy(visible = visible) else it })
    }
}

data class SetLayerBlendMode(val id: String, val blendMode: BlendMode) : EditorCommand {
    override fun apply(document: Document): Document {
        require(document.layers.any { it.id == id })
        return document.copy(layers = document.layers.map { if (it.id == id) it.copy(blendMode = blendMode) else it })
    }
}

data class SetLayerOpacity(val id: String, val opacity: Float) : EditorCommand {
    override fun apply(document: Document): Document {
        require(opacity in 0f..1f)
        require(document.layers.any { it.id == id })
        return document.copy(layers = document.layers.map { if (it.id == id) it.copy(opacity = opacity) else it })
    }
}

class DocumentHistory(initial: Document, private val limit: Int = 50) {
    init { require(limit > 0) }
    private val past = ArrayDeque<Document>()
    private val future = ArrayDeque<Document>()
    var current: Document = initial
        private set

    fun execute(command: EditorCommand) {
        val next = command.apply(current)
        if (next == current) return
        if (past.size == limit) past.removeFirst()
        past.addLast(current)
        current = next
        future.clear()
    }

    fun undo(): Boolean {
        if (past.isEmpty()) return false
        future.addLast(current)
        current = past.removeLast()
        return true
    }

    fun redo(): Boolean {
        if (future.isEmpty()) return false
        past.addLast(current)
        current = future.removeLast()
        return true
    }
}
