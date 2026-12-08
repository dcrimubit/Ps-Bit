package org.pstouch.core

import java.nio.file.Files
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.io.DataOutputStream

object StorageSafetyTest {
    @JvmStatic fun main(args: Array<String>) {
        val tmp = Files.createTempFile("pstmx-safety", ".pstmx")
        try {
            val layer = Layer(id="layer-1", name="Base")
            val doc = Document(2, 2, listOf(layer), layer.id)
            ProjectStorage.save(tmp, SavedProject(doc, mapOf(layer.id to PixelLayer(2,2, intArrayOf(1,2,3,4)))))
            check(ProjectStorage.load(tmp).pixels[layer.id]!!.pixels().contentEquals(intArrayOf(1,2,3,4)))
            var rejected = false
            try { ProjectStorage.save(tmp, SavedProject(doc, mapOf("missing" to PixelLayer(2,2)))) }
            catch (_: IllegalArgumentException) { rejected = true }
            check(rejected) { "Orphan pixel data was accepted" }
            ZipOutputStream(Files.newOutputStream(tmp)).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.bin"))
                val out = DataOutputStream(zip)
                out.writeUTF("PSTMX1"); out.writeInt(2); out.writeInt(2)
                out.writeInt(1); out.writeBoolean(true); out.writeUTF("nonexistent")
                out.writeUTF("layer-1"); out.writeUTF("Base")
                out.writeBoolean(true); out.writeFloat(1f); out.writeUTF("NORMAL"); out.writeBoolean(false)
                zip.closeEntry()
            }
            rejected = false
            try { ProjectStorage.load(tmp) } catch (_: IOException) { rejected = true }
            check(rejected) { "Invalid active layer was accepted" }
            println("PASS: roundtrip, orphan data rejected, malformed active layer rejected")
        } finally { Files.deleteIfExists(tmp) }
    }
}
