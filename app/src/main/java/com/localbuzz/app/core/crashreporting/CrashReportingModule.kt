package com.localbuzz.app.core.crashreporting

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Self-contained Hilt module for this chunk's own binding — mirrors
 * `feature/business/di/BusinessManagementModule.kt`'s established pattern. */
@Module
@InstallIn(SingletonComponent::class)
abstract class CrashReportingModule {
    @Binds
    @Singleton
    abstract fun bindAdminCrashReporter(impl: DefaultAdminCrashReporter): AdminCrashReporter
}
