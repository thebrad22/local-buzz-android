import Foundation

/// Loads the signed-in user's businesses plus per-business active/draft
/// counts. Mirrors Android's `MyBusinessesViewModel`.
@MainActor
final class MyBusinessesViewModel: ObservableObject {
    @Published private(set) var uiState = MyBusinessesUiState()

    private let businessManagementRepository: BusinessManagementRepository
    private let businessRepository: BusinessRepository
    private let authRepository: AuthRepository

    init(dependencies: AppDependencies) {
        self.businessManagementRepository = dependencies.businessManagementRepository
        self.businessRepository = dependencies.businessRepository
        self.authRepository = dependencies.authRepository
        load()
    }

    func onAction(_ action: MyBusinessesAction) {
        switch action {
        case .retry: load()
        }
    }

    private func load() {
        guard let uid = authRepository.currentUser()?.uid else {
            uiState.isLoading = false
            uiState.businesses = []
            return
        }
        uiState.isLoading = true
        uiState.error = nil
        Task { [weak self] in
            guard let self else { return }
            switch await businessManagementRepository.getMyBusinesses(uid: uid) {
            case .success(let businesses):
                let summaries = await summaries(for: businesses, uid: uid)
                uiState.isLoading = false
                uiState.businesses = summaries
            case .failure(let error):
                uiState.isLoading = false
                uiState.error = error
            }
        }
    }

    /// Per business, concurrently: active events+specials and draft events+specials.
    private func summaries(for businesses: [Business], uid: String) async -> [BusinessSummary] {
        let businessRepository = self.businessRepository
        let management = self.businessManagementRepository
        var byId: [String: BusinessSummary] = [:]
        await withTaskGroup(of: BusinessSummary.self) { group in
            for business in businesses {
                group.addTask {
                    async let activeEvents = businessRepository.getActiveEventsForBusiness(businessId: business.id, limit: 10)
                    async let activeSpecials = businessRepository.getActiveSpecialsForBusiness(businessId: business.id, limit: 10)
                    async let draftEvents = management.getEventsForBusiness(businessId: business.id, statuses: [.draft])
                    async let draftSpecials = management.getSpecialsForBusiness(businessId: business.id, statuses: [.draft])
                    let active = (await activeEvents).value?.count ?? 0
                    let activeS = (await activeSpecials).value?.count ?? 0
                    let drafts = (await draftEvents).value?.count ?? 0
                    let draftsS = (await draftSpecials).value?.count ?? 0
                    return BusinessSummary(
                        business: business,
                        role: business.ownerUid == uid ? .owner : .manager,
                        activeCount: active + activeS,
                        draftCount: drafts + draftsS
                    )
                }
            }
            for await summary in group { byId[summary.business.id] = summary }
        }
        return businesses.compactMap { byId[$0.id] }
    }
}
