package com.localbuzz.app.data.repository

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * A dedicated Hilt module for just this one binding, rather than adding to
 * `di/RepositoryModule.kt` — that file is outside this chunk's
 * file-ownership. See `data/repository/TripOptimizationRepository.kt`'s doc
 * comment for why the interface itself also lives here instead of
 * `domain/repository/`.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class TripOptimizationRepositoryModule {
    @Binds
    abstract fun bindTripOptimizationRepository(impl: TripOptimizationRepositoryImpl): TripOptimizationRepository
}
