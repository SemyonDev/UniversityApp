package com.semyon.universityapp.core.data.repository

import com.semyon.universityapp.core.data.di.IoDispatcher
import com.semyon.universityapp.core.data.local.dao.UniversityDao
import com.semyon.universityapp.core.data.mapper.toDomain
import com.semyon.universityapp.core.data.mapper.toEntityOrNull
import com.semyon.universityapp.core.data.remote.api.UniversityApi
import com.semyon.universityapp.core.data.util.AppLogger
import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.common.DomainResult
import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.core.domain.repository.UniversityRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

class UniversityRepositoryImpl @Inject constructor(
    private val api: UniversityApi,
    private val dao: UniversityDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
    private val logger: AppLogger,
) : UniversityRepository {

    override fun observeUniversities(): Flow<List<University>> =
        dao.observeAllUniversities()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun loadInitial(): DomainResult<DataOrigin> = withContext(ioDispatcher) {
        when (val result = fetchAndCache()) {
            is DomainResult.Success -> result
            is DomainResult.Error -> {
                val hasCache = try {
                    dao.count() > 0
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.warn("Cache availability check failed", e)
                    false
                }
                if (hasCache) DomainResult.Success(DataOrigin.CACHE) else result
            }
        }
    }

    override suspend fun refresh(): DomainResult<DataOrigin> = withContext(ioDispatcher) {
        fetchAndCache()
    }

    private suspend fun fetchAndCache(): DomainResult<DataOrigin> {
        return try {
            val entities = api.getUniversities(COUNTRY).mapNotNull { it.toEntityOrNull() }
            // Response is ready. Finishing saving even if the caller is cancelled.
            val wrote = withContext(NonCancellable) {
                dao.replaceAllUnlessEmptyWipe(entities)
            }
            if (!wrote) logger.warn("Empty universities response - keeping existing cache")
            // A rejected empty payload means the network never confirmed the visible data.
            DomainResult.Success(if (wrote) DataOrigin.NETWORK else DataOrigin.CACHE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.warn("University fetch failed", e)
            DomainResult.Error(e.toDomainError())
        }
    }

    private fun Throwable.toDomainError(): DomainError = when (this) {
        is IOException -> DomainError.NETWORK
        is HttpException -> DomainError.SERVER
        else -> DomainError.UNKNOWN
    }

    private companion object {
        // A business rule, not a transport detail, so we can use it here yet, otherwise we can put in the API.
        const val COUNTRY = "United Arab Emirates"
    }
}
