package com.semyon.universityapp.core.data.remote.api

import com.semyon.universityapp.core.data.remote.dto.UniversityDto
import retrofit2.http.GET
import retrofit2.http.Query

interface UniversityApi {
    @GET("search")
    suspend fun getUniversities(@Query("country") country: String): List<UniversityDto>
}
