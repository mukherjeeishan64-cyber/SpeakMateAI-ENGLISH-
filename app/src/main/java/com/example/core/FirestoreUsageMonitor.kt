package com.example.core

import com.example.BuildConfig
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Development-only Firestore usage diagnostic.
 *
 * Strictly gated behind [BuildConfig.DEBUG] (complete no-op in release builds).
 * Collects zero personal information — only aggregate operation counts per
 * logical screen/feature and collection name to help spot hot query paths.
 */
object FirestoreUsageMonitor {

    enum class OpKind {
        READ,
        WRITE,
        DELETE,
        CACHE_HIT,
        SKIPPED_NOOP,
        LISTENER_ATTACH
    }

    data class BucketStats(
        val screen: String,
        val collection: String,
        val reads: Long,
        val writes: Long,
        val deletes: Long,
        val cacheHits: Long,
        val skippedNoopWrites: Long,
        val listenerAttaches: Long
    ) {
        val totalBilledEstimate: Long get() = reads + writes + deletes
    }

    data class UsageReport(
        val totalReads: Long,
        val totalWrites: Long,
        val totalDeletes: Long,
        val totalCacheHits: Long,
        val totalSkippedNoopWrites: Long,
        val totalListenerAttaches: Long,
        val sessionDurationSeconds: Long,
        val estimatedDailyReadsPerUser: Long,
        val estimatedDailyWritesPerUser: Long,
        val estimatedMonthlyReadsFor1kUsers: Long,
        val estimatedMonthlyWritesFor1kUsers: Long,
        val buckets: List<BucketStats>
    ) {
        fun toReadableText(): String = buildString {
            appendLine("=== Firestore Usage Diagnostic (DEBUG) ===")
            appendLine("Session elapsed: ${sessionDurationSeconds}s")
            appendLine("Reads: $totalReads | Writes: $totalWrites | Deletes: $totalDeletes")
            appendLine("Cache hits (saved reads): $totalCacheHits")
            appendLine("Skipped no-op writes (saved): $totalSkippedNoopWrites")
            appendLine("Live listener attaches: $totalListenerAttaches")
            appendLine()
            appendLine("Projections (rough estimates from this session):")
            appendLine("• ~3 sessions/day per user: $estimatedDailyReadsPerUser reads, $estimatedDailyWritesPerUser writes/day")
            appendLine("• ~1,000 active users/mo: $estimatedMonthlyReadsFor1kUsers reads, $estimatedMonthlyWritesFor1kUsers writes/mo")
            appendLine("Note: Actual billing depends on real traffic, cache warmth, and document changes.")
            if (buckets.isNotEmpty()) {
                appendLine()
                appendLine("Top buckets (by billed ops):")
                buckets.take(10).forEach { b ->
                    appendLine("• [${b.screen}] ${b.collection}: R=${b.reads} W=${b.writes} D=${b.deletes} Cache=${b.cacheHits} Skip=${b.skippedNoopWrites} L=${b.listenerAttaches}")
                }
            }
        }
    }

    private class MutableBucket {
        val reads = AtomicLong(0)
        val writes = AtomicLong(0)
        val deletes = AtomicLong(0)
        val cacheHits = AtomicLong(0)
        val skippedNoop = AtomicLong(0)
        val listeners = AtomicLong(0)
    }

    @Volatile
    private var enabledOverride: Boolean? = null

    private var sessionStartMs = AtomicLong(System.currentTimeMillis())
    private val buckets = ConcurrentHashMap<String, MutableBucket>()

    internal fun isEnabled(): Boolean = enabledOverride ?: BuildConfig.DEBUG

    internal fun setEnabledForTesting(enabled: Boolean?) {
        enabledOverride = enabled
    }

    fun recordRead(screen: String, collection: String, count: Int = 1) {
        if (!isEnabled() || count <= 0) return
        bucket(screen, collection).reads.addAndGet(count.toLong())
    }

