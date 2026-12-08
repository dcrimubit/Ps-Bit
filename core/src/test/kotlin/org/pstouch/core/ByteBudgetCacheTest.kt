package org.pstouch.core

object ByteBudgetCacheTest {
    @JvmStatic fun main(args: Array<String>) {
        val cache = ByteBudgetCache<String, ByteArray>(10) { it.size.toLong() }
        cache.put("a", ByteArray(4)); cache.put("b", ByteArray(4))
        check(cache.usedBytes == 8L)
        check(cache.get("a") != null) // a becomes most recently used
        cache.put("c", ByteArray(5))
        check(cache.get("b") == null && cache.get("a") != null && cache.get("c") != null)
        check(cache.usedBytes == 9L)
        cache.put("oversize", ByteArray(11))
        check(cache.get("oversize") == null && cache.usedBytes == 9L)
        cache.put("a", ByteArray(2))
        check(cache.usedBytes == 7L)
        cache.remove("c"); check(cache.usedBytes == 2L)
        cache.clear(); check(cache.size == 0 && cache.usedBytes == 0L)
        check(runCatching { ByteBudgetCache<String, ByteArray>(0) { it.size.toLong() } }.isFailure)
        println("ByteBudgetCacheTest: PASS")
    }
}
