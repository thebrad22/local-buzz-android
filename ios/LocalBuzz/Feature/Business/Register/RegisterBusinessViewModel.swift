import Foundation

/// The 6-step registration stepper (identity → contact → location → hours →
/// images → review). Every step writes straight through to the real
/// `businesses/{businessId}` draft document; a `UserDefaults` pointer
/// remembers which draft/step to resume. Mirrors Android's
/// `RegisterBusinessViewModel`, including the optional discovery "Claim"
/// prefill (`RegisterBusinessPrefill`).
@MainActor
final class RegisterBusinessViewModel: ObservableObject {
    @Published private(set) var uiState = RegisterBusinessUiState()

    private let businessManagementRepository: BusinessManagementRepository
    private let businessRepository: BusinessRepository
    private let locationRepository: LocationRepository
    private let pointerStore: BusinessRegistrationPointerStore
    private let uid: String?
    private let prefill: RegisterBusinessPrefill?

    init(dependencies: AppDependencies, prefill: RegisterBusinessPrefill? = nil, pointerStore: BusinessRegistrationPointerStore = UserDefaultsBusinessRegistrationPointerStore()) {
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.businessRepository = dependencies.businessRepository
        self.locationRepository = dependencies.locationRepository
        self.pointerStore = pointerStore
        self.prefill = prefill
        self.uid = dependencies.authRepository.currentUser()?.uid
        resumeDraftIfAny()
    }

