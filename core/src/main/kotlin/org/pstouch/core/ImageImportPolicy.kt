package org.pstouch.core

/** Conservative decoding policy for imports. Never trust dimensions from an untrusted file. */
object ImageImportPolicy {
    const val MAX_SOURCE_PIXELS = 100_000_000L
    const val MAX_DECODE_PIXELS = 16_000_000L
    const val MAX_DOCUMENT_PIXELS = 16_000_000L

    fun validateDocument(width: Int, height: Int) {
        require(width > 0 && height > 0 && width.toLong() * height <= MAX_DOCUMENT_PIXELS) {
            "Document dimensions exceed import memory budget"
        }
    }

    fun sampleSize(width: Int, height: Int, maxPixels: Long = MAX_DECODE_PIXELS): Int {
        require(width > 0 && height > 0 && maxPixels > 0)
        require(width.toLong() * height <= MAX_SOURCE_PIXELS) { "Image dimensions too large" }
        var sample = 1
        while ((width.toLong() / sample) * (height.toLong() / sample) > maxPixels) {
            require(sample <= (1 shl 28)) { "Image dimensions unsupported" }
            sample *= 2
        }
        return sample
    }
}
