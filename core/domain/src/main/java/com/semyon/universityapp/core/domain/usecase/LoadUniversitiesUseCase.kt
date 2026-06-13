package com.semyon.universityapp.core.domain.usecase

import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainResult
import com.semyon.universityapp.core.domain.repository.UniversityRepository
import javax.inject.Inject

class LoadUniversitiesUseCase @Inject constructor(
    private val repository: UniversityRepository,
) {
    suspend operator fun invoke(): DomainResult<DataOrigin> = repository.loadInitial()
}
