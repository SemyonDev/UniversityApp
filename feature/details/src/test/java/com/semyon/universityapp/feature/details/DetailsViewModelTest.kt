package com.semyon.universityapp.feature.details

import app.cash.turbine.test
import androidx.lifecycle.SavedStateHandle
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.details.mapper.toParcel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DetailsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val fakeUniversity = University(
        id = 1,
        name = "Test University",
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Dubai",
        domains = listOf("test.ac.ae"),
        webPages = listOf("https://test.ac.ae"),
    )

    private fun buildViewModel(): DetailsViewModel {
        val savedStateHandle = SavedStateHandle(
            mapOf(DetailsViewModel.EXTRA_UNIVERSITY to fakeUniversity.toParcel())
        )
        return DetailsViewModel(savedStateHandle)
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state contains the university from SavedStateHandle`() = runTest {
        val vm = buildViewModel()
        assertEquals(fakeUniversity, vm.state.value.university)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `missing university extra fails fast`() {
        // Constructing without the required extra must throw immediately rather than render an
        // empty/partial screen.
        DetailsViewModel(SavedStateHandle())
    }

    @Test
    fun `Refresh intent emits RefreshAndGoBack effect`() = runTest {
        val vm = buildViewModel()

        vm.effect.test {
            vm.handleIntent(DetailsIntent.Refresh)
            testDispatcher.scheduler.advanceUntilIdle()
            assertEquals(DetailsEffect.RefreshAndGoBack, awaitItem())
        }
    }

    @Test
    fun `Refresh intent does not change state`() = runTest {
        val vm = buildViewModel()
        val stateBefore = vm.state.value

        vm.handleIntent(DetailsIntent.Refresh)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(stateBefore, vm.state.value)
    }
}
