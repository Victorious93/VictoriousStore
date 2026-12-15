package com.victorious.store.download

import org.junit.Assert.assertEquals
import org.junit.Test

class DownloadPolicyTest {
    private val mb = 1024L * 1024
    private val large = DownloadPolicy.LARGE_DOWNLOAD_BYTES

    @Test
    fun thresholdIsOneHundredMegabytes() {
        assertEquals(100 * mb, large)
    }

    @Test
    fun smallFileOnMobileDataIsAllowed() {
        assertEquals(PolicyDecision.Allow, DownloadPolicy.decide(10 * mb, NetworkKind.Metered, requireWifi = false))
    }

    @Test
    fun exactlyThresholdIsNotLarge() {
        assertEquals(PolicyDecision.Allow, DownloadPolicy.decide(large, NetworkKind.Metered, requireWifi = false))
    }

    @Test
    fun oneByteOverThresholdOnMobileDataAsksFirst() {
        assertEquals(
            PolicyDecision.ConfirmLargeOnMetered(large + 1),
            DownloadPolicy.decide(large + 1, NetworkKind.Metered, requireWifi = false),
        )
    }

    @Test
    fun largeFileOnWifiIsAllowedWithoutWarning() {
        assertEquals(PolicyDecision.Allow, DownloadPolicy.decide(400 * mb, NetworkKind.Unmetered, requireWifi = false))
        assertEquals(PolicyDecision.Allow, DownloadPolicy.decide(400 * mb, NetworkKind.Unmetered, requireWifi = true))
    }

    @Test
    fun requireWifiBlocksAnySizeOnMobileData() {
        assertEquals(PolicyDecision.Block(BlockReason.WifiRequired), DownloadPolicy.decide(1, NetworkKind.Metered, requireWifi = true))
        assertEquals(PolicyDecision.Block(BlockReason.WifiRequired), DownloadPolicy.decide(400 * mb, NetworkKind.Metered, requireWifi = true))
    }

    @Test
    fun noNetworkIsBlockedWhateverTheSetting() {
        assertEquals(PolicyDecision.Block(BlockReason.NoNetwork), DownloadPolicy.decide(1, NetworkKind.None, requireWifi = false))
        assertEquals(PolicyDecision.Block(BlockReason.NoNetwork), DownloadPolicy.decide(1, NetworkKind.None, requireWifi = true))
    }
}
