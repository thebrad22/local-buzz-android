import Foundation

/// Mirrors Android's `BusinessDashboardViewModel`.
@MainActor
final class BusinessDashboardViewModel: ObservableObject {
    @Published private(set) var uiState = BusinessDashboardUiState()

    let businessId: String
    private let businessManagementRepository: BusinessManagementRepository
    private let businessRepository: BusinessRepository
    private let authRepository: AuthRepository

    init(businessId: String, dependencies: AppDependencies) {
        self.businessId = businessId
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.businessRepository = dependencies.businessRepository
        self.authRepository = dependencies.authRepository
        load()
    }

    func onAction(_ action: BusinessDashboardAction) {
        switch action {
        case .retry: load()
        case .selectTab(let tab):
            uiState.selectedTab = tab
            loadContent(tab)
        case .publishEvent(let id): runContentAction { await $0.businessManagementRepository.publishEvent(eventId: id) }
        case .unpublishEvent(let id): runContentAction { await $0.businessManagementRepository.unpublishEvent(eventId: id) }
        case .deleteEvent(let id): runContentAction { await $0.businessManagementRepository.softDeleteEvent(eventId: id) }
        case .duplicateEvent(let event):
            runContentAction {
                await $0.businessManagementRepository.duplicateEvent(
                    newEventId: UUID().uuidString, ownerUid: $0.authRepository.currentUser()?.uid ?? "", source: event
                )
            }
        case .publishSpecial(let id): runContentAction { await $0.businessManagementRepository.publishSpecial(specialId: id) }
        case .unpublishSpecial(let id): runContentAction { await $0.businessManagementRepository.unpublishSpecial(specialId: id) }
        case .deleteSpecial(let id): runContentAction { await $0.businessManagementRepository.softDeleteSpecial(specialId: id) }
        case .duplicateSpecial(let special):
            runContentAction {
                await $0.businessManagementRepository.duplicateSpecial(newSpecialId: UUID().uuidString, source: special)
            }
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
                uiState.business = business
                uiState.error = nil
                uiState.profileCompleteness = ProfileCompleteness.calculate(business)
                loadContent(uiState.selectedTab)
            case .failure(let error):
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    private func loadContent(_ tab: ContentTab) {
        uiState.isContentLoading = true
        Task { [weak self] in
            guard let self else { return }
            async let events = businessManagementRepository.getEventsForBusiness(businessId: businessId, statuses: tab.eventStatuses)
            async let specials = businessManagementRepository.getSpecialsForBusiness(businessId: businessId, statuses: tab.specialStatuses)
            let (eventsResult, specialsResult) = await (events, specials)
            uiState.isContentLoading = false
            uiState.events = eventsResult.value ?? []
            uiState.specials = specialsResult.value ?? []
        }
    }

    private func runContentAction<T>(_ block: @escaping (BusinessDashboardViewModel) async -> DomainResult<T>) {
        Task { [weak self] in
            guard let self else { return }
            switch await block(self) {
            case .success: loadContent(uiState.selectedTab)
            case .failure: uiState.transientMessage = "Couldn't complete that action — try again."
            }
        }
    }
}
