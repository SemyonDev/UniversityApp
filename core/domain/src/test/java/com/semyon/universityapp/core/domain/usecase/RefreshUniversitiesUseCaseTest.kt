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

class RefreshUniversitiesUseCaseTest {

    private val repository: UniversityRepository = mockk()
    private val useCase = RefreshUniversitiesUseCase(repository)

    @Test
    fun `delegates to repository refresh`() = runTest {
        coEvery { repository.refresh() } returns DomainResult.Success(DataOrigin.NETWORK)

        val result = useCase()

        assertEquals(DomainResult.Success(DataOrigin.NETWORK), result)
        coVerify(exactly = 1) { repository.refresh() }
    }

    @Test
    fun `propagates error from repository`() = runTest {
        val error = DomainResult.Error(DomainError.NETWORK)
        coEvery { repository.refresh() } returns error

        val result = useCase()

        assertEquals(error, result)
    }
}
