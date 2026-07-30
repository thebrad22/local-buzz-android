import Foundation

/// Business detail's full, typed UI state. Mirrors Android's
/// `BusinessDetailUiState`.
struct BusinessDetailUiState {
    var isLoading = true
    var business: Business?
    var isSaved = false
    var isSavePending = false
    var openState: BusinessOpenState = .hoursUnavailable
    var openStatusText = "Hours unavailable"
    var activeEvents: [Event] = []
    var activeSpecials: [Special] = []
    var isContentLoading = true
    var distanceMiles: Double?
    var isShowingCachedData = false
    var error: DomainError?
    var reportSheet: ReportSheetState?
    var transientMessage: String?
    var showVerificationExplanation = false

    var isUnavailable: Bool { error != nil && business == nil }
}

enum BusinessDetailAction {
    case toggleSave
    case share
    case call
    case openWebsite
    case openDirections
    case openSocial(String)
    case openEvent(String)
    case openSpecial(String)
    case showVerificationExplanation
    case dismissVerificationExplanation
    case openReportSheet
    case dismissReportSheet
    case reportReasonSelected(String)
    case reportDetailsChanged(String)
    case submitReport
    case retry
    case transientMessageShown
}
