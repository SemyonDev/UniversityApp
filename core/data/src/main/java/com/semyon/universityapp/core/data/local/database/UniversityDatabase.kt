package com.semyon.universityapp.core.data.local.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.semyon.universityapp.core.data.local.dao.UniversityDao
import com.semyon.universityapp.core.data.local.entity.UniversityEntity

@Database(
    entities = [UniversityEntity::class],
    version = 3,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class UniversityDatabase : RoomDatabase() {
    abstract fun universityDao(): UniversityDao
}
