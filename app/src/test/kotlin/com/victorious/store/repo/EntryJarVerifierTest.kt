package com.victorious.store.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryJarVerifierTest {
    @Test
    fun validJarSignedByPinnedKeyIsAccepted() {
        val verified = EntryJarVerifier.verify(Fixtures.entryJar, Fixtures.pinned)
        assertEquals(Fixtures.pinned, verified.signer)
        assertTrue(verified.entryJson.decodeToString().contains("index-v2.json"))
    }

    @Test
    fun wrongPinnedFingerprintIsRefused() {
        val other = Fingerprint.parse("00".repeat(32))!!
        val e = assertThrows(RepoException.UntrustedSigner::class.java) { EntryJarVerifier.verify(Fixtures.entryJar, other) }
        assertTrue(e.message!!.contains("Signer mismatch"))
    }

    @Test
    fun tamperedEntryJsonIsRefused() {
        val original = EntryJarVerifier.verify(Fixtures.entryJar, Fixtures.pinned).entryJson.decodeToString()
        val evil = original.replace("\"numPackages\": 14", "\"numPackages\": 15").toByteArray()
        val tampered = Fixtures.rewriteJar(replace = mapOf("entry.json" to evil))
        assertThrows(RepoException.BadSignature::class.java) { EntryJarVerifier.verify(tampered, Fixtures.pinned) }
    }

    @Test
    fun jarWithoutSignatureFilesIsRefused() {
        val unsigned = Fixtures.rewriteJar(dropSignatureFiles = true)
        assertThrows(RepoException.BadSignature::class.java) { EntryJarVerifier.verify(unsigned, Fixtures.pinned) }
    }

    @Test
    fun extraUnsignedFileIsRefused() {
        val extra = Fixtures.rewriteJar(add = mapOf("evil.json" to "{}".toByteArray()))
        assertThrows(RepoException.BadSignature::class.java) { EntryJarVerifier.verify(extra, Fixtures.pinned) }
    }

    @Test
    fun garbageIsRefused() {
        assertThrows(RepoException.BadSignature::class.java) { EntryJarVerifier.verify(ByteArray(100) { it.toByte() }, Fixtures.pinned) }
    }

    @Test
    fun oversizedJarIsRefused() {
        assertThrows(RepoException.TooLarge::class.java) {
            EntryJarVerifier.verify(ByteArray((EntryJarVerifier.MAX_JAR_BYTES + 1).toInt()), Fixtures.pinned)
        }
    }

    @Test
    fun fingerprintParsing() {
        val colon = "C4:36:CD:94:36:9B:A5:0B:04:1F:88:59:17:52:D2:28:D1:F7:08:3E:0A:C8:A1:38:E1:F8:06:BF:28:98:FF:7A"
        assertEquals(Fingerprint.parse(colon), Fingerprint.parse(colon.lowercase().replace(":", " ")))
        assertNull(Fingerprint.parse("C4:36"))
        assertNull(Fingerprint.parse("zz".repeat(32)))
    }
}
