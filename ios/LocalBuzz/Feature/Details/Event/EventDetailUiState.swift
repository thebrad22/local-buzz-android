import Foundation

enum EventAvailability { case active, cancelled, expired, unpublished }

/// Event detail's full, typed UI state (`DETAIL_SCREENS.md`). Supports
/// **partial content**: `similarEvents` failing/being empty never blanks the
/// rest of the screen, and `business` is simply nil (not an error) whenever
/// the event has no `businessId`. Mirrors Android's `EventDetailUiState`.
struct EventDetailUiState {
    var isLoading = true
    var event: Event?
    var business: Business?
    var isSaved = false
    var isSavePending = false
    var similarEvents: SimilarContentState<NearbyMatch<Event>> = .loading
    var distanceMiles: Double?
    /// True only when the main document read came back from Firestore's local
    /// cache ("showing saved information", never claimed fresh).
    var isShowingCachedData = false
    var error: DomainError?
    var reportSheet: ReportSheetState?
    var transientMessage: String?

    var isUnavailable: Bool { error != nil && event == nil }

    var availability: EventAvailability {
        switch event?.status {
        case .cancelled: return .cancelled
        case .expired: return .expired
        case .unpublished, .removed, .draft: return .unpublished
        case .published, .none, .some(.unknown): return .active
        }
    }
}

enum EventDetailAction {
    case toggleSave
    case share
    case addToCalendar
    case openDirections
    case openTicket
    case openSource
    case openBusiness
    case openSimilarEvent(String)
    case openReportSheet
    case dismissReportSheet
    case reportReasonSelected(String)
    case reportDetailsChanged(String)
    case submitReport
    case retry
    case transientMessageShown
}
