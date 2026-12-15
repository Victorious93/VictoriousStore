package com.victorious.store.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** One HTTP response for a download. [contentRangeStart] is set only for a 206 answer. */
class DownloadResponse(
    val status: Int,
    /** Length of this response body, or -1 if the server did not say. */
    val contentLength: Long,
    val contentRangeStart: Long?,
    val body: InputStream,
    private val onClose: () -> Unit = {},
) : Closeable {
    override fun close() {
        runCatching { body.close() }
        onClose()
    }
}

fun interface DownloadTransport {
    /** Opens [url], asking for bytes from [rangeStart] on when it is above zero. Must refuse non-HTTPS URLs. */
    suspend fun open(
        url: String,
        rangeStart: Long,
    ): DownloadResponse
}

/** HTTPS-only transport. Redirects are followed by hand and must stay on HTTPS. Certificates use the system defaults. */
class HttpsDownloadTransport(
    private val userAgent: String = "VictoriousStore/0.1 (+https://github.com/Victorious93/VictoriousStore)",
) : DownloadTransport {
    override suspend fun open(
        url: String,
        rangeStart: Long,
    ): DownloadResponse =
        withContext(Dispatchers.IO) {
            var current = url
            repeat(MAX_REDIRECTS + 1) {
                requireHttps(current)
                val conn = URL(current).openConnection() as HttpURLConnection
                var handedOver = false
                try {
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = TIMEOUT_MS
                    conn.readTimeout = TIMEOUT_MS
                    conn.setRequestProperty("User-Agent", userAgent)
                    conn.setRequestProperty("Accept-Encoding", "identity")
                    if (rangeStart > 0) conn.setRequestProperty("Range", "bytes=$rangeStart-")
                    val code =
                        try {
                            conn.responseCode
                        } catch (e: IOException) {
                            throw DownloadException.Interrupted("Could not reach the server: ${e.message}", e)
                        }
                    when (code) {
                        200, 206 -> {
                            val start = if (code == 206) parseRangeStart(conn.getHeaderField("Content-Range")) else null
                            if (code == 206 && start == null) throw DownloadException.ServerRefused("Bad Content-Range header")
                            handedOver = true
                            return@withContext DownloadResponse(code, conn.contentLengthLong, start, conn.inputStream) { conn.disconnect() }
                        }
                        301, 302, 303, 307, 308 -> {
                            val location = conn.getHeaderField("Location") ?: throw DownloadException.ServerRefused("Redirect without a location")
                            current = URI(current).resolve(location).toString()
                        }
                        416 -> return@withContext DownloadResponse(416, 0, null, java.io.ByteArrayInputStream(ByteArray(0)))
                        else -> throw DownloadException.ServerRefused("HTTP $code")
                    }
                } finally {
                    if (!handedOver) conn.disconnect()
                }
            }
            throw DownloadException.ServerRefused("Too many redirects")
        }

    private fun requireHttps(url: String) {
        val uri = runCatching { URI(url) }.getOrNull() ?: throw DownloadException.UrlRefused("Malformed URL")
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) throw DownloadException.UrlRefused("Only HTTPS downloads are allowed")
    }

    companion object {
        private const val TIMEOUT_MS = 20_000
        private const val MAX_REDIRECTS = 3
        private val RANGE = Regex("^bytes (\\d+)-(\\d+)/(\\d+|\\*)$")

        internal fun parseRangeStart(header: String?): Long? = header?.let { RANGE.matchEntire(it.trim())?.groupValues?.get(1)?.toLongOrNull() }
    }
}
