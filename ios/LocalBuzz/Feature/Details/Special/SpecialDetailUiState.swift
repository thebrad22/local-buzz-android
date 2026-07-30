import Foundation

enum SpecialAvailability { case active, startsSoon, expired, unpublished }

/// Special detail's full, typed UI state. Mirrors Android's
/// `SpecialDetailUiState`, including time-derived availability (a special can
/// be `.expired` by its own `expiresAt` even while its stored status still
/// reads published).
struct SpecialDetailUiState {
    var isLoading = true
    var special: Special?
    var business: Business?
    var isSaved = false
    var isSavePending = false
    var similarSpecials: SimilarContentState<NearbyMatch<Special>> = .loading
    var distanceMiles: Double?
    var isShowingCachedData = false
    var error: DomainError?
    var reportSheet: ReportSheetState?
    var transientMessage: String?
    var couponCopiedMessage: String?

    var isUnavailable: Bool { error != nil && special == nil }

    func availability(now: Date) -> SpecialAvailability {
        guard let special else { return .active }
        if special.status == .removed || special.status == .unpublished || special.status == .draft { return .unpublished }
        if special.status == .expired || special.expiresAt <= now { return .expired }
        if special.startsAt > now { return .startsSoon }
        return .active
    }
}

enum SpecialDetailAction {
    case toggleSave
    case share
    case copyCoupon
    case openOffer
    case openDirections
    case openBusiness
    case openSimilarSpecial(String)
    case openReportSheet
    case dismissReportSheet
    case reportReasonSelected(String)
    case reportDetailsChanged(String)
    case submitReport
    case retry
    case transientMessageShown
    case couponCopiedMessageShown
}
