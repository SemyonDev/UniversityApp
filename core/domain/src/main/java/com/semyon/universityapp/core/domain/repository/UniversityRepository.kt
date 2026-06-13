package com.semyon.universityapp.core.domain.repository

import com.semyon.universityapp.core.domain.common.DataOrigin
import com.semyon.universityapp.core.domain.common.DomainResult
import com.semyon.universityapp.core.domain.model.University
import kotlinx.coroutines.flow.Flow

interface UniversityRepository {

    // The single source of truth, re-emits whenever the cache changes. */
    fun observeUniversities(): Flow<List<University>>

    // Fetches and replaces the cache
    suspend fun loadInitial(): DomainResult<DataOrigin>

    // Always hits the network and reports failures.
    suspend fun refresh(): DomainResult<DataOrigin>
}
