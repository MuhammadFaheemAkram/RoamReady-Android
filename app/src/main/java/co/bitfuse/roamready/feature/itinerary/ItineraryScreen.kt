package co.bitfuse.roamready.feature.itinerary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import co.bitfuse.roamready.core.navigation.DeepLinks
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import co.bitfuse.roamready.core.designsystem.component.ConfirmationDialog
import co.bitfuse.roamready.core.designsystem.component.EmptyState
import co.bitfuse.roamready.core.designsystem.component.InlineError
import co.bitfuse.roamready.core.designsystem.component.LoadingState
import co.bitfuse.roamready.core.designsystem.component.OfflineBanner

@Composable
fun ItineraryRoute(onOpenTrip: (String) -> Unit = {}, viewModel: ItineraryViewModel = hiltViewModel()) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    ItineraryScreen(
        uiState = uiState,
        onTitleChanged = viewModel::onTitleChanged,
        onCitySelected = viewModel::onCitySelected,
        onCreate = viewModel::create,
        onAddPlace = viewModel::addPlace,
        onRemoveStop = viewModel::removeStop,
        onVisitedChanged = viewModel::markVisited,
        onMoveUp = viewModel::moveUp,
        onMoveDown = viewModel::moveDown,
        onStartRename = viewModel::startRename,
        onRenameTitleChanged = viewModel::onRenameTitleChanged,
        onConfirmRename = viewModel::confirmRename,
        onCancelRename = viewModel::cancelRename,
        onRequestDelete = viewModel::requestDelete,
        onConfirmDelete = viewModel::confirmDelete,
        onCancelDelete = viewModel::cancelDelete,
        onDismissError = viewModel::dismissError,
        onOpenTrip = onOpenTrip,
    )
}

