package com.victorious.store.repo

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.cert.X509Certificate
import java.util.jar.JarFile

/** The contents of a signed entry.jar once its signature and signer have been checked. */
class VerifiedEntry(
    /** The raw bytes of entry.json, as signed. */
    val entryJson: ByteArray,
    val signer: Fingerprint,
)

/**
 * Verifies an F-Droid index-v2 `entry.jar`.
 *
 * Rules, all required:
 * 1. The jar signature must be valid (JarFile with verification on). The jar is written to a
 *    temporary file first, because JarFile needs a file and the F-Droid jar lists entry.json
 *    before its signature files, so it cannot be verified as a stream.
 * 2. The only signed file is `entry.json`. Any other non-META-INF file is refused.
 * 3. There is exactly one signer, and its certificate SHA-256 equals the pinned fingerprint.
 *
 * Note on trust: this proves the file is the one the pinned key signed. It does not prove the
 * apps listed are safe.
 */
object EntryJarVerifier {
    private const val ENTRY_NAME = "entry.json"
    const val MAX_JAR_BYTES: Long = 1L shl 20 // 1 MiB; a real entry.jar is a few KB.

    /** @param tempDir where the short-lived temporary copy is written (the app passes its cache dir). */
    fun verify(
        jarBytes: ByteArray,
        pinned: Fingerprint,
        tempDir: File? = null,
    ): VerifiedEntry {
        if (jarBytes.size > MAX_JAR_BYTES) throw RepoException.TooLarge("entry.jar", MAX_JAR_BYTES)
        var entryJson: ByteArray? = null
        var signer: Fingerprint? = null
        val temp =
            try {
                File.createTempFile("entry-", ".jar", tempDir).also { it.writeBytes(jarBytes) }
            } catch (e: IOException) {
                throw RepoException.BadSignature("Could not prepare entry.jar for checking: ${e.message}", e)
            }
        try {
            JarFile(temp, true).use { jar ->
                val entries = jar.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.isDirectory || entry.name.startsWith("META-INF/")) continue
                    if (entry.name != ENTRY_NAME) {
                        throw RepoException.BadSignature("Unexpected file in entry.jar: ${entry.name}")
                    }
                    // The signature is only checked once the entry has been read to the end.
                    val data = jar.getInputStream(entry).use { readCapped(it) }
                    val signers = entry.codeSigners
                    if (signers.isNullOrEmpty()) throw RepoException.BadSignature("entry.json is not signed")
                    if (signers.size != 1) throw RepoException.BadSignature("entry.json has ${signers.size} signers; expected 1")
                    val leaf =
                        signers[0].signerCertPath.certificates.firstOrNull() as? X509Certificate
                            ?: throw RepoException.BadSignature("Signer has no X.509 certificate")
                    signer = Fingerprint.of(leaf.encoded)
                    entryJson = data
                }
            }
        } catch (e: RepoException) {
            throw e
        } catch (e: SecurityException) {
            throw RepoException.BadSignature("entry.jar signature check failed: ${e.message}", e)
        } catch (e: IOException) {
            throw RepoException.BadSignature("entry.jar could not be read: ${e.message}", e)
        } finally {
            temp.delete()
        }
        val json = entryJson ?: throw RepoException.BadSignature("entry.jar has no entry.json")
        val actual = signer ?: throw RepoException.UntrustedSigner(pinned, null)
        if (actual != pinned) throw RepoException.UntrustedSigner(pinned, actual)
        return VerifiedEntry(json, actual)
    }

    /** Reads the whole entry (needed before the signature can be checked), capped in size. */
    private fun readCapped(stream: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_JAR_BYTES) throw RepoException.TooLarge("entry.json", MAX_JAR_BYTES)
        }
        return out.toByteArray()
    }
}
