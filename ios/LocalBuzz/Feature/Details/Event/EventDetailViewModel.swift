import Foundation

/// Mirrors Android's `EventDetailViewModel`: observes the event document
/// (cache-aware), resolves its business/distance/similar events, mirrors the
/// saved state, and records protected engagement counters (fire-and-forget).
@MainActor
final class EventDetailViewModel: ObservableObject {
    @Published private(set) var uiState = EventDetailUiState()

    let eventId: String
    private let uid: String?
    private let eventRepository: EventRepository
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

    init(eventId: String, dependencies: AppDependencies, now: @escaping () -> Date = Date.init) {
        self.eventId = eventId
        self.uid = dependencies.authRepository.currentUser()?.uid
        self.eventRepository = dependencies.eventRepository
        self.businessRepository = dependencies.businessRepository
        self.savedItemRepository = dependencies.savedItemRepository
        self.reportRepository = dependencies.reportRepository
        self.engagementRepository = dependencies.engagementRepository
        self.homeLocationStore = dependencies.homeLocationStore
        self.analyticsLogger = dependencies.analyticsLogger
        self.now = now
        observeEvent()
        observeSavedState()
        analyticsLogger.logEvent("event_detail_viewed")
        recordEngagement(.detailView, idempotencyKey: DetailSupport.detailViewIdempotencyKey(
            uid: uid, entity: "event", entityId: eventId, now: now()
        ))
    }

    deinit {
        observeTask?.cancel()
        savedTask?.cancel()
    }

    func onAction(_ action: EventDetailAction) {
        switch action {
        case .toggleSave: toggleSave()
        case .share: recordEngagement(.share)
        case .addToCalendar: recordEngagement(.calendarOpen)
        case .openDirections: recordEngagement(.directions)
        case .openTicket: recordEngagement(.ticketOpen)
        case .openSource: recordEngagement(.sourceOpen)
        case .openBusiness: break
        case .openSimilarEvent: analyticsLogger.logEvent("content_card_opened", params: ["content_type": "event"])
        case .openReportSheet:
            uiState.reportSheet = ReportSheetState(
                entityType: .event, entityId: eventId,
                cooldownActive: DetailSupport.isOnCooldown(lastSubmittedAt: lastReportSubmittedAt, now: now())
            )
        case .dismissReportSheet: uiState.reportSheet = nil
        case .reportReasonSelected(let reason):
            uiState.reportSheet?.selectedReason = reason
            uiState.reportSheet?.errorMessage = nil
        case .reportDetailsChanged(let value): uiState.reportSheet?.details = value
        case .submitReport: submitReport()
        case .retry: observeEvent()
        case .transientMessageShown: uiState.transientMessage = nil
        }
    }

    private func observeEvent() {
        uiState.isLoading = uiState.event == nil
        uiState.error = nil
        observeTask?.cancel()
        let repository = eventRepository
        let id = eventId
        observeTask = Task { [weak self] in
            for await result in repository.observeEvent(eventId: id) {
                guard let self, !Task.isCancelled else { return }
                await self.handleEventResult(result)
            }
        }
    }

    private func handleEventResult(_ result: DomainResult<CachedValue<Event>>) async {
        switch result {
        case .success(let cached):
            let event = cached.value
            uiState.isLoading = false
            uiState.event = event
            uiState.error = nil
            uiState.isShowingCachedData = cached.isFromCache
            await loadBusiness(event.businessId)
            await loadDistance(latitude: event.geo?.latitude, longitude: event.geo?.longitude)
            await loadSimilarEvents()
        case .failure(let error):
            if uiState.event == nil {
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    private func loadBusiness(_ businessId: String?) async {
        guard let businessId else {
            uiState.business = nil
            return
        }
        uiState.business = await businessRepository.getBusiness(businessId: businessId).value
    }

    private func loadDistance(latitude: Double?, longitude: Double?) async {
        let center = await homeLocationStore.loadActiveLocation()?.geo
        uiState.distanceMiles = DetailSupport.distanceMiles(center: center, latitude: latitude, longitude: longitude)
    }

    private func loadSimilarEvents() async {
        uiState.similarEvents = .loading
        guard let event = uiState.event else { return }
        let center = await homeLocationStore.loadActiveLocation()?.geo ?? event.geo
        guard let center else {
            uiState.similarEvents = .unavailable
            return
        }
        let radius = Double(await homeLocationStore.loadActiveRadiusMiles() ?? DetailSupport.defaultRadiusMiles)
        let result = await eventRepository.getSimilarEvents(
            eventId: eventId, category: event.category,
            centerLatitude: center.latitude, centerLongitude: center.longitude,
            radiusMiles: radius, limit: DetailSupport.similarLimit
        )
        switch result {
        case .success(let matches): uiState.similarEvents = matches.isEmpty ? .unavailable : .content(matches)
        case .failure: uiState.similarEvents = .unavailable
        }
    }

    private func observeSavedState() {
        guard let uid else { return }
        let stream = savedItemRepository.observeIsSaved(uid: uid, entityType: .event, entityId: eventId)
        savedTask = Task { [weak self] in
            for await result in stream {
                guard let self, !Task.isCancelled else { return }
                if case .success(let saved) = result { self.uiState.isSaved = saved }
            }
        }
    }

    private func toggleSave() {
        guard let uid else {
            uiState.transientMessage = "Sign in to save events."
            return
        }
        guard !uiState.isSavePending else { return }
        let wasSaved = uiState.isSaved
        uiState.isSaved = !wasSaved
        uiState.isSavePending = true
        let repository = savedItemRepository
        let id = eventId
        Task { [weak self] in
            let result = wasSaved
                ? await repository.unsaveItem(uid: uid, entityType: .event, entityId: id)
                : await repository.saveItem(uid: uid, entityType: .event, entityId: id)
            guard let self else { return }
            self.uiState.isSavePending = false
            switch result {
            case .success:
                self.analyticsLogger.logEvent("content_saved", params: ["content_type": "event"])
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

    /// Fire-and-forget: a failure never surfaces to the user or blocks the
    /// accompanying action (`ENGAGEMENT_ANALYTICS.md`).
    private func recordEngagement(_ actionType: EngagementActionType, idempotencyKey: String? = nil) {
        let repository = engagementRepository
        let id = eventId
        let businessId = uiState.event?.businessId
        Task {
            _ = await repository.recordEngagement(
                entityType: .event, entityId: id, actionType: actionType,
                businessId: businessId, idempotencyKey: idempotencyKey
            )
        }
    }
}
