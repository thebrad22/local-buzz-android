import Foundation

/// Create/edit a special. Mirrors Android's `SpecialEditorViewModel` (a new
/// special's location is copied from its business on first save).
@MainActor
final class SpecialEditorViewModel: ObservableObject {
    @Published private(set) var uiState: SpecialEditorUiState

    let businessId: String
    private let routeSpecialId: String?
    private let workingSpecialId: String
    private var hasCreatedDocument: Bool
    private var business: Business?

    private let businessManagementRepository: BusinessManagementRepository
    private let specialRepository: SpecialRepository
    private let businessRepository: BusinessRepository
    private let authRepository: AuthRepository

    init(businessId: String, specialId: String?, dependencies: AppDependencies) {
        self.businessId = businessId
        self.routeSpecialId = specialId
        self.workingSpecialId = specialId ?? UUID().uuidString
        self.hasCreatedDocument = specialId != nil
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.specialRepository = dependencies.specialRepository
        self.businessRepository = dependencies.businessRepository
        self.authRepository = dependencies.authRepository
        var initial = SpecialEditorUiState()
        initial.isEditMode = specialId != nil
        initial.specialId = specialId ?? workingSpecialId
        self.uiState = initial
        Task { [weak self] in
            guard let self else { return }
            business = await businessRepository.getBusiness(businessId: businessId).value
            if let specialId { load(specialId) } else { uiState.isLoading = false }
        }
    }

