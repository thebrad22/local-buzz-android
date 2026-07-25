package com.localbuzz.app.feature.business.di

import com.localbuzz.app.data.datasource.business.BusinessAnalyticsDataSource
import com.localbuzz.app.data.datasource.business.BusinessMediaDataSource
import com.localbuzz.app.data.datasource.business.MyBusinessesDataSource
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.data.repository.BusinessManagementRepositoryImpl
import com.localbuzz.app.feature.business.register.AndroidBusinessRegistrationPointerStore
import com.localbuzz.app.feature.business.register.BusinessRegistrationPointerStore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * A self-contained Hilt module for this chunk's own repository, kept inside
 * `feature/business/` rather than added to `di/RepositoryModule.kt` — that
 * file isn't in this chunk's owned file set (see
 * `feature/business/INTEGRATION_REQUIREMENTS.md`'s "Resource conflicts").
 * Hilt has no requirement that every binding live in one module, so this
 * compiles and injects correctly on its own; a future cleanup pass can
 * fold it into `RepositoryModule.kt` if the project prefers one central
 * file, but nothing here depends on that happening.
 *
 * [MyBusinessesDataSource]/[BusinessMediaDataSource]/[BusinessAnalyticsDataSource]
 * are plain `@Inject constructor` classes with no interface, so they need no
 * `@Binds` entry — Hilt provides them directly.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class BusinessManagementModule {
    @Binds
    @Singleton
    abstract fun bindBusinessManagementRepository(impl: BusinessManagementRepositoryImpl): BusinessManagementRepository

    @Binds
    @Singleton
    abstract fun bindBusinessRegistrationPointerStore(impl: AndroidBusinessRegistrationPointerStore): BusinessRegistrationPointerStore
}
