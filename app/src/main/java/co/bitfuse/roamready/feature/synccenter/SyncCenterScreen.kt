package co.bitfuse.roamready.feature.synccenter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import co.bitfuse.roamready.core.designsystem.component.CacheStatusChip
import co.bitfuse.roamready.core.designsystem.component.ConfirmationDialog
import co.bitfuse.roamready.core.designsystem.component.EmptyState
import co.bitfuse.roamready.core.designsystem.component.InlineError
import co.bitfuse.roamready.core.designsystem.component.OfflineBanner

@Composable
fun SyncCenterRoute(viewModel: SyncCenterViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SyncCenterEffect.ShowSnackbar -> snackbarHostState.showSnackbar(effect.message)
            }
        }
    }
    SyncCenterScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onSync = viewModel::syncNow,
        onRequestClearCache = viewModel::requestClearCache,
        onConfirmClearCache = viewModel::confirmClearCache,
        onCancelClearCache = viewModel::cancelClearCache,
        onDismissError = viewModel::dismissError,
    )
}

@Composable
fun SyncCenterScreen(
    uiState: SyncCenterUiState,
    snackbarHostState: SnackbarHostState,
    onSync: () -> Unit,
    onRequestClearCache: () -> Unit,
    onConfirmClearCache: () -> Unit,
    onCancelClearCache: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (uiState.showClearCacheDialog) {
        ConfirmationDialog(
            title = "Clear downloaded cities?",
            message = "The city packs will be removed and downloaded again at the next sync. Your saved places and trips stay (they're also on the server).",
            confirmLabel = "Clear cache",
            onConfirm = onConfirmClearCache,
            onDismiss = onCancelClearCache,
        )
    }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (!uiState.isOnline) OfflineBanner()
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { ConnectionCard(uiState) }
                if (uiState.errorMessage != null) {
                    item { InlineError(uiState.errorMessage, onDismissError) }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Cities", uiState.cachedCitiesCount.toString(), Modifier.weight(1f))
                        MetricCard("Places", uiState.cachedPlacesCount.toString(), Modifier.weight(1f))
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MetricCard("Saved", uiState.savedPlacesCount.toString(), Modifier.weight(1f))
                        MetricCard("Pending", uiState.pendingLocalChangesCount.toString(), Modifier.weight(1f))
                    }
                }
                item {
                    Button(
                        onClick = onSync,
                        enabled = uiState.isOnline && !uiState.isSyncing,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (uiState.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.padding(end = 10.dp),
                                strokeWidth = 2.dp,
                            )
                        }
                        Text(if (uiState.isSyncing) "Syncing…" else "Sync all now")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onRequestClearCache,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Clear downloaded cache")
                    }
                }
                item {
                    Text("Recent sync activity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                if (uiState.logs.isEmpty()) {
                    item {
                        EmptyState(
                            title = "No sync activity yet",
                            message = "Each sync appears here: what was sent, what came back, which city packs were downloaded.",
                        )
                    }
                } else {
                    items(uiState.logs, key = SyncLogUiModel::id) { log -> SyncLogCard(log) }
                }
            }
        }
    }
}

@Composable
private fun ConnectionCard(state: SyncCenterUiState) {
    Card {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (state.isOnline) "Online" else "Offline",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("Last successful sync: ${state.lastSuccessfulSyncText}")
                    if (state.lastFailedSyncText != null) Text("Last failed sync: ${state.lastFailedSyncText}")
                    if (state.pendingLocalChangesCount > 0) {
                        Text("${state.pendingLocalChangesCount} change(s) waiting to be sent")
                    }
                    // 7A: what the server refused last time (a stop already in the trip,
                    // a trip someone deleted): the server's copy was restored here.
                    if (state.lastSyncError != null) {
                        Text(
                            "Not saved on the server: ${state.lastSyncError}",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                CacheStatusChip(state.cacheStatus)
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SyncLogCard(log: SyncLogUiModel) {
    Card {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row {
                Text(log.operation, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(log.statusText)
            }
            Text(log.message, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(log.timeText, style = MaterialTheme.typography.labelSmall)
        }
    }
}
