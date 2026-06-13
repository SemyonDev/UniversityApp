package com.semyon.universityapp.core.data.di

import android.content.Context
import androidx.room.Room
import com.semyon.universityapp.core.data.local.dao.UniversityDao
import com.semyon.universityapp.core.data.local.database.Converters
import com.semyon.universityapp.core.data.local.database.UniversityDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideUniversityDatabase(
        @ApplicationContext context: Context,
        converters: Converters,
    ): UniversityDatabase =
        Room.databaseBuilder(
            context,
            UniversityDatabase::class.java,
            "university_database",
        )
            .addTypeConverter(converters)
            // Dropping the cache on a schema change. After the next rebuilds it will fetch.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    //  @Singleton not needed here (the database is already a singleton)
    @Provides
    fun provideUniversityDao(database: UniversityDatabase): UniversityDao =
        database.universityDao()
}
