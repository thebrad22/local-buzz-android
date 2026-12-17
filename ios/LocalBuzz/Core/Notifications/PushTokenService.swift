import CryptoKit
import FirebaseMessaging
import Foundation

/// Per-install random UUID, persisted locally, so a rotated FCM token updates
/// the same `fcmTokens/{uid}/tokens/{tokenId}` document. Mirrors Android's
/// `DeviceIdentifierStore`.
protocol DeviceIdentifierStore {
    func getOrCreateDeviceId() -> String
}

final class UserDefaultsDeviceIdentifierStore: DeviceIdentifierStore {
    private let defaults: UserDefaults
    private let key = "localbuzz.fcm.deviceId"

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    func getOrCreateDeviceId() -> String {
        if let existing = defaults.string(forKey: key), !existing.isEmpty { return existing }
        let created = UUID().uuidString
        defaults.set(created, forKey: key)
        return created
    }
}

/// SHA-256 hex of the device id, first 32 chars. Mirrors Android's `deriveFcmTokenId`.
func deriveFcmTokenId(deviceId: String) -> String {
    let digest = SHA256.hash(data: Data(deviceId.utf8))
    let hex = digest.map { String(format: "%02x", $0) }.joined()
    return String(hex.prefix(32))
}

/// Registers/removes/touches this install's FCM token for the signed-in user.
/// Folds Android's `RegisterFcmTokenUseCase`, `RemoveFcmTokenUseCase` and
/// `TouchFcmTokenLastSeenUseCase` into one type. `platform` is always `ios`.
final class PushTokenService {
    static let touchThrottle: TimeInterval = 4 * 60 * 60

    private let authRepository: AuthRepository
    private let fcmTokenRepository: FcmTokenRepository
    private let deviceIdStore: DeviceIdentifierStore
    private let tokenProvider: () async -> String?
    private let now: () -> Date
    private let lock = NSLock()
    private var cachedToken: String?

    init(
        authRepository: AuthRepository,
        fcmTokenRepository: FcmTokenRepository,
        deviceIdStore: DeviceIdentifierStore = UserDefaultsDeviceIdentifierStore(),
        tokenProvider: @escaping () async -> String? = { try? await Messaging.messaging().token() },
        now: @escaping () -> Date = { Date() }
    ) {
        self.authRepository = authRepository
        self.fcmTokenRepository = fcmTokenRepository
        self.deviceIdStore = deviceIdStore
        self.tokenProvider = tokenProvider
        self.now = now
    }

    var tokenId: String { deriveFcmTokenId(deviceId: deviceIdStore.getOrCreateDeviceId()) }

    /// Called from `MessagingDelegate.messaging(_:didReceiveRegistrationToken:)`.
    func tokenDidRefresh(_ token: String?) async {
        lock.lock(); cachedToken = token; lock.unlock()
        await registerCurrentToken()
    }

    /// Registers the current token for the signed-in, verified user (no-op otherwise).
    func registerCurrentToken() async {
        guard let uid = authRepository.currentUser()?.uid else { return }
        lock.lock(); var token = cachedToken; lock.unlock()
        if token == nil {
            token = await tokenProvider()
            lock.lock(); cachedToken = token; lock.unlock()
        }
        guard let token, !token.isEmpty else { return }
        _ = await fcmTokenRepository.registerToken(
            uid: uid,
            tokenId: tokenId,
            token: token,
            platform: .ios,
            appVersion: AppVersionInfo.versionName,
            deviceLabel: nil
        )
    }

    /// Skips the write when `lastSeenAt` is within 4 hours.
    func touchLastSeenIfStale() async {
        guard let uid = authRepository.currentUser()?.uid else { return }
        let id = tokenId
        if case .success(let lastSeen) = await fcmTokenRepository.getLastSeenAt(uid: uid, tokenId: id) {
            guard let lastSeen else { return }
            if now().timeIntervalSince(lastSeen) < Self.touchThrottle { return }
            _ = await fcmTokenRepository.touchLastSeen(uid: uid, tokenId: id)
        }
    }

    /// Deletes this install's token doc. Must run with the pre-sign-out uid,
    /// before `AuthRepository.signOut()`, or Firestore rules reject it.
    func removeToken(uid: String) async {
        _ = await fcmTokenRepository.deleteToken(uid: uid, tokenId: tokenId)
    }
}

/// Persists a tapped notification's raw type/data while the user is signed
/// out or mid-onboarding. The raw values are re-resolved through the
/// allowlist at consume time. Mirrors Android's `PendingNotificationDeepLinkStore`.
final class PendingNotificationDeepLinkStore {
    private let defaults: UserDefaults
    private let typeKey = "localbuzz.pendingNotification.type"
    private let dataKey = "localbuzz.pendingNotification.data"

    init(defaults: UserDefaults = .standard) { self.defaults = defaults }

    func save(type: String, data: [String: String]) {
        defaults.set(type, forKey: typeKey)
        defaults.set(data, forKey: dataKey)
    }

    func consume() -> (type: String, data: [String: String])? {
        guard let type = defaults.string(forKey: typeKey) else { return nil }
        let data = defaults.dictionary(forKey: dataKey) as? [String: String] ?? [:]
        defaults.removeObject(forKey: typeKey)
        defaults.removeObject(forKey: dataKey)
        return (type, data)
    }
}

struct BuzzThreadTarget: Hashable {
    let channelId: String
    let messageId: String
}

/// Carries a notification tap to the tab stacks. Event/Special/Business go
/// through the shared `DeepLinkCoordinator` (same routes as Universal Links);
/// trip and Buzz-thread taps are published for their tabs, and account-area /
/// unresolvable taps don't navigate (same as Android).
final class NotificationRouter: ObservableObject {
    @Published private(set) var pendingTripId: String?
    @Published private(set) var pendingBuzzThread: BuzzThreadTarget?

    private let deepLinkCoordinator: DeepLinkCoordinator
    private let pendingStore: PendingNotificationDeepLinkStore
    private let isSignedIn: () -> Bool

    init(deepLinkCoordinator: DeepLinkCoordinator, pendingStore: PendingNotificationDeepLinkStore = PendingNotificationDeepLinkStore(), isSignedIn: @escaping () -> Bool) {
        self.deepLinkCoordinator = deepLinkCoordinator
        self.pendingStore = pendingStore
        self.isSignedIn = isSignedIn
    }

    /// Stores the tap and routes it now if the user is signed in; otherwise it
    /// stays pending until `consumePending()` runs after reaching Main.
    func handleTap(type: String, data: [String: String]) {
        pendingStore.save(type: type, data: data)
        if isSignedIn() { consumePending() }
    }

    func consumePending() {
        guard let pending = pendingStore.consume() else { return }
        route(resolveNotificationDestination(type: pending.type, data: pending.data))
    }

    func route(_ destination: NotificationDestination) {
        switch destination {
        case .event(let id): deepLinkCoordinator.open(.event(id: id))
        case .special(let id): deepLinkCoordinator.open(.special(id: id))
        case .business(let id): deepLinkCoordinator.open(.business(id: id))
        case .trip(let id): pendingTripId = id
        case .buzzThread(let channelId, let messageId): pendingBuzzThread = BuzzThreadTarget(channelId: channelId, messageId: messageId)
        case .accountArea, .unresolvable: break
        }
    }

    func consumeTrip() { pendingTripId = nil }
    func consumeBuzzThread() { pendingBuzzThread = nil }
}
