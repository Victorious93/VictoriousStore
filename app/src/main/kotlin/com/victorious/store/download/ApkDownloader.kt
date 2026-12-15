package com.victorious.store.download

import com.victorious.store.repo.CatalogBuilder
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException

/** What to download. All of it comes from the verified index; none of it comes from the user or the network. */
data class DownloadRequest(
    val url: String,
    /** The repository URL the user configured. [url] must be a plain file directly under it. */
    val repoUrl: String,
    val sha256: String,
    val sizeBytes: Long,
)

class VerifiedApk(
    val file: File,
    val sha256: String,
    val sizeBytes: Long,
)

/**
 * Downloads one APK into app-private storage and only returns it if the size and SHA-256 match the
 * verified index. On a mismatch the file is deleted and the download is refused. Nothing here installs anything.
 *
 * Files: `<sha256>.part` while downloading (kept after a network break so it can resume), then renamed to
 * `<sha256>.apk` only after it has been verified. A `.apk` in the folder was therefore verified when it was saved.
 */
class ApkDownloader(
    private val dir: File,
    private val transport: DownloadTransport,
    private val freeBytes: () -> Long = { dir.usableSpace },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    /** Called as bytes arrive: (downloaded so far, expected total). */
    fun interface Progress {
        fun onProgress(
            downloaded: Long,
            total: Long,
        )
    }

    suspend fun download(
        request: DownloadRequest,
        progress: Progress = Progress { _, _ -> },
    ): VerifiedApk =
        withContext(ioDispatcher) {
            val expectedHash = validate(request)
            dir.mkdirs()
            val partial = File(dir, "$expectedHash.part")
            val finalFile = File(dir, "$expectedHash.apk")
            try {
                existingVerified(finalFile, expectedHash, request.sizeBytes)?.let { return@withContext it }
                downloadInto(request, expectedHash, partial, progress)
                verifyAndPromote(partial, finalFile, expectedHash, request.sizeBytes)
            } catch (e: CancellationException) {
                // The user cancelled: clean up the partial file.
                partial.delete()
                throw e
            }
        }

    /** Deletes a saved APK or partial file for this hash. Used by "remove" and on failures. */
    fun discard(sha256: String) {
        val h = sha256.lowercase()
        if (HEX64.matches(h)) {
            File(dir, "$h.part").delete()
            File(dir, "$h.apk").delete()
        }
    }

    /** Deletes only the unfinished file. A verified APK is left alone. */
    fun discardPartial(sha256: String) {
        val h = sha256.lowercase()
        if (HEX64.matches(h)) File(dir, "$h.part").delete()
    }

    /** Removes partial files older than [maxAgeMs] and anything in the folder that is not ours. */
    fun cleanup(maxAgeMs: Long = 7L * 24 * 3600 * 1000) {
        val now = nowMs()
        dir.listFiles()?.forEach { f ->
            val ours = f.isFile && (f.name.endsWith(".apk") || f.name.endsWith(".part")) && HEX64.matches(f.name.substringBefore('.'))
            val old = f.name.endsWith(".part") && now - f.lastModified() > maxAgeMs
            if (!ours || old) f.deleteRecursively()
        }
    }

    private fun validate(request: DownloadRequest): String {
        val hash = request.sha256.lowercase()
        if (!HEX64.matches(hash)) throw DownloadException.BadMetadata("The index has no valid SHA-256 for this file")
        if (request.sizeBytes <= 0) throw DownloadException.BadMetadata("The index has no size for this file")
        if (request.sizeBytes > MAX_APK_BYTES) throw DownloadException.BadMetadata("File is bigger than the $MAX_APK_BYTES byte limit")
        val base = request.repoUrl.trim().trimEnd('/')
        if (!base.startsWith("https://")) throw DownloadException.UrlRefused("The repository URL is not HTTPS")
        val name = request.url.removePrefix("$base/")
        val expectedUrl = CatalogBuilder.apkUrl(base, name)
        if (!request.url.startsWith("$base/") || expectedUrl != request.url) {
            throw DownloadException.UrlRefused("The URL is not a plain file under the verified repository URL")
        }
        return hash
    }

    private fun existingVerified(
        file: File,
        hash: String,
        size: Long,
    ): VerifiedApk? {
        if (!file.isFile) return null
        if (file.length() == size && hashOf(file) == hash) return VerifiedApk(file, hash, size)
        file.delete() // Not what the index says. Do not keep it.
        return null
    }

    private suspend fun downloadInto(
        request: DownloadRequest,
        hash: String,
        partial: File,
        progress: Progress,
    ) {
        var offset = if (partial.isFile) partial.length() else 0L
        if (offset > request.sizeBytes) {
            partial.delete()
            offset = 0
        }
        checkStorage(request.sizeBytes - offset)
        var response = transport.open(request.url, offset)
        try {
            if (offset > 0 && response.status == 416) {
                // The server will not resume from there. Start again from zero.
                response.close()
                partial.delete()
                offset = 0
                checkStorage(request.sizeBytes)
                response = transport.open(request.url, 0)
            }
            if (offset > 0 && response.status == 200) {
                // Server ignored the range request and is sending everything. Restart cleanly.
                partial.delete()
                offset = 0
                checkStorage(request.sizeBytes)
            } else if (offset > 0 && (response.status != 206 || response.contentRangeStart != offset)) {
                throw DownloadException.ServerRefused("The server answered a resume request in an unexpected way")
            }
            if (response.status != 200 && response.status != 206) throw DownloadException.ServerRefused("HTTP ${response.status}")
            val expectedBody = request.sizeBytes - offset
            if (response.contentLength >= 0 && response.contentLength != expectedBody) {
                partial.delete()
                throw DownloadException.SizeMismatch(request.sizeBytes, offset + response.contentLength)
            }
            writeBody(response, partial, offset, request.sizeBytes, progress)
        } finally {
            response.close()
        }
    }

    private suspend fun writeBody(
        response: DownloadResponse,
        partial: File,
        startOffset: Long,
        expectedSize: Long,
        progress: Progress,
    ) {
        var total = startOffset
        val ctx = currentCoroutineContext()
        progress.onProgress(total, expectedSize)
        try {
            FileOutputStream(partial, startOffset > 0).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ctx.ensureActive()
                    val n = response.body.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > expectedSize) {
                        out.close()
                        partial.delete()
                        throw DownloadException.SizeMismatch(expectedSize, total)
                    }
                    out.write(buffer, 0, n)
                    progress.onProgress(total, expectedSize)
                }
                out.fd.sync()
            }
        } catch (e: IOException) {
            throw DownloadException.Interrupted("The connection broke after $total of $expectedSize bytes: ${e.message}", e)
        }
        if (total < expectedSize) {
            throw DownloadException.Interrupted("The server stopped after $total of $expectedSize bytes. You can resume.")
        }
    }

    private fun verifyAndPromote(
        partial: File,
        finalFile: File,
        hash: String,
        size: Long,
    ): VerifiedApk {
        val actualSize = partial.length()
        if (actualSize != size) {
            partial.delete()
            throw DownloadException.SizeMismatch(size, actualSize)
        }
        val actualHash = hashOf(partial)
        if (actualHash != hash) {
            partial.delete()
            throw DownloadException.HashMismatch(hash, actualHash)
        }
        finalFile.delete()
        if (!partial.renameTo(finalFile)) {
            partial.delete()
            throw DownloadException.Interrupted("Could not save the verified file")
        }
        return VerifiedApk(finalFile, hash, size)
    }

    private fun checkStorage(bytesStillNeeded: Long) {
        val needed = bytesStillNeeded + STORAGE_RESERVE_BYTES
        val free = freeBytes()
        if (free < needed) throw DownloadException.InsufficientStorage(needed, free)
    }

    private fun hashOf(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        /** No APK in the fleet index is near this. A bigger size in the index is treated as bad data. */
        const val MAX_APK_BYTES: Long = 2L * 1024 * 1024 * 1024

        /** Always leave this much free after the download. */
        const val STORAGE_RESERVE_BYTES: Long = 64L * 1024 * 1024
        private val HEX64 = Regex("^[0-9a-f]{64}$")
    }
}
