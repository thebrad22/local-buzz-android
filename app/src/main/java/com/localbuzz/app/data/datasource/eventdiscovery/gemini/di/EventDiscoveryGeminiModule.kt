package com.localbuzz.app.data.datasource.eventdiscovery.gemini.di

import com.localbuzz.app.data.datasource.eventdiscovery.gemini.EventExtractionProvider
import com.localbuzz.app.data.datasource.eventdiscovery.gemini.GeminiEventExtractionProvider
import com.localbuzz.app.data.datasource.eventdiscovery.gemini.GeminiGroundedEventSearchProvider
import com.localbuzz.app.data.datasource.eventdiscovery.gemini.GroundedEventSearchProvider
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Bindings only -- the `@GeminiApiKey` string and shared `OkHttpClient` are
 * already provided by `BusinessDiscoveryGeminiModule` and reused here as-is. */
@Module
@InstallIn(SingletonComponent::class)
abstract class EventDiscoveryGeminiModule {

    @Binds
    abstract fun bindGroundedEventSearchProvider(impl: GeminiGroundedEventSearchProvider): GroundedEventSearchProvider

    @Binds
    abstract fun bindEventExtractionProvider(impl: GeminiEventExtractionProvider): EventExtractionProvider
}
