package com.semyon.universityapp.core.domain.usecase

import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.core.domain.repository.UniversityRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ObserveUniversitiesUseCaseTest {

    private val repository: UniversityRepository = mockk()
    private val useCase = ObserveUniversitiesUseCase(repository)

    private val fakeList = listOf(
        University(
            id = 1,
            name = "Test University",
            country = "United Arab Emirates",
            alphaTwoCode = "AE",
            stateProvince = null,
            domains = emptyList(),
            webPages = emptyList(),
        )
    )

    @Test
    fun `delegates to repository observeUniversities`() = runTest {
        every { repository.observeUniversities() } returns flowOf(fakeList)

        val result = useCase().first()

        assertEquals(fakeList, result)
        verify(exactly = 1) { repository.observeUniversities() }
    }
}
