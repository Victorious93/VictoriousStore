package com.victorious.store.repo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * Plain HTTPS downloader with no extra dependencies. HTTPS only, certificate checks left on
 * (the system default), manual redirects that must stay on HTTPS, timeouts, and a size cap.
 */
class HttpsFetcher(
    private val userAgent: String = "VictoriousStore/0.1 (+https://github.com/Victorious93/VictoriousStore)",
) : Fetcher {
    override suspend fun get(
        url: String,
        maxBytes: Long,
    ): ByteArray =
        withContext(Dispatchers.IO) {
            var current = url
            repeat(MAX_REDIRECTS + 1) {
                requireHttps(current)
                val conn = URL(current).openConnection() as HttpURLConnection
                try {
                    conn.instanceFollowRedirects = false
                    conn.connectTimeout = TIMEOUT_MS
                    conn.readTimeout = TIMEOUT_MS
                    conn.setRequestProperty("User-Agent", userAgent)
                    conn.setRequestProperty("Accept-Encoding", "identity")
                    val code =
                        try {
                            conn.responseCode
                        } catch (e: IOException) {
                            throw RepoException.NetworkFailure("Could not reach $current: ${e.message}", e)
                        }
                    when (code) {
                        in 200..299 -> return@withContext readCapped(conn, maxBytes)
                        301, 302, 303, 307, 308 -> {
                            val location = conn.getHeaderField("Location") ?: throw RepoException.NetworkFailure("Redirect without a location")
                            current = URI(current).resolve(location).toString()
                        }
                        else -> throw RepoException.NetworkFailure("HTTP $code for $current")
                    }
                } finally {
                    conn.disconnect()
                }
            }
            throw RepoException.NetworkFailure("Too many redirects for $url")
        }

    private fun readCapped(
        conn: HttpURLConnection,
        maxBytes: Long,
    ): ByteArray {
        val declared = conn.contentLengthLong
        if (declared > maxBytes) throw RepoException.TooLarge(conn.url.toString(), maxBytes)
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        try {
            conn.inputStream.use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > maxBytes) throw RepoException.TooLarge(conn.url.toString(), maxBytes)
                }
            }
        } catch (e: IOException) {
            throw RepoException.NetworkFailure("Download failed: ${e.message}", e)
        }
        return out.toByteArray()
    }

    private fun requireHttps(url: String) {
        val uri = runCatching { URI(url) }.getOrNull() ?: throw RepoException.InsecureUrl(url)
        if (uri.scheme != "https" || uri.host.isNullOrBlank()) throw RepoException.InsecureUrl(url)
    }

    private companion object {
        const val TIMEOUT_MS = 20_000
        const val MAX_REDIRECTS = 3
    }
}
