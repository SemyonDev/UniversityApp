package com.semyon.universityapp.core.data.repository

import com.semyon.universityapp.core.data.local.dao.UniversityDao
import com.semyon.universityapp.core.data.local.entity.UniversityEntity
import com.semyon.universityapp.core.data.remote.api.UniversityApi
import com.semyon.universityapp.core.data.remote.dto.UniversityDto
import com.semyon.universityapp.core.data.util.AppLogger
import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.common.DomainResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class UniversityRepositoryImplTest {

    private val api: UniversityApi = mockk()
    private val dao: UniversityDao = mockk(relaxed = true)
    private val logger: AppLogger = mockk(relaxed = true)

    // Built inside runTest so the dispatcher shares the test scheduler.
    private fun TestScope.buildRepository() =
        UniversityRepositoryImpl(api, dao, UnconfinedTestDispatcher(testScheduler), logger)

    private val fakeDto = UniversityDto(
        name = "Test University",
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Dubai",
        domains = listOf("test.ac.ae"),
        webPages = listOf("https://test.ac.ae"),
    )

    private val fakeEntity = UniversityEntity(
        id = 1,
        name = "Test University",
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Dubai",
        domains = listOf("test.ac.ae"),
        webPages = listOf("https://test.ac.ae"),
    )

    private fun stubCacheWrite(wrote: Boolean) {
        coEvery { dao.replaceAllUnlessEmptyWipe(any()) } returns wrote
    }

    @Test
    fun `observeUniversities maps cached entities to domain`() = runTest {
        every { dao.observeAllUniversities() } returns flowOf(listOf(fakeEntity))

        val result = buildRepository().observeUniversities().first()

        assertEquals(1, result.size)
        assertEquals(1L, result[0].id)
        assertEquals("Test University", result[0].name)
    }

    @Test
    fun `loadInitial always fetches from network even when cache is populated`() = runTest {
        coEvery { dao.count() } returns 5
        coEvery { api.getUniversities(any()) } returns listOf(fakeDto)
        stubCacheWrite(wrote = true)

        val result = buildRepository().loadInitial()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        coVerify(exactly = 1) { api.getUniversities(any()) }
        coVerify(exactly = 1) { dao.replaceAllUnlessEmptyWipe(any()) }
    }

    @Test
    fun `loadInitial reports CACHE when an empty payload was rejected`() = runTest {
        coEvery { api.getUniversities(any()) } returns emptyList()
        stubCacheWrite(wrote = false)

        val result = buildRepository().loadInitial()

        // The visible data was not confirmed by the network - never claim it fresh.
        assertEquals(DomainResult.Success(DataOrigin.CACHE), result)
    }

    @Test
    fun `loadInitial falls back to cache when network fails and cache has data`() = runTest {
        coEvery { dao.count() } returns 1
        coEvery { api.getUniversities(any()) } throws IOException("Network error")

        val result = buildRepository().loadInitial()

        assertEquals(DomainResult.Success(DataOrigin.CACHE), result)
    }

    @Test
    fun `loadInitial returns NETWORK error when network fails and cache is empty`() = runTest {
        coEvery { dao.count() } returns 0
        coEvery { api.getUniversities(any()) } throws IOException("Network error")

        val result = buildRepository().loadInitial()

        assertTrue(result is DomainResult.Error)
        assertEquals(DomainError.NETWORK, (result as DomainResult.Error).error)
    }

    @Test
    fun `loadInitial surfaces network error when the cache check itself fails`() = runTest {
        coEvery { dao.count() } throws IllegalStateException("DB corrupted")
        coEvery { api.getUniversities(any()) } throws IOException("Network error")

        val result = buildRepository().loadInitial()

        // A broken cache must not crash the caller - it is treated as "no cache".
        assertTrue(result is DomainResult.Error)
        assertEquals(DomainError.NETWORK, (result as DomainResult.Error).error)
    }

    @Test
    fun `refresh always calls network and replaces cache`() = runTest {
        coEvery { api.getUniversities(any()) } returns listOf(fakeDto)
        stubCacheWrite(wrote = true)

        val result = buildRepository().refresh()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        coVerify(exactly = 1) { api.getUniversities(any()) }
        coVerify(exactly = 1) { dao.replaceAllUnlessEmptyWipe(any()) }
    }

    @Test
    fun `refresh reports CACHE when the empty-payload guard skipped the write`() = runTest {
        coEvery { api.getUniversities(any()) } returns emptyList()
        stubCacheWrite(wrote = false)

        val result = buildRepository().refresh()

        // Pinned: a guarded refresh must NOT present itself as a fresh network result.
        assertEquals(DomainResult.Success(DataOrigin.CACHE), result)
    }

    @Test
    fun `refresh returns error on network failure even when cache has data`() = runTest {
        coEvery { dao.count() } returns 1
        coEvery { api.getUniversities(any()) } throws IOException("Network error")

        val result = buildRepository().refresh()

        assertTrue(result is DomainResult.Error)
        assertEquals(DomainError.NETWORK, (result as DomainResult.Error).error)
    }

    @Test
    fun `records missing mandatory fields are dropped instead of failing the fetch`() = runTest {
        val dirty = listOf(
            fakeDto,
            UniversityDto(name = null, country = "United Arab Emirates"),
            UniversityDto(name = "  ", country = "United Arab Emirates"),
            UniversityDto(name = "No Country University", country = null),
        )
        coEvery { api.getUniversities(any()) } returns dirty
        val written = slot<List<UniversityEntity>>()
        coEvery { dao.replaceAllUnlessEmptyWipe(capture(written)) } returns true

        val result = buildRepository().refresh()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        assertEquals(listOf("Test University"), written.captured.map { it.name })
    }

    @Test
    fun `http errors map to SERVER`() = runTest {
        coEvery { dao.count() } returns 0
        coEvery { api.getUniversities(any()) } throws HttpException(
            Response.error<Any>(500, "".toResponseBody("application/json".toMediaType()))
        )

        val result = buildRepository().loadInitial()

        assertTrue(result is DomainResult.Error)
        assertEquals(DomainError.SERVER, (result as DomainResult.Error).error)
    }

    @Test
    fun `unexpected exceptions map to UNKNOWN`() = runTest {
        coEvery { dao.count() } returns 0
        coEvery { api.getUniversities(any()) } throws IllegalStateException("Parsing failed")

        val result = buildRepository().loadInitial()

        assertTrue(result is DomainResult.Error)
        assertEquals(DomainError.UNKNOWN, (result as DomainResult.Error).error)
    }
}
