package com.localbuzz.app.data.datasource.notifications

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt bindings for this chunk's own `data/datasource/notifications/`
 * interfaces — kept in a small module scoped to this package (mirroring
 * `data/datasource/explore/ExploreDataSourceModule.kt`'s precedent) rather
 * than added to `di/AppModule.kt`/`di/RepositoryModule.kt`, both of which are
 * out of this chunk's file-ownership boundary.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class NotificationsDataModule {
    @Binds
    @Singleton
    abstract fun bindDeviceIdentifierStore(impl: AndroidDeviceIdentifierStore): DeviceIdentifierStore

    @Binds
    @Singleton
    abstract fun bindNotificationPreferencesDataSource(
        impl: FirestoreNotificationPreferencesDataSource,
    ): NotificationPreferencesDataSource

    @Binds
    @Singleton
    abstract fun bindPendingNotificationDeepLinkStore(
        impl: AndroidPendingNotificationDeepLinkStore,
    ): PendingNotificationDeepLinkStore
}
