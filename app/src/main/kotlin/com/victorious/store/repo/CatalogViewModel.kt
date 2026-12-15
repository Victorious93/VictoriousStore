package com.victorious.store.repo

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class CatalogUiState(
    val repo: TrustedRepo = TrustedRepo.FleetFdroid,
    val catalog: Catalog? = null,
    /** True when the catalog on screen came from the saved copy, not a sync in this session. */
    val fromCache: Boolean = false,
    val fetchedAtMs: Long? = null,
    val syncing: Boolean = false,
    val error: String? = null,
)

class CatalogViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = TrustedRepo.FleetFdroid
    private val sync = IndexSync(HttpsFetcher(), tempDir = app.cacheDir)
    private val cache = CatalogCache(File(app.filesDir, "catalog"))

    private val _state = MutableStateFlow(CatalogUiState(repo = repo))
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch { loadCache() }
    }

    private suspend fun loadCache() {
        val saved = cache.load(repo.id) ?: return
        try {
            val result = sync.verifyAndBuild(repo, saved.entryJar, null) { _, _ -> saved.indexJson }
            _state.update { it.copy(catalog = result.catalog, fromCache = true, fetchedAtMs = saved.fetchedAtMs) }
        } catch (e: RepoException) {
            // A saved copy that no longer verifies is deleted, not trusted.
            cache.clear(repo.id)
            _state.update { it.copy(error = "Saved catalog was discarded: ${e.message}") }
        }
    }

    fun refresh() {
        if (_state.value.syncing) return
        _state.update { it.copy(syncing = true, error = null) }
        viewModelScope.launch {
            try {
                val previous = _state.value.catalog?.indexTimestampMs
                val result = sync.sync(repo, previous)
                val now = System.currentTimeMillis()
                runCatching { cache.save(repo.id, result, now) }
                _state.update {
                    it.copy(catalog = result.catalog, fromCache = false, fetchedAtMs = now, syncing = false, error = null)
                }
            } catch (e: RepoException) {
                _state.update { it.copy(syncing = false, error = e.message ?: "Sync failed") }
            }
        }
    }
}
