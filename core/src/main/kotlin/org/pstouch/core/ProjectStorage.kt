package org.pstouch.core

import java.io.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Independent PSTMX1 format: ZIP with manifest.bin and raw ARGB layer payloads. */
data class SavedProject(val document: Document, val pixels: Map<String, PixelLayer>)

object ProjectStorage {
    private const val MAGIC = "PSTMX1"
    private const val MAX_LAYERS = 256
    private const val MAX_PIXELS = 32_000_000L
    private const val MAX_STRING = 4096

    fun save(path: Path, project: SavedProject) {
        validate(project.document)
        require(project.pixels.keys.all { id -> project.document.layers.any { it.id == id } }) { "Orphan pixel layer" }
        val parent = path.toAbsolutePath().parent
        Files.createDirectories(parent)
        val temp = Files.createTempFile(parent, ".pstmx-", ".tmp")
        try {
            Files.newOutputStream(temp).use { output ->
                ZipOutputStream(BufferedOutputStream(output)).use { zip ->
                    val doc = project.document
                    validate(doc)
                    zip.putNextEntry(ZipEntry("manifest.bin"))
                    val manifest = DataOutputStream(zip)
                    manifest.writeUTF(MAGIC)
                    manifest.writeInt(doc.width); manifest.writeInt(doc.height)
                    manifest.writeInt(doc.layers.size)
                    manifest.writeBoolean(doc.activeLayerId != null)
                    if (doc.activeLayerId != null) manifest.writeUTF(doc.activeLayerId)
                    doc.layers.forEach { layer ->
                        require(layer.id.length <= MAX_STRING && layer.name.length <= MAX_STRING)
                        manifest.writeUTF(layer.id); manifest.writeUTF(layer.name)
                        manifest.writeBoolean(layer.visible); manifest.writeFloat(layer.opacity)
                        manifest.writeUTF(layer.blendMode.name)
                        manifest.writeBoolean(project.pixels.containsKey(layer.id))
                    }
                    zip.closeEntry()
                    doc.layers.forEachIndexed { index, layer ->
                        val pixelLayer = project.pixels[layer.id] ?: return@forEachIndexed
                        require(pixelLayer.width == doc.width && pixelLayer.height == doc.height)
                        zip.putNextEntry(ZipEntry("layers/$index.argb"))
                        val bytes = DataOutputStream(zip)
                        for (pixel in pixelLayer.pixels()) bytes.writeInt(pixel)
                        zip.closeEntry()
                    }
                }
            }
            try {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally { Files.deleteIfExists(temp) }
    }

    fun load(path: Path): SavedProject = ZipFile(path.toFile()).use { zip ->
        val entry = zip.getEntry("manifest.bin") ?: throw IOException("Missing manifest")
        val input = DataInputStream(BufferedInputStream(zip.getInputStream(entry)))
        if (input.readUTF() != MAGIC) throw IOException("Unsupported project format")
        val width = input.readInt(); val height = input.readInt()
        if (width <= 0 || height <= 0 || width.toLong() * height > MAX_PIXELS) throw IOException("Invalid dimensions")
        val count = input.readInt()
        if (count !in 0..MAX_LAYERS) throw IOException("Invalid layer count")
        val active = if (input.readBoolean()) input.readUTF() else null
        val layers = ArrayList<Layer>(count)
        val hasPixels = BooleanArray(count)
        repeat(count) { i ->
            val id = input.readUTF(); val name = input.readUTF()
            if (id.length > MAX_STRING || name.length > MAX_STRING) throw IOException("Invalid string length")
            val visible = input.readBoolean(); val opacity = input.readFloat()
            val blend = BlendMode.valueOf(input.readUTF())
            hasPixels[i] = input.readBoolean()
            layers.add(Layer(id, name, visible, opacity, blend))
        }
        val document = try { Document(width, height, layers, active) }
            catch (e: IllegalArgumentException) { throw IOException("Invalid document metadata", e) }
        val pixels = mutableMapOf<String, PixelLayer>()
        layers.forEachIndexed { i, layer ->
            if (hasPixels[i]) {
                val pixelEntry = zip.getEntry("layers/$i.argb") ?: throw IOException("Missing layer data $i")
                val expected = width.toLong() * height * 4
                if (pixelEntry.size != expected) throw IOException("Invalid layer data size $i")
                DataInputStream(BufferedInputStream(zip.getInputStream(pixelEntry))).use { data ->
                    pixels[layer.id] = PixelLayer(width, height, IntArray(width * height) { data.readInt() })
                }
            }
        }
        SavedProject(document, pixels)
    }

    private fun validate(doc: Document) {
        require(doc.width > 0 && doc.height > 0 && doc.width.toLong() * doc.height <= MAX_PIXELS)
        require(doc.layers.size <= MAX_LAYERS)
        require(doc.layers.map { it.id }.distinct().size == doc.layers.size)
        require(doc.activeLayerId == null || doc.layers.any { it.id == doc.activeLayerId })
    }
}

/** Flattens visible layers in document order, bottom first, to straight-alpha ARGB. */
object ProjectCompositor {
    fun flatten(project: SavedProject): IntArray {
        val doc = project.document
        val output = IntArray(doc.width * doc.height)
        for (layer in doc.layers) {
            if (!layer.visible || layer.opacity == 0f) continue
            val src = project.pixels[layer.id]?.pixels() ?: continue
            for (i in output.indices) output[i] = composite(output[i], src[i], layer.opacity, layer.blendMode)
        }
        return output
    }
    private fun composite(dst: Int, src: Int, opacity: Float, mode: BlendMode): Int {
        val asrc = ((src ushr 24) / 255f * opacity).coerceIn(0f, 1f)
        val adst = (dst ushr 24) / 255f
        val ao = asrc + adst * (1f - asrc)
        if (ao <= 0f) return 0
        fun channel(shift: Int): Int {
            val s = ((src ushr shift) and 255) / 255f
            val d = ((dst ushr shift) and 255) / 255f
            val blend = when(mode) {
                BlendMode.NORMAL -> s
                BlendMode.MULTIPLY -> s*d
                BlendMode.SCREEN -> s+d-s*d
                BlendMode.OVERLAY -> if (d <= .5f) 2*s*d else 1-2*(1-s)*(1-d)
            }
            val premul = asrc * (1-adst) * s + asrc * adst * blend + (1-asrc)*adst*d
            return ((premul / ao * 255f).toInt()).coerceIn(0,255)
        }
        return ((ao*255f).toInt().coerceIn(0,255) shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }
}
