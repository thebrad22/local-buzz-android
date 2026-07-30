import Foundation

/// Mirrors Android's `BusinessDetailViewModel`.
@MainActor
final class BusinessDetailViewModel: ObservableObject {
    @Published private(set) var uiState = BusinessDetailUiState()

    let businessId: String
    private let uid: String?
    private let businessRepository: BusinessRepository
    private let savedItemRepository: SavedItemRepository
    private let reportRepository: ReportRepository
    private let engagementRepository: EngagementRepository
    private let homeLocationStore: HomeLocationStore
    private let analyticsLogger: AnalyticsLogger
    private let now: () -> Date

    private static let contentLimit = 5

    private var observeTask: Task<Void, Never>?
    private var savedTask: Task<Void, Never>?
    private var lastReportSubmittedAt: Date?

    init(businessId: String, dependencies: AppDependencies, now: @escaping () -> Date = Date.init) {
        self.businessId = businessId
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.businessRepository = dependencies.businessRepository
        self.savedItemRepository = dependencies.savedItemRepository
        self.reportRepository = dependencies.reportRepository
        self.engagementRepository = dependencies.engagementRepository
        self.homeLocationStore = dependencies.homeLocationStore
        self.analyticsLogger = dependencies.analyticsLogger
        self.now = now
        observeBusiness()
        observeSavedState()
        analyticsLogger.logEvent("business_detail_viewed")
        recordEngagement(.detailView, idempotencyKey: DetailSupport.detailViewIdempotencyKey(
            uid: uid, entity: "business", entityId: businessId, now: now()
        ))
    }

    deinit {
        observeTask?.cancel()
        savedTask?.cancel()
    }

    func onAction(_ action: BusinessDetailAction) {
        switch action {
        case .toggleSave: toggleSave()
        case .share: recordEngagement(.share)
        case .call: recordEngagement(.phoneOpen)
        case .openWebsite: recordEngagement(.websiteOpen)
        case .openDirections: recordEngagement(.directions)
        case .openSocial: recordEngagement(.socialOpen)
        case .openEvent: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "event"])
        case .openSpecial: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "special"])
        case .showVerificationExplanation: uiState.showVerificationExplanation = true
        case .dismissVerificationExplanation: uiState.showVerificationExplanation = false
        case .openReportSheet:
            uiState.reportSheet = ReportSheetState(
                entityType: .business, entityId: businessId,
                cooldownActive: DetailSupport.isOnCooldown(lastSubmittedAt: lastReportSubmittedAt, now: now())
            )
        case .dismissReportSheet: uiState.reportSheet = nil
        case .reportReasonSelected(let reason):
            uiState.reportSheet?.selectedReason = reason
            uiState.reportSheet?.errorMessage = nil
        case .reportDetailsChanged(let value): uiState.reportSheet?.details = value
        case .submitReport: submitReport()
        case .retry: observeBusiness()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func observeBusiness() {
        uiState.isLoading = uiState.business == nil
        uiState.error = nil
        observeTask?.cancel()
        let repository = businessRepository
        let id = businessId
        observeTask = Task { [weak self] in
            for await result in repository.observeBusiness(businessId: id) {
                guard let self, !Task.isCancelled else { return }
                await self.handleBusinessResult(result)
            }
        }
    }

    private func handleBusinessResult(_ result: DomainResult<CachedValue<Business>>) async {
        switch result {
        case .success(let cached):
            let business = cached.value
            let current = now()
            uiState.isLoading = false
            uiState.business = business
            uiState.error = nil
            uiState.isShowingCachedData = cached.isFromCache
            uiState.openState = BusinessHoursCalculator.currentState(business.hours, now: current)
            uiState.openStatusText = BusinessOpenStatusFormatter.statusText(hours: business.hours, now: current)
            let center = await homeLocationStore.loadActiveLocation()?.geo
            uiState.distanceMiles = DetailSupport.distanceMiles(
                center: center, latitude: business.geo?.latitude, longitude: business.geo?.longitude
            )
            await loadContent()
        case .failure(let error):
            if uiState.business == nil {
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    private func loadContent() async {
        uiState.isContentLoading = true
        let events = await businessRepository.getActiveEventsForBusiness(businessId: businessId, limit: Self.contentLimit).value ?? []
        let specials = await businessRepository.getActiveSpecialsForBusiness(businessId: businessId, limit: Self.contentLimit).value ?? []
        uiState.activeEvents = events
        uiState.activeSpecials = specials
        uiState.isContentLoading = false
    }

    private func observeSavedState() {
        guard let uid else { return }
        let stream = savedItemRepository.observeIsSaved(uid: uid, entityType: .business, entityId: businessId)
        savedTask = Task { [weak self] in
            for await result in stream {
                guard let self, !Task.isCancelled else { return }
                if case .success(let saved) = result { self.uiState.isSaved = saved }
            }
        }
    }

    private func toggleSave() {
        guard let uid else {
            uiState.transientMessage = "Sign in to save businesses."
            return
        }
        guard !uiState.isSavePending else { return }
        let wasSaved = uiState.isSaved
        uiState.isSaved = !wasSaved
        uiState.isSavePending = true
        let repository = savedItemRepository
        let id = businessId
        Task { [weak self] in
            let result = wasSaved
                ? await repository.unsaveItem(uid: uid, entityType: .business, entityId: id)
                : await repository.saveItem(uid: uid, entityType: .business, entityId: id)
            guard let self else { return }
            self.uiState.isSavePending = false
            switch result {
            case .success:
                self.analyticsLogger.logEvent("content_saved", params: ["content_type": "business"])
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
        let id = businessId
        Task {
            _ = await repository.recordEngagement(
                entityType: .business, entityId: id, actionType: actionType,
                businessId: id, idempotencyKey: idempotencyKey
            )
        }
    }
}
