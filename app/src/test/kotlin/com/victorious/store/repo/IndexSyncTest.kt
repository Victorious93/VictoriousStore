package com.victorious.store.repo

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class IndexSyncTest {
    private val repo = TrustedRepo.FleetFdroid
    private val now = 1_797_200_000_000L // a few hours after the fixture index was signed

    /** A fetcher that serves the fixture files, with optional changes. */
    private class FakeFetcher(
        val jar: ByteArray = Fixtures.entryJar,
        val index: ByteArray = Fixtures.indexJson,
        val failWith: RepoException? = null,
    ) : Fetcher {
        val requested = mutableListOf<String>()

        override suspend fun get(
            url: String,
            maxBytes: Long,
        ): ByteArray {
            requested += url
            failWith?.let { throw it }
            return when {
                url.endsWith("/entry.jar") -> jar
                url.endsWith("/index-v2.json") -> index
                else -> throw RepoException.NetworkFailure("unexpected $url")
            }
        }
    }

    private fun sync(
        fetcher: Fetcher,
        previous: Long? = null,
        at: Long = now,
    ) = IndexSync(fetcher, nowMs = { at })

    @Test
    fun syncsTheRealFleetIndex() =
        runTest {
            val fetcher = FakeFetcher()
            val result = sync(fetcher).sync(repo)
            assertEquals(listOf("${repo.url}/entry.jar", "${repo.url}/index-v2.json"), fetcher.requested)
            val catalog = result.catalog
            assertEquals("Victorious93 Fleet", catalog.repoName)
            assertEquals(1_797_121_063_000L, catalog.indexTimestampMs)
            assertEquals(14, catalog.apps.size)
            val launch = catalog.apps.first { it.packageName == "com.victorious.launch" }
            assertEquals("VictorLaunch", launch.name)
            val v = launch.suggested!!
            assertEquals("0.1.0", v.versionName)
            assertEquals("${repo.url}/victorlaunch-debug-latest.apk", v.apkUrl)
            assertEquals(CatalogApp.CHANNEL_UNSPECIFIED, v.channel)
            assertEquals("9469ffb1935d32bba633cc3b0944fd6c7cc1ddecab5090a24e2cee289b3d2be9", v.apkSha256)
            assertEquals(listOf("b99aafe2c1418b5d64aa0d4bac61fcf7a7ba814435e0ef89e8aa55be564e4a69"), v.signerSha256)
            assertEquals(26, v.minSdk)
        }

    @Test
    fun indexThatDoesNotMatchTheSignedHashIsRefused() =
        runTest {
            val evil = Fixtures.indexJson.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
            failsWith<RepoException.HashMismatch> { runBlockingSync(FakeFetcher(index = evil)) }
        }

    @Test
    fun indexWithDifferentSizeIsRefused() =
        runTest {
            val longer = Fixtures.indexJson + " ".toByteArray()
            failsWith<RepoException.HashMismatch> { runBlockingSync(FakeFetcher(index = longer)) }
        }

    @Test
    fun jarSignedByAnotherKeyIsRefused() =
        runTest {
            val other = repo.copy(signerFingerprint = Fingerprint.parse("11".repeat(32))!!)
            failsWith<RepoException.UntrustedSigner> { sync(FakeFetcher()).sync(other) }
        }

    @Test
    fun tamperedJarStopsBeforeTheIndexIsDownloaded() =
        runTest {
            val tampered = Fixtures.rewriteJar(replace = mapOf("entry.json" to "{}".toByteArray()))
            val fetcher = FakeFetcher(jar = tampered)
            failsWith<RepoException.BadSignature> { sync(fetcher).sync(repo) }
            assertEquals(listOf("${repo.url}/entry.jar"), fetcher.requested)
        }

    @Test
    fun olderIndexThanAcceptedIsRefusedAsRollback() =
        runTest {
            failsWith<RepoException.Rollback> { sync(FakeFetcher()).sync(repo, previousTimestampMs = 1_797_121_063_001L) }
            // Same timestamp is fine.
            assertNotNull(sync(FakeFetcher()).sync(repo, previousTimestampMs = 1_797_121_063_000L))
        }

    @Test
    fun indexFromTheFutureIsRefused() =
        runTest {
            failsWith<RepoException.FutureTimestamp> { sync(FakeFetcher(), at = 1_700_000_000_000L).sync(repo) }
        }

    @Test
    fun plainHttpRepoIsRefused() =
        runTest {
            val http = repo.copy(url = "http://victorious93.github.io/fleet-fdroid/repo")
            failsWith<RepoException.InsecureUrl> { sync(FakeFetcher()).sync(http) }
        }

    @Test
    fun networkFailureIsReportedAndNothingIsAccepted() =
        runTest {
            val e = failsWith<RepoException.NetworkFailure> { sync(FakeFetcher(failWith = RepoException.NetworkFailure("down"))).sync(repo) }
            assertEquals("down", e.message)
        }

    @Test
    fun verifyAndBuildWorksFromSavedBytesWithoutNetwork() =
        runTest {
            val result = sync(FakeFetcher()).verifyAndBuild(repo, Fixtures.entryJar, null) { _, _ -> Fixtures.indexJson }
            assertEquals(14, result.catalog.apps.size)
        }

    @Test
    fun freshnessFlagsOldIndexes() {
        val signed = 1_797_121_063_000L
        assertTrue(!Freshness.isStale(signed, signed + 29L * 24 * 3600 * 1000))
        assertTrue(Freshness.isStale(signed, signed + 31L * 24 * 3600 * 1000))
    }

    @Test
    fun apkUrlsCannotEscapeTheRepository() {
        val base = "https://example.org/repo"
        assertEquals("https://example.org/repo/app-1.apk", CatalogBuilder.apkUrl(base, "/app-1.apk"))
        assertNull(CatalogBuilder.apkUrl(base, "/../evil.apk"))
        assertNull(CatalogBuilder.apkUrl(base, "//evil.example/x.apk"))
        assertNull(CatalogBuilder.apkUrl(base, "https://evil.example/x.apk"))
        assertNull(CatalogBuilder.apkUrl(base, "sub/dir.apk"))
        assertNull(CatalogBuilder.apkUrl(base, ".."))
    }

    @Test
    fun malformedIndexJsonIsRefused() =
        runTest {
            // Valid hash in a hand-made entry cannot be produced without the key, so test the parser directly.
            failsWith<Exception> { IndexJson.decodeFromString(IndexV2.serializer(), "{not json") }
            failsWith<Exception> { IndexJson.decodeFromString(IndexV2.serializer(), "{}") }
        }

    private inline fun <reified T : Throwable> failsWith(crossinline block: suspend () -> Unit): T =
        assertThrows(T::class.java) { kotlinx.coroutines.runBlocking { block() } }

    private suspend fun runBlockingSync(f: Fetcher) = sync(f).sync(repo)
}
