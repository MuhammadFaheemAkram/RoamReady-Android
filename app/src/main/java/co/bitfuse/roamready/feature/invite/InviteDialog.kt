package co.bitfuse.roamready.feature.invite

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import co.bitfuse.roamready.domain.model.InvitePreview
import co.bitfuse.roamready.domain.repository.SharingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface InviteUiState {
    data object Loading : InviteUiState
    data class Ready(val preview: InvitePreview, val joining: Boolean = false) : InviteUiState
    data class Joined(val tripId: String) : InviteUiState
    data class Failed(val message: String) : InviteUiState
}

/**
 * An invite link was opened (7B): first a PREVIEW (whose trip, which role,
 * who invites), then the traveller decides. Joining is the server's call:
 * the link may have expired or been used up meanwhile.
 */
@HiltViewModel
class InviteViewModel @Inject constructor(
    private val sharing: SharingRepository,
) : ViewModel() {
    private val state = MutableStateFlow<InviteUiState>(InviteUiState.Loading)
    val uiState: StateFlow<InviteUiState> = state.asStateFlow()
    private var loadedToken: String? = null

    fun load(token: String) {
        if (token == loadedToken) return
        loadedToken = token
        state.value = InviteUiState.Loading
        launch { state.value = InviteUiState.Ready(sharing.previewInvite(token)) }
    }

    fun join() {
        val ready = state.value as? InviteUiState.Ready ?: return
        state.value = ready.copy(joining = true)
        launch { state.value = InviteUiState.Joined(sharing.acceptInvite(ready.preview.token)) }
    }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (failure: Throwable) {
                // 404: unknown or revoked; 410: expired or used up (the server's message says which).
                state.value = InviteUiState.Failed(failure.message ?: "This invite can't be opened.")
            }
        }
    }
}

@Composable
fun InviteDialog(
    token: String,
    onJoined: (String) -> Unit,
    onDismiss: () -> Unit,
    viewModel: InviteViewModel = hiltViewModel(),
) {
    LaunchedEffect(token) { viewModel.load(token) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        (state as? InviteUiState.Joined)?.let { onJoined(it.tripId) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join a trip") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (val current = state) {
                    InviteUiState.Loading, is InviteUiState.Joined -> CircularProgressIndicator()
                    is InviteUiState.Failed -> Text(current.message)
                    is InviteUiState.Ready -> {
                        val preview = current.preview
                        Text("${preview.invitedBy ?: "Someone"} invites you to \"${preview.title}\" (${preview.cityName}).")
                        Text("You'll be ${if (preview.role == "VIEWER") "a viewer: you can see the trip" else "an editor: you can change the trip"}.")
                        Text("${preview.memberCount} ${if (preview.memberCount == 1) "person is" else "people are"} in it.")
                        if (preview.alreadyMember) Text("You're already in this trip.")
                    }
                }
            }
        },
        confirmButton = {
            val ready = state as? InviteUiState.Ready
            if (ready != null) {
                TextButton(onClick = viewModel::join, enabled = !ready.joining) {
                    Text(if (ready.preview.alreadyMember) "Open the trip" else if (ready.joining) "Joining…" else "Join")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(if (state is InviteUiState.Failed) "Close" else "Not now") } },
    )
}
