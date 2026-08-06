package com.localbuzz.app.feature.business.register

import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.localbuzz.app.data.repository.BusinessManagementRepository
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.Address
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.DayHours
import com.localbuzz.app.domain.model.OpeningInterval
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BusinessRepository
import com.localbuzz.app.domain.repository.GeocodingRepository
import com.localbuzz.app.domain.usecase.business.BusinessCategory
import com.localbuzz.app.domain.usecase.business.BusinessHoursValidation
import com.localbuzz.app.domain.usecase.business.BusinessProfileValidation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Nav argument key for [BusinessManagementRoutes.RegisterBusiness.prefillBusinessId] --
 * read as a plain [SavedStateHandle] entry (rather than `toRoute<>()`) so this
 * ViewModel — and its tests — don't need a real `NavBackStackEntry`-populated
 * handle, matching the simpler-arg pattern already used elsewhere in this
 * codebase (e.g. `EditTripViewModel`) for a single nullable String argument. */
const val PREFILL_BUSINESS_ID_ARG = "prefillBusinessId"

@HiltViewModel
class RegisterBusinessViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val businessManagementRepository: BusinessManagementRepository,
    private val businessRepository: BusinessRepository,
    private val geocodingRepository: GeocodingRepository,
    private val authRepository: AuthRepository,
    private val pointerStore: BusinessRegistrationPointerStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterBusinessUiState())
    val uiState: StateFlow<RegisterBusinessUiState> = _uiState.asStateFlow()

    private val uid: String? = authRepository.currentUser()?.uid

    /** Non-null when reached via a "Claim this business" CTA
     * (`BUSINESS_DISCOVERY.md`) rather than Account -> My Businesses ->
     * Register — routes identity/first-save through [loadPrefillBusiness]/
     * `claimBusiness` instead of [resumeDraftIfAny]/`createBusiness`. */
    private val prefillBusinessId: String? = savedStateHandle.get<String>(PREFILL_BUSINESS_ID_ARG)

    init {
        if (prefillBusinessId != null) loadPrefillBusiness(prefillBusinessId) else resumeDraftIfAny()
    }

    fun onAction(action: RegisterBusinessAction) {
        when (action) {
            is RegisterBusinessAction.NameChanged -> _uiState.update { it.copy(name = action.value) }
            is RegisterBusinessAction.CategorySelected -> _uiState.update { it.copy(category = action.value) }
            is RegisterBusinessAction.DescriptionChanged -> _uiState.update { it.copy(description = action.value) }
            is RegisterBusinessAction.EmailChanged -> _uiState.update { it.copy(email = action.value) }
            is RegisterBusinessAction.PhoneChanged -> _uiState.update { it.copy(phone = action.value) }
            is RegisterBusinessAction.WebsiteChanged -> _uiState.update { it.copy(websiteUrl = action.value) }
            is RegisterBusinessAction.SocialLinkChanged -> _uiState.update { it.copy(socialLinks = it.socialLinks.with(action.platform, action.value)) }
            is RegisterBusinessAction.AddressLine1Changed -> _uiState.update { it.copy(addressLine1 = action.value) }
            is RegisterBusinessAction.AddressLine2Changed -> _uiState.update { it.copy(addressLine2 = action.value) }
            is RegisterBusinessAction.CityChanged -> _uiState.update { it.copy(city = action.value) }
            is RegisterBusinessAction.StateChanged -> _uiState.update { it.copy(state = action.value) }
            is RegisterBusinessAction.PostalCodeChanged -> _uiState.update { it.copy(postalCode = action.value) }
            is RegisterBusinessAction.CountryChanged -> _uiState.update { it.copy(country = action.value) }
            is RegisterBusinessAction.ToggleDayClosed -> toggleDayClosed(action.day)
            is RegisterBusinessAction.AddInterval -> addInterval(action.day)
            is RegisterBusinessAction.UpdateInterval -> updateInterval(action.day, action.index, action.opensAt, action.closesAt)
            is RegisterBusinessAction.RemoveInterval -> removeInterval(action.day, action.index)
            is RegisterBusinessAction.CopyToOtherDays -> copyToOtherDays(action.sourceDay, action.targetDays)
            is RegisterBusinessAction.LogoSelected -> uploadLogo(action.localUri)
            RegisterBusinessAction.RemoveLogo -> removeLogo()
            RegisterBusinessAction.RetryLogoUpload -> _uiState.value.logoLocalUri?.let { uploadLogo(it) }
            is RegisterBusinessAction.CoverSelected -> uploadCover(action.localUri)
            RegisterBusinessAction.RemoveCover -> removeCover()
            RegisterBusinessAction.RetryCoverUpload -> _uiState.value.coverLocalUri?.let { uploadCover(it) }
            RegisterBusinessAction.NextStep -> onNextStep()
            RegisterBusinessAction.PreviousStep -> _uiState.update { it.copy(step = (it.step - 1).coerceAtLeast(0), stepErrors = emptyList()) }
            is RegisterBusinessAction.EditStep -> _uiState.update { it.copy(step = action.step, stepErrors = emptyList()) }
            RegisterBusinessAction.SaveDraftAndExit -> saveCurrentStep(advance = false, thenFinish = true)
            RegisterBusinessAction.Submit -> submit()
            RegisterBusinessAction.TransientMessageShown -> _uiState.update { it.copy(transientMessage = null) }
        }
    }

    private fun resumeDraftIfAny() {
        val currentUid = uid
        if (currentUid == null) {
            _uiState.update { it.copy(isLoadingDraft = false) }
            return
        }
        viewModelScope.launch {
            val pointer = pointerStore.load(currentUid)
            if (pointer == null) {
                _uiState.update { it.copy(isLoadingDraft = false) }
                return@launch
            }
            when (val result = businessRepository.getBusiness(pointer.businessId)) {
                is DomainResult.Success -> {
                    val business = result.value
                    _uiState.update {
                        it.copy(
                            isLoadingDraft = false,
                            step = pointer.step,
                            businessId = business.id,
                            name = business.name,
                            category = BusinessCategory.fromValue(business.category),
                            description = business.description.orEmpty(),
                            email = business.email.orEmpty(),
                            phone = business.phone.orEmpty(),
                            websiteUrl = business.websiteUrl.orEmpty(),
                            socialLinks = business.socialLinks,
                            addressLine1 = business.address?.line1.orEmpty(),
                            addressLine2 = business.address?.line2.orEmpty(),
                            city = business.address?.city.orEmpty(),
                            state = business.address?.state.orEmpty(),
                            postalCode = business.address?.postalCode.orEmpty(),
                            country = business.address?.country.orEmpty(),
                            geo = business.geo,
                            geohash = business.geohash,
                            timezone = business.timezone,
                            weeklyHours = business.hours?.weekly ?: BusinessHoursValidation.emptyWeek(),
                            logoRemoteUrl = business.logoUrl,
                            coverRemoteUrl = business.coverImageUrl,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update { it.copy(isLoadingDraft = false) }
            }
        }
    }

    /** Loads a `BusinessStatus.UNCLAIMED` business directly by id (no
     * per-user draft-pointer lookup — an unclaimed business isn't this
     * user's draft, it's a shared, publicly-readable discovery) and
     * pre-populates every step's fields, reusing exactly the same
     * population logic [resumeDraftIfAny] uses for its own draft-resume
     * case. Leaves [RegisterBusinessUiState.businessId] `null` until the
     * identity step's first save actually claims it. */
    private fun loadPrefillBusiness(businessId: String) {
        viewModelScope.launch {
            when (val result = businessRepository.getBusiness(businessId)) {
                is DomainResult.Success -> {
                    val business = result.value
                    _uiState.update {
                        it.copy(
                            isLoadingDraft = false,
                            pendingClaimBusinessId = businessId,
                            name = business.name,
                            category = BusinessCategory.fromValue(business.category),
                            description = business.description.orEmpty(),
                            email = business.email.orEmpty(),
                            phone = business.phone.orEmpty(),
                            websiteUrl = business.websiteUrl.orEmpty(),
                            socialLinks = business.socialLinks,
                            addressLine1 = business.address?.line1.orEmpty(),
                            addressLine2 = business.address?.line2.orEmpty(),
                            city = business.address?.city.orEmpty(),
                            state = business.address?.state.orEmpty(),
                            postalCode = business.address?.postalCode.orEmpty(),
                            country = business.address?.country.orEmpty(),
                            geo = business.geo,
                            geohash = business.geohash,
                            timezone = business.timezone,
                            weeklyHours = business.hours?.weekly ?: BusinessHoursValidation.emptyWeek(),
                            logoRemoteUrl = business.logoUrl,
                            coverRemoteUrl = business.coverImageUrl,
                        )
                    }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isLoadingDraft = false, transientMessage = "Couldn't load this business — try again.")
                }
            }
        }
    }

    private fun onNextStep() {
        val state = _uiState.value
        val errors = validateStep(state.step)
        if (errors.isNotEmpty()) {
            _uiState.update { it.copy(stepErrors = errors) }
            return
        }
        saveCurrentStep(advance = true, thenFinish = false)
    }

    private fun validateStep(step: Int): List<String> {
        val state = _uiState.value
        return when (step) {
            RegisterBusinessUiState.STEP_IDENTITY -> listOfNotNull(
                BusinessProfileValidation.validateName(state.name),
                BusinessProfileValidation.validateCategory(state.category?.value),
                BusinessProfileValidation.validateDescription(state.description.ifBlank { null }),
            )
            RegisterBusinessUiState.STEP_CONTACT -> listOfNotNull(
                BusinessProfileValidation.validateEmail(state.email.ifBlank { null }),
                BusinessProfileValidation.validatePhone(state.phone.ifBlank { null }),
                BusinessProfileValidation.validateUrl(state.websiteUrl.ifBlank { null }, "Website"),
            )
            RegisterBusinessUiState.STEP_LOCATION -> BusinessProfileValidation.validateAddress(
                Address(state.addressLine1, state.addressLine2.ifBlank { null }, state.city, state.state, state.postalCode, state.country),
            )
            RegisterBusinessUiState.STEP_HOURS -> BusinessHoursValidation.validate(
                BusinessHours(state.timezone ?: "UTC", state.weeklyHours),
            ).values.flatten()
            else -> emptyList()
        }
    }

    private fun saveCurrentStep(advance: Boolean, thenFinish: Boolean) {
        val currentUid = uid ?: return
        val state = _uiState.value
        _uiState.update { it.copy(isSavingStep = true, stepErrors = emptyList()) }

        viewModelScope.launch {
            val result = when (state.step) {
                RegisterBusinessUiState.STEP_IDENTITY -> saveIdentity(currentUid, state)
                RegisterBusinessUiState.STEP_CONTACT -> saveContact(state)
                RegisterBusinessUiState.STEP_LOCATION -> saveLocation(state)
                RegisterBusinessUiState.STEP_HOURS -> saveHours(state)
                else -> DomainResult.Success(Unit)
            }
            when (result) {
                is DomainResult.Success -> {
                    val nextStep = if (advance) (state.step + 1).coerceAtMost(RegisterBusinessUiState.STEP_COUNT - 1) else state.step
                    val businessId = _uiState.value.businessId
                    if (businessId != null) pointerStore.save(currentUid, businessId, nextStep)
                    _uiState.update { it.copy(isSavingStep = false, step = nextStep) }
                    if (thenFinish) _uiState.update { it.copy(didSubmit = true) }
                }
                is DomainResult.Failure -> _uiState.update {
                    it.copy(isSavingStep = false, transientMessage = "Couldn't save — try again.")
                }
            }
        }
    }

    private suspend fun saveIdentity(currentUid: String, state: RegisterBusinessUiState): DomainResult<Unit> {
        val category = state.category?.value ?: return DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.Validation("Choose a category."))
        val existingId = state.businessId
        if (existingId == null) {
            val claimId = state.pendingClaimBusinessId
            if (claimId != null) {
                // "Claim this business" flow (`BUSINESS_DISCOVERY.md`): the
                // doc already exists (unclaimed) -- transfer ownership
                // instead of creating a duplicate, then apply this step's
                // fields via the normal profile/location update path (same
                // as any already-existing business below).
                when (val claimed = businessRepository.claimBusiness(claimId, currentUid)) {
                    is DomainResult.Success -> _uiState.update { it.copy(businessId = claimId, pendingClaimBusinessId = null) }
                    is DomainResult.Failure -> return claimed
                }
                val profileResult = businessManagementRepository.updateBusinessProfile(claimId, name = state.name.trim(), description = state.description.trim().ifBlank { null })
                if (profileResult is DomainResult.Failure) return profileResult
                return businessManagementRepository.updateBusinessLocation(claimId, category = category)
            }
            return when (
                val created = businessManagementRepository.registerBusiness(
                    ownerUid = currentUid, name = state.name.trim(), category = category,
                    description = state.description.trim().ifBlank { null }, email = null, phone = null,
                    websiteUrl = null, socialLinks = SocialLinks(), address = null, geo = null,
                    geohash = null, city = null, state = null, country = null, timezone = null,
                )
            ) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(businessId = created.value) }
                    DomainResult.Success(Unit)
                }
                is DomainResult.Failure -> created
            }
        }
        val profileResult = businessManagementRepository.updateBusinessProfile(existingId, name = state.name.trim(), description = state.description.trim().ifBlank { null })
        if (profileResult is DomainResult.Failure) return profileResult
        return businessManagementRepository.updateBusinessLocation(existingId, category = category)
    }

    private suspend fun saveContact(state: RegisterBusinessUiState): DomainResult<Unit> {
        val businessId = state.businessId ?: return DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.Validation("Complete step 1 first."))
        return businessManagementRepository.updateBusinessProfile(
            businessId, email = state.email.trim().ifBlank { null }, phone = state.phone.trim().ifBlank { null },
            websiteUrl = state.websiteUrl.trim().ifBlank { null }, socialLinks = state.socialLinks,
        )
    }

    private suspend fun saveLocation(state: RegisterBusinessUiState): DomainResult<Unit> {
        val businessId = state.businessId ?: return DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.Validation("Complete step 1 first."))
        val address = Address(state.addressLine1.trim(), state.addressLine2.trim().ifBlank { null }, state.city.trim(), state.state.trim(), state.postalCode.trim(), state.country.trim())
        val resolved = geocodingRepository.resolveManual(address.city, address.state, address.country, address.postalCode)
        _uiState.update { it.copy(geo = resolved?.geo, geohash = resolved?.geohash, timezone = resolved?.timezone) }
        return businessManagementRepository.updateBusinessLocation(
            businessId, address = address, geo = resolved?.geo, geohash = resolved?.geohash,
            city = address.city, state = address.state, country = address.country, timezone = resolved?.timezone,
        )
    }

    private suspend fun saveHours(state: RegisterBusinessUiState): DomainResult<Unit> {
        val businessId = state.businessId ?: return DomainResult.Failure(com.localbuzz.app.domain.error.DomainError.Validation("Complete step 1 first."))
        val hours = BusinessHours(state.timezone ?: "UTC", state.weeklyHours)
        return businessManagementRepository.updateBusinessHours(businessId, hours)
    }

    private fun submit() {
        val currentUid = uid ?: return
        viewModelScope.launch {
            pointerStore.clear(currentUid)
            _uiState.update { it.copy(didSubmit = true) }
        }
    }

    // ---- Hours editing ----

    private fun toggleDayClosed(day: String) = updateDay(day) { current ->
        current.copy(closed = !current.closed, intervals = if (!current.closed) emptyList() else current.intervals)
    }

    private fun addInterval(day: String) = updateDay(day) { current ->
        current.copy(closed = false, intervals = current.intervals + OpeningInterval("09:00", "17:00"))
    }

    private fun updateInterval(day: String, index: Int, opensAt: String, closesAt: String) = updateDay(day) { current ->
        current.copy(intervals = current.intervals.mapIndexed { i, interval -> if (i == index) OpeningInterval(opensAt, closesAt) else interval })
    }

    private fun removeInterval(day: String, index: Int) = updateDay(day) { current ->
        current.copy(intervals = current.intervals.filterIndexed { i, _ -> i != index })
    }

    private fun copyToOtherDays(sourceDay: String, targetDays: List<String>) {
        _uiState.update { it.copy(weeklyHours = BusinessHoursValidation.copyToOtherDays(it.weeklyHours, sourceDay, targetDays)) }
    }

    private fun updateDay(day: String, transform: (DayHours) -> DayHours) {
        _uiState.update { state ->
            val current = state.weeklyHours[day] ?: DayHours()
            state.copy(weeklyHours = state.weeklyHours + (day to transform(current)))
        }
    }

    // ---- Images ----

    private fun uploadLogo(localUri: String) {
        val businessId = _uiState.value.businessId ?: return
        _uiState.update { it.copy(logoLocalUri = localUri, logoUploadProgress = 0f, logoUploadError = false) }
        viewModelScope.launch {
            val result = businessManagementRepository.uploadLogo(businessId, localUri.toUri()) { progress ->
                _uiState.update { it.copy(logoUploadProgress = progress) }
            }
            when (result) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(logoRemoteUrl = result.value, logoUploadProgress = null) }
                    businessManagementRepository.updateBusinessProfile(businessId, logoUrl = result.value)
                }
                is DomainResult.Failure -> _uiState.update { it.copy(logoUploadProgress = null, logoUploadError = true) }
            }
        }
    }

    private fun uploadCover(localUri: String) {
        val businessId = _uiState.value.businessId ?: return
        _uiState.update { it.copy(coverLocalUri = localUri, coverUploadProgress = 0f, coverUploadError = false) }
        viewModelScope.launch {
            val result = businessManagementRepository.uploadCover(businessId, localUri.toUri()) { progress ->
                _uiState.update { it.copy(coverUploadProgress = progress) }
            }
            when (result) {
                is DomainResult.Success -> {
                    _uiState.update { it.copy(coverRemoteUrl = result.value, coverUploadProgress = null) }
                    businessManagementRepository.updateBusinessProfile(businessId, coverImageUrl = result.value)
                }
                is DomainResult.Failure -> _uiState.update { it.copy(coverUploadProgress = null, coverUploadError = true) }
            }
        }
    }

    private fun removeLogo() {
        val businessId = _uiState.value.businessId ?: return
        val remoteUrl = _uiState.value.logoRemoteUrl
        _uiState.update { it.copy(logoLocalUri = null, logoRemoteUrl = null, logoUploadError = false) }
        viewModelScope.launch {
            remoteUrl?.let { businessManagementRepository.deleteUploadedAsset(it) }
            businessManagementRepository.removeLogo(businessId)
        }
    }

    private fun removeCover() {
        val businessId = _uiState.value.businessId ?: return
        val remoteUrl = _uiState.value.coverRemoteUrl
        _uiState.update { it.copy(coverLocalUri = null, coverRemoteUrl = null, coverUploadError = false) }
        viewModelScope.launch {
            remoteUrl?.let { businessManagementRepository.deleteUploadedAsset(it) }
            businessManagementRepository.removeCover(businessId)
        }
    }
}

private fun SocialLinks.with(platform: SocialPlatform, value: String): SocialLinks = when (platform) {
    SocialPlatform.FACEBOOK -> copy(facebook = value.ifBlank { null })
    SocialPlatform.INSTAGRAM -> copy(instagram = value.ifBlank { null })
    SocialPlatform.X -> copy(x = value.ifBlank { null })
    SocialPlatform.TIKTOK -> copy(tiktok = value.ifBlank { null })
    SocialPlatform.YOUTUBE -> copy(youtube = value.ifBlank { null })
    SocialPlatform.LINKEDIN -> copy(linkedin = value.ifBlank { null })
}
