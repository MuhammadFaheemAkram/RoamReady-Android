package co.bitfuse.roamready.feature.synccenter

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import co.bitfuse.roamready.core.designsystem.theme.RoamReadyTheme
import co.bitfuse.roamready.domain.model.CacheStatus
import org.junit.Rule
import org.junit.Test

class SyncCenterScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun cacheStatusCountsAndSyncLogAreDisplayed() {
        composeRule.setContent {
            RoamReadyTheme(dynamicColor = false) {
                SyncCenterScreen(
                    uiState = state(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onSync = {},
                    onRequestClearCache = {},
                    onConfirmClearCache = {},
                    onCancelClearCache = {},
                    onDismissError = {},
                )
            }
        }

        composeRule.onNodeWithText("Stale").assertIsDisplayed()
        composeRule.onNodeWithText("Last successful sync: 2 hr ago").assertIsDisplayed()
        composeRule.onNodeWithText("Cached 3 cities and 9 places").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun clearCacheConfirmationExplainsPreservedData() {
        composeRule.setContent {
            RoamReadyTheme(dynamicColor = false) {
                SyncCenterScreen(
                    uiState = state().copy(showClearCacheDialog = true),
                    snackbarHostState = remember { SnackbarHostState() },
                    onSync = {},
                    onRequestClearCache = {},
                    onConfirmClearCache = {},
                    onCancelClearCache = {},
                    onDismissError = {},
                )
            }
        }

        composeRule.onNodeWithText("Clear downloaded cities?").assertIsDisplayed()
        composeRule.onNodeWithText("Your saved places and trips stay", substring = true).assertIsDisplayed()
    }

    private fun state() = SyncCenterUiState(
        isOnline = true,
        lastSuccessfulSyncText = "2 hr ago",
        cacheStatus = CacheStatus.STALE,
        cachedCitiesCount = 3,
        cachedPlacesCount = 9,
        savedPlacesCount = 2,
        logs = listOf(
            SyncLogUiModel(
                id = 1,
                operation = "Sync all",
                statusText = "Success",
                message = "Cached 3 cities and 9 places",
                timeText = "2 hr ago",
            ),
        ),
    )
}