    fun recordWrite(screen: String, collection: String, count: Int = 1) {
        if (!isEnabled() || count <= 0) return
        bucket(screen, collection).writes.addAndGet(count.toLong())
    }

    fun recordDelete(screen: String, collection: String, count: Int = 1) {
        if (!isEnabled() || count <= 0) return
        bucket(screen, collection).deletes.addAndGet(count.toLong())
    }

    fun recordCacheHit(screen: String, collection: String, count: Int = 1) {
        if (!isEnabled() || count <= 0) return
        bucket(screen, collection).cacheHits.addAndGet(count.toLong())
    }

    fun recordSkippedNoopWrite(screen: String, collection: String) {
        if (!isEnabled()) return
        bucket(screen, collection).skippedNoop.incrementAndGet()
    }

    fun recordListenerAttach(screen: String, collection: String) {
        if (!isEnabled()) return
        bucket(screen, collection).listeners.incrementAndGet()
    }

    fun buildReport(
        nowMs: Long = System.currentTimeMillis(),
        sessionsPerUserPerDay: Int = 3,
        activeUsersPerMonth: Int = 1000
    ): UsageReport {
        val elapsedMs = (nowMs - sessionStartMs.get()).coerceAtLeast(1000L)
        val stats = buckets.entries.map { (key, b) ->
            val parts = key.split('|', limit = 2)
            BucketStats(
                screen = parts.getOrElse(0) { "unknown" },
                collection = parts.getOrElse(1) { "unknown" },
                reads = b.reads.get(),
                writes = b.writes.get(),
                deletes = b.deletes.get(),
                cacheHits = b.cacheHits.get(),
                skippedNoopWrites = b.skippedNoop.get(),
                listenerAttaches = b.listeners.get()
            )
        }.sortedByDescending { it.totalBilledEstimate }

        val totalReads = stats.sumOf { it.reads }
        val totalWrites = stats.sumOf { it.writes }
        val totalDeletes = stats.sumOf { it.deletes }
        val totalCacheHits = stats.sumOf { it.cacheHits }
        val totalSkipped = stats.sumOf { it.skippedNoopWrites }
        val totalListeners = stats.sumOf { it.listenerAttaches }

        val safeSessions = sessionsPerUserPerDay.coerceAtLeast(1).toLong()
        val safeUsers = activeUsersPerMonth.coerceAtLeast(1).toLong()
        val dailyReads = totalReads * safeSessions
        val dailyWrites = totalWrites * safeSessions

        return UsageReport(
            totalReads = totalReads,
            totalWrites = totalWrites,
            totalDeletes = totalDeletes,
            totalCacheHits = totalCacheHits,
            totalSkippedNoopWrites = totalSkipped,
            totalListenerAttaches = totalListeners,
            sessionDurationSeconds = elapsedMs / 1000L,
            estimatedDailyReadsPerUser = dailyReads,
            estimatedDailyWritesPerUser = dailyWrites,
            estimatedMonthlyReadsFor1kUsers = dailyReads * 30L * safeUsers,
            estimatedMonthlyWritesFor1kUsers = dailyWrites * 30L * safeUsers,
            buckets = stats
        )
    }

    fun reset() {
        buckets.clear()
        sessionStartMs.set(System.currentTimeMillis())
    }

    private fun bucket(screen: String, collection: String): MutableBucket {
        val safeScreen = screen.trim().ifBlank { "app" }.take(40)
        val safeCol = sanitizeCollectionPath(collection)
        return buckets.getOrPut("$safeScreen|$safeCol") { MutableBucket() }
    }

    /** Strips document IDs (which could be user IDs) so no PII is ever kept. */
    private fun sanitizeCollectionPath(path: String): String {
        val segments = path.trim('/').split('/')
        return buildList {
            segments.forEachIndexed { idx, seg ->
                if (idx % 2 == 0) add(seg) else add("{id}")
            }
        }.joinToString("/").ifBlank { "unknown" }.take(64)
    }
}
