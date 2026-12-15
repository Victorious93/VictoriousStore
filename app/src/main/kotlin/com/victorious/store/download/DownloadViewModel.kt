package com.victorious.store.download

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.victorious.store.repo.CatalogVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class DownloadViewModel(app: Application) : AndroidViewModel(app) {
    // App-private storage: nothing else can read these files, and no storage permission is needed.
    private val downloadsDir = File(app.filesDir, "downloads")
    private val prefs = SharedPrefsDownloadPrefs(app)
    private val downloader = ApkDownloader(downloadsDir, HttpsDownloadTransport())
    private val manager = DownloadManager(downloader, AndroidNetworkProvider(app), prefs, viewModelScope)

    val states: StateFlow<Map<String, DownloadUiState>> = manager.states

    private val _requireWifi = MutableStateFlow(prefs.requireWifi)
    val requireWifi: StateFlow<Boolean> = _requireWifi.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) { downloader.cleanup() }
    }

    fun setRequireWifi(value: Boolean) {
        prefs.requireWifi = value
        _requireWifi.value = value
    }

    fun download(
        version: CatalogVersion,
        repoUrl: String,
        confirmedLarge: Boolean = false,
    ) {
        manager.request(DownloadRequest(version.apkUrl, repoUrl, version.apkSha256, version.sizeBytes), confirmedLarge)
    }

    fun cancel(version: CatalogVersion) = manager.cancel(version.apkSha256)

    fun dismiss(version: CatalogVersion) = manager.dismiss(version.apkSha256)
}
