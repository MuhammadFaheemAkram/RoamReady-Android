package co.bitfuse.roamready.feature.settings

import app.cash.turbine.test
import co.bitfuse.roamready.core.testing.FakeAccountSettingsRepository
import co.bitfuse.roamready.core.testing.FakeAuthRepository
import co.bitfuse.roamready.core.testing.FakeSettingsRepository
import co.bitfuse.roamready.core.testing.FakeSyncRepository
import co.bitfuse.roamready.core.testing.MainDispatcherRule
import co.bitfuse.roamready.domain.usecase.auth.LogoutUseCase
import co.bitfuse.roamready.domain.usecase.auth.ObserveSessionUseCase
import co.bitfuse.roamready.domain.usecase.settings.ObserveSettingsUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateAutoSyncUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateCacheExpirationUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateDynamicColorUseCase
import co.bitfuse.roamready.domain.usecase.settings.UpdateThemeUseCase
import co.bitfuse.roamready.domain.usecase.sync.ClearCacheUseCase
import co.bitfuse.roamready.domain.usecase.sync.ObserveSyncStateUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `settings mutations update observable state`() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = createViewModel(settings)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.setDarkMode(true)
        viewModel.setDynamicColor(false)
        viewModel.setAutoSync(false)
        viewModel.setCacheExpiration(CacheExpirationOption.SEVEN_DAYS.millis)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.darkModeEnabled)
        assertFalse(viewModel.uiState.value.dynamicColorEnabled)
        assertFalse(viewModel.uiState.value.autoSyncEnabled)
        assertEquals(CacheExpirationOption.SEVEN_DAYS.millis, viewModel.uiState.value.cacheExpirationMillis)
    }

    @Test
    fun `clear cache emits a confirmation effect`() = runTest {
        val settings = FakeSettingsRepository()
        val sync = FakeSyncRepository()
        val viewModel = createViewModel(settings, sync)

        viewModel.effects.test {
            viewModel.clearDownloadedCache()
            assertEquals(SettingsEffect.ShowSnackbar("Downloaded cache cleared"), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(1, sync.clearCalls)
    }

    @Test
    fun `the account card shows who is signed in and the unsent changes`() = runTest {
        val sync = FakeSyncRepository().apply { state.value = state.value.copy(pendingLocalChangesCount = 3) }
        val viewModel = createViewModel(FakeSettingsRepository(), sync)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }
        advanceUntilIdle()

        assertEquals("Demo Traveller", viewModel.uiState.value.accountName)
        assertEquals("demo@roamready.app", viewModel.uiState.value.accountEmail)
        assertEquals(3, viewModel.uiState.value.pendingChanges)
    }

    @Test
    fun `sign out asks first, then signs out`() = runTest {
        val auth = FakeAuthRepository()
        val viewModel = createViewModel(FakeSettingsRepository(), auth = auth)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.requestSignOut()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.showSignOutDialog)
        assertEquals(0, auth.logoutCalls)

        viewModel.confirmSignOut()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showSignOutDialog)
        assertEquals(1, auth.logoutCalls)
    }

    /** 7B: the server's settings show on the screen, and a change goes through the repository. */
    @Test
    fun `server settings are shown and changed`() = runTest {
        val server = FakeAccountSettingsRepository()
        val viewModel = createViewModel(FakeSettingsRepository(), accountSettings = server)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.setDistanceUnit("MI")
        viewModel.setTripReminders(false)
        advanceUntilIdle()

        assertEquals("MI", viewModel.uiState.value.distanceUnit)
        assertFalse(viewModel.uiState.value.tripReminders)
        assertTrue(viewModel.uiState.value.collaboratorAlerts)
    }

    @Test
    fun `offline, a server setting change shows the error`() = runTest {
        val server = FakeAccountSettingsRepository().apply { failure = IllegalStateException("Can't reach RoamReady.") }
        val viewModel = createViewModel(FakeSettingsRepository(), accountSettings = server)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect() }

        viewModel.setCollaboratorAlerts(false)
        advanceUntilIdle()

        assertEquals("Can't reach RoamReady.", viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.collaboratorAlerts) // unchanged: the server didn't confirm
    }

    private fun createViewModel(
        settings: FakeSettingsRepository,
        sync: FakeSyncRepository = FakeSyncRepository(),
        auth: FakeAuthRepository = FakeAuthRepository(),
        accountSettings: FakeAccountSettingsRepository = FakeAccountSettingsRepository(),
    ) = SettingsViewModel(
        observeSettings = ObserveSettingsUseCase(settings),
        observeSession = ObserveSessionUseCase(auth),
        observeSyncState = ObserveSyncStateUseCase(sync),
        updateTheme = UpdateThemeUseCase(settings),
        updateDynamicColor = UpdateDynamicColorUseCase(settings),
        updateAutoSync = UpdateAutoSyncUseCase(settings),
        updateCacheExpiration = UpdateCacheExpirationUseCase(settings),
        clearCache = ClearCacheUseCase(sync),
        logout = LogoutUseCase(auth),
        accountSettings = accountSettings,
    )
}
