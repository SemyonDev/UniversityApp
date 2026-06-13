package com.semyon.universityapp.core.domain.usecase

import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.core.domain.repository.UniversityRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveUniversitiesUseCase @Inject constructor(
    private val repository: UniversityRepository,
) {
    operator fun invoke(): Flow<List<University>> = repository.observeUniversities()
}
