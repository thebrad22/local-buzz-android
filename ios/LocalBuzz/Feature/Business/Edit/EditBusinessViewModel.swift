import Foundation

/// Mirrors Android's `EditBusinessViewModel`.
@MainActor
final class EditBusinessViewModel: ObservableObject {
    @Published private(set) var uiState = EditBusinessUiState()

    let businessId: String
    private let businessManagementRepository: BusinessManagementRepository
    private let businessRepository: BusinessRepository
    private let locationRepository: LocationRepository

    init(businessId: String, dependencies: AppDependencies) {
        self.businessId = businessId
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.businessRepository = dependencies.businessRepository
        self.locationRepository = dependencies.locationRepository
        load()
    }

    func onAction(_ action: EditBusinessAction) {
        switch action {
        case .retry: load()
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
        case .coverSelected(let url): uploadCover(url)
        case .removeCover: removeCover()
        case .save: save()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func load() {
        uiState.isLoading = true
        uiState.error = nil
        Task { [weak self] in
            guard let self else { return }
            switch await businessRepository.getBusiness(businessId: businessId) {
            case .success(let business):
                uiState.isLoading = false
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
                uiState.timezone = business.timezone
                uiState.weeklyHours = business.hours?.weekly ?? BusinessHoursValidation.emptyWeek()
                uiState.logoUrl = business.logoUrl
                uiState.coverImageUrl = business.coverImageUrl
            case .failure(let error):
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    /// Form-level validation, in Android's order. Pure given the state.
    static func validationErrors(_ state: EditBusinessUiState) -> [String] {
        let address = Address(
            line1: state.addressLine1, line2: state.addressLine2.blankToNil, city: state.city,
            state: state.state, postalCode: state.postalCode, country: state.country
        )
        var errors: [String] = [
            BusinessProfileValidation.validateName(state.name),
            BusinessProfileValidation.validateCategory(state.category?.value),
            BusinessProfileValidation.validateDescription(state.description.blankToNil),
            BusinessProfileValidation.validateEmail(state.email.blankToNil),
            BusinessProfileValidation.validatePhone(state.phone.blankToNil),
            BusinessProfileValidation.validateUrl(state.websiteUrl.blankToNil, fieldLabel: "Website"),
        ].compactMap { $0 }
        errors += BusinessProfileValidation.validateAddress(address)
        errors += BusinessHoursValidation.validationMessages(BusinessHours(timezone: state.timezone ?? "UTC", weekly: state.weeklyHours))
        return errors
    }

    private func save() {
        let state = uiState
        let errors = Self.validationErrors(state)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        uiState.isSaving = true
        uiState.fieldErrors = []
        let address = Address(
            line1: state.addressLine1, line2: state.addressLine2.blankToNil, city: state.city,
            state: state.state, postalCode: state.postalCode, country: state.country
        )
        Task { [weak self] in
            guard let self else { return }
            let resolved = await locationRepository.resolveManual(
                city: address.city, state: address.state, country: address.country, postalCode: address.postalCode
            )
            let profileResult = await businessManagementRepository.patchBusinessProfile(
                businessId: businessId, name: state.name.trimmedOrNil ?? "", description: state.description.trimmedOrNil,
                email: state.email.trimmedOrNil, phone: state.phone.trimmedOrNil,
                websiteUrl: state.websiteUrl.trimmedOrNil, socialLinks: state.socialLinks
            )
            let locationResult = await businessManagementRepository.patchBusinessLocation(
                businessId: businessId, category: state.category?.value, address: address,
                geo: resolved.geo ?? state.geo, geohash: resolved.geohash, city: address.city,
                state: address.state, country: address.country, timezone: resolved.timezone ?? state.timezone
            )
            let hoursResult = await businessManagementRepository.updateBusinessHours(
                businessId: businessId,
                hours: BusinessHours(timezone: resolved.timezone ?? state.timezone ?? "UTC", weekly: state.weeklyHours)
            )
            let failed = profileResult.error != nil || locationResult.error != nil || hoursResult.error != nil
            uiState.isSaving = false
            uiState.didSave = !failed
            uiState.transientMessage = failed ? "Some changes couldn't be saved — try again." : nil
        }
    }

    private func updateDay(_ day: String, _ transform: (DayHours) -> DayHours) {
        let current = uiState.weeklyHours[day] ?? DayHours()
        uiState.weeklyHours[day] = transform(current)
    }

    private func uploadLogo(_ url: URL) {
        uiState.logoUploadProgress = 0
        Task { [weak self] in
            guard let self else { return }
            let result = await businessManagementRepository.uploadLogo(businessId: businessId, localImageURL: url) { [weak self] progress in
                Task { @MainActor in self?.uiState.logoUploadProgress = progress }
            }
            switch result {
            case .success(let downloadUrl):
                uiState.logoUrl = downloadUrl
                uiState.logoUploadProgress = nil
                _ = await businessManagementRepository.patchBusinessProfile(businessId: businessId, logoUrl: downloadUrl)
            case .failure:
                uiState.logoUploadProgress = nil
                uiState.transientMessage = "Logo upload failed."
            }
        }
    }

    private func uploadCover(_ url: URL) {
        uiState.coverUploadProgress = 0
        Task { [weak self] in
            guard let self else { return }
            let result = await businessManagementRepository.uploadCover(businessId: businessId, localImageURL: url) { [weak self] progress in
                Task { @MainActor in self?.uiState.coverUploadProgress = progress }
            }
            switch result {
            case .success(let downloadUrl):
                uiState.coverImageUrl = downloadUrl
                uiState.coverUploadProgress = nil
                _ = await businessManagementRepository.patchBusinessProfile(businessId: businessId, coverImageUrl: downloadUrl)
            case .failure:
                uiState.coverUploadProgress = nil
                uiState.transientMessage = "Cover upload failed."
            }
        }
    }

    private func removeLogo() {
        let current = uiState.logoUrl
        uiState.logoUrl = nil
        Task { [weak self] in
            guard let self else { return }
            if let current { _ = await businessManagementRepository.deleteUploadedAsset(downloadURL: current) }
            _ = await businessManagementRepository.removeLogo(businessId: businessId)
        }
    }

    private func removeCover() {
        let current = uiState.coverImageUrl
        uiState.coverImageUrl = nil
        Task { [weak self] in
            guard let self else { return }
            if let current { _ = await businessManagementRepository.deleteUploadedAsset(downloadURL: current) }
            _ = await businessManagementRepository.removeCover(businessId: businessId)
        }
    }
}
