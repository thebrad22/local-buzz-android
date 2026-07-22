package com.localbuzz.app.di

import com.localbuzz.app.core.billing.EntitlementRepository
import com.localbuzz.app.core.billing.NoOpEntitlementRepository
import com.localbuzz.app.core.billing.NoOpSubscriptionManager
import com.localbuzz.app.core.billing.SubscriptionManager
import com.localbuzz.app.core.common.DefaultDispatcherProvider
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.location.LocationProvider
import com.localbuzz.app.core.location.PlaceholderLocationProvider
import com.localbuzz.app.data.repository.AppStartStateRepository
import com.localbuzz.app.data.repository.AuthAppStartStateRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Application-level bindings. Every interface here is meant to be swapped in
 * later chunks (Firebase, RevenueCat, Play Services Location) without
 * touching any `@Inject`-annotated call site in feature code.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AppModule {

    @Binds
    @Singleton
    abstract fun bindDispatcherProvider(impl: DefaultDispatcherProvider): DispatcherProvider

    @Binds
    @Singleton
    abstract fun bindEntitlementRepository(impl: NoOpEntitlementRepository): EntitlementRepository

    @Binds
    @Singleton
    abstract fun bindSubscriptionManager(impl: NoOpSubscriptionManager): SubscriptionManager

    @Binds
    @Singleton
    abstract fun bindLocationProvider(impl: PlaceholderLocationProvider): LocationProvider

    @Binds
    @Singleton
    abstract fun bindAppStartStateRepository(
        impl: AuthAppStartStateRepository,
    ): AppStartStateRepository
}
