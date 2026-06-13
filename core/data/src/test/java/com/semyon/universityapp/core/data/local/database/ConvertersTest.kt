package com.semyon.universityapp.core.data.local.database

import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters(Moshi.Builder().build())

    @Test
    fun `string list round-trips through json`() {
        val original = listOf("a.ac.ae", "b.ac.ae")

        val json = converters.toStringList(original)
        val restored = converters.fromStringList(json)

        assertEquals(original, restored)
    }

    @Test
    fun `empty list round-trips`() {
        val json = converters.toStringList(emptyList())
        assertEquals(emptyList<String>(), converters.fromStringList(json))
    }

    @Test
    fun `malformed json degrades to an empty list instead of crashing`() {
        assertEquals(emptyList<String>(), converters.fromStringList("not json at all"))
        assertEquals(emptyList<String>(), converters.fromStringList("{\"oops\": true}"))
        assertEquals(emptyList<String>(), converters.fromStringList(""))
    }
}
