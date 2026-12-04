package co.bitfuse.roamready.feature.itinerary

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import co.bitfuse.roamready.core.designsystem.theme.RoamReadyTheme
import org.junit.Rule
import org.junit.Test

class ItineraryScreenTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun emptyItineraryShowsCreateWorkflow() {
        composeRule.setContent {
            RoamReadyTheme(dynamicColor = false) {
                ItineraryScreen(
                    uiState = ItineraryUiState(
                        isLoading = false,
                        cityOptions = listOf(ItineraryCityOptionUiModel("lisbon", "Lisbon")),
                    ),
                    onTitleChanged = {},
                    onCitySelected = {},
                    onCreate = {},
                    onAddPlace = { _, _ -> },
                    onRemoveStop = {},
                    onVisitedChanged = { _, _ -> },
                    onMoveUp = {},
                    onMoveDown = {},
                    onStartRename = {},
                    onRenameTitleChanged = {},
                    onConfirmRename = {},
                    onCancelRename = {},
                    onRequestDelete = {},
                    onConfirmDelete = {},
                    onCancelDelete = {},
                    onDismissError = {},
                )
            }
        }

        composeRule.onNodeWithText("Plan a new trip").assertIsDisplayed()
        composeRule.onNodeWithText("Lisbon").assertIsDisplayed()
        composeRule.onNodeWithText("No trips planned yet").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun itineraryShowsPlacesProgressAndAddOptions() {
        composeRule.setContent {
            RoamReadyTheme(dynamicColor = false) {
                ItineraryScreen(
                    uiState = ItineraryUiState(
                        isLoading = false,
                        itineraries = listOf(
                            ItineraryUiModel(
                                id = "trip-1",
                                title = "Cape Town weekend",
                                cityName = "Cape Town",
                                places = listOf(
                                    ItineraryPlaceUiModel("stop-1", "Table Mountain", "Nature", true),
                                ),
                                availablePlaces = listOf(
                                    ItineraryPlaceOptionUiModel("museum", "Zeitz MOCAA"),
                                ),
                                visitedCount = 1,
                            ),
                        ),
                    ),
                    onTitleChanged = {},
                    onCitySelected = {},
                    onCreate = {},
                    onAddPlace = { _, _ -> },
                    onRemoveStop = {},
                    onVisitedChanged = { _, _ -> },
                    onMoveUp = {},
                    onMoveDown = {},
                    onStartRename = {},
                    onRenameTitleChanged = {},
                    onConfirmRename = {},
                    onCancelRename = {},
                    onRequestDelete = {},
                    onConfirmDelete = {},
                    onCancelDelete = {},
                    onDismissError = {},
                )
            }
        }

        composeRule.onNodeWithText("Cape Town weekend").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Cape Town · 1/1 visited").assertIsDisplayed()
        composeRule.onNodeWithText("Table Mountain").assertIsDisplayed()
        composeRule.onNodeWithText("Zeitz MOCAA").assertIsDisplayed()
        composeRule.onNodeWithText("Rename").assertIsDisplayed()
        composeRule.onNodeWithText("Delete").assertIsDisplayed()
    }

    /** 7A: a trip shared with me as a VIEWER: no edit controls at all. */
    @Test
    fun viewerSeesTheTripButCannotChangeIt() {
        composeRule.setContent {
            RoamReadyTheme(dynamicColor = false) {
                ItineraryScreen(
                    uiState = ItineraryUiState(
                        isLoading = false,
                        itineraries = listOf(
                            ItineraryUiModel(
                                id = "trip-2",
                                title = "Sara's Lisbon",
                                cityName = "Lisbon",
                                places = listOf(ItineraryPlaceUiModel("stop-9", "Belém Tower", "Landmark", false)),
                                availablePlaces = emptyList(),
                                visitedCount = 0,
                                canEdit = false,
                                canDelete = false,
                                roleText = "Shared with you · viewer",
                            ),
                        ),
                    ),
                    onTitleChanged = {},
                    onCitySelected = {},
                    onCreate = {},
                    onAddPlace = { _, _ -> },
                    onRemoveStop = {},
                    onVisitedChanged = { _, _ -> },
                    onMoveUp = {},
                    onMoveDown = {},
                    onStartRename = {},
                    onRenameTitleChanged = {},
                    onConfirmRename = {},
                    onCancelRename = {},
                    onRequestDelete = {},
                    onConfirmDelete = {},
                    onCancelDelete = {},
                    onDismissError = {},
                )
            }
        }

        composeRule.onNodeWithText("Sara's Lisbon").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Shared with you · viewer").assertIsDisplayed()
        composeRule.onNodeWithText("Rename").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
        composeRule.onNodeWithText("Remove").assertDoesNotExist()
    }

    @Test
    fun renameDialogShowsTheCurrentTitle() {
        composeRule.setContent {
            RoamReadyTheme(dynamicColor = false) {
                ItineraryScreen(
                    uiState = ItineraryUiState(isLoading = false, renaming = RenameUiModel("trip-1", "Kyoto weekend")),
                    onTitleChanged = {},
                    onCitySelected = {},
                    onCreate = {},
                    onAddPlace = { _, _ -> },
                    onRemoveStop = {},
                    onVisitedChanged = { _, _ -> },
                    onMoveUp = {},
                    onMoveDown = {},
                    onStartRename = {},
                    onRenameTitleChanged = {},
                    onConfirmRename = {},
                    onCancelRename = {},
                    onRequestDelete = {},
                    onConfirmDelete = {},
                    onCancelDelete = {},
                    onDismissError = {},
                )
            }
        }

        composeRule.onNodeWithText("Rename trip").assertIsDisplayed()
        composeRule.onNodeWithText("Kyoto weekend").assertIsDisplayed()
    }
}
