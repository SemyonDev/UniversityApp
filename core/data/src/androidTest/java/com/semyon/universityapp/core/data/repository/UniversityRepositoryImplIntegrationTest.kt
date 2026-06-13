package com.semyon.universityapp.core.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.semyon.universityapp.core.data.local.dao.UniversityDao
import com.semyon.universityapp.core.data.local.database.Converters
import com.semyon.universityapp.core.data.local.database.UniversityDatabase
import com.semyon.universityapp.core.data.local.entity.UniversityEntity
import com.semyon.universityapp.core.data.remote.api.UniversityApi
import com.semyon.universityapp.core.data.remote.dto.UniversityDto
import com.semyon.universityapp.core.data.util.AppLogger
import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainResult
import com.squareup.moshi.Moshi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Repository against a real Room DB (not a mocked DAO): covers the transactional cache write,
 * cancellation safety, and the empty-response guard end to end.
 */
@RunWith(AndroidJUnit4::class)
class UniversityRepositoryImplIntegrationTest {

    private lateinit var database: UniversityDatabase
    private lateinit var dao: UniversityDao
    private lateinit var api: FakeUniversityApi
    private lateinit var repository: UniversityRepositoryImpl

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            UniversityDatabase::class.java,
        )
            .addTypeConverter(Converters(Moshi.Builder().build()))
            .build()
        dao = database.universityDao()
        api = FakeUniversityApi()
        repository = UniversityRepositoryImpl(api, dao, Dispatchers.IO, NoopLogger)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun loadInitial_writesNetworkResultThroughToTheCache() = runBlocking {
        api.response = listOf(dto("Khalifa University"), dto("Zayed University"))

        val result = repository.loadInitial()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        assertEquals(
            listOf("Khalifa University", "Zayed University"),
            repository.observeUniversities().first().map { it.name },
        )
    }

    @Test
    fun emptyResponse_doesNotWipeANonEmptyCache() = runBlocking {
        dao.insertAll(listOf(entity("Existing University")))
        api.response = emptyList()

        val result = repository.refresh()

        // The good cache is preserved, and the result says CACHE: the data was not confirmed
        // fresh, so callers must not clear their stale indicators.
        assertEquals(DomainResult.Success(DataOrigin.CACHE), result)
        assertEquals(1, dao.count())
        assertEquals(listOf("Existing University"), dao.observeAllUniversities().first().map { it.name })
    }

    @Test
    fun emptyResponse_isPersistedWhenThereIsNoCacheToProtect() = runBlocking {
        api.response = emptyList()

        val result = repository.refresh()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        assertEquals(0, dao.count())
    }

    @Test
    fun cancellationDuringNetwork_leavesTheCacheUntouched() = runBlocking {
        dao.insertAll(listOf(entity("Existing University")))
        api.suspendUntilReleased = true
        api.response = listOf(dto("New University"))

        val job = launch(Dispatchers.IO) { repository.loadInitial() }
        api.entered.await()        // network call is in flight
        job.cancelAndJoin()        // caller cancels before the response arrives

        // No partial write: the prior cache is intact and the in-flight response was discarded.
        assertEquals(listOf("Existing University"), dao.observeAllUniversities().first().map { it.name })
    }

    private fun dto(name: String) = UniversityDto(
        name = name,
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Dubai",
        domains = listOf("$name.ac.ae"),
        webPages = listOf("https://$name.ac.ae"),
    )

    private fun entity(name: String) = UniversityEntity(
        name = name,
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Dubai",
        domains = listOf("$name.ac.ae"),
        webPages = listOf("https://$name.ac.ae"),
    )

    private class FakeUniversityApi : UniversityApi {
        var response: List<UniversityDto> = emptyList()
        var suspendUntilReleased = false
        val entered = CompletableDeferred<Unit>()
        private val released = CompletableDeferred<Unit>()

        override suspend fun getUniversities(country: String): List<UniversityDto> {
            if (suspendUntilReleased) {
                entered.complete(Unit)
                released.await() // never completed: the test cancels the caller while suspended
            }
            return response
        }
    }

    private object NoopLogger : AppLogger {
        override fun warn(message: String, throwable: Throwable?) = Unit
    }
}
