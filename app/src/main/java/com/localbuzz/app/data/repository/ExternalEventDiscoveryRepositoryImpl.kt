package com.localbuzz.app.data.repository

import com.google.firebase.functions.FirebaseFunctions
import com.localbuzz.app.core.common.DispatcherProvider
import com.localbuzz.app.core.firebase.FirebaseAvailability
import com.localbuzz.app.data.datasource.eventdiscovery.parseDiscoverExternalEventsResponse
import com.localbuzz.app.data.datasource.eventdiscovery.toCallablePayload
import com.localbuzz.app.data.datasource.functions.functionsCall
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchRequest
import com.localbuzz.app.domain.usecase.trips.discovery.EventDiscoverySearchResult
import dagger.Lazy
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

/**
 * Calls the trusted `discoverExternalEvents` callable — reuses the same
 * `functionsCall`/`FirebaseAvailability` guard [EngagementRepositoryImpl]
 * already established for Cloud Functions calls (bails out to
 * [com.localbuzz.app.domain.error.DomainError.BackendUnavailable] before
 * ever touching Firebase if it isn't configured, runs on
 * [DispatcherProvider.io], maps every SDK exception through the existing
 * `FirebaseErrorMapper`).
 */
class ExternalEventDiscoveryRepositoryImpl @Inject constructor(
    private val firebaseAvailability: FirebaseAvailability,
    private val functionsLazy: Lazy<FirebaseFunctions>,
    private val dispatcherProvider: DispatcherProvider,
) : ExternalEventDiscoveryRepository {

    override suspend fun searchEvents(request: EventDiscoverySearchRequest): DomainResult<EventDiscoverySearchResult> =
        functionsCall(firebaseAvailability, dispatcherProvider) {
            val result = functionsLazy.get()
                .getHttpsCallable("discoverExternalEvents")
                .call(request.toCallablePayload())
                .await()
            parseDiscoverExternalEventsResponse(result.data)
        }
}
