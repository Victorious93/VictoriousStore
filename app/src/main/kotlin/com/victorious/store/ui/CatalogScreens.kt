package com.victorious.store.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.victorious.store.download.DownloadUiState
import com.victorious.store.repo.CatalogApp
import com.victorious.store.repo.CatalogVersion
import com.victorious.store.repo.CatalogUiState
import com.victorious.store.repo.Freshness
import com.victorious.store.ui.theme.FleetColors
import java.text.DateFormat
import java.util.Date

private fun formatDate(ms: Long): String = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

private fun formatSize(bytes: Long): String =
    when {
        bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
        bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.0f KB".format(bytes / 1024.0)
    }

@Composable
fun RepositoriesScreen(
    state: CatalogUiState,
    onSync: () -> Unit,
) {
    val catalog = state.catalog
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = FleetColors.Surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(state.repo.name, style = MaterialTheme.typography.titleMedium, color = FleetColors.Cyan)
                Text(state.repo.url, style = MaterialTheme.typography.bodySmall, color = FleetColors.Muted)
                Text("Pinned signer (SHA-256)", style = MaterialTheme.typography.labelMedium, color = FleetColors.Muted)
                Text(state.repo.signerFingerprint.pretty(), style = MaterialTheme.typography.bodySmall, color = FleetColors.OnBackground)
                Spacer(Modifier.height(4.dp))
                when {
                    state.syncing ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NeonLottie(NeonAnimation.Loading, size = 36.dp, description = "Syncing and verifying the repository")
                            Text("Syncing and verifying...", color = FleetColors.Cyan)
                        }
                    catalog == null -> Text("Not synced yet.", color = FleetColors.Muted)
                    else -> {
                        val stale = Freshness.isStale(catalog.indexTimestampMs, System.currentTimeMillis())
                        val source = if (state.fromCache) "Saved copy (offline)" else "Synced"
                        Text(
                            "$source, verified. ${catalog.apps.size} apps.",
                            color = if (state.fromCache) FleetColors.Stale else FleetColors.Cyan,
                        )
                        state.fetchedAtMs?.let { Text("Fetched: ${formatDate(it)}", color = FleetColors.Muted) }
                        Text("Index signed: ${formatDate(catalog.indexTimestampMs)}", color = FleetColors.Muted)
                        if (stale) Text("This index is more than 30 days old.", color = FleetColors.Stale)
                    }
                }
                state.error?.let { Text("Refused: $it", color = FleetColors.Danger) }
                Text(
                    "A valid signature proves the file is from this repository. It does not prove an app is safe.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FleetColors.Muted,
                )
                Button(
                    onClick = onSync,
                    enabled = !state.syncing,
                    colors = ButtonDefaults.buttonColors(containerColor = FleetColors.Cyan, contentColor = FleetColors.Background),
                ) { Text("Sync now") }
            }
        }
    }
}

@Composable
fun AppListScreen(
    state: CatalogUiState,
    downloads: Map<String, DownloadUiState>,
    onDownload: (CatalogVersion, Boolean) -> Unit,
    onCancel: (CatalogVersion) -> Unit,
    onDismiss: (CatalogVersion) -> Unit,
    onGoToRepositories: () -> Unit,
) {
    val apps = state.catalog?.apps.orEmpty()
    if (apps.isEmpty()) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.syncing) {
                NeonLottie(NeonAnimation.Loading, size = 96.dp, description = "Loading the app list")
                Text("Loading the app list...", color = FleetColors.Cyan)
            } else {
                NeonLottie(NeonAnimation.Empty, size = 120.dp, description = "No apps to show")
                Text(
                    if (state.catalog == null) "No catalog yet. Sync the repository first." else "No apps in this repository.",
                    color = FleetColors.OnBackground,
                )
            }
            Button(
                onClick = onGoToRepositories,
                colors = ButtonDefaults.buttonColors(containerColor = FleetColors.Magenta, contentColor = FleetColors.Background),
            ) { Text("Go to Repositories") }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(apps, key = { it.packageName }) { app ->
            AppRow(app, app.suggested?.let { downloads[it.apkSha256] }, onDownload, onCancel, onDismiss)
        }
    }
}

@Composable
private fun AppRow(
    app: CatalogApp,
    download: DownloadUiState?,
    onDownload: (CatalogVersion, Boolean) -> Unit,
    onCancel: (CatalogVersion) -> Unit,
    onDismiss: (CatalogVersion) -> Unit,
) {
    val v = app.suggested
    Card(colors = CardDefaults.cardColors(containerColor = FleetColors.Surface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(app.name, style = MaterialTheme.typography.titleMedium, color = FleetColors.OnBackground)
            Text(app.packageName, style = MaterialTheme.typography.bodySmall, color = FleetColors.Muted)
            if (v != null) {
                Text(
                    "${v.versionName} (${v.versionCode}) · ${formatSize(v.sizeBytes)} · ${v.channel}",
                    color = FleetColors.Cyan,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text("APK SHA-256: ${v.apkSha256.take(16)}...", style = MaterialTheme.typography.bodySmall, color = FleetColors.Muted)
                v.signerSha256.firstOrNull()?.let {
                    Text("App signer: ${it.take(16)}...", style = MaterialTheme.typography.bodySmall, color = FleetColors.Muted)
                }
                DownloadControls(
                    version = v,
                    state = download,
                    onDownload = { confirmed -> onDownload(v, confirmed) },
                    onCancel = { onCancel(v) },
                    onDismiss = { onDismiss(v) },
                )
            }
        }
    }
}
