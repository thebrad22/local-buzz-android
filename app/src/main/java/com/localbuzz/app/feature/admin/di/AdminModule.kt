package com.localbuzz.app.feature.admin.di

import com.localbuzz.app.data.repository.AdminRepositoryImpl
import com.localbuzz.app.domain.repository.AdminRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * A self-contained Hilt module for this chunk's own repository, kept inside
 * `feature/admin/` rather than added to `di/RepositoryModule.kt` — that
 * file isn't in this chunk's owned file set. Mirrors
 * `feature/business/di/BusinessManagementModule.kt`'s exact same rationale
 * (Hilt has no requirement that every binding live in one central module).
 *
 * [com.localbuzz.app.data.datasource.admin.AdminClaimsDataSource] is a
 * plain `@Inject constructor` class with no interface, so it needs no
 * `@Binds` entry here — Hilt provides it directly.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AdminModule {
    @Binds
    @Singleton
    abstract fun bindAdminRepository(impl: AdminRepositoryImpl): AdminRepository
}
