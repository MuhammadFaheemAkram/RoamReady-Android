package co.bitfuse.roamready.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.designsystem.component.CityCard
import co.bitfuse.roamready.core.designsystem.component.EmptyState
import co.bitfuse.roamready.core.designsystem.component.ErrorState
import co.bitfuse.roamready.core.designsystem.component.InlineError
import co.bitfuse.roamready.core.designsystem.component.LoadingState
import co.bitfuse.roamready.core.designsystem.component.OfflineBanner
import co.bitfuse.roamready.core.designsystem.component.RoamReadyTextField
import co.bitfuse.roamready.core.designsystem.component.SyncStatusBanner

@Composable
fun ExploreRoute(
    onOpenCity: (String) -> Unit,
    onNearMe: () -> Unit = {},
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ExploreScreen(
        uiState = uiState,
        onSearchQueryChanged = viewModel::onSearchQueryChanged,
        onRefresh = viewModel::refresh,
        onDismissError = viewModel::dismissError,
        onOpenCity = onOpenCity,
        onNearMe = onNearMe,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onSearchQueryChanged: (String) -> Unit,
    onRefresh: () -> Unit,
    onDismissError: () -> Unit,
    onOpenCity: (String) -> Unit,
    modifier: Modifier = Modifier,
    onNearMe: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxSize()) {
        if (!uiState.isOnline) OfflineBanner()
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            RoamReadyTextField(
                value = uiState.query,
                onValueChange = onSearchQueryChanged,
                label = "Search cities or countries",
            )
            SyncStatusBanner(
                cacheStatus = uiState.cacheStatus,
                lastSyncText = uiState.lastSyncText,
                isRefreshing = uiState.isRefreshing,
                onRefresh = onRefresh,
            )
            // 7B: places around you, from the server (or the downloads, offline).
            OutlinedButton(onClick = onNearMe, modifier = Modifier.fillMaxWidth()) { Text("Places near me") }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (uiState.errorMessage != null && uiState.cities.isNotEmpty()) {
                    item {
                        InlineError(
                            message = uiState.errorMessage,
                            onDismiss = onDismissError,
                        )
                    }
                }
                when {
                    uiState.isLoading && uiState.cities.isEmpty() -> item { LoadingState() }
                    uiState.errorMessage != null && uiState.cities.isEmpty() -> item {
                        ErrorState(message = uiState.errorMessage, onRetry = onRefresh)
                    }
                    uiState.cities.isEmpty() -> item {
                        EmptyState(
                            title = if (uiState.query.isBlank()) "No cached cities" else "No matches",
                            message = if (uiState.query.isBlank()) {
                                "Connect once and refresh to download travel guides."
                            } else {
                                "Try a different city, country, or keyword."
                            },
                            actionLabel = if (uiState.query.isBlank()) "Refresh" else null,
                            onAction = if (uiState.query.isBlank()) onRefresh else null,
                        )
                    }
                    else -> items(uiState.cities, key = CityUiModel::id) { city ->
                        CityCard(
                            cityId = city.id,
                            name = city.name,
                            country = city.country,
                            description = city.description,
                            imageUrl = city.imageUrl,
                            lastUpdatedText = city.lastUpdatedText,
                            cacheStatus = city.cacheStatus,
                            onClick = { onOpenCity(city.id) },
                        )
                    }
                }
            }
        }
    }
}
