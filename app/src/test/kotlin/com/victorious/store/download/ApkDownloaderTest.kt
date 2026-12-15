package com.victorious.store.download

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.FilterInputStream

class ApkDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()

    private val data = payload(300_000)

    private fun dir() = tmp.root.resolve("downloads")

    private fun downloader(
        transport: DownloadTransport,
        free: Long = Long.MAX_VALUE / 2,
    ) = ApkDownloader(dir(), transport, freeBytes = { free }, ioDispatcher = Dispatchers.Unconfined)

    private fun leftovers(): List<String> = dir().listFiles()?.map { it.name }.orEmpty()

    private inline fun <reified T : Throwable> failsWith(crossinline block: suspend () -> Unit): T =
        assertThrows(T::class.java) { runBlocking { block() } }

    @Test
    fun matchingDownloadIsSavedVerified() =
        runBlocking {
            val progress = mutableListOf<Long>()
            val apk = downloader(FakeTransport(data)).download(requestFor(data)) { done, _ -> progress += done }
            assertEquals(sha256(data) + ".apk", apk.file.name)
            assertArrayEquals(data, apk.file.readBytes())
            assertEquals(listOf(sha256(data) + ".apk"), leftovers())
            assertEquals(data.size.toLong(), progress.last())
            assertEquals(0L, progress.first())
        }

    @Test
    fun hashMismatchDeletesTheFileAndRefuses() {
        val tampered = data.copyOf().also { it[1000] = (it[1000] + 1).toByte() } // same size, different bytes
        failsWith<DownloadException.HashMismatch> { downloader(FakeTransport(tampered)).download(requestFor(data)) }
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun serverSendingMoreBytesThanTheIndexSaysIsRefusedAndDeleted() {
        // No Content-Length, so it is only caught while reading.
        val e =
            failsWith<DownloadException.SizeMismatch> {
                downloader(FakeTransport(data, extra = ByteArray(50) { 1 }, declareLength = false)).download(requestFor(data))
            }
        assertEquals(data.size.toLong(), e.expected)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun declaredLengthDifferentFromIndexIsRefusedBeforeDownloading() {
        failsWith<DownloadException.SizeMismatch> {
            downloader(FakeTransport(data, extra = ByteArray(10))).download(requestFor(data))
        }
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun indexSizeSmallerThanTheRealFileIsRefused() {
        failsWith<DownloadException.SizeMismatch> {
            downloader(FakeTransport(data, declareLength = false)).download(requestFor(data, size = data.size - 5L))
        }
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun truncatedDownloadKeepsThePartialFileAndThenResumes() =
        runBlocking {
            val cut = FakeTransport(data, cutBodyAt = 120_000)
            failsWith<DownloadException.Interrupted> { downloader(cut).download(requestFor(data)) }
            assertEquals(listOf(sha256(data) + ".part"), leftovers())
            assertEquals(120_000L, dir().resolve(sha256(data) + ".part").length())

            val good = FakeTransport(data)
            val apk = downloader(good).download(requestFor(data))
            assertEquals(listOf("$REPO/app-1.apk" to 120_000L), good.opens)
            assertArrayEquals(data, apk.file.readBytes())
            assertEquals(listOf(sha256(data) + ".apk"), leftovers())
        }

    @Test
    fun serverThatIgnoresRangeRestartsCleanly() =
        runBlocking {
            failsWith<DownloadException.Interrupted> { downloader(FakeTransport(data, cutBodyAt = 50_000)).download(requestFor(data)) }
            val noRange = FakeTransport(data, supportRange = false)
            val apk = downloader(noRange).download(requestFor(data))
            assertArrayEquals(data, apk.file.readBytes())
            assertEquals(listOf(sha256(data) + ".apk"), leftovers())
        }

    @Test
    fun resumedFileThatTurnsOutWrongIsDeleted() {
        val other = payload(300_000, seed = 99)
        failsWith<DownloadException.Interrupted> { downloader(FakeTransport(other, cutBodyAt = 100_000)).download(requestFor(data)) }
        // The first 100k came from different content. The rest matches the index, but the whole must not verify.
        failsWith<DownloadException.HashMismatch> { downloader(FakeTransport(data)).download(requestFor(data)) }
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun badOrHugeIndexMetadataIsRefusedBeforeAnyRequest() {
        val t = FakeTransport(data)
        failsWith<DownloadException.BadMetadata> {
            downloader(t).download(requestFor(data, size = ApkDownloader.MAX_APK_BYTES + 1))
        }
        failsWith<DownloadException.BadMetadata> { downloader(t).download(requestFor(data, size = 0)) }
        failsWith<DownloadException.BadMetadata> { downloader(t).download(requestFor(data, sha = "nothex")) }
        assertTrue(t.opens.isEmpty())
    }

    @Test
    fun plainHttpUrlIsRefusedBeforeAnyRequest() {
        val t = FakeTransport(data)
        failsWith<DownloadException.UrlRefused> {
            downloader(t).download(requestFor(data, url = "http://example.org/repo/app-1.apk", repo = "http://example.org/repo"))
        }
        failsWith<DownloadException.UrlRefused> {
            downloader(t).download(requestFor(data, url = "http://example.org/repo/app-1.apk"))
        }
        assertTrue(t.opens.isEmpty())
    }

    @Test
    fun urlsThatEscapeTheRepositoryAreRefused() {
        val t = FakeTransport(data)
        listOf(
            "https://evil.example/app-1.apk",
            "https://example.org/repo/../evil.apk",
            "https://example.org/repo/sub/app-1.apk",
            "https://example.org/repo//evil.example/x.apk",
            "https://example.org/repo/app-1.apk?x=1",
            "https://example.org/repository/app-1.apk",
            "https://user@example.org/repo/app-1.apk",
        ).forEach { bad ->
            failsWith<DownloadException.UrlRefused> { downloader(t).download(requestFor(data, url = bad)) }
        }
        assertTrue(t.opens.isEmpty())
    }

    @Test
    fun cancelDeletesThePartialFile() {
        runBlocking {
            lateinit var job: Job
            val t =
                FakeTransport(data, wrap = { s ->
                    object : FilterInputStream(s) {
                        var reads = 0

                        override fun read(
                            b: ByteArray,
                            off: Int,
                            len: Int,
                        ): Int {
                            if (++reads == 3) job.cancel() // the user taps Cancel after some bytes arrived
                            return super.read(b, off, len)
                        }
                    }
                })
            job = launch(context = Dispatchers.Unconfined, start = CoroutineStart.LAZY) { downloader(t).download(requestFor(data)) }
            job.start()
            job.join()
            assertTrue(job.isCancelled)
        }
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test
    fun notEnoughStorageIsRefusedBeforeDownloading() {
        val t = FakeTransport(data)
        val e = failsWith<DownloadException.InsufficientStorage> { downloader(t, free = 1_000).download(requestFor(data)) }
        assertTrue(e.neededBytes > data.size)
        assertTrue(t.opens.isEmpty())
        // Enough space for the file but not for the safety reserve is also refused.
        failsWith<DownloadException.InsufficientStorage> { downloader(t, free = data.size + 1L).download(requestFor(data)) }
        assertTrue(t.opens.isEmpty())
    }

    @Test
    fun alreadyVerifiedFileIsReusedWithoutDownloading() =
        runBlocking {
            downloader(FakeTransport(data)).download(requestFor(data))
            val t = FakeTransport(data)
            val apk = downloader(t).download(requestFor(data))
            assertTrue(t.opens.isEmpty())
            assertArrayEquals(data, apk.file.readBytes())
        }

    @Test
    fun corruptedSavedFileIsDeletedAndDownloadedAgain() =
        runBlocking {
            val apk = downloader(FakeTransport(data)).download(requestFor(data))
            apk.file.writeBytes(ByteArray(data.size)) // same size, wrong content
            val t = FakeTransport(data)
            val again = downloader(t).download(requestFor(data))
            assertEquals(1, t.opens.size)
            assertArrayEquals(data, again.file.readBytes())
        }

    @Test
    fun cleanupRemovesOldPartialsAndForeignFiles() {
        val d = dir().apply { mkdirs() }
        val oldPart = d.resolve(sha256(data) + ".part").apply { writeText("x") }
        oldPart.setLastModified(1_000L)
        val freshPart = d.resolve(sha256(byteArrayOf(1)) + ".part").apply { writeText("x") }
        val apk = d.resolve(sha256(byteArrayOf(2)) + ".apk").apply { writeText("x") }
        val foreign = d.resolve("notes.txt").apply { writeText("x") }
        ApkDownloader(d, FakeTransport(data), freeBytes = { Long.MAX_VALUE }).cleanup(maxAgeMs = 7L * 24 * 3600 * 1000)
        assertFalse(oldPart.exists())
        assertTrue(freshPart.exists())
        assertTrue(apk.exists())
        assertFalse(foreign.exists())
    }
}
