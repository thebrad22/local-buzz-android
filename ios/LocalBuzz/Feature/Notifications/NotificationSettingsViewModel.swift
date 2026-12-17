import Foundation
import UIKit
import UserNotifications

/// Android's `PermissionState` mapped to iOS authorization.
enum NotificationPermissionStatus: Equatable {
    case notRequested   // .notDetermined
    case denied         // not used on iOS (a denial is permanent) — kept for parity
    case permanentlyDenied
    case granted        // .authorized / .provisional / .ephemeral

    static func from(_ status: UNAuthorizationStatus) -> NotificationPermissionStatus {
        switch status {
        case .notDetermined: return .notRequested
        case .denied: return .permanentlyDenied
        case .authorized, .provisional, .ephemeral: return .granted
        @unknown default: return .notRequested
        }
    }
}

/// The nine per-category toggles, in Android's display order.
enum NotificationToggle: CaseIterable {
    case savedEventReminders, eventChanges, expiringSpecials, weekendRecommendations, buzzReplies
    case businessVerification, businessPostExpiration, tripReminders, marketing

    var title: String {
        switch self {
        case .savedEventReminders: return "Event reminders"
        case .eventChanges: return "Event changes"
        case .expiringSpecials: return "Expiring specials"
        case .weekendRecommendations: return "Weekend recommendations"
        case .buzzReplies: return "Buzz replies & reactions"
        case .businessVerification: return "Business verification updates"
        case .businessPostExpiration: return "Business post expiration"
        case .tripReminders: return "Trip reminders"
        case .marketing: return "Marketing and promotions"
        }
    }

    var detail: String {
        switch self {
        case .savedEventReminders: return "Reminders for events you've saved"
        case .eventChanges: return "Updates when a saved event changes or is cancelled"
        case .expiringSpecials: return "Alerts when a saved special is about to expire"
        case .weekendRecommendations: return "Suggestions for things to do this weekend"
        case .buzzReplies: return "Replies and reactions to your Buzz messages — combined under one setting for now"
        case .businessVerification: return "Updates on your business verification status"
        case .businessPostExpiration: return "Alerts when your business posts are about to expire"
        case .tripReminders: return "Reminders for upcoming trip items"
        case .marketing: return "Occasional news and promotions from LocalBuzz (off by default)"
        }
    }

    func value(in prefs: NotificationPreferences) -> Bool {
        switch self {
        case .savedEventReminders: return prefs.savedEventReminders
        case .eventChanges: return prefs.eventChanges
        case .expiringSpecials: return prefs.expiringSpecials
        case .weekendRecommendations: return prefs.weekendRecommendations
        case .buzzReplies: return prefs.buzzReplies
        case .businessVerification: return prefs.businessVerification
        case .businessPostExpiration: return prefs.businessPostExpiration
        case .tripReminders: return prefs.tripReminders
        case .marketing: return prefs.marketing
        }
    }

    func setting(_ value: Bool, in prefs: NotificationPreferences) -> NotificationPreferences {
        var copy = prefs
        switch self {
        case .savedEventReminders: copy.savedEventReminders = value
        case .eventChanges: copy.eventChanges = value
        case .expiringSpecials: copy.expiringSpecials = value
        case .weekendRecommendations: copy.weekendRecommendations = value
        case .buzzReplies: copy.buzzReplies = value
        case .businessVerification: copy.businessVerification = value
        case .businessPostExpiration: copy.businessPostExpiration = value
        case .tripReminders: copy.tripReminders = value
        case .marketing: copy.marketing = value
        }
        return copy
    }
}

struct NotificationSettingsUiState: Equatable {
    var isLoading = true
    var isSignedIn = true
    var errorMessage: String?
    var preferences = NotificationPreferences()
    var permission: NotificationPermissionStatus = .notRequested
    var transientMessage: String?
}

/// Mirrors Android's `NotificationSettingsViewModel`.
@MainActor
final class NotificationSettingsViewModel: ObservableObject {
    @Published private(set) var uiState = NotificationSettingsUiState()

    private let repository: NotificationPreferencesRepository
    private let uid: String?
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        repository = dependencies.notificationPreferencesRepository
        uid = dependencies.authRepository.currentUser()?.uid
        start()
        refreshPermission()
    }

    deinit { observeTask?.cancel() }

    func retry() {
        uiState.isLoading = true
        uiState.errorMessage = nil
        start()
    }

    private func start() {
        observeTask?.cancel()
        guard let uid else {
            uiState.isLoading = false
            uiState.isSignedIn = false
            return
        }
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.repository.observePreferences(uid: uid) {
                if Task.isCancelled { return }
                switch result {
                case .success(let prefs):
                    self.uiState.preferences = prefs
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = nil
                case .failure:
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = "Couldn't load your notification settings."
                }
            }
        }
    }

    /// Re-read on appear and on app resume (the user may have flipped it in Settings).
    func refreshPermission() {
        UNUserNotificationCenter.current().getNotificationSettings { [weak self] settings in
            let status = NotificationPermissionStatus.from(settings.authorizationStatus)
            DispatchQueue.main.async {
                self?.uiState.permission = status
                if status == .granted { UIApplication.shared.registerForRemoteNotifications() }
            }
        }
    }

    func requestPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { [weak self] _, _ in
            DispatchQueue.main.async { self?.refreshPermission() }
        }
    }

    func openSystemSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { UIApplication.shared.open(url) }
    }

    /// Optimistic: update locally, revert + message on failure.
    func setToggle(_ toggle: NotificationToggle, _ value: Bool) {
        guard let uid else { return }
        let previous = uiState.preferences
        let updated = toggle.setting(value, in: previous)
        uiState.preferences = updated
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await self.repository.updatePreferences(uid: uid, preferences: updated) {
                self.uiState.preferences = previous
                self.uiState.transientMessage = "Couldn't save — try again."
            }
        }
    }

    func transientMessageShown() { uiState.transientMessage = nil }
}
