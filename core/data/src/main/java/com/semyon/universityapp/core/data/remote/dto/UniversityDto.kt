package com.semyon.universityapp.core.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// Every field is nullable so one dirty record can't sink the whole response parse.
@JsonClass(generateAdapter = true)
data class UniversityDto(
    @Json(name = "name") val name: String? = null,
    @Json(name = "country") val country: String? = null,
    @Json(name = "alpha_two_code") val alphaTwoCode: String? = null,
    @Json(name = "state-province") val stateProvince: String? = null,
    @Json(name = "domains") val domains: List<String>? = null,
    @Json(name = "web_pages") val webPages: List<String>? = null,
)
