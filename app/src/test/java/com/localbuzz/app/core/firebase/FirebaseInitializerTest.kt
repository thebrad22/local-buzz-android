package com.localbuzz.app.core.firebase

import com.google.common.truth.Truth.assertThat
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.storage.FirebaseStorage
import dagger.Lazy
import org.junit.Test

class FirebaseInitializerTest {

    @Test
    fun `reports NotConfigured and never touches any Firebase SDK when google-services_json is absent`() {
        val initializer = FirebaseInitializer(
            firebaseAvailability = FakeFirebaseAvailability(isConfigured = false),
            authLazy = Lazy<FirebaseAuth> { error("must not be called when not configured") },
            firestoreLazy = Lazy<FirebaseFirestore> { error("must not be called when not configured") },
            functionsLazy = Lazy<FirebaseFunctions> { error("must not be called when not configured") },
            storageLazy = Lazy<FirebaseStorage> { error("must not be called when not configured") },
        )

        assertThat(initializer.state.value).isEqualTo(FirebaseAvailabilityState.NotConfigured)

        initializer.initialize()

        assertThat(initializer.state.value).isEqualTo(FirebaseAvailabilityState.NotConfigured)
    }
}
