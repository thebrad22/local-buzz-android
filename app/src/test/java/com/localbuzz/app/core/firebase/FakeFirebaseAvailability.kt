package com.localbuzz.app.core.firebase

/** Shared test fixture for the core/firebase test suite. */
class FakeFirebaseAvailability(override val isConfigured: Boolean) : FirebaseAvailability {
    override fun isInitialized(): Boolean = isConfigured
}
