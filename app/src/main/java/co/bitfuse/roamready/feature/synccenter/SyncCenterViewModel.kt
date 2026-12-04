package co.bitfuse.roamready.feature.synccenter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.bitfuse.roamready.core.common.time.RelativeTimeFormatter
import co.bitfuse.roamready.domain.usecase.sync.ClearCacheUseCase
import co.bitfuse.roamready.domain.usecase.sync.ObserveSyncLogsUseCase
import co.bitfuse.roamready.domain.usecase.sync.ObserveSyncStateUseCase
import co.bitfuse.roamready.domain.usecase.sync.SyncAllUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class SyncCenterViewModel @Inject constructor(
    observeSyncState: ObserveSyncStateUseCase,
    observeSyncLogs: ObserveSyncLogsUseCase,
    private val syncAll: SyncAllUseCase,
    private val clearCache: ClearCacheUseCase,
    private val timeFormatter: RelativeTimeFormatter,
) : ViewModel() {
    private val showClearCacheDialog = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val effectChannel = Channel<SyncCenterEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    val uiState: StateFlow<SyncCenterUiState> = combine(
        observeSyncState(),
        observeSyncLogs(),
        showClearCacheDialog,
        errorMessage,
    ) { sync, logs, showDialog, error ->
        SyncCenterUiState(
            isOnline = sync.isOnline,
            isSyncing = sync.isSyncing,
            lastSuccessfulSyncText = timeFormatter.format(sync.lastSuccessfulSync),
            lastFailedSyncText = sync.lastFailedSync?.let(timeFormatter::format),
            cacheStatus = sync.cacheStatus,
            cachedCitiesCount = sync.cachedCitiesCount,
            cachedPlacesCount = sync.cachedPlacesCount,
            savedPlacesCount = sync.savedPlacesCount,
            pendingLocalChangesCount = sync.pendingLocalChangesCount,
            lastSyncError = sync.lastError,
            logs = logs.map { log ->
                SyncLogUiModel(
                    id = log.id,
                    operation = log.operation.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase),
                    statusText = if (log.isSuccess) "Success" else "Failed",
                    message = log.message,
                    timeText = timeFormatter.format(log.timestamp),
                )
            },
            showClearCacheDialog = showDialog,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SyncCenterUiState(),
    )

    fun syncNow() {
        if (uiState.value.isSyncing) return
        viewModelScope.launch {
            errorMessage.value = null
            syncAll().fold(
                onSuccess = { effectChannel.send(SyncCenterEffect.ShowSnackbar("Sync completed")) },
                onFailure = { throwable ->
                    val message = throwable.message ?: "Sync failed"
                    errorMessage.value = message
                    effectChannel.send(SyncCenterEffect.ShowSnackbar(message))
                },
            )
        }
    }

    fun requestClearCache() {
        showClearCacheDialog.value = true
    }

    fun cancelClearCache() {
        showClearCacheDialog.value = false
    }

    fun confirmClearCache() {
        showClearCacheDialog.value = false
        viewModelScope.launch {
            try {
                clearCache()
                effectChannel.send(SyncCenterEffect.ShowSnackbar("City packs cleared; saved places and trips kept"))
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                val message = throwable.message ?: "Unable to clear cache"
                errorMessage.value = message
                effectChannel.send(SyncCenterEffect.ShowSnackbar(message))
            }
        }
    }

    fun dismissError() {
        errorMessage.value = null
    }
}
