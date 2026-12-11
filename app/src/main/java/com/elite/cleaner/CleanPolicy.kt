package com.elite.cleaner

/** Shared files are never classified as safe based on filename alone. */
object CleanPolicy {
    fun potentialJunk(name: String): Boolean {
        val n = name.lowercase(java.util.Locale.ROOT)
        return n.endsWith(".tmp") || n.endsWith(".temp") || n.endsWith(".log") || n.endsWith(".partial") || n.endsWith(".crdownload")
    }
    fun cacheReduction(before: Long?, after: Long?): Long? =
        if (before == null || after == null || before < 0 || after < 0) null else (before - after).coerceAtLeast(0)
}
