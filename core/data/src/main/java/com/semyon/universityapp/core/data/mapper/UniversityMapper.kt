package com.semyon.universityapp.core.data.mapper

import com.semyon.universityapp.core.data.local.entity.UniversityEntity
import com.semyon.universityapp.core.data.remote.dto.UniversityDto
import com.semyon.universityapp.core.domain.model.University

fun UniversityDto.toEntityOrNull(): UniversityEntity? {
    val name = name?.takeUnless { it.isBlank() } ?: return null
    val country = country?.takeUnless { it.isBlank() } ?: return null
    return UniversityEntity(
        name = name,
        country = country,
        alphaTwoCode = alphaTwoCode.orEmpty(),
        stateProvince = stateProvince,
        domains = domains.orEmpty(),
        webPages = webPages.orEmpty(),
    )
}

fun UniversityEntity.toDomain(): University = University(
    id = id,
    name = name,
    country = country,
    alphaTwoCode = alphaTwoCode,
    stateProvince = stateProvince,
    domains = domains,
    webPages = webPages,
)
