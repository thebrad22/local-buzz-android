package com.localbuzz.app.di

import com.localbuzz.app.data.local.AndroidHomeLocationStore
import com.localbuzz.app.data.local.AndroidOnboardingDraftStore
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.data.local.OnboardingDraftStore
import com.localbuzz.app.data.repository.AndroidGeocoderRepository
import com.localbuzz.app.data.repository.AndroidLocationRepository
import com.localbuzz.app.data.repository.AppConfigRepositoryImpl
import com.localbuzz.app.data.repository.BlockRepositoryImpl
import com.localbuzz.app.data.repository.BusinessRepositoryImpl
import com.localbuzz.app.data.repository.BuzzRepositoryImpl
import com.localbuzz.app.data.repository.EngagementRepositoryImpl
import com.localbuzz.app.data.repository.EntitlementMirrorRepositoryImpl
import com.localbuzz.app.data.repository.EventRepositoryImpl
import com.localbuzz.app.data.repository.FcmTokenRepositoryImpl
import com.localbuzz.app.data.repository.FirebaseProfileImageRepositoryImpl
import com.localbuzz.app.data.repository.NotificationRepositoryImpl
import com.localbuzz.app.data.repository.PublicProfileRepositoryImpl
import com.localbuzz.app.data.repository.ReportRepositoryImpl
import com.localbuzz.app.data.repository.SavedItemRepositoryImpl
import com.localbuzz.app.data.repository.SpecialRepositoryImpl
import com.localbuzz.app.data.repository.TripRepositoryImpl
import com.localbuzz.app.data.repository.UserRepositoryImpl
import com.localbuzz.app.domain.repository.AppConfigRepository
import com.localbuzz.app.domain.repository.BlockRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.BuzzRepository
import com.localbuzz.app.domain.repository.EngagementRepository
import com.localbuzz.app.domain.repository.EntitlementMirrorRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.FcmTokenRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.NotificationRepository
import com.localbuzz.app.domain.repository.ProfileImageRepository
import com.localbuzz.app.domain.repository.PublicProfileRepository
import com.localbuzz.app.domain.repository.ReportRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import com.localbuzz.app.domain.repository.TripRepository
import com.localbuzz.app.domain.repository.UserRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Firestore-backed repositories from the Chunk 3 data model — see `DATA_MODEL.md`. */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindUserRepository(impl: UserRepositoryImpl): UserRepository

    @Binds
    @Singleton
    abstract fun bindPublicProfileRepository(impl: PublicProfileRepositoryImpl): PublicProfileRepository

    @Binds
    @Singleton
    abstract fun bindBusinessRepository(impl: BusinessRepositoryImpl): BusinessRepository

    @Binds
    @Singleton
    abstract fun bindEventRepository(impl: EventRepositoryImpl): EventRepository

    @Binds
    @Singleton
    abstract fun bindSpecialRepository(impl: SpecialRepositoryImpl): SpecialRepository

    @Binds
    @Singleton
    abstract fun bindSavedItemRepository(impl: SavedItemRepositoryImpl): SavedItemRepository

    @Binds
    @Singleton
    abstract fun bindBuzzRepository(impl: BuzzRepositoryImpl): BuzzRepository

    @Binds
    @Singleton
    abstract fun bindTripRepository(impl: TripRepositoryImpl): TripRepository

    @Binds
    @Singleton
    abstract fun bindEntitlementMirrorRepository(impl: EntitlementMirrorRepositoryImpl): EntitlementMirrorRepository

    @Binds
    @Singleton
    abstract fun bindReportRepository(impl: ReportRepositoryImpl): ReportRepository

    @Binds
    @Singleton
    abstract fun bindBlockRepository(impl: BlockRepositoryImpl): BlockRepository

    @Binds
    @Singleton
    abstract fun bindNotificationRepository(impl: NotificationRepositoryImpl): NotificationRepository

    @Binds
    @Singleton
    abstract fun bindFcmTokenRepository(impl: FcmTokenRepositoryImpl): FcmTokenRepository

    @Binds
    @Singleton
    abstract fun bindAppConfigRepository(impl: AppConfigRepositoryImpl): AppConfigRepository

    @Binds
    @Singleton
    abstract fun bindLocationRepository(impl: AndroidLocationRepository): LocationRepository

    @Binds
    @Singleton
    abstract fun bindGeocodingRepository(impl: AndroidGeocoderRepository): GeocodingRepository

    @Binds
    @Singleton
    abstract fun bindProfileImageRepository(impl: FirebaseProfileImageRepositoryImpl): ProfileImageRepository

    @Binds
    @Singleton
    abstract fun bindOnboardingDraftStore(impl: AndroidOnboardingDraftStore): OnboardingDraftStore

    @Binds
    @Singleton
    abstract fun bindHomeLocationStore(impl: AndroidHomeLocationStore): HomeLocationStore

    @Binds
    @Singleton
    abstract fun bindEngagementRepository(impl: EngagementRepositoryImpl): EngagementRepository
}
