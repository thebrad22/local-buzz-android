package com.localbuzz.app.core.firebase

import com.google.firebase.Firebase
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.analytics
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.crashlytics.crashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.functions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.messaging
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.remoteConfig
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import com.localbuzz.app.data.repository.FirebaseAuthRepositoryImpl
import com.localbuzz.app.domain.repository.AuthRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Every Firebase-service accessor and Firebase-backed binding lives here,
 * separate from the generic [com.localbuzz.app.di.AppModule]. Every
 * `@Provides` below is only actually invoked the first time something
 * injects it (Dagger/Hilt bindings are lazy by default) — call sites that
 * need to stay safe when Firebase isn't configured inject `dagger.Lazy<T>`
 * and check [FirebaseAvailability.isConfigured] before calling `.get()`
 * (see [FirebaseHealthRepositoryImpl] for the pattern).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class FirebaseModule {

    @Binds
    @Singleton
    abstract fun bindFirebaseAvailability(impl: DefaultFirebaseAvailability): FirebaseAvailability

    @Binds
    @Singleton
    abstract fun bindFirebaseHealthRepository(impl: FirebaseHealthRepositoryImpl): FirebaseHealthRepository

    @Binds
    @Singleton
    abstract fun bindAuthRepository(impl: FirebaseAuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindRemoteConfigRepository(impl: DefaultRemoteConfigRepository): RemoteConfigRepository

    @Binds
    @Singleton
    abstract fun bindAnalyticsLogger(impl: DefaultAnalyticsLogger): AnalyticsLogger

    @Binds
    @Singleton
    abstract fun bindCrashReporter(impl: DefaultCrashReporter): CrashReporter

    @Binds
    @Singleton
    abstract fun bindFcmDeviceTokenProvider(impl: PlaceholderFcmDeviceTokenProvider): FcmDeviceTokenProvider

    @Binds
    @Singleton
    abstract fun bindNotificationRouter(impl: DefaultNotificationRouter): NotificationRouter

    companion object {
        @Provides
        @Singleton
        fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

        @Provides
        @Singleton
        fun provideFirebaseFirestore(): FirebaseFirestore = Firebase.firestore

        @Provides
        @Singleton
        fun provideFirebaseFunctions(): FirebaseFunctions = Firebase.functions

        @Provides
        @Singleton
        fun provideFirebaseStorage(): FirebaseStorage = Firebase.storage

        @Provides
        @Singleton
        fun provideFirebaseMessaging(): FirebaseMessaging = Firebase.messaging

        @Provides
        @Singleton
        fun provideFirebaseAnalytics(): FirebaseAnalytics = Firebase.analytics

        @Provides
        @Singleton
        fun provideFirebaseCrashlytics(): FirebaseCrashlytics = Firebase.crashlytics

        @Provides
        @Singleton
        fun provideFirebaseRemoteConfig(): FirebaseRemoteConfig = Firebase.remoteConfig
    }
}
