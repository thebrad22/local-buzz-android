package com.localbuzz.app.core.config

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Self-contained Hilt module for this chunk's own binding — `core/config/`
 * isn't reachable from `di/AppModule.kt`/`di/RepositoryModule.kt`, neither
 * of which is in this chunk's owned file set. Mirrors
 * `feature/business/di/BusinessManagementModule.kt`'s established pattern. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ConfigModule {
    @Binds
    @Singleton
    abstract fun bindAppConfigRepository(impl: DefaultAppConfigRepository): AppConfigRepository
}
