package com.victorious.store.repo

import java.security.MessageDigest

/** A SHA-256 fingerprint, kept as 64 uppercase hex characters with no separators. */
@JvmInline
value class Fingerprint private constructor(val hex: String) {
    /** Colon-separated form, like keytool prints it. */
    fun pretty(): String = hex.chunked(2).joinToString(":")

    override fun toString(): String = pretty()

    companion object {
        private val HEX64 = Regex("^[0-9A-F]{64}$")

        /** Accepts "C4:36:...", "c436..." or with spaces. Returns null if it is not 32 bytes of hex. */
        fun parse(raw: String): Fingerprint? {
            val cleaned = raw.filterNot { it == ':' || it.isWhitespace() }.uppercase()
            return if (HEX64.matches(cleaned)) Fingerprint(cleaned) else null
        }

        fun of(certificateDer: ByteArray): Fingerprint {
            val digest = MessageDigest.getInstance("SHA-256").digest(certificateDer)
            return Fingerprint(digest.toHex().uppercase())
        }
    }
}

internal fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

internal fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
