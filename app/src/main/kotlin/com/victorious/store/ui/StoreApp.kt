package com.victorious.store.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.victorious.store.download.DownloadUiState
import com.victorious.store.download.DownloadViewModel
import com.victorious.store.repo.CatalogUiState
import com.victorious.store.repo.CatalogVersion
import com.victorious.store.repo.CatalogViewModel
import com.victorious.store.ui.theme.FleetColors
import kotlinx.coroutines.launch

private val WideLayoutMinWidth = 840.dp

/** Everything the screens can ask the app to do, in one place. */
class ScreenActions(
    val onSync: () -> Unit,
    val downloads: Map<String, DownloadUiState>,
    val requireWifi: Boolean,
    val onDownload: (CatalogVersion, Boolean) -> Unit,
    val onCancel: (CatalogVersion) -> Unit,
    val onDismiss: (CatalogVersion) -> Unit,
    val onRequireWifiChange: (Boolean) -> Unit,
)

/**
 * App shell. Phones get a modal drawer; tablets and unfolded foldables (840dp and wider)
 * get a permanent drawer. Every section is listed so nothing is hidden, and each one says
 * honestly how far along it is.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoreApp() {
    var selected by rememberSaveable { mutableStateOf(Section.Home) }
    val catalogVm: CatalogViewModel = viewModel()
    val catalogState by catalogVm.state.collectAsStateWithLifecycle()
    val downloadVm: DownloadViewModel = viewModel()
    val downloads by downloadVm.states.collectAsStateWithLifecycle()
    val requireWifi by downloadVm.requireWifi.collectAsStateWithLifecycle()
    val actions =
        ScreenActions(
            onSync = catalogVm::refresh,
            downloads = downloads,
            requireWifi = requireWifi,
            onDownload = { v, confirmed -> downloadVm.download(v, catalogState.repo.url, confirmed) },
            onCancel = downloadVm::cancel,
            onDismiss = downloadVm::dismiss,
            onRequireWifiChange = downloadVm::setRequireWifi,
        )
    BoxWithConstraints(Modifier.fillMaxSize().background(FleetColors.Background)) {
        val wide = maxWidth >= WideLayoutMinWidth
        if (wide) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(280.dp),
                        drawerContainerColor = FleetColors.Surface,
                    ) {
                        DrawerContent(selected) { selected = it }
                    }
                },
            ) {
                SectionScaffold(selected, catalogState, actions, { selected = it }, onMenu = null)
            }
        } else {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            val scope = rememberCoroutineScope()
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(drawerContainerColor = FleetColors.Surface) {
                        DrawerContent(selected) {
                            selected = it
                            scope.launch { drawerState.close() }
                        }
                    }
                },
            ) {
                SectionScaffold(selected, catalogState, actions, { selected = it }, onMenu = { scope.launch { drawerState.open() } })
            }
        }
    }
}

@Composable
private fun DrawerContent(
    selected: Section,
    onSelect: (Section) -> Unit,
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp).safeDrawingPadding()) {
        Text(
            "Victorious Store",
            style = MaterialTheme.typography.titleLarge,
            color = FleetColors.Cyan,
            modifier = Modifier.padding(16.dp),
        )
        HorizontalDivider(color = FleetColors.SurfaceHigh)
        Spacer(Modifier.height(8.dp))
        Section.entries.forEach { section ->
            NavigationDrawerItem(
                label = { Text(section.title) },
                icon = { Icon(section.icon, contentDescription = null) },
                selected = section == selected,
                onClick = { onSelect(section) },
                colors =
                    NavigationDrawerItemDefaults.colors(
                        selectedContainerColor = FleetColors.SurfaceHigh,
                        selectedIconColor = FleetColors.Cyan,
                        selectedTextColor = FleetColors.Cyan,
                        unselectedIconColor = FleetColors.Muted,
                        unselectedTextColor = FleetColors.OnBackground,
                        unselectedContainerColor = FleetColors.Surface,
                    ),
            )
        }
        Spacer(Modifier.height(16.dp))
        Text(
            "Built by Victorious",
            style = MaterialTheme.typography.labelMedium,
            color = FleetColors.Muted,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionScaffold(
    section: Section,
    catalogState: CatalogUiState,
    actions: ScreenActions,
    onNavigate: (Section) -> Unit,
    onMenu: (() -> Unit)?,
) {
    Scaffold(
        containerColor = FleetColors.Background,
        topBar = {
            TopAppBar(
                title = { Text(section.title) },
                navigationIcon = {
                    if (onMenu != null) {
                        IconButton(onClick = onMenu) {
                            Icon(Icons.Filled.Menu, contentDescription = "Open navigation")
                        }
                    }
                },
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = FleetColors.Background,
                        titleContentColor = FleetColors.OnBackground,
                        navigationIconContentColor = FleetColors.Cyan,
                    ),
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (section) {
                Section.Extensions -> ExtensionsScreen()
                Section.Repositories -> RepositoriesScreen(catalogState, actions.onSync)
                Section.AllApps ->
                    AppListScreen(
                        catalogState,
                        actions.downloads,
                        actions.onDownload,
                        actions.onCancel,
                        actions.onDismiss,
                    ) { onNavigate(Section.Repositories) }
                Section.Settings -> SettingsScreen(actions.requireWifi, actions.onRequireWifiChange)
                else -> SectionPlaceholder(section)
            }
        }
    }
}

@Composable
private fun SectionPlaceholder(section: Section) {
    Column(Modifier.fillMaxWidth().padding(24.dp)) {
        Text(
            section.status.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (section.status == SectionStatus.InProgress) FleetColors.Magenta else FleetColors.Stale,
        )
        Spacer(Modifier.height(8.dp))
        Text(section.note, style = MaterialTheme.typography.bodyLarge, color = FleetColors.OnBackground)
        Spacer(Modifier.height(16.dp))
        Row {
            Text(
                "Nothing here works yet. This is an early skeleton.",
                style = MaterialTheme.typography.bodyMedium,
                color = FleetColors.Muted,
            )
        }
    }
}
