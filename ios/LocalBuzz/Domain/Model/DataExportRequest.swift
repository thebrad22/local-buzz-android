import Foundation

/// `dataExportRequests/{id}` — owner create/read; processing is server-only.
enum DataExportStatus: String {
    case requested, processing, ready, failed, expired, downloaded, unknown

    static func fromValue(_ value: String?) -> DataExportStatus {
        value.flatMap(DataExportStatus.init(rawValue:)) ?? .unknown
    }

    var displayLabel: String {
        switch self {
        case .requested: return "Requested"
        case .processing: return "Processing"
        case .ready: return "Ready to download"
        case .failed: return "Failed"
        case .expired: return "Expired"
        case .downloaded: return "Downloaded"
        case .unknown: return "Unknown"
        }
    }
}

struct DataExportRequest: Identifiable, Equatable {
    let id: String
    let uid: String
    let status: DataExportStatus
    let failureReason: String?
    let requestedAt: Date?
    let processedAt: Date?
    let expiresAt: Date?
}
