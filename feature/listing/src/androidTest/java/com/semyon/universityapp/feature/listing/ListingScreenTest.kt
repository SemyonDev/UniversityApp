package com.semyon.universityapp.feature.listing

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.listing.ui.theme.UniversityAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListingScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val university = University(
        id = 1,
        name = "Khalifa University",
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Abu Dhabi",
        domains = listOf("ku.ac.ae"),
        webPages = listOf("https://www.ku.ac.ae"),
    )

    private fun setScreen(
        state: ListingState,
        onUniversityClick: (University) -> Unit = {},
        onRetry: () -> Unit = {},
        onRefresh: () -> Unit = {},
    ) {
        composeRule.setContent {
            UniversityAppTheme {
                ListingScreen(
                    state = state,
                    onUniversityClick = onUniversityClick,
                    onRetry = onRetry,
                    onRefresh = onRefresh,
                )
            }
        }
    }

    @Test
    fun contentState_showsUniversitiesAndLocation() {
        setScreen(ListingState(universities = listOf(university)))

        composeRule.onNodeWithText("Khalifa University").assertIsDisplayed()
        composeRule.onNodeWithText("Abu Dhabi, United Arab Emirates").assertIsDisplayed()
    }

    @Test
    fun clickingAUniversity_invokesCallback() {
        var clicked: University? = null
        setScreen(
            ListingState(universities = listOf(university)),
            onUniversityClick = { clicked = it },
        )

        composeRule.onNodeWithText("Khalifa University").performClick()

        assertEquals(university, clicked)
    }

    @Test
    fun failedStateWithNoContent_showsErrorAndRetry() {
        var retried = false
        setScreen(
            ListingState(fetchState = FetchState.Failed(DomainError.NETWORK)),
            onRetry = { retried = true },
        )

        composeRule.onNodeWithText("Something went wrong").assertIsDisplayed()
        composeRule.onNodeWithText("Retry").performClick()
        assertEquals(true, retried)
    }

    @Test
    fun failedRefreshWithContent_keepsShowingTheList() {
        setScreen(
            ListingState(
                universities = listOf(university),
                fetchState = FetchState.Failed(DomainError.NETWORK),
            )
        )

        composeRule.onNodeWithText("Khalifa University").assertIsDisplayed()
    }

    @Test
    fun settledEmptyState_showsEmptyMessage() {
        setScreen(ListingState(hasLoadedOnce = true))

        composeRule.onNodeWithText("No universities found.").assertIsDisplayed()
    }

    @Test
    fun beforeFirstLoadSettles_doesNotFlashEmptyMessage() {
        // hasLoadedOnce = false: the empty message must not appear before the first load result.
        setScreen(ListingState())

        composeRule.onNodeWithText("No universities found.").assertDoesNotExist()
    }

    @Test
    fun refreshingAnEmptyList_doesNotShowTheEmptyMessage() {
        // The empty message must not sit under the pull-refresh spinner mid-fetch.
        setScreen(
            ListingState(hasLoadedOnce = true, fetchState = FetchState.Refreshing)
        )

        composeRule.onNodeWithText("No universities found.").assertDoesNotExist()
    }

    @Test
    fun duplicateRecords_renderWithoutKeyCollision() {
        // The API contains byte-identical records; only the cache row id tells them apart.
        val twin = university.copy(id = 2)
        setScreen(ListingState(universities = listOf(university, twin)))

        composeRule.onAllNodesWithText("Khalifa University").assertCountEquals(2)
    }

    @Test
    fun swipingDownOnTheList_invokesRefresh() {
        var refreshed = false
        setScreen(
            ListingState(universities = listOf(university), hasLoadedOnce = true),
            onRefresh = { refreshed = true },
        )

        composeRule.onNodeWithTag(ListingTestTags.LIST).performTouchInput { swipeDown() }
        composeRule.waitUntil(timeoutMillis = 5_000) { refreshed }

        assertEquals(true, refreshed)
    }

    @Test
    fun staleState_showsOfflineBannerAboveTheList() {
        setScreen(
            ListingState(universities = listOf(university), isStale = true, hasLoadedOnce = true)
        )

        composeRule.onNodeWithText("Khalifa University").assertIsDisplayed()
        composeRule.onNodeWithText("You're offline - showing saved data.").assertIsDisplayed()
    }
}