    func onAction(_ action: SpecialEditorAction) {
        switch action {
        case .retry: if let id = routeSpecialId { load(id) }
        case .titleChanged(let v): uiState.title = v
        case .descriptionChanged(let v): uiState.description = v
        case .imageSelected(let url): uploadImage(url)
        case .removeImage:
            uiState.imageLocalURL = nil
            uiState.imageRemoteUrl = nil
        case .originalPriceChanged(let v): uiState.originalPrice = v
        case .offerPriceChanged(let v): uiState.offerPrice = v
        case .currencyChanged(let v): uiState.currency = v
        case .couponCodeChanged(let v): uiState.couponCode = v
        case .termsChanged(let v): uiState.terms = v
        case .startsAtChanged(let v): uiState.startsAtEpochSeconds = v
        case .expiresAtChanged(let v): uiState.expiresAtEpochSeconds = v
        case .redemptionUrlChanged(let v): uiState.redemptionUrl = v
        case .redemptionInstructionsChanged(let v): uiState.redemptionInstructions = v
        case .inStoreChanged(let v): uiState.inStore = v
        case .onlineChanged(let v): uiState.online = v
        case .quantityCapChanged(let v): uiState.quantityCap = v
        case .togglePreview: uiState.showPreview.toggle()
        case .saveDraft: save()
        case .publish: publish()
        case .unpublish:
            transition({ await $0.businessManagementRepository.unpublishSpecial(specialId: $0.workingSpecialId) })
        case .duplicate: duplicate()
        case .softDelete:
            transition(
                { await $0.businessManagementRepository.softDeleteSpecial(specialId: $0.workingSpecialId) },
                onSuccess: { $0.uiState.didDelete = true }
            )
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func load(_ specialId: String) {
        uiState.isLoading = true
        uiState.error = nil
        Task { [weak self] in
            guard let self else { return }
            switch await specialRepository.getSpecial(specialId: specialId) {
            case .success(let special): hydrate(special)
            case .failure(let error):
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    private func hydrate(_ special: Special) {
        uiState.isLoading = false
        uiState.status = special.status
        uiState.title = special.title
        uiState.description = special.description ?? ""
        uiState.imageRemoteUrl = special.imageUrl
        uiState.originalPrice = BusinessFormatting.priceText(special.originalPrice)
        uiState.offerPrice = BusinessFormatting.priceText(special.offerPrice)
        uiState.currency = special.currency ?? ""
        uiState.couponCode = special.couponCode ?? ""
        uiState.terms = special.terms ?? ""
        uiState.startsAtEpochSeconds = BusinessFormatting.epochSeconds(special.startsAt)
        uiState.expiresAtEpochSeconds = BusinessFormatting.epochSeconds(special.expiresAt)
        uiState.redemptionUrl = special.redemptionUrl ?? ""
        uiState.redemptionInstructions = special.redemptionInstructions ?? ""
        uiState.inStore = special.inStore
        uiState.online = special.online
        uiState.quantityCap = special.quantityCap.map(String.init) ?? ""
    }

    /// Android's fallback: missing start = now, missing expiry = start + 1h.
    static func resolvedWindow(_ state: SpecialEditorUiState, now: Date = Date()) -> (startsAt: Date, expiresAt: Date) {
        let startsAt = state.startsAtEpochSeconds.map(BusinessFormatting.epochDate) ?? now
        let expiresAt = state.expiresAtEpochSeconds.map(BusinessFormatting.epochDate) ?? startsAt.addingTimeInterval(3600)
        return (startsAt, expiresAt)
    }

    static func validationErrors(_ state: SpecialEditorUiState, now: Date = Date()) -> [String] {
        let window = resolvedWindow(state, now: now)
        return SpecialFormValidation.validate(
            title: state.title, description: state.description.blankToNil, startsAt: window.startsAt, expiresAt: window.expiresAt,
            originalPrice: Double(state.originalPrice), offerPrice: Double(state.offerPrice),
            couponCode: state.couponCode.blankToNil, redemptionUrl: state.redemptionUrl.blankToNil,
            quantityCap: Int(state.quantityCap), inStore: state.inStore, online: state.online
        )
    }

    private func performSave() async -> DomainResult<Void> {
        let state = uiState
        let window = Self.resolvedWindow(state)
        let originalPrice = Double(state.originalPrice)
        let offerPrice = Double(state.offerPrice)
        let quantityCap = Int(state.quantityCap)
        let title = state.title.trimmedOrNil ?? ""

        let result: DomainResult<Void>
        if !hasCreatedDocument {
            let b = business
            result = await businessManagementRepository.createSpecialDraft(
                specialId: workingSpecialId, ownerUid: authRepository.currentUser()?.uid ?? "", businessId: businessId,
                title: title, normalizedTitle: title.lowercased(), description: state.description.trimmedOrNil,
                imageUrl: state.imageRemoteUrl, originalPrice: originalPrice, offerPrice: offerPrice,
                currency: state.currency.trimmedOrNil, couponCode: state.couponCode.trimmedOrNil, terms: state.terms.trimmedOrNil,
                startsAt: window.startsAt, expiresAt: window.expiresAt, redemptionUrl: state.redemptionUrl.trimmedOrNil,
                redemptionInstructions: state.redemptionInstructions.trimmedOrNil, inStore: state.inStore, online: state.online,
                quantityCap: quantityCap, address: b?.address, geo: b?.geo, geohash: b?.geohash, city: b?.city,
                state: b?.state, country: b?.country, timezone: b?.timezone
            )
        } else {
            result = await businessManagementRepository.updateSpecial(
                specialId: workingSpecialId, title: title, normalizedTitle: title.lowercased(),
                description: state.description.trimmedOrNil, imageUrl: state.imageRemoteUrl, originalPrice: originalPrice,
                offerPrice: offerPrice, currency: state.currency.trimmedOrNil, couponCode: state.couponCode.trimmedOrNil,
                terms: state.terms.trimmedOrNil, startsAt: window.startsAt, expiresAt: window.expiresAt,
                redemptionUrl: state.redemptionUrl.trimmedOrNil, redemptionInstructions: state.redemptionInstructions.trimmedOrNil,
                inStore: state.inStore, online: state.online, quantityCap: quantityCap, address: nil, geo: nil,
                geohash: nil, city: nil, state: nil, country: nil, timezone: nil
            )
        }
        if case .success = result { hasCreatedDocument = true }
        return result
    }

    private func save() {
        let errors = Self.validationErrors(uiState)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        uiState.isSaving = true
        uiState.fieldErrors = []
        Task { [weak self] in
            guard let self else { return }
            switch await performSave() {
            case .success:
                uiState.isSaving = false
                uiState.transientMessage = "Draft saved."
            case .failure:
                uiState.isSaving = false
                uiState.transientMessage = "Couldn't save — try again."
            }
        }
    }

    private func publish() {
        let errors = Self.validationErrors(uiState)
        if !errors.isEmpty {
            uiState.fieldErrors = errors
            return
        }
        uiState.isSaving = true
        uiState.fieldErrors = []
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await performSave() {
                uiState.isSaving = false
                uiState.transientMessage = "Couldn't save — try again."
                return
            }
            switch await businessManagementRepository.publishSpecial(specialId: workingSpecialId) {
            case .success:
                uiState.isSaving = false
                uiState.status = .published
                uiState.transientMessage = "Published."
            case .failure:
                uiState.isSaving = false
                uiState.transientMessage = "Couldn't publish — try again."
            }
        }
    }

    private func duplicate() {
        Task { [weak self] in
            guard let self else { return }
            switch await specialRepository.getSpecial(specialId: workingSpecialId) {
            case .success(let original):
                let newId = UUID().uuidString
                switch await businessManagementRepository.duplicateSpecial(newSpecialId: newId, source: original) {
                case .success: uiState.duplicatedSpecialId = newId
                case .failure: uiState.transientMessage = "Couldn't duplicate — try again."
                }
            case .failure:
                uiState.transientMessage = "Couldn't duplicate — try again."
            }
        }
    }

    private func transition(
        _ block: @escaping (SpecialEditorViewModel) async -> DomainResult<Void>,
        onSuccess: @escaping (SpecialEditorViewModel) -> Void = { _ in }
    ) {
        Task { [weak self] in
            guard let self else { return }
            switch await block(self) {
            case .success:
                onSuccess(self)
                if let id = routeSpecialId { load(id) }
            case .failure:
                uiState.transientMessage = "Couldn't complete that action — try again."
            }
        }
    }

    private func uploadImage(_ url: URL) {
        uiState.imageLocalURL = url
        uiState.imageUploadProgress = 0
        Task { [weak self] in
            guard let self else { return }
            let result = await businessManagementRepository.uploadSpecialImage(
                businessId: businessId, specialId: workingSpecialId, localImageURL: url
            ) { [weak self] progress in
                Task { @MainActor in self?.uiState.imageUploadProgress = progress }
            }
            switch result {
            case .success(let downloadUrl):
                uiState.imageRemoteUrl = downloadUrl
                uiState.imageUploadProgress = nil
            case .failure:
                uiState.imageUploadProgress = nil
                uiState.transientMessage = "Image upload failed."
            }
        }
    }
}
