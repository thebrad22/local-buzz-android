package com.localbuzz.app.data.datasource.businessdiscovery.gemini.di

import com.localbuzz.app.BuildConfig
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.BusinessExtractionProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiBusinessExtractionProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GeminiGroundedBusinessSearchProvider
import com.localbuzz.app.data.datasource.businessdiscovery.gemini.GroundedBusinessSearchProvider
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/** Empty string when no `GEMINI_API_KEY` is set in `local.properties` —
 * never a fake/placeholder key, same reasoning as [com.localbuzz.app.core.billing.revenuecat.di.RevenueCatPublicApiKey].
 * Injected rather than read as `BuildConfig.*` directly so the real
 * providers are unit-testable with a fake key. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class GeminiApiKey

@Module
@InstallIn(SingletonComponent::class)
abstract class BusinessDiscoveryGeminiModule {

    @Binds
    abstract fun bindGroundedBusinessSearchProvider(impl: GeminiGroundedBusinessSearchProvider): GroundedBusinessSearchProvider

    @Binds
    abstract fun bindBusinessExtractionProvider(impl: GeminiBusinessExtractionProvider): BusinessExtractionProvider

    companion object {
        @Provides
        @GeminiApiKey
        fun provideGeminiApiKey(): String = BuildConfig.GEMINI_API_KEY

        /** 45s call/read/write timeouts -- the ported TypeScript providers' 15s
         * `REQUEST_TIMEOUT_MS` only ever ran server-side (fast Google-internal
         * network to the Gemini API); this call runs directly from the device,
         * where grounded search routinely takes longer than 15s. `readTimeout`
         * matters as much as `callTimeout` here: it governs how long OkHttp waits
         * between response chunks (default 10s), and Gemini can go quiet for a
         * while producing the first output token during a grounded search --
         * without raising this too, calls timed out waiting on response headers
         * well before hitting the 45s call deadline. */
        @Provides
        @Singleton
        fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .callTimeout(45, TimeUnit.SECONDS)
            .connectTimeout(45, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }
}
