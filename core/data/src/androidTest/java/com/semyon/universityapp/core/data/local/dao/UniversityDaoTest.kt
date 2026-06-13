package com.semyon.universityapp.core.data.local.dao

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.semyon.universityapp.core.data.local.database.Converters
import com.semyon.universityapp.core.data.local.database.UniversityDatabase
import com.semyon.universityapp.core.data.local.entity.UniversityEntity
import com.squareup.moshi.Moshi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UniversityDaoTest {

    private lateinit var database: UniversityDatabase
    private lateinit var dao: UniversityDao

    @Before
    fun setup() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            UniversityDatabase::class.java,
        )
            .addTypeConverter(Converters(Moshi.Builder().build()))
            .build()
        dao = database.universityDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun entity(name: String) = UniversityEntity(
        name = name,
        country = "United Arab Emirates",
        alphaTwoCode = "AE",
        stateProvince = "Dubai",
        domains = listOf("$name.ac.ae"),
        webPages = listOf("https://$name.ac.ae"),
    )

    @Test
    fun duplicateNames_areBothKept() = runTest {
        // Same natural key (name + country) must not collapse: the surrogate id keeps both.
        dao.insertAll(listOf(entity("campus"), entity("campus")))

        assertEquals(2, dao.count())
    }

    @Test
    fun observeAllUniversities_sortsByNameAndRoundTripsConvertedLists() = runTest {
        dao.insertAll(listOf(entity("zayed"), entity("ajman")))

        val rows = dao.observeAllUniversities().first()

        assertEquals(listOf("ajman", "zayed"), rows.map { it.name })
        assertEquals(listOf("ajman.ac.ae"), rows[0].domains)
        assertEquals(listOf("https://ajman.ac.ae"), rows[0].webPages)
    }

    @Test
    fun replaceAllUnlessEmptyWipe_replacesWhenPayloadIsNonEmpty() = runTest {
        dao.insertAll(listOf(entity("old")))

        val wrote = dao.replaceAllUnlessEmptyWipe(listOf(entity("new")))

        assertTrue(wrote)
        assertEquals(listOf("new"), dao.observeAllUniversities().first().map { it.name })
    }

    @Test
    fun replaceAllUnlessEmptyWipe_refusesToWipeANonEmptyCache() = runTest {
        dao.insertAll(listOf(entity("existing")))

        val wrote = dao.replaceAllUnlessEmptyWipe(emptyList())

        assertFalse(wrote)
        assertEquals(1, dao.count())
    }

    @Test
    fun replaceAllUnlessEmptyWipe_persistsEmptyWhenCacheIsAlreadyEmpty() = runTest {
        val wrote = dao.replaceAllUnlessEmptyWipe(emptyList())

        assertTrue(wrote)
        assertEquals(0, dao.count())
    }
}
