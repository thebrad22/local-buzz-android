package com.localbuzz.app.feature.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.core.location.GeoDistance
import com.localbuzz.app.data.local.HomeLocationStore
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.Event
import com.localbuzz.app.domain.model.SavedItem
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.domain.model.Special
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.EventRepository
import com.localbuzz.app.domain.repository.SavedItemRepository
import com.localbuzz.app.domain.repository.SpecialRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Resolves every saved [SavedItem] into a real entity (`SavedEntry`) so the
 * list can render cards instead of bare references — a small, bounded
 * fan-out per saved-list change (saved lists are never expected to be
 * large), not a paginated query. Owns its `uid` at construction the same
 * way `HomeViewModel` does, which is what makes "no previous user's saved
 * content after sign-out" hold: this screen's route creates a *fresh*
 * ViewModel instance every time it's navigated to, so a sign-out/sign-in
 * between visits never reuses a stale instance (`DETAIL_SCREENS.md`).
 */
@HiltViewModel
class SavedViewModel @Inject constructor(
    private val savedItemRepository: SavedItemRepository,
    private val eventRepository: EventRepository,
    private val specialRepository: SpecialRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
    private val homeLocationStore: HomeLocationStore,
) : ViewModel() {

    private val uid: String? = authRepository.currentUser()?.uid

    private val _uiState = MutableStateFlow(SavedUiState())
    val uiState: StateFlow<SavedUiState> = _uiState.asStateFlow()

    private var subscriptionJob: Job? = null

    init {
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, errorMessage = "Sign in to see your saved items.") }
        } else {
            subscribe(uid)
        }
    }

    private fun subscribe(currentUid: String) {
        subscriptionJob?.cancel()
        subscriptionJob = viewModelScope.launch {
            savedItemRepository.observeSavedItems(currentUid).collect { result ->
                when (result) {
                    is DomainResult.Success -> resolveAndApply(result.value)
                    is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, errorMessage = "Couldn't load your saved items.") }
                }
            }
        }
    }

    fun onAction(action: SavedUiAction) {
        when (action) {
            is SavedUiAction.SelectTab -> _uiState.update { it.copy(selectedTab = action.tab) }
            is SavedUiAction.ChangeEventSort -> _uiState.update { it.copy(eventSort = action.sort, events = sortEvents(it.events, action.sort)) }
            is SavedUiAction.ChangeSpecialSort -> _uiState.update { it.copy(specialSort = action.sort, specials = sortSpecials(it.specials, action.sort)) }
            is SavedUiAction.ChangeBusinessSort -> _uiState.update { it.copy(businesses = sortBusinesses(it.businesses, action.sort), businessSort = action.sort) }
            is SavedUiAction.Unsave -> unsave(action.entry)
            SavedUiAction.Retry -> uid?.let { subscribe(it) }
            SavedUiAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private suspend fun resolveAndApply(items: List<SavedItem>) {
        _uiState.update { it.copy(isLoading = true) }
        val center = homeLocationStore.loadActiveLocation()?.geo
        val entries = coroutineScope {
            items.map { item ->
                async {
                    when (item.entityType) {
                        SavedItemEntityType.EVENT -> when (val result = eventRepository.getEvent(item.entityId)) {
                            is DomainResult.Success -> SavedEntry.EventEntry(item, result.value, result.value.geo?.let { g -> center?.let { c -> GeoDistance.haversineDistanceMiles(c.latitude, c.longitude, g.latitude, g.longitude) } })
                            is DomainResult.Failure -> SavedEntry.Unavailable(item)
                        }
                        SavedItemEntityType.SPECIAL -> when (val result = specialRepository.getSpecial(item.entityId)) {
                            is DomainResult.Success -> {
                                val businessName = (businessRepository.getBusiness(result.value.businessId) as? DomainResult.Success)?.value?.name
                                SavedEntry.SpecialEntry(item, result.value, businessName, result.value.geo?.let { g -> center?.let { c -> GeoDistance.haversineDistanceMiles(c.latitude, c.longitude, g.latitude, g.longitude) } })
                            }
                            is DomainResult.Failure -> SavedEntry.Unavailable(item)
                        }
                        SavedItemEntityType.BUSINESS -> when (val result = businessRepository.getBusiness(item.entityId)) {
                            is DomainResult.Success -> SavedEntry.BusinessEntry(item, result.value, result.value.geo?.let { g -> center?.let { c -> GeoDistance.haversineDistanceMiles(c.latitude, c.longitude, g.latitude, g.longitude) } })
                            is DomainResult.Failure -> SavedEntry.Unavailable(item)
                        }
                        SavedItemEntityType.UNKNOWN -> SavedEntry.Unavailable(item)
                    }
                }
            }.map { it.await() }
        }

        val events = sortEvents(entries.filter { it.savedItem.entityType == SavedItemEntityType.EVENT }, uiState.value.eventSort)
        val specials = sortSpecials(entries.filter { it.savedItem.entityType == SavedItemEntityType.SPECIAL }, uiState.value.specialSort)
        val businesses = sortBusinesses(entries.filter { it.savedItem.entityType == SavedItemEntityType.BUSINESS }, uiState.value.businessSort)
        _uiState.update { it.copy(isLoading = false, events = events, specials = specials, businesses = businesses, errorMessage = null) }
    }

    private fun sortEvents(entries: List<SavedEntry>, sort: EventSortOption): List<SavedEntry> = when (sort) {
        EventSortOption.SOONEST -> entries.sortedBy { (it as? SavedEntry.EventEntry)?.event?.startAt ?: java.time.Instant.MAX }
        EventSortOption.RECENTLY_SAVED -> entries.sortedByDescending { it.savedItem.createdAt ?: java.time.Instant.MIN }
        EventSortOption.NEAREST -> entries.sortedBy { (it as? SavedEntry.EventEntry)?.distanceMiles ?: Double.MAX_VALUE }
    }

    private fun sortSpecials(entries: List<SavedEntry>, sort: SpecialSortOption): List<SavedEntry> = when (sort) {
        SpecialSortOption.EXPIRING_SOON -> entries.sortedBy { (it as? SavedEntry.SpecialEntry)?.special?.expiresAt ?: java.time.Instant.MAX }
        SpecialSortOption.RECENTLY_SAVED -> entries.sortedByDescending { it.savedItem.createdAt ?: java.time.Instant.MIN }
        SpecialSortOption.NEAREST -> entries.sortedBy { (it as? SavedEntry.SpecialEntry)?.distanceMiles ?: Double.MAX_VALUE }
    }

    private fun sortBusinesses(entries: List<SavedEntry>, sort: BusinessSortOption): List<SavedEntry> = when (sort) {
        BusinessSortOption.RECENTLY_SAVED -> entries.sortedByDescending { it.savedItem.createdAt ?: java.time.Instant.MIN }
        BusinessSortOption.NEAREST -> entries.sortedBy { (it as? SavedEntry.BusinessEntry)?.distanceMiles ?: Double.MAX_VALUE }
        BusinessSortOption.NAME -> entries.sortedBy { (it as? SavedEntry.BusinessEntry)?.business?.name ?: "" }
    }

    private fun unsave(entry: SavedEntry) {
        val currentUid = uid ?: return
        val id = entry.savedItem.id
        if (id in uiState.value.pendingUnsaveIds) return
        _uiState.update { it.copy(pendingUnsaveIds = it.pendingUnsaveIds + id) }
        viewModelScope.launch {
            val result = savedItemRepository.unsaveItem(currentUid, entry.savedItem.entityType, entry.savedItem.entityId)
            _uiState.update { current ->
                val cleared = current.copy(pendingUnsaveIds = current.pendingUnsaveIds - id)
                when (result) {
                    is DomainResult.Success -> cleared.copy(
                        events = cleared.events.filterNot { it.savedItem.id == id },
                        specials = cleared.specials.filterNot { it.savedItem.id == id },
                        businesses = cleared.businesses.filterNot { it.savedItem.id == id },
                    )
                    is DomainResult.Failure -> cleared.copy(transientMessage = "Couldn't remove — try again.")
                }
            }
        }
    }
}
