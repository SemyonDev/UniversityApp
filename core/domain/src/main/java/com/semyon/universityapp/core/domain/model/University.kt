package com.semyon.universityapp.core.domain.model

data class University(
    // Stable only within one cache generation, a refresh regenerates every id.
    val id: Long,
    val name: String,
    val country: String,
    val alphaTwoCode: String,
    val stateProvince: String?,
    val domains: List<String>,
    val webPages: List<String>,
)
