package com.localbuzz.app.core.billing.revenuecat.di

import com.localbuzz.app.BuildConfig
import com.localbuzz.app.core.billing.revenuecat.LiveRevenueCatClient
import com.localbuzz.app.core.billing.revenuecat.RevenueCatClient
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

/** Empty string when no `REVENUECAT_PUBLIC_SDK_KEY` is set in
 * `local.properties` — never a fake/placeholder key (chunk spec: "do not
 * hard-code fake keys"). Injected rather than read as `BuildConfig.*`
 * directly from business logic so [com.localbuzz.app.core.billing.revenuecat.RevenueCatEntitlementRepository]/
 * [com.localbuzz.app.core.billing.revenuecat.RevenueCatIdentityCoordinator]
 * are unit-testable with a fake key regardless of the local build's actual
 * `local.properties` — see their tests. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RevenueCatPublicApiKey

/** Mirrors `BuildConfig.IS_DEBUG_MENU_ENABLED` (already `false` in release
 * builds, per `app/build.gradle.kts`'s existing `buildTypes` config) —
 * injected for the same testability reason as [RevenueCatPublicApiKey]. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RevenueCatDebugMenuEnabled

/**
 * This chunk's own Hilt module — kept separate from the root `di/AppModule.kt`
 * (not owned by this chunk) rather than added to it, mirroring the Business
 * Management chunk's `feature/business/di/BusinessManagementModule.kt`
 * precedent. Only binds types this chunk introduces; does **not** rebind
 * `com.localbuzz.app.core.billing.EntitlementRepository` (still `@Binds`-ed
 * to `NoOpEntitlementRepository` in the root module) — see
 * `feature/subscription/INTEGRATION_REQUIREMENTS.md` for that swap.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RevenueCatModule {

    @Binds
    @Singleton
    abstract fun bindRevenueCatClient(impl: LiveRevenueCatClient): RevenueCatClient

    companion object {
        @Provides
        @RevenueCatPublicApiKey
        fun provideRevenueCatPublicApiKey(): String = BuildConfig.REVENUECAT_PUBLIC_SDK_KEY

        @Provides
        @RevenueCatDebugMenuEnabled
        fun provideRevenueCatDebugMenuEnabled(): Boolean = BuildConfig.IS_DEBUG_MENU_ENABLED
    }
}
