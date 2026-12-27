package com.victorious.store.repo

import kotlinx.serialization.SerializationException

/** A repository the user trusts: where it lives and the signing certificate it is pinned to. */
data class TrustedRepo(
    val id: String,
    val name: String,
    val url: String,
    val signerFingerprint: Fingerprint,
) {
    companion object {
        /** The Victorious fleet F-Droid repository. The fingerprint is the SHA-256 of its signing certificate. */
        val FleetFdroid =
            TrustedRepo(
                id = "fleet-fdroid",
                name = "Victorious93 Fleet",
                url = "https://victorious93.github.io/fleet-fdroid/repo",
                signerFingerprint =
                    checkNotNull(
                        Fingerprint.parse("C4:36:CD:94:36:9B:A5:0B:04:1F:88:59:17:52:D2:28:D1:F7:08:3E:0A:C8:A1:38:E1:F8:06:BF:28:98:FF:7A"),
                    ),
            )
    }
}

/** Fetches bytes over HTTPS. Implementations must refuse non-HTTPS URLs and cap the size. */
fun interface Fetcher {
    suspend fun get(
        url: String,
        maxBytes: Long,
    ): ByteArray
}

/** Result of one successful, fully verified sync. */
class SyncResult(
    val catalog: Catalog,
    val entryJar: ByteArray,
    val indexJson: ByteArray,
)

/**
 * Sync steps (every step must pass; there is no fallback that skips a check):
 * 1. Download entry.jar over HTTPS.
 * 2. Verify its jar signature and that the signer SHA-256 equals the pinned fingerprint.
 * 3. Parse the signed entry.json.
 * 4. Download the index file it names and check its size and SHA-256 against entry.json.
 * 5. Parse index-v2.json and build the catalog.
 * 6. Refuse a timestamp older than the one already accepted, or one in the future.
 */
class IndexSync(
    private val fetcher: Fetcher,
    private val nowMs: () -> Long = System::currentTimeMillis,
    private val tempDir: java.io.File? = null,
) {
    suspend fun sync(
        repo: TrustedRepo,
        previousTimestampMs: Long? = null,
    ): SyncResult {
        val base = repo.url.trim().trimEnd('/')
        if (!base.startsWith("https://")) throw RepoException.InsecureUrl(repo.url)
        val entryJar = fetcher.get("$base/entry.jar", EntryJarVerifier.MAX_JAR_BYTES)
        return verifyAndBuild(repo, entryJar, previousTimestampMs) { name, max -> fetcher.get("$base/$name", max) }
    }

    /** Verifies bytes that were already downloaded or read from the cache. Never trusts the cache blindly. */
    suspend fun verifyAndBuild(
        repo: TrustedRepo,
        entryJar: ByteArray,
        previousTimestampMs: Long?,
        loadIndex: suspend (name: String, maxBytes: Long) -> ByteArray,
    ): SyncResult {
        val verified = EntryJarVerifier.verify(entryJar, repo.signerFingerprint, tempDir)
        val entry =
            try {
                IndexJson.decodeFromString(EntryJson.serializer(), verified.entryJson.decodeToString())
            } catch (e: SerializationException) {
                throw RepoException.Malformed("entry.json is not valid", e)
            } catch (e: IllegalArgumentException) {
                throw RepoException.Malformed("entry.json is not valid", e)
            }
        val indexName = entry.index.name.removePrefix("/")
        if (indexName != "index-v2.json") throw RepoException.Malformed("Unexpected index file name: ${entry.index.name}")
        if (entry.index.size <= 0 || entry.index.size > MAX_INDEX_BYTES) throw RepoException.TooLarge("index-v2.json", MAX_INDEX_BYTES)
        if (!entry.index.sha256.matches(SHA256_HEX)) throw RepoException.Malformed("entry.json has a bad SHA-256")

        checkTimestamp(entry.timestamp, previousTimestampMs)

        val indexBytes = loadIndex(indexName, entry.index.size)
        if (indexBytes.size.toLong() != entry.index.size) {
            throw RepoException.HashMismatch("index-v2.json size ${indexBytes.size} does not match signed size ${entry.index.size}")
        }
        if (!sha256Hex(indexBytes).equals(entry.index.sha256, ignoreCase = true)) {
            throw RepoException.HashMismatch("index-v2.json SHA-256 does not match the signed entry.json")
        }
        val index =
            try {
                IndexJson.decodeFromString(IndexV2.serializer(), indexBytes.decodeToString())
            } catch (e: SerializationException) {
                throw RepoException.Malformed("index-v2.json is not valid", e)
            } catch (e: IllegalArgumentException) {
                throw RepoException.Malformed("index-v2.json is not valid", e)
            }
        if (index.repo.timestamp != entry.timestamp) {
            throw RepoException.Malformed("index-v2.json timestamp does not match entry.json")
        }
        val catalog = CatalogBuilder.build(index, repo.url, verified.signer)
        return SyncResult(catalog, entryJar, indexBytes)
    }

    private fun checkTimestamp(
        received: Long,
        previous: Long?,
    ) {
        if (received > nowMs() + MAX_CLOCK_SKEW_MS) throw RepoException.FutureTimestamp(received)
        if (previous != null && received < previous) throw RepoException.Rollback(previous, received)
    }

    companion object {
        const val MAX_INDEX_BYTES: Long = 32L * 1024 * 1024
        const val MAX_CLOCK_SKEW_MS: Long = 24L * 60 * 60 * 1000
        private val SHA256_HEX = Regex("^[0-9a-fA-F]{64}$")
    }
}

/** How old the signed index is. Old does not mean bad (the fleet repo only changes when apps do), but we show it. */
object Freshness {
    const val STALE_AFTER_MS: Long = 30L * 24 * 60 * 60 * 1000

    fun isStale(
        indexTimestampMs: Long,
        nowMs: Long,
    ): Boolean = nowMs - indexTimestampMs > STALE_AFTER_MS
}
