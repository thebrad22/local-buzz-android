package com.localbuzz.app.feature.business.register

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

private val Context.businessRegistrationPointerDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "business_registration_pointer",
)

/** Which in-progress registration draft (its Firestore `businessId`) and which
 * step a `uid` last left off on. Every registration step writes straight
 * through to the real `businesses/{businessId}` draft document (see
 * `RegisterBusinessViewModel`), so this store only needs to remember a
 * pointer to that document — not a full field-by-field mirror — to survive
 * process death and resume exactly where the user left off. */
data class BusinessRegistrationPointer(val businessId: String, val step: Int)

interface BusinessRegistrationPointerStore {
    suspend fun save(uid: String, businessId: String, step: Int)
    suspend fun load(uid: String): BusinessRegistrationPointer?
    suspend fun clear(uid: String)
}

@Singleton
class AndroidBusinessRegistrationPointerStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BusinessRegistrationPointerStore {

    override suspend fun save(uid: String, businessId: String, step: Int) {
        context.businessRegistrationPointerDataStore.edit { prefs ->
            prefs[businessIdKey(uid)] = businessId
            prefs[stepKey(uid)] = step
        }
    }

    override suspend fun load(uid: String): BusinessRegistrationPointer? {
        val prefs = context.businessRegistrationPointerDataStore.data.first()
        val businessId = prefs[businessIdKey(uid)] ?: return null
        val step = prefs[stepKey(uid)] ?: 0
        return BusinessRegistrationPointer(businessId, step)
    }

    override suspend fun clear(uid: String) {
        context.businessRegistrationPointerDataStore.edit { prefs ->
            prefs.remove(businessIdKey(uid))
            prefs.remove(stepKey(uid))
        }
    }

    private fun businessIdKey(uid: String) = stringPreferencesKey("business_id_$uid")
    private fun stepKey(uid: String) = intPreferencesKey("step_$uid")
}
