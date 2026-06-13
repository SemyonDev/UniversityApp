package com.semyon.universityapp.core.domain.usecase

import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainError
import com.semyon.universityapp.core.domain.common.DomainResult
import com.semyon.universityapp.core.domain.repository.UniversityRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class LoadUniversitiesUseCaseTest {

    private val repository: UniversityRepository = mockk()
    private val useCase = LoadUniversitiesUseCase(repository)

    @Test
    fun `delegates to repository loadInitial`() = runTest {
        coEvery { repository.loadInitial() } returns DomainResult.Success(DataOrigin.NETWORK)

        val result = useCase()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        coVerify(exactly = 1) { repository.loadInitial() }
    }

    @Test
    fun `propagates cache fallback from repository`() = runTest {
        coEvery { repository.loadInitial() } returns DomainResult.Success(DataOrigin.CACHE)

        assertEquals(DomainResult.Success(DataOrigin.CACHE), useCase())
    }

    @Test
    fun `propagates error from repository`() = runTest {
        val error = DomainResult.Error(DomainError.NETWORK)
        coEvery { repository.loadInitial() } returns error

        val result = useCase()

        assertEquals(error, result)
    }
}
