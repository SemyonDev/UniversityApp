package com.semyon.universityapp.core.data.mapper

import com.semyon.universityapp.core.data.local.entity.UniversityEntity
import com.semyon.universityapp.core.data.remote.dto.UniversityDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UniversityMapperTest {

    @Test
    fun `toEntityOrNull leaves id at 0 for Room autogeneration and maps all fields`() {
        val dto = UniversityDto(
            name = "Test University",
            country = "United Arab Emirates",
            alphaTwoCode = "AE",
            stateProvince = "Dubai",
            domains = listOf("test.ac.ae"),
            webPages = listOf("https://test.ac.ae"),
        )

        val entity = requireNotNull(dto.toEntityOrNull())

        assertEquals(0L, entity.id)
        assertEquals("Test University", entity.name)
        assertEquals("AE", entity.alphaTwoCode)
        assertEquals(listOf("test.ac.ae"), entity.domains)
    }

    @Test
    fun `toEntityOrNull defaults null collections and code to empty`() {
        val dto = UniversityDto(
            name = "No Code University",
            country = "United Arab Emirates",
            alphaTwoCode = null,
            stateProvince = null,
            domains = null,
            webPages = null,
        )

        val entity = requireNotNull(dto.toEntityOrNull())

        assertEquals("", entity.alphaTwoCode)
        assertEquals(emptyList<String>(), entity.domains)
        assertEquals(emptyList<String>(), entity.webPages)
    }

    @Test
    fun `toEntityOrNull drops records missing mandatory fields`() {
        assertNull(UniversityDto(name = null, country = "United Arab Emirates").toEntityOrNull())
        assertNull(UniversityDto(name = "", country = "United Arab Emirates").toEntityOrNull())
        assertNull(UniversityDto(name = "X University", country = null).toEntityOrNull())
        assertNull(UniversityDto(name = "X University", country = "  ").toEntityOrNull())
    }

    @Test
    fun `toDomain maps all fields including the cache row id`() {
        val entity = UniversityEntity(
            id = 7,
            name = "Test University",
            country = "United Arab Emirates",
            alphaTwoCode = "AE",
            stateProvince = "Dubai",
            domains = listOf("test.ac.ae"),
            webPages = listOf("https://test.ac.ae"),
        )

        val domain = entity.toDomain()

        assertEquals(7L, domain.id)
        assertEquals("Test University", domain.name)
        assertEquals("Dubai", domain.stateProvince)
        assertEquals(listOf("https://test.ac.ae"), domain.webPages)
    }
}
