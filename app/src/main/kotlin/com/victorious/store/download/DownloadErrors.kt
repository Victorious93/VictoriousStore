package com.victorious.store.download

/** Why a download did not produce a verified APK. Integrity failures delete the file; there is no "keep it anyway". */
sealed class DownloadException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** The URL is not HTTPS, or is not a plain file under the verified repository URL. */
    class UrlRefused(message: String) : DownloadException(message)

    /** The size in the index is missing, zero, or bigger than we allow. */
    class BadMetadata(message: String) : DownloadException(message)

    class InsufficientStorage(val neededBytes: Long, val freeBytes: Long) :
        DownloadException("Not enough storage. Need $neededBytes bytes, have $freeBytes.")

    /** The connection broke or the server stopped early. The partial file is kept so it can resume. */
    class Interrupted(message: String, cause: Throwable? = null) : DownloadException(message, cause)

    /** The server answered with an error, or something we cannot use. */
    class ServerRefused(message: String) : DownloadException(message)

    /** Too many or too few bytes compared to the verified index. The file was deleted. */
    class SizeMismatch(val expected: Long, val actual: Long) :
        DownloadException("Size mismatch. The verified index says $expected bytes, the download was $actual bytes. The file was deleted.")

    /** The SHA-256 does not match the verified index. The file was deleted. */
    class HashMismatch(expected: String, actual: String) :
        DownloadException("SHA-256 mismatch. Expected $expected but got $actual. The file was deleted.")
}
