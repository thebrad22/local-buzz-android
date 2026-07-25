package com.localbuzz.app.core.analytics

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Self-contained Hilt module for this chunk's own bindings — `core/analytics/`
 * isn't reachable from `di/AppModule.kt`/`di/RepositoryModule.kt`. Mirrors
 * `feature/business/di/BusinessManagementModule.kt`'s established pattern. */
@Module
@InstallIn(SingletonComponent::class)
abstract class AnalyticsModule {
    @Binds
    @Singleton
    abstract fun bindConsentStore(impl: AndroidConsentStore): ConsentStore

    @Binds
    @Singleton
    abstract fun bindPrivacyAnalyticsLogger(impl: DefaultPrivacyAnalyticsLogger): PrivacyAnalyticsLogger
}
