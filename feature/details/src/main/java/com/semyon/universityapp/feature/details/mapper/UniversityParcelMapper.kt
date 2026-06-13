package com.semyon.universityapp.feature.details.mapper

import com.semyon.universityapp.core.domain.model.University
import com.semyon.universityapp.feature.details.UniversityParcel

internal fun University.toParcel(): UniversityParcel = UniversityParcel(
    id = id,
    name = name,
    country = country,
    alphaTwoCode = alphaTwoCode,
    stateProvince = stateProvince,
    domains = domains,
    webPages = webPages,
)

internal fun UniversityParcel.toDomain(): University = University(
    id = id,
    name = name,
    country = country,
    alphaTwoCode = alphaTwoCode,
    stateProvince = stateProvince,
    domains = domains,
    webPages = webPages,
)
