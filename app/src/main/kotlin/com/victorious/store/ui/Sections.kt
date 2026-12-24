package com.victorious.store.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/** How far along a section is. Nothing is Available until it is built, tested and verified. */
enum class SectionStatus(val label: String) {
    InProgress("In progress"),
    Planned("Planned"),
}

/** The main navigation from the project directive (section 4), in order. */
enum class Section(
    val title: String,
    val icon: ImageVector,
    val status: SectionStatus,
    val note: String,
) {
    Home("Home", Icons.Filled.Home, SectionStatus.InProgress, "Featured, recent and updated apps will show here."),
    Discover("Discover", Icons.Filled.Search, SectionStatus.Planned, "Local, tracking-free recommendations."),
    AllApps("All applications", Icons.AutoMirrored.Filled.List, SectionStatus.InProgress, "Every app from your trusted repositories."),
    Extensions("Extensions", Icons.Filled.Build, SectionStatus.InProgress, "Review and export bundled examples."),
    Categories("Categories", Icons.Filled.Menu, SectionStatus.Planned, "Browse apps by category."),
    Updates("Updates", Icons.Filled.Refresh, SectionStatus.Planned, "Update checks, channels, pinning and history."),
    Installed("Installed applications", Icons.Filled.CheckCircle, SectionStatus.Planned, "Apps on this device and their versions."),
    Downloads("Downloads", Icons.Filled.KeyboardArrowDown, SectionStatus.InProgress, "Queue, pause, resume and checksum checks."),
    Favorites("Favorites", Icons.Filled.Favorite, SectionStatus.Planned, "Apps you starred."),
    Repositories("Repositories", Icons.Filled.LocationOn, SectionStatus.InProgress, "Trusted repositories and their signing fingerprints."),
    Fleet("Fleet applications", Icons.Filled.Build, SectionStatus.Planned, "Optional Victorious Framework integrations."),
    Settings("Settings", Icons.Filled.Settings, SectionStatus.InProgress, "Network, storage and update preferences."),
    Security("Security and privacy", Icons.Filled.Lock, SectionStatus.Planned, "Permissions, signer changes and the audit log."),
}