@Composable
fun ItineraryScreen(
    uiState: ItineraryUiState,
    onTitleChanged: (String) -> Unit,
    onCitySelected: (String) -> Unit,
    onCreate: () -> Unit,
    onAddPlace: (String, String) -> Unit,
    onRemoveStop: (String) -> Unit,
    onVisitedChanged: (String, Boolean) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onStartRename: (String) -> Unit,
    onRenameTitleChanged: (String) -> Unit,
    onConfirmRename: () -> Unit,
    onCancelRename: () -> Unit,
    onRequestDelete: (String) -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTrip: (String) -> Unit = {},
) {
    uiState.renaming?.let { rename ->
        RenameDialog(rename.title, onRenameTitleChanged, onConfirmRename, onCancelRename)
    }
    uiState.deleting?.let { trip ->
        ConfirmationDialog(
            title = "Delete \"${trip.title}\"?",
            message = "The trip and its ${trip.places.size} stop${if (trip.places.size == 1) "" else "s"} are deleted on every device. " +
                "Your saved places stay.",
            confirmLabel = "Delete trip",
            onConfirm = onConfirmDelete,
            onDismiss = onCancelDelete,
        )
    }
    Column(modifier = modifier.fillMaxSize()) {
        if (!uiState.isOnline) OfflineBanner()
        if (uiState.isLoading) {
            LoadingState(message = "Loading offline itinerary…")
            return@Column
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                CreateItineraryCard(
                    uiState = uiState,
                    onTitleChanged = onTitleChanged,
                    onCitySelected = onCitySelected,
                    onCreate = onCreate,
                )
            }
            if (uiState.errorMessage != null) {
                item { InlineError(uiState.errorMessage, onDismissError) }
            }
            item { JoinWithLinkCard() }
            if (uiState.itineraries.isEmpty()) {
                item {
                    EmptyState(
                        title = "No trips planned yet",
                        message = "Create a trip, then add places you've saved for offline use.",
                    )
                }
            } else {
                items(uiState.itineraries, key = ItineraryUiModel::id) { itinerary ->
                    ItineraryCard(
                        itinerary = itinerary,
                        onAddPlace = { placeId -> onAddPlace(itinerary.id, placeId) },
                        onRemoveStop = onRemoveStop,
                        onVisitedChanged = onVisitedChanged,
                        onMoveUp = onMoveUp,
                        onMoveDown = onMoveDown,
                        onRename = { onStartRename(itinerary.id) },
                        onDelete = { onRequestDelete(itinerary.id) },
                        onOpen = { onOpenTrip(itinerary.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateItineraryCard(
    uiState: ItineraryUiState,
    onTitleChanged: (String) -> Unit,
    onCitySelected: (String) -> Unit,
    onCreate: () -> Unit,
) {
    Card {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Plan a new trip", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = uiState.tripTitle,
                onValueChange = onTitleChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Trip title") },
                singleLine = true,
            )
            if (uiState.cityOptions.isEmpty()) {
                Text(
                    "Save at least one place before creating an itinerary.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Choose a city", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.cityOptions, key = ItineraryCityOptionUiModel::cityId) { option ->
                        FilterChip(
                            selected = uiState.selectedCityId == option.cityId,
                            onClick = { onCitySelected(option.cityId) },
                            label = { Text(option.cityName) },
                        )
                    }
                }
            }
            Button(
                onClick = onCreate,
                enabled = uiState.tripTitle.isNotBlank() && uiState.selectedCityId != null,
            ) {
                Text("Create itinerary")
            }
        }
    }
}

@Composable
private fun ItineraryCard(
    itinerary: ItineraryUiModel,
    onAddPlace: (String) -> Unit,
    onRemoveStop: (String) -> Unit,
    onVisitedChanged: (String, Boolean) -> Unit,
    onMoveUp: (String) -> Unit,
    onMoveDown: (String) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onOpen: () -> Unit = {},
) {
    Card(onClick = onOpen) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    itinerary.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (itinerary.canEdit) TextButton(onClick = onRename) { Text("Rename") }
                if (itinerary.canDelete) TextButton(onClick = onDelete) { Text("Delete") }
            }
            Text(
                "${itinerary.cityName} · ${itinerary.visitedCount}/${itinerary.places.size} visited",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            itinerary.roleText?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
            // 7B: dates and days, the route, Optimize, people: one tap away.
            TextButton(onClick = onOpen) { Text("Plan, share and see the route ›") }
            if (itinerary.places.isEmpty()) {
                Text(if (itinerary.canEdit) "Add a saved place below to start planning." else "No stops yet.")
            }
            itinerary.places.forEach { place ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = place.isVisited,
                        onCheckedChange = { onVisitedChanged(place.stopId, it) },
                        enabled = itinerary.canEdit,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(place.name, fontWeight = FontWeight.SemiBold)
                        Text(place.categoryText, style = MaterialTheme.typography.bodySmall)
                    }
                    // 7A: reorder. One tap = one MOVE_STOP: only this stop's sort key changes.
                    if (itinerary.canEdit) {
                        TextButton(onClick = { onMoveUp(place.stopId) }, enabled = place.canMoveUp) { Text("↑") }
                        TextButton(onClick = { onMoveDown(place.stopId) }, enabled = place.canMoveDown) { Text("↓") }
                        TextButton(onClick = { onRemoveStop(place.stopId) }) { Text("Remove") }
                    }
                }
            }
            if (itinerary.availablePlaces.isNotEmpty()) {
                Text("Add saved places", style = MaterialTheme.typography.titleSmall)
                itinerary.availablePlaces.forEach { place ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(place.name, modifier = Modifier.weight(1f))
                        TextButton(onClick = { onAddPlace(place.id) }) { Text("Add") }
                    }
                }
            } else if (itinerary.places.isNotEmpty() && itinerary.canEdit) {
                Text("All saved places for this city are in your trip.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** 7A: rename a trip (RENAME_TRIP). The API allows 1 to 80 characters. */
@Composable
private fun RenameDialog(
    title: String,
    onTitleChanged: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename trip") },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { onTitleChanged(it.take(80)) },
                label = { Text("Trip title") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = title.isNotBlank()) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * 7B: "Have an invite link?" A friend's link opens the app by itself when
 * tapped; pasting it here is the same path (for links that arrive somewhere
 * that doesn't open apps, or a laptop's copy-paste).
 */
@Composable
private fun JoinWithLinkCard() {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Card {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Join a friend's trip", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = text,
                onValueChange = { text = it; error = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("roamready://invite/…") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { message -> { Text(message) } },
            )
            TextButton(
                onClick = {
                    if (DeepLinks.openInvite(text)) text = "" else error = "That isn't a RoamReady invite link."
                },
                enabled = text.isNotBlank(),
            ) { Text("Open the invite") }
        }
    }
}
