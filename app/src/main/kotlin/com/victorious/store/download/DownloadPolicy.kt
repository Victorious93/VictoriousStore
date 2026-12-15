package com.victorious.store.download

enum class NetworkKind { None, Unmetered, Metered }

enum class BlockReason { NoNetwork, WifiRequired }

sealed class PolicyDecision {
    data object Allow : PolicyDecision()

    /** Over the size threshold on mobile data. The user must confirm. */
    data class ConfirmLargeOnMetered(val sizeBytes: Long) : PolicyDecision()

    data class Block(val reason: BlockReason) : PolicyDecision()
}

/**
 * When may a download start?
 * - No network: blocked.
 * - "Require Wi-Fi" on and the network is metered: blocked, whatever the size.
 * - Metered and bigger than 100 MB: warn and ask first (the default).
 * - Otherwise: allowed.
 */
object DownloadPolicy {
    /** Strictly more than this many bytes counts as large. 100 MB = 100 * 1024 * 1024. */
    const val LARGE_DOWNLOAD_BYTES: Long = 100L * 1024 * 1024

    fun decide(
        sizeBytes: Long,
        network: NetworkKind,
        requireWifi: Boolean,
    ): PolicyDecision =
        when {
            network == NetworkKind.None -> PolicyDecision.Block(BlockReason.NoNetwork)
            network == NetworkKind.Metered && requireWifi -> PolicyDecision.Block(BlockReason.WifiRequired)
            network == NetworkKind.Metered && sizeBytes > LARGE_DOWNLOAD_BYTES -> PolicyDecision.ConfirmLargeOnMetered(sizeBytes)
            else -> PolicyDecision.Allow
        }
}
