package com.localbuzz.app.feature.business.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.error.getOrNull
import com.localbuzz.app.domain.model.EventStatus
import com.localbuzz.app.domain.model.SpecialStatus
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MyBusinessesViewModel @Inject constructor(
    private val businessManagementRepository: BusinessManagementRepository,
    private val businessRepository: BusinessRepository,
    private val authRepository: AuthRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyBusinessesUiState())
    val uiState: StateFlow<MyBusinessesUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun onAction(action: MyBusinessesAction) {
        when (action) {
            MyBusinessesAction.Retry -> load()
            MyBusinessesAction.RegisterBusiness -> Unit
            is MyBusinessesAction.ManageBusiness -> Unit
        }
    }

    private fun load() {
        val uid = authRepository.currentUser()?.uid
        if (uid == null) {
            _uiState.update { it.copy(isLoading = false, businesses = emptyList()) }
            return
        }
        _uiState.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            when (val result = businessManagementRepository.getMyBusinesses(uid)) {
                is DomainResult.Success -> {
                    val summaries = loadSummaries(result.value, uid)
                    _uiState.update { it.copy(isLoading = false, businesses = summaries, error = null) }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoading = false, error = result.error) }
            }
        }
    }

    private suspend fun loadSummaries(
        businesses: List<com.localbuzz.app.domain.model.Business>,
        uid: String,
    ): List<BusinessSummary> = kotlinx.coroutines.coroutineScope {
        businesses.map { business ->
            async {
                val activeEvents = businessRepository.getActiveEventsForBusiness(business.id).getOrNull().orEmpty().size
                val activeSpecials = businessRepository.getActiveSpecialsForBusiness(business.id).getOrNull().orEmpty().size
                val draftEvents = businessManagementRepository.getEventsForBusiness(business.id, setOf(EventStatus.DRAFT)).getOrNull().orEmpty().size
                val draftSpecials = businessManagementRepository.getSpecialsForBusiness(business.id, setOf(SpecialStatus.DRAFT)).getOrNull().orEmpty().size
                BusinessSummary(
                    business = business,
                    role = if (business.ownerUid == uid) BusinessRole.OWNER else BusinessRole.MANAGER,
                    activeContentCount = activeEvents + activeSpecials,
                    draftContentCount = draftEvents + draftSpecials,
                )
            }
        }.awaitAll()
    }
}
