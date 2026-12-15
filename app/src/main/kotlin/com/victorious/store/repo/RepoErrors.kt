package com.victorious.store.repo

/**
 * Why a repository could not be used. There is no "ignore and continue" path:
 * any of these means the repository data is refused.
 */
sealed class RepoException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class InsecureUrl(url: String) : RepoException("Refusing a non-HTTPS or malformed URL: $url")

    class NetworkFailure(message: String, cause: Throwable? = null) : RepoException(message, cause)

    class TooLarge(what: String, limit: Long) : RepoException("$what is larger than the $limit byte limit")

    /** The signed entry.jar is missing, unsigned, tampered with, or has an unexpected shape. */
    class BadSignature(message: String, cause: Throwable? = null) : RepoException(message, cause)

    /** The jar is validly signed, but not by the certificate this repository is pinned to. */
    class UntrustedSigner(expected: Fingerprint, actual: Fingerprint?) :
        RepoException("Signer mismatch. Expected $expected but got ${actual ?: "no certificate"}")

    /** index-v2.json does not match the size or SHA-256 recorded in the signed entry.json. */
    class HashMismatch(message: String) : RepoException(message)

    class Malformed(message: String, cause: Throwable? = null) : RepoException(message, cause)

    /** The index is older than the one we already accepted (rollback or replay). */
    class Rollback(previous: Long, received: Long) :
        RepoException("Index timestamp $received is older than the accepted $previous")

    class FutureTimestamp(received: Long) : RepoException("Index timestamp $received is in the future")
}
