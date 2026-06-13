package com.semyon.universityapp.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.semyon.universityapp.core.data.local.entity.UniversityEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class UniversityDao {

    @Query("SELECT * FROM universities ORDER BY name ASC")
    abstract fun observeAllUniversities(): Flow<List<UniversityEntity>>

    @Query("SELECT COUNT(*) FROM universities")
    abstract suspend fun count(): Int

    @Insert
    abstract suspend fun insertAll(universities: List<UniversityEntity>)

    @Query("DELETE FROM universities")
    abstract suspend fun deleteAll()

    @Transaction
    open suspend fun replaceAllUnlessEmptyWipe(universities: List<UniversityEntity>): Boolean {
        if (universities.isEmpty() && count() > 0) return false
        deleteAll()
        insertAll(universities)
        return true
    }
}
