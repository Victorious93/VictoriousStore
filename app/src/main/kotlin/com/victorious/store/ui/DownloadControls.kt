package com.victorious.store.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.victorious.store.download.DownloadUiState
import com.victorious.store.repo.CatalogVersion
import com.victorious.store.ui.theme.FleetColors

internal fun formatBytes(bytes: Long): String =
    when {
        bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1024.0 * 1024 * 1024))
        bytes >= 1L shl 20 -> "%.1f MB".format(bytes / (1024.0 * 1024))
        else -> "%.0f KB".format(bytes / 1024.0)
    }

private fun formatEta(seconds: Long): String =
    when {
        seconds >= 3600 -> "${seconds / 3600} h ${(seconds % 3600) / 60} min"
        seconds >= 60 -> "${seconds / 60} min ${seconds % 60} s"
        else -> "$seconds s"
    }

/** Download controls for one APK version. This only downloads and verifies. It does not install. */
@Composable
fun DownloadControls(
    version: CatalogVersion,
    state: DownloadUiState?,
    onDownload: (confirmedLarge: Boolean) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        when (state) {
            null ->
                Button(
                    onClick = { onDownload(false) },
                    colors = ButtonDefaults.buttonColors(containerColor = FleetColors.Cyan, contentColor = FleetColors.Background),
                ) { Text("Download ${formatBytes(version.sizeBytes)}") }

            is DownloadUiState.NeedsConfirm -> {
                Text(
                    "Large download (${formatBytes(state.sizeBytes)}) on mobile data. It may use a lot of your data plan.",
                    color = FleetColors.Stale,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onDownload(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = FleetColors.Magenta, contentColor = FleetColors.Background),
                    ) { Text("Download anyway") }
                    OutlinedButton(onClick = onDismiss) { Text("Not now", color = FleetColors.Cyan) }
                }
            }

            is DownloadUiState.Running -> {
                val fraction = if (state.total > 0) state.downloaded.toFloat() / state.total else 0f
                LinearProgressIndicator(
                    progress = { fraction.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                    color = FleetColors.Cyan,
                    trackColor = FleetColors.SurfaceHigh,
                )
                val speed = if (state.bytesPerSecond > 0) " · ${formatBytes(state.bytesPerSecond)}/s" else ""
                val eta = state.etaSeconds?.let { " · ${formatEta(it)} left" } ?: ""
                Text(
                    "${formatBytes(state.downloaded)} of ${formatBytes(state.total)}$speed$eta",
                    color = FleetColors.OnBackground,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(onClick = onCancel) { Text("Cancel", color = FleetColors.Magenta) }
            }

            is DownloadUiState.Done -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NeonLottie(NeonAnimation.DownloadComplete, size = 44.dp)
                    Text(
                        "Saved and verified: size and SHA-256 match the signed index. Install is not built yet.",
                        color = FleetColors.Cyan,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                OutlinedButton(onClick = onDismiss) { Text("OK", color = FleetColors.Cyan) }
            }

            is DownloadUiState.Failed -> {
                Text("Refused: ${state.message}", color = FleetColors.Danger, style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            onDismiss()
                            onDownload(false)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = FleetColors.Cyan, contentColor = FleetColors.Background),
                    ) { Text(if (state.canResume) "Resume" else "Try again") }
                    OutlinedButton(onClick = onCancel) { Text("Discard", color = FleetColors.Magenta) }
                }
            }

            is DownloadUiState.Blocked -> {
                Text(state.message, color = FleetColors.Stale, style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onDismiss) { Text("OK", color = FleetColors.Cyan) }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    requireWifi: Boolean,
    onRequireWifiChange: (Boolean) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Downloads", style = MaterialTheme.typography.titleMedium, color = FleetColors.Cyan)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Wi-Fi only (unmetered networks)", color = FleetColors.OnBackground)
                Text(
                    "Off by default. When off, downloads over 100 MB on mobile data ask you first. When on, nothing downloads on mobile data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FleetColors.Muted,
                )
            }
            Switch(
                checked = requireWifi,
                onCheckedChange = onRequireWifiChange,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = FleetColors.Background,
                        checkedTrackColor = FleetColors.Cyan,
                        uncheckedThumbColor = FleetColors.Muted,
                        uncheckedTrackColor = FleetColors.SurfaceHigh,
                    ),
            )
        }
    }
}
