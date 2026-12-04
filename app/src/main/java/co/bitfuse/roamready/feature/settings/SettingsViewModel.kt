package co.bitfuse.roamready.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.bitfuse.roamready.domain.model.AccountSettings
import co.bitfuse.roamready.domain.repository.AccountSettingsRepository
import co.bitfuse.roamready.domain.usecase.auth.LogoutUseCase
import co.bitfuse.roamready.domain.usecase.auth.ObserveSessionUseCase
import co.bitfuse.roamready.domain.usecase.settings.ObserveSettingsUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateAutoSyncUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateCacheExpirationUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateDynamicColorUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateThemeUseCase
import co.bitfuse.roamready.domain.usecase.sync.ClearCacheUseCase
import co.bitfuse.roamready.domain.usecase.sync.ObserveSyncStateUseCase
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
class SettingsViewModel @Inject constructor(
    observeSettings: ObserveSettingsUseCase,
    observeSession: ObserveSessionUseCase,
    observeSyncState: ObserveSyncStateUseCase,
    private val updateTheme: UpdateThemeUseCase,
    private val updateDynamicColor: UpdateDynamicColorUseCase,
    private val updateAutoSync: UpdateAutoSyncUseCase,
    private val updateCacheExpiration: UpdateCacheExpirationUseCase,
    private val clearCache: ClearCacheUseCase,
    private val logout: LogoutUseCase,
    private val accountSettings: AccountSettingsRepository,
) : ViewModel() {
    private val isWorking = MutableStateFlow(false)
    private val showSignOutDialog = MutableStateFlow(false)
    private val errorMessage = MutableStateFlow<String?>(null)
    private val effectChannel = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    // 7A: the account and the outbox, next to the phone's own settings.
    private val account = combine(observeSession(), observeSyncState(), accountSettings.observe()) { session, sync, server ->
        AccountInfo(session?.account?.name.orEmpty(), session?.account?.email.orEmpty(), sync.pendingLocalChangesCount, server)
    }

    val uiState: StateFlow<SettingsUiState> = combine(
        observeSettings(),
        isWorking,
        showSignOutDialog,
        errorMessage,
        account,
    ) { settings, working, showDialog, error, info ->
        SettingsUiState(
            darkModeEnabled = settings.darkModeEnabled,
            dynamicColorEnabled = settings.dynamicColorEnabled,
            autoSyncEnabled = settings.autoSyncEnabled,
            cacheExpirationMillis = settings.cacheExpirationMillis,
            isWorking = working,
            accountName = info.name,
            accountEmail = info.email,
            pendingChanges = info.pending,
            distanceUnit = info.server.distanceUnit,
            collaboratorAlerts = info.server.collaboratorAlerts,
            tripReminders = info.server.tripReminders,
            showSignOutDialog = showDialog,
            errorMessage = error,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(),
    )

    fun setDarkMode(enabled: Boolean) = launchMutation { updateTheme(enabled) }
    fun setDynamicColor(enabled: Boolean) = launchMutation { updateDynamicColor(enabled) }
    fun setAutoSync(enabled: Boolean) = launchMutation { updateAutoSync(enabled) }
    fun setCacheExpiration(expirationMillis: Long) = launchMutation {
        updateCacheExpiration(expirationMillis)
    }

    fun clearDownloadedCache() = launchMutation("Downloaded cache cleared") { clearCache() }

    // ---- 7B: settings the server acts on (a PATCH of one field; needs a connection)

    fun setDistanceUnit(unit: String) = launchMutation { accountSettings.setDistanceUnit(unit) }
    fun setCollaboratorAlerts(enabled: Boolean) = launchMutation { accountSettings.setCollaboratorAlerts(enabled) }
    fun setTripReminders(enabled: Boolean) = launchMutation { accountSettings.setTripReminders(enabled) }

    /** The screen opened: get the server's current values (another phone may have changed them). */
    fun refreshAccountSettings() {
        viewModelScope.launch { runCatching { accountSettings.refresh() } }
    }

    fun requestSignOut() {
        showSignOutDialog.value = true
    }

    fun cancelSignOut() {
        showSignOutDialog.value = false
    }

    /** 7A: the session gate shows the sign-in screen as soon as this finishes. */
    fun confirmSignOut() {
        showSignOutDialog.value = false
        launchMutation { logout() }
    }

    fun dismissError() {
        errorMessage.value = null
    }

    private fun launchMutation(
        successMessage: String? = null,
        action: suspend () -> Unit,
    ) {
        viewModelScope.launch {
            isWorking.value = true
            errorMessage.value = null
            try {
                action()
                if (successMessage != null) {
                    effectChannel.send(SettingsEffect.ShowSnackbar(successMessage))
                }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                val message = throwable.message ?: "Unable to update settings"
                errorMessage.value = message
                effectChannel.send(SettingsEffect.ShowSnackbar(message))
            } finally {
                isWorking.value = false
            }
        }
    }
}

private data class AccountInfo(val name: String, val email: String, val pending: Int, val server: AccountSettings)
