package com.victorious.store.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/** What the UI shows for one APK. The key is the APK SHA-256 from the verified index. */
sealed class DownloadUiState {
    /** Large file on mobile data. Waiting for the user to confirm. */
    data class NeedsConfirm(val sizeBytes: Long) : DownloadUiState()

    data class Running(
        val downloaded: Long,
        val total: Long,
        val bytesPerSecond: Long,
    ) : DownloadUiState() {
        val etaSeconds: Long? get() = if (bytesPerSecond > 0) (total - downloaded) / bytesPerSecond else null
    }

    /** Saved in app-private storage and checked against the verified index. This is not an install. */
    data class Done(val file: File, val sizeBytes: Long) : DownloadUiState()

    data class Failed(val message: String, val canResume: Boolean) : DownloadUiState()

    data class Blocked(val message: String) : DownloadUiState()
}

fun interface NetworkProvider {
    fun current(): NetworkKind
}

interface DownloadPrefs {
    var requireWifi: Boolean
}

/**
 * Starts, tracks, and cancels downloads. One download per APK hash at a time (a second tap does nothing).
 * Downloads run while the app process is alive. Background and notification support is not built yet.
 */
class DownloadManager(
    private val downloader: ApkDownloader,
    private val network: NetworkProvider,
    private val prefs: DownloadPrefs,
    private val scope: CoroutineScope,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val _states = MutableStateFlow<Map<String, DownloadUiState>>(emptyMap())
    val states: StateFlow<Map<String, DownloadUiState>> = _states.asStateFlow()
    private val jobs = HashMap<String, Job>()

    /** Starts a download if the network policy allows it. [confirmedLarge] answers the mobile-data warning. */
    fun request(
        request: DownloadRequest,
        confirmedLarge: Boolean = false,
    ) {
        val key = request.sha256.lowercase()
        synchronized(jobs) { if (jobs[key]?.isActive == true) return }
        when (val decision = DownloadPolicy.decide(request.sizeBytes, network.current(), prefs.requireWifi)) {
            is PolicyDecision.Block -> {
                val msg =
                    when (decision.reason) {
                        BlockReason.NoNetwork -> "No network connection."
                        BlockReason.WifiRequired -> "Waiting for Wi-Fi. Mobile data is blocked by your Wi-Fi only setting."
                    }
                set(key, DownloadUiState.Blocked(msg))
                return
            }
            is PolicyDecision.ConfirmLargeOnMetered ->
                if (!confirmedLarge) {
                    set(key, DownloadUiState.NeedsConfirm(decision.sizeBytes))
                    return
                }
            PolicyDecision.Allow -> Unit
        }
        start(key, request)
    }

    private fun start(
        key: String,
        request: DownloadRequest,
    ) {
        set(key, DownloadUiState.Running(0, request.sizeBytes, 0))
        val job =
            scope.launch {
                var lastAt = nowMs()
                var lastBytes = 0L
                var speed = 0L
                try {
                    val apk =
                        downloader.download(request) { done, total ->
                            val now = nowMs()
                            if (now - lastAt >= SPEED_WINDOW_MS) {
                                val instant = (done - lastBytes) * 1000 / (now - lastAt)
                                speed = if (speed == 0L) instant else (speed * 7 + instant * 3) / 10
                                lastAt = now
                                lastBytes = done
                            }
                            set(key, DownloadUiState.Running(done, total, speed))
                        }
                    set(key, DownloadUiState.Done(apk.file, apk.sizeBytes))
                } catch (e: CancellationException) {
                    _states.update { it - key }
                    throw e
                } catch (e: DownloadException) {
                    val resumable = e is DownloadException.Interrupted
                    set(key, DownloadUiState.Failed(e.message ?: "Download failed", resumable))
                }
            }
        synchronized(jobs) { jobs[key] = job }
    }

    /** Cancels a running download and deletes its partial file. */
    fun cancel(sha256: String) {
        val key = sha256.lowercase()
        val job = synchronized(jobs) { jobs.remove(key) }
        if (job != null && job.isActive) {
            job.cancel()
        } else {
            downloader.discardPartial(key)
        }
        _states.update { it - key }
    }

    /** Hides a finished or failed result. A verified file stays on disk. */
    fun dismiss(sha256: String) {
        _states.update { it - sha256.lowercase() }
    }

    private fun set(
        key: String,
        state: DownloadUiState,
    ) {
        _states.update { it + (key to state) }
    }

    private companion object {
        const val SPEED_WINDOW_MS = 500L
    }
}
