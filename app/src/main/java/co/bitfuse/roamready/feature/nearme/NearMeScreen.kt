package co.bitfuse.roamready.feature.nearme

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import co.bitfuse.roamready.core.designsystem.component.EmptyState
import co.bitfuse.roamready.core.designsystem.component.LoadingState
import co.bitfuse.roamready.core.location.LocationProvider
import co.bitfuse.roamready.domain.planning.Distances
import co.bitfuse.roamready.domain.repository.AccountSettingsRepository
import co.bitfuse.roamready.domain.repository.NearbyRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class NearbyLine(val placeId: String, val name: String, val detail: String, val distanceText: String)

sealed interface NearMeUiState {
    data object NeedsPermission : NearMeUiState
    data object Locating : NearMeUiState
    data class Found(val places: List<NearbyLine>, val fromDownloads: Boolean) : NearMeUiState
    data class Failed(val message: String) : NearMeUiState
}

/**
 * Places near me (7B): the phone's position -> GET /places/nearby (or the
 * downloaded cities when offline), nearest first, within a 5 km walk.
 * The position is used for this one question and never stored or sent anywhere else.
 */
@HiltViewModel
class NearMeViewModel @Inject constructor(
    private val location: LocationProvider,
    private val nearby: NearbyRepository,
    private val accountSettings: AccountSettingsRepository,
) : ViewModel() {
    private val state = MutableStateFlow<NearMeUiState>(
        if (location.hasPermission()) NearMeUiState.Locating else NearMeUiState.NeedsPermission,
    )
    val uiState: StateFlow<NearMeUiState> = state.asStateFlow()

    init {
        if (location.hasPermission()) search()
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) search() else state.value = NearMeUiState.Failed("Near me needs your location. You can allow it in the system settings.")
    }

    fun search() {
        state.value = NearMeUiState.Locating
        viewModelScope.launch {
            try {
                val here = location.currentLocation()
                if (here == null) {
                    state.value = NearMeUiState.Failed("Your location isn't available. Is location turned on?")
                    return@launch
                }
                val result = nearby.nearby(here.latitude, here.longitude)
                val unit = accountSettings.observe().first().distanceUnit
                state.value = NearMeUiState.Found(
                    places = result.places.map {
                        NearbyLine(
                            placeId = it.placeId,
                            name = it.name,
                            detail = "${it.category.name.lowercase().replaceFirstChar(Char::uppercase)} · ${it.cityName}",
                            distanceText = Distances.format(it.distanceM, unit),
                        )
                    },
                    fromDownloads = result.fromDownloads,
                )
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Throwable) {
                state.value = NearMeUiState.Failed(failure.message ?: "Couldn't look around.")
            }
        }
    }
}

@Composable
fun NearMeRoute(viewModel: NearMeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        viewModel.onPermissionResult(results.values.any { it })
    }
    LaunchedEffect(Unit) {
        if (state is NearMeUiState.NeedsPermission) {
            // Coarse is enough for "what's near" (the user may choose "approximate").
            permission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
        }
    }
    NearMeScreen(state, onRetry = viewModel::search)
}

@Composable
fun NearMeScreen(state: NearMeUiState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    when (state) {
        NearMeUiState.NeedsPermission -> EmptyState(title = "Near me", message = "Allow location to see the places around you.")
        NearMeUiState.Locating -> LoadingState(message = "Finding where you are…")
        is NearMeUiState.Failed -> Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(state.message)
            Button(onClick = onRetry) { Text("Try again") }
        }
        is NearMeUiState.Found -> LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    if (state.fromDownloads) "Offline: from your downloaded cities." else "Nearest first, within a 5 km walk.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (state.places.isEmpty()) {
                item { EmptyState(title = "Nothing near you", message = "No place of the guide is within 5 km.") }
            }
            items(state.places, key = NearbyLine::placeId) { place ->
                Card {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(place.name, fontWeight = FontWeight.SemiBold)
                            Text(place.detail, style = MaterialTheme.typography.bodySmall)
                        }
                        Text(place.distanceText, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }
}
