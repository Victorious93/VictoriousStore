package com.victorious.store.download

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest

fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

fun payload(
    size: Int,
    seed: Int = 7,
): ByteArray = ByteArray(size) { ((it * 31 + seed) % 251).toByte() }

const val REPO = "https://example.org/repo"

fun requestFor(
    data: ByteArray,
    url: String = "$REPO/app-1.apk",
    sha: String = sha256(data),
    size: Long = data.size.toLong(),
    repo: String = REPO,
) = DownloadRequest(url = url, repoUrl = repo, sha256 = sha, sizeBytes = size)

/** Serves [data] like a web server would, with switches to break it in the ways real servers and networks do. */
class FakeTransport(
    private val data: ByteArray,
    private val supportRange: Boolean = true,
    /** Close the stream after this many bytes of the body (a dropped connection). */
    private val cutBodyAt: Int? = null,
    /** Say nothing about the length, like a chunked response. */
    private val declareLength: Boolean = true,
    private val extra: ByteArray = ByteArray(0),
    private val wrap: (InputStream) -> InputStream = { it },
    private val gate: (suspend () -> Unit)? = null,
) : DownloadTransport {
    val opens = mutableListOf<Pair<String, Long>>()

    override suspend fun open(
        url: String,
        rangeStart: Long,
    ): DownloadResponse {
        opens += url to rangeStart
        if (!url.startsWith("https://")) throw DownloadException.UrlRefused("Only HTTPS downloads are allowed")
        gate?.invoke()
        val ranged = rangeStart > 0 && supportRange
        val start = if (ranged) rangeStart.toInt() else 0
        val full = data.copyOfRange(start, data.size) + extra
        val sent = if (cutBodyAt != null) full.copyOf(minOf(cutBodyAt, full.size)) else full
        return DownloadResponse(
            status = if (ranged) 206 else 200,
            contentLength = if (declareLength) full.size.toLong() else -1,
            contentRangeStart = if (ranged) rangeStart else null,
            body = wrap(ByteArrayInputStream(sent)),
        )
    }
}
