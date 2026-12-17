import Foundation

/// Basic analytics cards: aggregate views/saves/directions/ticket-opens per
/// event/special over the last 30 days. Reads only — never writes a total
/// (`analyticsDaily` is Cloud-Function-write-only). Mirrors Android's
/// `BusinessAnalyticsViewModel`.
@MainActor
final class BusinessAnalyticsViewModel: ObservableObject {
    @Published private(set) var uiState = BusinessAnalyticsUiState()

    private let businessId: String
    private let businessManagementRepository: BusinessManagementRepository

    init(businessId: String, dependencies: AppDependencies) {
        self.businessId = businessId
        self.businessManagementRepository = dependencies.businessManagementRepository
        load()
    }

    func onAction(_ action: BusinessAnalyticsAction) {
        switch action {
        case .retry: load()
        }
    }

    private func load() {
        uiState.isLoading = true
        uiState.error = nil
        Task { [weak self] in
            guard let self else { return }
            let repository = businessManagementRepository
            async let eventsResult = repository.getEventsForBusiness(
                businessId: businessId, statuses: [.published, .draft, .expired, .unpublished]
            )
            async let specialsResult = repository.getSpecialsForBusiness(
                businessId: businessId, statuses: [.published, .draft, .expired, .unpublished]
            )
            let (events, specials) = await (eventsResult, specialsResult)
            if let error = events.error, specials.error != nil {
                uiState.isLoading = false
                uiState.error = error
                return
            }
            let now = Date()
            var rows: [AnalyticsRow] = []
            await withTaskGroup(of: (Int, AnalyticsRow).self) { group in
                var order = 0
                for event in events.value ?? [] {
                    let index = order
                    order += 1
                    group.addTask {
                        let summary = await repository.getContentAnalytics(entityType: "event", entityId: event.id, now: now).value
                        return (index, AnalyticsRow(entityType: .event, entityId: event.id, title: event.title, summary: summary))
                    }
                }
                for special in specials.value ?? [] {
                    let index = order
                    order += 1
                    group.addTask {
                        let summary = await repository.getContentAnalytics(entityType: "special", entityId: special.id, now: now).value
                        return (index, AnalyticsRow(entityType: .special, entityId: special.id, title: special.title, summary: summary))
                    }
                }
                var indexed: [(Int, AnalyticsRow)] = []
                for await item in group { indexed.append(item) }
                rows = indexed.sorted { $0.0 < $1.0 }.map(\.1)
            }
            uiState.isLoading = false
            uiState.rows = rows
        }
    }
}
