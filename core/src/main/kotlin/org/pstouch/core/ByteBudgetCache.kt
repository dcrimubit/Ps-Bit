package org.pstouch.core

/** LRU cache with an explicit byte budget. Eviction drops references; it never
 * forcibly disposes values that may still be in use by a rendering frame.
 */
class ByteBudgetCache<K : Any, V : Any>(
    val maxBytes: Long,
    private val weigh: (V) -> Long
) {
    init { require(maxBytes > 0) }
    private val entries = LinkedHashMap<K, V>(16, 0.75f, true)
    var usedBytes: Long = 0
        private set
    val size: Int get() = entries.size
    fun get(key: K): V? = entries[key]
    fun put(key: K, value: V) {
        val weight = weigh(value)
        require(weight >= 0) { "Negative entry weight" }
        remove(key)
        // Never retain a single entry larger than the budget.
        if (weight > maxBytes) return
        entries[key] = value
        usedBytes += weight
        while (usedBytes > maxBytes) {
            val oldest = entries.entries.iterator().next()
            remove(oldest.key)
        }
    }
    fun remove(key: K): V? {
        val removed = entries.remove(key) ?: return null
        usedBytes -= weigh(removed)
        return removed
    }
    fun clear() { entries.clear(); usedBytes = 0 }
}
