package com.semyon.universityapp.feature.listing

import app.cash.turbine.test
import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.common.DomainResult
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.core.domain.usecase.LoadUniversitiesUseCase
import com.semyon.universityapp.core.domain.usecase.ObserveUniversitiesUseCase
import com.semyon.universityapp.core.domain.usecase.RefreshUniversitiesUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ListingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val observeUniversitiesUseCase: ObserveUniversitiesUseCase = mockk()
    private val loadUniversitiesUseCase: LoadUniversitiesUseCase = mockk()
    private val refreshUniversitiesUseCase: RefreshUniversitiesUseCase = mockk()

    private val fakeUniversities = listOf(
        University(
            id = 1,
            name = "Test University",
            country = "United Arab Emirates",
            alphaTwoCode = "AE",
            stateProvince = "Dubai",
            domains = listOf("test.ac.ae"),
            webPages = listOf("https://test.ac.ae"),
        )
    )

    // Backs the single source of truth; updating it simulates the cache changing.
    private val cacheFlow = MutableStateFlow<List<University>>(emptyList())

    private fun buildViewModel() = ListingViewModel(
        observeUniversitiesUseCase,
        loadUniversitiesUseCase,
        refreshUniversitiesUseCase,
    )

    /** Builds the ViewModel and sends the initial ScreenStarted, as the view would. */
    private fun buildStartedViewModel(): ListingViewModel =
        buildViewModel().also { it.handleIntent(ListingIntent.ScreenStarted) }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        every { observeUniversitiesUseCase() } returns cacheFlow
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `ScreenStarted triggers a load and emits success state from the cache stream`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.state.value
        assertEquals(FetchState.Idle, state.fetchState)
        assertEquals(fakeUniversities, state.universities)
        coVerify(exactly = 1) { loadUniversitiesUseCase() }
    }

    @Test
    fun `repeated ScreenStarted loads exactly once`() = runTest {
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        // Simulates the view re-sending the intent after a configuration change.
        vm.handleIntent(ListingIntent.ScreenStarted)
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify(exactly = 1) { loadUniversitiesUseCase() }
    }

    @Test
    fun `load failure with empty cache surfaces a Failed state`() = runTest {
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Error(DomainError.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.state.value
        assertEquals(FetchState.Failed(DomainError.NETWORK), state.fetchState)
        assertTrue(state.universities.isEmpty())
    }

    @Test
    fun `retry after a failed load recovers to Idle`() = runTest {
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Error(DomainError.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(FetchState.Failed(DomainError.NETWORK), vm.state.value.fetchState)

        // The Retry button re-sends LoadUniversities; this time the network works.
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)
        vm.handleIntent(ListingIntent.LoadUniversities)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(FetchState.Idle, vm.state.value.fetchState)
        assertEquals(false, vm.state.value.isStale)
        coVerify(exactly = 2) { loadUniversitiesUseCase() }
    }

    @Test
    fun `load served from cache marks the state stale`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.CACHE)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.state.value
        assertEquals(FetchState.Idle, state.fetchState)
        assertEquals(fakeUniversities, state.universities)
        // Durable stale flag drives the banner.
        assertTrue(state.isStale)
        assertTrue(state.hasLoadedOnce)
    }

    @Test
    fun `a fresh network load is not marked stale`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, vm.state.value.isStale)
        assertTrue(vm.state.value.hasLoadedOnce)
    }

    @Test
    fun `a successful refresh clears a previously stale state`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.CACHE)
        coEvery { refreshUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(vm.state.value.isStale)

        vm.handleIntent(ListingIntent.RefreshUniversities)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(false, vm.state.value.isStale)
    }

    @Test
    fun `a refresh answered from cache keeps the state stale`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)
        // The repository rejected an empty payload: success, but NOT network-confirmed.
        coEvery { refreshUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.CACHE)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.handleIntent(ListingIntent.RefreshUniversities)
        testDispatcher.scheduler.advanceUntilIdle()

        // Pinned: unconfirmed data must never be presented as fresh.
        assertTrue(vm.state.value.isStale)
        assertEquals(FetchState.Idle, vm.state.value.fetchState)
    }

    @Test
    fun `refresh updates state with new data from the cache stream`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)
        val refreshed = fakeUniversities + University(
            id = 2,
            name = "New University",
            country = "United Arab Emirates",
            alphaTwoCode = "AE",
            stateProvince = null,
            domains = emptyList(),
            webPages = emptyList(),
        )
        // Refresh succeeds and the cache (source of truth) emits the new list.
        coEvery { refreshUniversitiesUseCase() } coAnswers {
            cacheFlow.value = refreshed
            DomainResult.Success(DataOrigin.NETWORK)
        }

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.handleIntent(ListingIntent.RefreshUniversities)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(refreshed, vm.state.value.universities)
        assertEquals(FetchState.Idle, vm.state.value.fetchState)
    }

    @Test
    fun `refresh failure keeps existing universities and emits ShowError effect`() = runTest {
        cacheFlow.value = fakeUniversities
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)
        coEvery { refreshUniversitiesUseCase() } returns DomainResult.Error(DomainError.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.effect.test {
            vm.handleIntent(ListingIntent.RefreshUniversities)
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertTrue(effect is ListingEffect.ShowError)
            assertEquals(DomainError.NETWORK, (effect as ListingEffect.ShowError).error)
        }

        assertEquals(fakeUniversities, vm.state.value.universities)
        assertEquals(FetchState.Idle, vm.state.value.fetchState)
    }

    @Test
    fun `a failing cache stream surfaces an error instead of crashing`() = runTest {
        // Simulates Room failing mid-collection (disk I/O error, corruption).
        every { observeUniversitiesUseCase() } returns flow {
            emit(fakeUniversities)
            throw IllegalStateException("disk I/O error")
        }
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)

        val vm = buildViewModel()
        vm.effect.test {
            vm.handleIntent(ListingIntent.ScreenStarted)
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertTrue(effect is ListingEffect.ShowError)
            assertEquals(DomainError.UNKNOWN, (effect as ListingEffect.ShowError).error)
        }

        // The data emitted before the failure is still on screen.
        assertEquals(fakeUniversities, vm.state.value.universities)
    }

    @Test
    fun `a new refresh cancels the in-flight one - only the latest result lands`() = runTest {
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)
        var calls = 0
        coEvery { refreshUniversitiesUseCase() } coAnswers {
            calls++
            if (calls == 1) {
                // First refresh hangs long enough to be cancelled by the second.
                delay(10_000)
                DomainResult.Error(DomainError.NETWORK)
            } else {
                DomainResult.Success(DataOrigin.NETWORK)
            }
        }

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.effect.test {
            vm.handleIntent(ListingIntent.RefreshUniversities)
            testDispatcher.scheduler.runCurrent()
            vm.handleIntent(ListingIntent.RefreshUniversities)
            testDispatcher.scheduler.advanceUntilIdle()

            // The first refresh's error must never surface: it was cancelled.
            expectNoEvents()
        }

        assertEquals(2, calls)
        assertEquals(FetchState.Idle, vm.state.value.fetchState)
    }

    @Test
    fun `refresh while loading takes over the in-flight indicator`() = runTest {
        coEvery { loadUniversitiesUseCase() } coAnswers {
            delay(10_000)
            DomainResult.Success(DataOrigin.NETWORK)
        }
        coEvery { refreshUniversitiesUseCase() } coAnswers {
            delay(1_000)
            DomainResult.Success(DataOrigin.NETWORK)
        }

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.runCurrent()
        assertEquals(FetchState.Loading, vm.state.value.fetchState)

        vm.handleIntent(ListingIntent.RefreshUniversities)
        testDispatcher.scheduler.runCurrent()
        assertEquals(FetchState.Refreshing, vm.state.value.fetchState)

        testDispatcher.scheduler.advanceUntilIdle()
        assertEquals(FetchState.Idle, vm.state.value.fetchState)
    }

    @Test
    fun `an unexpected exception surfaces an error instead of vanishing`() = runTest {
        // Not a DomainResult.Error - a genuine bug escaping the use case.
        coEvery { loadUniversitiesUseCase() } throws IllegalStateException("bug")

        val vm = buildViewModel()
        vm.effect.test {
            vm.handleIntent(ListingIntent.ScreenStarted)
            testDispatcher.scheduler.advanceUntilIdle()

            val effect = awaitItem()
            assertTrue(effect is ListingEffect.ShowError)
            assertEquals(DomainError.UNKNOWN, (effect as ListingEffect.ShowError).error)
        }
        // The spinner must not be left stuck either.
        assertEquals(FetchState.Idle, vm.state.value.fetchState)
    }

    @Test
    fun `SelectUniversity intent emits NavigateToDetails effect`() = runTest {
        coEvery { loadUniversitiesUseCase() } returns DomainResult.Success(DataOrigin.NETWORK)

        val vm = buildStartedViewModel()
        testDispatcher.scheduler.advanceUntilIdle()

        vm.effect.test {
            vm.handleIntent(ListingIntent.SelectUniversity(fakeUniversities[0]))
            val effect = awaitItem()
            assertTrue(effect is ListingEffect.NavigateToDetails)
            assertEquals(fakeUniversities[0], (effect as ListingEffect.NavigateToDetails).university)
        }
    }
}
