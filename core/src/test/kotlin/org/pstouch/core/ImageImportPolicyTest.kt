package org.pstouch.core

object ImageImportPolicyTest {
    @JvmStatic fun main(args: Array<String>) {
        check(ImageImportPolicy.sampleSize(4000, 3000) == 1)
        check(ImageImportPolicy.sampleSize(8000, 6000) == 2)
        check(ImageImportPolicy.sampleSize(10000, 8000) == 4)
        check(runCatching { ImageImportPolicy.sampleSize(0, 100) }.isFailure)
        check(runCatching { ImageImportPolicy.sampleSize(20000, 20000) }.isFailure)
        check(runCatching { ImageImportPolicy.validateDocument(100000, 100000) }.isFailure)
        ImageImportPolicy.validateDocument(1080, 1080)
        println("ImageImportPolicyTest: 7 checks PASS")
    }
}
