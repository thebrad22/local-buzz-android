import FirebaseMessaging
import SwiftUI
import UIKit
import UserNotifications

/// Bridges UIKit push callbacks to the SwiftUI composition root. The app
/// delegate is created by UIKit before `AppDependencies` exists, so
/// `RootView` attaches the services once they do.
final class PushBridge {
    static let shared = PushBridge()
    var tokenService: PushTokenService?
    var router: NotificationRouter?
    /// A token or tap that arrived before `attach` ran.
    var earlyToken: String?
    var earlyTap: (type: String, data: [String: String])?

    func attach(tokenService: PushTokenService, router: NotificationRouter) {
        self.tokenService = tokenService
        self.router = router
        if let token = earlyToken {
            earlyToken = nil
            Task { await tokenService.tokenDidRefresh(token) }
        }
        if let tap = earlyTap {
            earlyTap = nil
            router.handleTap(type: tap.type, data: tap.data)
        }
        // Already-authorized users re-register for APNs each launch.
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            let status = settings.authorizationStatus
            if status == .authorized || status == .provisional {
                DispatchQueue.main.async { UIApplication.shared.registerForRemoteNotifications() }
            }
        }
    }
}

/// Wires APNs → FCM, the foreground presentation policy and tap routing.
/// Mirrors Android's `LocalBuzzMessagingService` + `NotificationRouter`.
final class PushAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, MessagingDelegate {
    func application(_ application: UIApplication, didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]?) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        Messaging.messaging().delegate = self
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Messaging.messaging().apnsToken = deviceToken
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        // Expected on the simulator and when the Push capability isn't enabled.
    }

    func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        guard let service = PushBridge.shared.tokenService else {
            PushBridge.shared.earlyToken = fcmToken
            return
        }
        Task { await service.tokenDidRefresh(fcmToken) }
    }

    /// Foreground presentation: show the banner, sound and badge (Android
    /// shows its heads-up notification in the foreground too).
    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        [.banner, .list, .sound, .badge]
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        let userInfo = response.notification.request.content.userInfo
        let type = userInfo["type"] as? String ?? ""
        var data: [String: String] = [:]
        for (key, value) in userInfo {
            guard let key = key as? String, key != "aps" else { continue }
            if let string = value as? String { data[key] = string }
        }
        await MainActor.run {
            if let router = PushBridge.shared.router {
                router.handleTap(type: type, data: data)
            } else {
                PushBridge.shared.earlyTap = (type, data)
            }
        }
    }
}
