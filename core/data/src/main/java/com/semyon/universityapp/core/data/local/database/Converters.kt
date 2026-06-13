package com.semyon.universityapp.core.data.local.database

import androidx.room.ProvidedTypeConverter
import androidx.room.TypeConverter
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import javax.inject.Inject

@ProvidedTypeConverter
class Converters @Inject constructor(moshi: Moshi) {

    private val listAdapter = moshi.adapter<List<String>>(
        Types.newParameterizedType(List::class.java, String::class.java)
    )

    @TypeConverter
    fun fromStringList(json: String): List<String> =
        runCatching { listAdapter.fromJson(json) }.getOrNull() ?: emptyList()

    @TypeConverter
    fun toStringList(list: List<String>): String =
        listAdapter.toJson(list)
}
