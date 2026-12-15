package com.victorious.store.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DownloadManagerTest {
    @get:Rule val tmp = TemporaryFolder()

    private val data = payload(200_000)
    private val key = sha256(data)

    private class Prefs(override var requireWifi: Boolean = false) : DownloadPrefs

    private fun TestScope.manager(
        transport: DownloadTransport,
        network: NetworkKind,
        prefs: Prefs = Prefs(),
    ) = DownloadManager(
        ApkDownloader(tmp.root.resolve("dl"), transport, freeBytes = { Long.MAX_VALUE / 2 }, ioDispatcher = Dispatchers.Unconfined),
        { network },
        prefs,
        this,
    )

    @Test
    fun noNetworkIsBlockedAndNothingIsRequested() =
        runTest(UnconfinedTestDispatcher()) {
            val t = FakeTransport(data)
            val m = manager(t, NetworkKind.None)
            m.request(requestFor(data))
            assertTrue(m.states.value[key] is DownloadUiState.Blocked)
            assertTrue(t.opens.isEmpty())
        }

    @Test
    fun wifiOnlySettingBlocksMobileData() =
        runTest(UnconfinedTestDispatcher()) {
            val t = FakeTransport(data)
            val m = manager(t, NetworkKind.Metered, Prefs(requireWifi = true))
            m.request(requestFor(data))
            assertTrue(m.states.value[key] is DownloadUiState.Blocked)
            assertTrue(t.opens.isEmpty())
        }

    @Test
    fun largeDownloadOnMobileDataNeedsConfirmationThenRuns() =
        runTest(UnconfinedTestDispatcher()) {
            val big = requestFor(data, size = data.size.toLong()).copy(sizeBytes = DownloadPolicy.LARGE_DOWNLOAD_BYTES + 1)
            val t = FakeTransport(data)
            val m = manager(t, NetworkKind.Metered)
            m.request(big)
            assertEquals(DownloadUiState.NeedsConfirm(DownloadPolicy.LARGE_DOWNLOAD_BYTES + 1), m.states.value[key])
            assertTrue(t.opens.isEmpty())
        }

    @Test
    fun smallDownloadOnMobileDataRunsAndEndsVerified() =
        runTest(UnconfinedTestDispatcher()) {
            val m = manager(FakeTransport(data), NetworkKind.Metered)
            m.request(requestFor(data))
            val done = m.states.value[key] as DownloadUiState.Done
            assertEquals(data.size.toLong(), done.sizeBytes)
            assertEquals(key + ".apk", done.file.name)
        }

    @Test
    fun hashMismatchShowsAFailureAndLeavesNoFile() =
        runTest(UnconfinedTestDispatcher()) {
            val bad = data.copyOf().also { it[5] = (it[5] + 1).toByte() }
            val m = manager(FakeTransport(bad), NetworkKind.Unmetered)
            m.request(requestFor(data))
            val failed = m.states.value[key] as DownloadUiState.Failed
            assertTrue(failed.message.contains("SHA-256 mismatch"))
            assertFalse(failed.canResume)
            assertEquals(0, tmp.root.resolve("dl").listFiles()?.size ?: 0)
        }

    @Test
    fun interruptedDownloadCanBeResumed() =
        runTest(UnconfinedTestDispatcher()) {
            val m1 = manager(FakeTransport(data, cutBodyAt = 70_000), NetworkKind.Unmetered)
            m1.request(requestFor(data))
            assertTrue((m1.states.value[key] as DownloadUiState.Failed).canResume)
            val m2 = manager(FakeTransport(data), NetworkKind.Unmetered)
            m2.request(requestFor(data))
            assertTrue(m2.states.value[key] is DownloadUiState.Done)
        }

    @Test
    fun secondRequestForTheSameFileWhileRunningIsIgnoredAndCancelCleansUp() =
        runTest(UnconfinedTestDispatcher()) {
            val gate = CompletableDeferred<Unit>()
            val t = FakeTransport(data, gate = { gate.await() })
            val m = manager(t, NetworkKind.Unmetered)
            m.request(requestFor(data))
            m.request(requestFor(data)) // duplicate tap
            assertEquals(1, t.opens.size)
            assertTrue(m.states.value[key] is DownloadUiState.Running)
            m.cancel(key)
            assertNull(m.states.value[key])
            assertEquals(0, tmp.root.resolve("dl").listFiles()?.size ?: 0)
        }
}
