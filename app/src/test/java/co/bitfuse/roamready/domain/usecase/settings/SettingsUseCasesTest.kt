package co.bitfuse.roamready.domain.usecase.settings

import app.cash.turbine.test
import co.bitfuse.roamready.core.testing.FakeSettingsRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsUseCasesTest {
    @Test
    fun `settings flow emits persisted updates`() = runTest {
        val repository = FakeSettingsRepository()
        val observe = ObserveSettingsUseCase(repository)

        observe().test {
            assertFalse(awaitItem().darkModeEnabled)
            UpdateThemeUseCase(repository)(true)
            assertTrue(awaitItem().darkModeEnabled)
            UpdateDynamicColorUseCase(repository)(false)
            assertFalse(awaitItem().dynamicColorEnabled)
            UpdateAutoSyncUseCase(repository)(false)
            assertFalse(awaitItem().autoSyncEnabled)
            UpdateCacheExpirationUseCase(repository)(123_000L)
            assertEquals(123_000L, awaitItem().cacheExpirationMillis)
            cancelAndIgnoreRemainingEvents()
        }
    }
}
