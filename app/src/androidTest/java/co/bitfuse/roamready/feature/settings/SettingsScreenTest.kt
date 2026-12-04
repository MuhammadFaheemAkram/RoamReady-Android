package co.bitfuse.roamready.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import co.bitfuse.roamready.core.designsystem.theme.RoamReadyTheme
import org.junit.Rule
import org.junit.Test

class SettingsScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun settingsControlsAreDisplayed() {
        composeRule.setContent { SettingsTestContent(SettingsUiState()) }

        composeRule.onNodeWithText("Sign out").assertIsDisplayed()
        composeRule.onNodeWithText("Dark mode").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Auto sync").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cache expiration").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("24 hours").assertExists() // in a horizontally scrolling row
        composeRule.onNodeWithText("Trip reminders").performScrollTo().assertIsDisplayed() // 7B
    }

    @Test
    fun accountCardShowsWhoIsSignedIn() {
        composeRule.setContent {
            SettingsTestContent(SettingsUiState(accountName = "Demo Traveller", accountEmail = "demo@roamready.app", pendingChanges = 2))
        }

        composeRule.onNodeWithText("Demo Traveller").assertIsDisplayed()
        composeRule.onNodeWithText("demo@roamready.app").assertIsDisplayed()
        composeRule.onNodeWithText("2 changes waiting to sync.").assertIsDisplayed()
    }

    @Test
    fun signOutWarnsAboutUnsentChanges() {
        composeRule.setContent { SettingsTestContent(SettingsUiState(showSignOutDialog = true, pendingChanges = 3)) }

        composeRule.onNodeWithText("Sign out?").assertIsDisplayed()
        composeRule.onNodeWithText("3 changes haven't reached the server yet", substring = true).assertIsDisplayed()
    }

    @androidx.compose.runtime.Composable
    private fun SettingsTestContent(state: SettingsUiState) {
        RoamReadyTheme(dynamicColor = false) {
            SettingsScreen(
                uiState = state,
                snackbarHostState = remember { SnackbarHostState() },
                onDarkModeChanged = {},
                onDynamicColorChanged = {},
                onAutoSyncChanged = {},
                onCacheExpirationChanged = {},
                onClearCache = {},
                onRequestSignOut = {},
                onConfirmSignOut = {},
                onCancelSignOut = {},
                onDismissError = {},
            )
        }
    }
}
