package com.semyon.universityapp.core.data.di

import com.semyon.universityapp.core.data.repository.UniversityRepositoryImpl
import com.semyon.universityapp.core.data.util.AndroidLogger
import com.semyon.universityapp.core.data.util.AppLogger
import com.semyon.universityapp.core.domain.repository.UniversityRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindUniversityRepository(
        impl: UniversityRepositoryImpl,
    ): UniversityRepository

    @Binds
    @Singleton
    abstract fun bindAppLogger(impl: AndroidLogger): AppLogger
}
