package co.bitfuse.roamready.feature.tripdetail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import co.bitfuse.roamready.core.designsystem.theme.RoamReadyTheme
import co.bitfuse.roamready.domain.model.TripMember
import org.junit.Rule
import org.junit.Test

/** 7B: the trip screen renders its days, route and people from a state (no ViewModel). */
class TripDetailScreenTest {
    @get:Rule val composeRule = createComposeRule()

    private val planned = TripDetailUiState(
        isLoading = false,
        title = "Lisbon long weekend",
        cityName = "Lisbon",
        timingText = "Starts in 5 days",
        datesText = "12 May 2027 – 13 May 2027",
        startDate = "2027-05-12",
        endDate = "2027-05-13",
        dayCount = 2,
        routeText = "3 stops · 4.5 km · ~57 min walk",
        sections = listOf(
            DaySection(
                "Day 1 · Wed 12 May", 1, "1.2 km · ~15 min walk",
                listOf(
                    StopLine("s1", "Belém Tower", true, "Book tickets online", null, 1),
                    StopLine("s2", "Time Out Market", false, null, "1.2 km · ~15 min", 1),
                ),
            ),
            DaySection("Day 2 · Thu 13 May", 2, "Nothing planned", emptyList()),
        ),
        canEdit = true,
        isOwner = true,
        members = listOf(TripMember("u1", "Sara Owner", "OWNER"), TripMember("u2", "Ali Friend", "EDITOR")),
    )

    @Test
    fun daysRouteAndPeopleAreShown() {
        composeRule.setContent { RoamReadyTheme(dynamicColor = false) { TripDetailScreen(planned, actions = null) } }

        composeRule.onNodeWithText("Lisbon long weekend").assertIsDisplayed()
        composeRule.onNodeWithText("12 May 2027 – 13 May 2027 · Starts in 5 days").assertIsDisplayed()
        composeRule.onNodeWithText("3 stops · 4.5 km · ~57 min walk").assertIsDisplayed()
        composeRule.onNodeWithText("Day 1 · Wed 12 May").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("“Book tickets online”").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("↓ 1.2 km · ~15 min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Ali Friend").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Invite people").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun offlinePlanningIsDisabledButTheTripStillWorks() {
        composeRule.setContent { RoamReadyTheme(dynamicColor = false) { TripDetailScreen(planned.copy(isOnline = false), actions = null) } }

        composeRule.onNodeWithText("Optimize route").assertIsNotEnabled()
        composeRule.onNodeWithText("Planning needs a connection. Everything else works offline.").assertIsDisplayed()
        composeRule.onNodeWithText("Change dates").assertIsDisplayed()
    }

    @Test
    fun aViewerCanLeaveButNotPlanOrInvite() {
        val viewer = planned.copy(canEdit = false, isOwner = false)
        composeRule.setContent { RoamReadyTheme(dynamicColor = false) { TripDetailScreen(viewer, actions = null) } }

        composeRule.onNodeWithText("Optimize route").assertDoesNotExist()
        composeRule.onNodeWithText("Invite people").assertDoesNotExist()
        composeRule.onNodeWithText("Leave trip").performScrollTo().assertIsDisplayed()
    }
}