    func onAction(_ action: RegisterBusinessAction) {
        switch action {
        case .nameChanged(let v): uiState.name = v
        case .categorySelected(let v): uiState.category = v
        case .descriptionChanged(let v): uiState.description = v
        case .emailChanged(let v): uiState.email = v
        case .phoneChanged(let v): uiState.phone = v
        case .websiteChanged(let v): uiState.websiteUrl = v
        case .socialLinkChanged(let platform, let v): uiState.socialLinks = uiState.socialLinks.with(platform, v)
        case .addressLine1Changed(let v): uiState.addressLine1 = v
        case .addressLine2Changed(let v): uiState.addressLine2 = v
        case .cityChanged(let v): uiState.city = v
        case .stateChanged(let v): uiState.state = v
        case .postalCodeChanged(let v): uiState.postalCode = v
        case .countryChanged(let v): uiState.country = v
        case .toggleDayClosed(let day):
            updateDay(day) { var d = $0; d.intervals = !d.closed ? [] : d.intervals; d.closed.toggle(); return d }
        case .addInterval(let day):
            updateDay(day) { DayHours(closed: false, intervals: $0.intervals + [OpeningInterval(opensAt: "09:00", closesAt: "17:00")]) }
        case .updateInterval(let day, let index, let opensAt, let closesAt):
            updateDay(day) { current in
                var d = current
                d.intervals = current.intervals.enumerated().map { i, interval in
                    i == index ? OpeningInterval(opensAt: opensAt, closesAt: closesAt) : interval
                }
                return d
            }
        case .removeInterval(let day, let index):
            updateDay(day) { current in
                var d = current
                d.intervals = current.intervals.enumerated().filter { $0.offset != index }.map(\.element)
                return d
            }
        case .copyToOtherDays(let source, let targets):
            uiState.weeklyHours = BusinessHoursValidation.copyToOtherDays(uiState.weeklyHours, source: source, targetDays: targets)
        case .logoSelected(let url): uploadLogo(url)
        case .removeLogo: removeLogo()
        case .retryLogoUpload: if let url = uiState.logoLocalURL { uploadLogo(url) }
        case .coverSelected(let url): uploadCover(url)
        case .removeCover: removeCover()
        case .retryCoverUpload: if let url = uiState.coverLocalURL { uploadCover(url) }
        case .nextStep: onNextStep()
        case .previousStep:
            uiState.step = max(uiState.step - 1, 0)
            uiState.stepErrors = []
        case .editStep(let step):
            uiState.step = step
            uiState.stepErrors = []
        case .saveDraftAndExit: saveCurrentStep(advance: false, thenFinish: true)
        case .submit: submit()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func resumeDraftIfAny() {
        guard let currentUid = uid else {
            uiState.isLoadingDraft = false
            applyPrefill()
            return
        }
        Task { [weak self] in
            guard let self else { return }
            guard let pointer = pointerStore.load(uid: currentUid) else {
                uiState.isLoadingDraft = false
                applyPrefill()
                return
            }
            switch await businessRepository.getBusiness(businessId: pointer.businessId) {
            case .success(let business):
                uiState.isLoadingDraft = false
                uiState.step = pointer.step
                uiState.businessId = business.id
                uiState.name = business.name
                uiState.category = BusinessCategory.fromValue(business.category)
                uiState.description = business.description ?? ""
                uiState.email = business.email ?? ""
                uiState.phone = business.phone ?? ""
                uiState.websiteUrl = business.websiteUrl ?? ""
                uiState.socialLinks = business.socialLinks
                uiState.addressLine1 = business.address?.line1 ?? ""
                uiState.addressLine2 = business.address?.line2 ?? ""
                uiState.city = business.address?.city ?? ""
                uiState.state = business.address?.state ?? ""
                uiState.postalCode = business.address?.postalCode ?? ""
                uiState.country = business.address?.country ?? ""
                uiState.geo = business.geo
                uiState.geohash = business.geohash
                uiState.timezone = business.timezone
                uiState.weeklyHours = business.hours?.weekly ?? BusinessHoursValidation.emptyWeek()
                uiState.logoRemoteUrl = business.logoUrl
                uiState.coverRemoteUrl = business.coverImageUrl
            case .failure:
                uiState.isLoadingDraft = false
            }
        }
    }

    /// Applied only on a fresh wizard (no draft resumed) -- claiming a
    /// discovered business only ever seeds the wizard's initial fields,
    /// never overwrites an in-progress draft.
    private func applyPrefill() {
        guard let prefill else { return }
        uiState.name = prefill.name
        uiState.category = prefill.category
        uiState.description = prefill.description ?? ""
        uiState.email = prefill.email ?? ""
        uiState.phone = prefill.phone ?? ""
        uiState.websiteUrl = prefill.websiteUrl ?? ""
        uiState.addressLine1 = prefill.addressLine1 ?? ""
        uiState.geo = prefill.geo
    }

    private func onNextStep() {
        let errors = Self.validateStep(uiState.step, uiState)
        if !errors.isEmpty {
            uiState.stepErrors = errors
            return
        }
        saveCurrentStep(advance: true, thenFinish: false)
    }

    /// Per-step form validation, in Android's order. Pure given the state.
    static func validateStep(_ step: Int, _ state: RegisterBusinessUiState) -> [String] {
        switch step {
        case RegisterBusinessUiState.stepIdentity:
            return [
                BusinessProfileValidation.validateName(state.name),
                BusinessProfileValidation.validateCategory(state.category?.value),
                BusinessProfileValidation.validateDescription(state.description.blankToNil),
            ].compactMap { $0 }
        case RegisterBusinessUiState.stepContact:
            return [
                BusinessProfileValidation.validateEmail(state.email.blankToNil),
                BusinessProfileValidation.validatePhone(state.phone.blankToNil),
                BusinessProfileValidation.validateUrl(state.websiteUrl.blankToNil, fieldLabel: "Website"),
            ].compactMap { $0 }
        case RegisterBusinessUiState.stepLocation:
            return BusinessProfileValidation.validateAddress(
                Address(
                    line1: state.addressLine1, line2: state.addressLine2.blankToNil, city: state.city,
                    state: state.state, postalCode: state.postalCode, country: state.country
                )
            )
        case RegisterBusinessUiState.stepHours:
            return BusinessHoursValidation.validationMessages(BusinessHours(timezone: state.timezone ?? "UTC", weekly: state.weeklyHours))
        default:
            return []
        }
    }

    private func saveCurrentStep(advance: Bool, thenFinish: Bool) {
        guard let currentUid = uid else { return }
        let state = uiState
        uiState.isSavingStep = true
        uiState.stepErrors = []

        Task { [weak self] in
            guard let self else { return }
            let result: DomainResult<Void>
            switch state.step {
            case RegisterBusinessUiState.stepIdentity: result = await saveIdentity(currentUid, state)
            case RegisterBusinessUiState.stepContact: result = await saveContact(state)
            case RegisterBusinessUiState.stepLocation: result = await saveLocation(state)
            case RegisterBusinessUiState.stepHours: result = await saveHours(state)
            default: result = .success(())
            }
            switch result {
            case .success:
                let nextStep = advance ? min(state.step + 1, RegisterBusinessUiState.stepCount - 1) : state.step
                if let businessId = uiState.businessId { pointerStore.save(uid: currentUid, businessId: businessId, step: nextStep) }
                uiState.isSavingStep = false
                uiState.step = nextStep
                if thenFinish { uiState.didSubmit = true }
            case .failure:
                uiState.isSavingStep = false
                uiState.transientMessage = "Couldn't save — try again."
            }
        }
    }

    private func saveIdentity(_ currentUid: String, _ state: RegisterBusinessUiState) async -> DomainResult<Void> {
        guard let category = state.category?.value else { return .failure(.validation(message: "Choose a category.")) }
        guard let existingId = state.businessId else {
            let created = await businessManagementRepository.registerBusiness(
                ownerUid: currentUid, name: state.name.trimmedOrNil ?? "", category: category,
                description: state.description.trimmedOrNil, email: nil, phone: nil, websiteUrl: nil,
                socialLinks: SocialLinks(), address: nil, geo: nil, geohash: nil, city: nil, state: nil,
                country: nil, timezone: nil
            )
            switch created {
            case .success(let id):
                uiState.businessId = id
                return .success(())
            case .failure(let error):
                return .failure(error)
            }
        }
        let profileResult = await businessManagementRepository.patchBusinessProfile(
            businessId: existingId, name: state.name.trimmedOrNil ?? "", description: state.description.trimmedOrNil
        )
        if case .failure = profileResult { return profileResult }
        return await businessManagementRepository.patchBusinessLocation(businessId: existingId, category: category)
    }

    private func saveContact(_ state: RegisterBusinessUiState) async -> DomainResult<Void> {
        guard let businessId = state.businessId else { return .failure(.validation(message: "Complete step 1 first.")) }
        return await businessManagementRepository.patchBusinessProfile(
            businessId: businessId, email: state.email.trimmedOrNil, phone: state.phone.trimmedOrNil,
            websiteUrl: state.websiteUrl.trimmedOrNil, socialLinks: state.socialLinks
        )
    }

    private func saveLocation(_ state: RegisterBusinessUiState) async -> DomainResult<Void> {
        guard let businessId = state.businessId else { return .failure(.validation(message: "Complete step 1 first.")) }
        let address = Address(
            line1: state.addressLine1.trimmingCharacters(in: .whitespacesAndNewlines),
            line2: state.addressLine2.trimmedOrNil,
            city: state.city.trimmingCharacters(in: .whitespacesAndNewlines),
            state: state.state.trimmingCharacters(in: .whitespacesAndNewlines),
            postalCode: state.postalCode.trimmingCharacters(in: .whitespacesAndNewlines),
            country: state.country.trimmingCharacters(in: .whitespacesAndNewlines)
        )
        let resolved = await locationRepository.resolveManual(
            city: address.city, state: address.state, country: address.country, postalCode: address.postalCode
        )
        uiState.geo = resolved.geo
        uiState.geohash = resolved.geohash
        uiState.timezone = resolved.timezone
        return await businessManagementRepository.patchBusinessLocation(
            businessId: businessId, address: address, geo: resolved.geo, geohash: resolved.geohash,
            city: address.city, state: address.state, country: address.country, timezone: resolved.timezone
        )
    }

    private func saveHours(_ state: RegisterBusinessUiState) async -> DomainResult<Void> {
        guard let businessId = state.businessId else { return .failure(.validation(message: "Complete step 1 first.")) }
        return await businessManagementRepository.updateBusinessHours(
            businessId: businessId, hours: BusinessHours(timezone: state.timezone ?? "UTC", weekly: state.weeklyHours)
        )
    }

    private func submit() {
        guard let currentUid = uid else { return }
        pointerStore.clear(uid: currentUid)
        uiState.didSubmit = true
    }

    private func updateDay(_ day: String, _ transform: (DayHours) -> DayHours) {
        let current = uiState.weeklyHours[day] ?? DayHours()
        uiState.weeklyHours[day] = transform(current)
    }

    // MARK: Images

    private func uploadLogo(_ url: URL) {
        guard let businessId = uiState.businessId else { return }
        uiState.logoLocalURL = url
        uiState.logoUploadProgress = 0
        uiState.logoUploadError = false
        Task { [weak self] in
            guard let self else { return }
            let result = await businessManagementRepository.uploadLogo(businessId: businessId, localImageURL: url) { [weak self] progress in
                Task { @MainActor in self?.uiState.logoUploadProgress = progress }
            }
            switch result {
            case .success(let downloadUrl):
                uiState.logoRemoteUrl = downloadUrl
                uiState.logoUploadProgress = nil
                _ = await businessManagementRepository.patchBusinessProfile(businessId: businessId, logoUrl: downloadUrl)
            case .failure:
                uiState.logoUploadProgress = nil
                uiState.logoUploadError = true
            }
        }
    }

    private func uploadCover(_ url: URL) {
        guard let businessId = uiState.businessId else { return }
        uiState.coverLocalURL = url
        uiState.coverUploadProgress = 0
        uiState.coverUploadError = false
        Task { [weak self] in
            guard let self else { return }
            let result = await businessManagementRepository.uploadCover(businessId: businessId, localImageURL: url) { [weak self] progress in
                Task { @MainActor in self?.uiState.coverUploadProgress = progress }
            }
            switch result {
            case .success(let downloadUrl):
                uiState.coverRemoteUrl = downloadUrl
                uiState.coverUploadProgress = nil
                _ = await businessManagementRepository.patchBusinessProfile(businessId: businessId, coverImageUrl: downloadUrl)
            case .failure:
                uiState.coverUploadProgress = nil
                uiState.coverUploadError = true
            }
        }
    }

    private func removeLogo() {
        guard let businessId = uiState.businessId else { return }
        let remoteUrl = uiState.logoRemoteUrl
        uiState.logoLocalURL = nil
        uiState.logoRemoteUrl = nil
        uiState.logoUploadError = false
        Task { [weak self] in
            guard let self else { return }
            if let remoteUrl { _ = await businessManagementRepository.deleteUploadedAsset(downloadURL: remoteUrl) }
            _ = await businessManagementRepository.removeLogo(businessId: businessId)
        }
    }

    private func removeCover() {
        guard let businessId = uiState.businessId else { return }
        let remoteUrl = uiState.coverRemoteUrl
        uiState.coverLocalURL = nil
        uiState.coverRemoteUrl = nil
        uiState.coverUploadError = false
        Task { [weak self] in
            guard let self else { return }
            if let remoteUrl { _ = await businessManagementRepository.deleteUploadedAsset(downloadURL: remoteUrl) }
            _ = await businessManagementRepository.removeCover(businessId: businessId)
        }
    }
}
