package com.localbuzz.app.feature.account.di

import com.localbuzz.app.data.repository.AccountDeletionRepositoryImpl
import com.localbuzz.app.data.repository.AccountRepositoryImpl
import com.localbuzz.app.data.repository.DataExportRepositoryImpl
import com.localbuzz.app.data.repository.PrivacyRepositoryImpl
import com.localbuzz.app.domain.repository.AccountDeletionRepository
import com.localbuzz.app.domain.repository.AccountRepository
import com.localbuzz.app.domain.repository.DataExportRepository
import com.localbuzz.app.domain.repository.PrivacyRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * This chunk's own Hilt module — kept separate from the root `di/RepositoryModule.kt`
 * (not owned by this chunk) rather than added to it, mirroring the RevenueCat
 * and Business Management chunks' own `di/` module precedent (see
 * `core/billing/revenuecat/di/RevenueCatModule.kt`'s doc comment). Only
 * binds the four repository interfaces this chunk introduces.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AccountModule {

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindPrivacyRepository(impl: PrivacyRepositoryImpl): PrivacyRepository

    @Binds
    @Singleton
    abstract fun bindDataExportRepository(impl: DataExportRepositoryImpl): DataExportRepository

    @Binds
    @Singleton
    abstract fun bindAccountDeletionRepository(impl: AccountDeletionRepositoryImpl): AccountDeletionRepository
}
