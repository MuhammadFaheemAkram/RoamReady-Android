package co.bitfuse.roamready.feature.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.designsystem.component.ConfirmationDialog
import co.bitfuse.roamready.core.designsystem.component.InlineError

@Composable
fun SettingsRoute(viewModel: SettingsViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { viewModel.refreshAccountSettings() }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SettingsEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }
    SettingsScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onDarkModeChanged = viewModel::setDarkMode,
        onDynamicColorChanged = viewModel::setDynamicColor,
        onAutoSyncChanged = viewModel::setAutoSync,
        onCacheExpirationChanged = viewModel::setCacheExpiration,
        onClearCache = viewModel::clearDownloadedCache,
        onRequestSignOut = viewModel::requestSignOut,
        onConfirmSignOut = viewModel::confirmSignOut,
        onCancelSignOut = viewModel::cancelSignOut,
        onDismissError = viewModel::dismissError,
        onDistanceUnitChanged = viewModel::setDistanceUnit,
        onCollaboratorAlertsChanged = viewModel::setCollaboratorAlerts,
        onTripRemindersChanged = viewModel::setTripReminders,
    )
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    snackbarHostState: SnackbarHostState,
    onDarkModeChanged: (Boolean) -> Unit,
    onDynamicColorChanged: (Boolean) -> Unit,
    onAutoSyncChanged: (Boolean) -> Unit,
    onCacheExpirationChanged: (Long) -> Unit,
    onClearCache: () -> Unit,
    onRequestSignOut: () -> Unit,
    onConfirmSignOut: () -> Unit,
    onCancelSignOut: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onDistanceUnitChanged: (String) -> Unit = {},
    onCollaboratorAlertsChanged: (Boolean) -> Unit = {},
    onTripRemindersChanged: (Boolean) -> Unit = {},
) {
    if (uiState.showSignOutDialog) {
        // 7A: unsent changes are lost on sign-out; say so, with the number.
        val pending = uiState.pendingChanges
        ConfirmationDialog(
            title = "Sign out?",
            message = if (pending > 0) {
                "$pending change${if (pending == 1) "" else "s"} haven't reached the server yet and will be lost. " +
                    "Go online and sync first to keep ${if (pending == 1) "it" else "them"}."
            } else {
                "Your saved places and trips are on the server; they come back when you sign in again. " +
                    "Downloaded cities stay on this phone."
            },
            confirmLabel = "Sign out",
            onConfirm = onConfirmSignOut,
            onDismiss = onCancelSignOut,
        )
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (uiState.isWorking) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (uiState.errorMessage != null) {
                item { InlineError(uiState.errorMessage, onDismissError) }
            }
            item {
                SettingsSection("Account") {
                    Text(uiState.accountName, style = MaterialTheme.typography.titleMedium)
                    Text(uiState.accountEmail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (uiState.pendingChanges == 0) {
                            "Everything is synced."
                        } else {
                            "${uiState.pendingChanges} change${if (uiState.pendingChanges == 1) "" else "s"} waiting to sync."
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedButton(
                        onClick = onRequestSignOut,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Sign out") }
                }
            }
            item {
                // 7B: saved on the server, for every phone of the account.
                SettingsSection("Trips and notifications") {
                    ToggleRow(
                        "Shared trip changes",
                        "A push when someone changes a trip you share",
                        uiState.collaboratorAlerts,
                        onCollaboratorAlertsChanged,
                    )
                    ToggleRow(
                        "Trip reminders",
                        "The evening before a trip starts (18:00 in its city)",
                        uiState.tripReminders,
                        onTripRemindersChanged,
                    )
                    Text("Distances", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = uiState.distanceUnit == "KM", onClick = { onDistanceUnitChanged("KM") }, label = { Text("Kilometres") })
                        FilterChip(selected = uiState.distanceUnit == "MI", onClick = { onDistanceUnitChanged("MI") }, label = { Text("Miles") })
                    }
                    Text(
                        "These are saved on your account and need a connection to change.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item {
                SettingsSection("Appearance") {
                    ToggleRow("Dark mode", "Use the dark RoamReady color scheme", uiState.darkModeEnabled, onDarkModeChanged)
                    ToggleRow("Dynamic color", "Use device colors on Android 12+", uiState.dynamicColorEnabled, onDynamicColorChanged)
                }
            }
            item {
                SettingsSection("Offline and sync") {
                    ToggleRow("Auto sync", "Check for new trips and city updates every 15 minutes", uiState.autoSyncEnabled, onAutoSyncChanged)
                    Text("Cache expiration", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CacheExpirationOption.entries.forEach { option ->
                            FilterChip(
                                selected = uiState.cacheExpirationMillis == option.millis,
                                onClick = { onCacheExpirationChanged(option.millis) },
                                label = { Text(option.label) },
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onClearCache,
                        enabled = !uiState.isWorking,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Clear downloaded cache") }
                }
            }
            item {
                SettingsSection("About") {
                    Text("RoamReady")
                    Text("Offline-first travel guide · Version 1.2.0")
                    Text(
                        "Room is the source of truth. Your changes are saved here first and synced with the RoamReady API; cities arrive as offline packs.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
