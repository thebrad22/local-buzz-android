import Foundation

/// Mirrors Android's `SpecialDetailViewModel`.
@MainActor
final class SpecialDetailViewModel: ObservableObject {
    @Published private(set) var uiState = SpecialDetailUiState()

    let specialId: String
    private let uid: String?
    private let specialRepository: SpecialRepository
    private let businessRepository: BusinessRepository
    private let savedItemRepository: SavedItemRepository
    private let reportRepository: ReportRepository
    private let engagementRepository: EngagementRepository
    private let homeLocationStore: HomeLocationStore
    private let analyticsLogger: AnalyticsLogger
    private let now: () -> Date

    private var observeTask: Task<Void, Never>?
    private var savedTask: Task<Void, Never>?
    private var lastReportSubmittedAt: Date?

    init(specialId: String, dependencies: AppDependencies, now: @escaping () -> Date = Date.init) {
        self.specialId = specialId
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.specialRepository = dependencies.specialRepository
        self.businessRepository = dependencies.businessRepository
        self.savedItemRepository = dependencies.savedItemRepository
        self.reportRepository = dependencies.reportRepository
        self.engagementRepository = dependencies.engagementRepository
        self.homeLocationStore = dependencies.homeLocationStore
        self.analyticsLogger = dependencies.analyticsLogger
        self.now = now
        observeSpecial()
        observeSavedState()
        analyticsLogger.logEvent("special_detail_viewed")
        recordEngagement(.detailView, idempotencyKey: DetailSupport.detailViewIdempotencyKey(
            uid: uid, entity: "special", entityId: specialId, now: now()
        ))
    }

    deinit {
        observeTask?.cancel()
        savedTask?.cancel()
    }

    func onAction(_ action: SpecialDetailAction) {
        switch action {
        case .toggleSave: toggleSave()
        case .share: recordEngagement(.share)
        case .copyCoupon:
            recordEngagement(.couponCopy)
            uiState.couponCopiedMessage = "Code copied"
        case .openOffer: recordEngagement(.offerOpen)
        case .openDirections: recordEngagement(.directions)
        case .openBusiness: break
        case .openSimilarSpecial: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "special"])
        case .openReportSheet:
            uiState.reportSheet = ReportSheetState(
                entityType: .special, entityId: specialId,
                cooldownActive: DetailSupport.isOnCooldown(lastSubmittedAt: lastReportSubmittedAt, now: now())
            )
        case .dismissReportSheet: uiState.reportSheet = nil
        case .reportReasonSelected(let reason):
            uiState.reportSheet?.selectedReason = reason
            uiState.reportSheet?.errorMessage = nil
        case .reportDetailsChanged(let value): uiState.reportSheet?.details = value
        case .submitReport: submitReport()
        case .retry: observeSpecial()
        case .transientMessageShown: uiState.transientMessage = nil
        case .couponCopiedMessageShown: uiState.couponCopiedMessage = nil
        }
    }

    private func observeSpecial() {
        uiState.isLoading = uiState.special == nil
        uiState.error = nil
        observeTask?.cancel()
        let repository = specialRepository
        let id = specialId
        observeTask = Task { [weak self] in
            for await result in repository.observeSpecial(specialId: id) {
                guard let self, !Task.isCancelled else { return }
                await self.handleSpecialResult(result)
            }
        }
    }

    private func handleSpecialResult(_ result: DomainResult<CachedValue<Special>>) async {
        switch result {
        case .success(let cached):
            let special = cached.value
            uiState.isLoading = false
            uiState.special = special
            uiState.error = nil
            uiState.isShowingCachedData = cached.isFromCache
            uiState.business = await businessRepository.getBusiness(businessId: special.businessId).value
            let center = await homeLocationStore.loadActiveLocation()?.geo
            uiState.distanceMiles = DetailSupport.distanceMiles(
                center: center, latitude: special.geo?.latitude, longitude: special.geo?.longitude
            )
            await loadSimilarSpecials()
        case .failure(let error):
            if uiState.special == nil {
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    private func loadSimilarSpecials() async {
        uiState.similarSpecials = .loading
        guard let special = uiState.special else { return }
        let center = await homeLocationStore.loadActiveLocation()?.geo ?? special.geo
        guard let center else {
            uiState.similarSpecials = .unavailable
            return
        }
        let radius = Double(await homeLocationStore.loadActiveRadiusMiles() ?? DetailSupport.defaultRadiusMiles)
        let result = await specialRepository.getSimilarSpecials(
            specialId: specialId, centerLatitude: center.latitude, centerLongitude: center.longitude,
            radiusMiles: radius, limit: DetailSupport.similarLimit
        )
        switch result {
        case .success(let matches): uiState.similarSpecials = matches.isEmpty ? .unavailable : .content(matches)
        case .failure: uiState.similarSpecials = .unavailable
        }
    }

    private func observeSavedState() {
        guard let uid else { return }
        let stream = savedItemRepository.observeIsSaved(uid: uid, entityType: .special, entityId: specialId)
        savedTask = Task { [weak self] in
            for await result in stream {
                guard let self, !Task.isCancelled else { return }
                if case .success(let saved) = result { self.uiState.isSaved = saved }
            }
        }
    }

    private func toggleSave() {
        guard let uid else {
            uiState.transientMessage = "Sign in to save specials."
            return
        }
        guard !uiState.isSavePending else { return }
        let wasSaved = uiState.isSaved
        uiState.isSaved = !wasSaved
        uiState.isSavePending = true
        let repository = savedItemRepository
        let id = specialId
        Task { [weak self] in
            let result = wasSaved
                ? await repository.unsaveItem(uid: uid, entityType: .special, entityId: id)
                : await repository.saveItem(uid: uid, entityType: .special, entityId: id)
            guard let self else { return }
            self.uiState.isSavePending = false
            switch result {
            case .success:
                self.analyticsLogger.logEvent("content_saved", params: ["content_type": "special"])
                self.recordEngagement(wasSaved ? .unsave : .save)
            case .failure:
                self.uiState.isSaved = wasSaved
                self.uiState.transientMessage = "Couldn't update — try again."
            }
        }
    }

    private func submitReport() {
        guard var sheet = uiState.reportSheet, sheet.canSubmit else { return }
        sheet.isSubmitting = true
        sheet.errorMessage = nil
        uiState.reportSheet = sheet
        let submitted = sheet
        Task { [weak self] in
            guard let self else { return }
            let outcome = await DetailSupport.submitReport(sheet: submitted, uid: self.uid, reportRepository: self.reportRepository)
            guard self.uiState.reportSheet != nil else { return }
            self.uiState.reportSheet = outcome.sheet
            if outcome.didSucceed {
                self.lastReportSubmittedAt = self.now()
                self.recordEngagement(.reportSubmitted)
            }
        }
    }

    private func recordEngagement(_ actionType: EngagementActionType, idempotencyKey: String? = nil) {
        let repository = engagementRepository
        let id = specialId
        let businessId = uiState.special?.businessId
        Task {
            _ = await repository.recordEngagement(
                entityType: .special, entityId: id, actionType: actionType,
                businessId: businessId, idempotencyKey: idempotencyKey
            )
        }
    }
}
