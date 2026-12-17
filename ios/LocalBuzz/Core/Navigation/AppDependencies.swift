import FirebaseMessaging
import Foundation

/// Lightweight composition root — no DI framework, per `IOS_BUILD_PLAN.md`'s
/// cross-cutting decision ("constructor injection + a lightweight composition
/// root... revisit only if the graph grows unmanageable"). Mirrors what
/// Hilt's generated graph provides on Android for the repositories Chunk 4
/// needs (`AuthRepository`, `UserRepository`), constructed once and shared
/// down the view hierarchy via `@EnvironmentObject`/explicit passing.
///
/// Added in Chunk 4 (didn't exist after Chunks 1-3a — those chunks shipped
/// repository *implementations* but nothing wired them together yet). Chunks
/// 5+ are expected to extend this same object with their own repositories
/// rather than each inventing a separate composition mechanism.
final class AppDependencies: ObservableObject {
    let firebaseAvailability: FirebaseAvailability
    let authRepository: AuthRepository
    let userRepository: UserRepository
    let eventRepository: EventRepository
    let specialRepository: SpecialRepository
    let businessRepository: BusinessRepository
    /// Added in Chunk 6 (Explore) — same `DefaultOnboardingLocationService`
    /// instance Chunk 4 already constructs for onboarding, now also exposed
    /// through the promoted `LocationRepository` protocol.
    let locationRepository: LocationRepository
    let savedItemRepository: SavedItemRepository
    let analyticsLogger: AnalyticsLogger
    let locationDiscoveryTrigger: LocationDiscoveryTrigger
    let exploreRepository: ExploreRepository
    let exploreDestinationController: ExploreDestinationController
    let recentSearchesStore: RecentSearchesStore
    /// Added in Chunk 5 (Home) — Chunk 3c's territory (`ReportRepository`)
    /// and Chunk 12's territory (`EntitlementRepository`) hadn't run yet, so
    /// Home ships a real report repository and a no-op entitlement stub,
    /// same "necessary boundary extension" pattern Chunk 6 used for
    /// `NoOpLocationDiscoveryTrigger`.
    let reportRepository: ReportRepository
    let entitlementRepository: EntitlementRepository
    let homeLocationStore: HomeLocationStore
    /// Added in Chunk 8a (Business management data layer) — composes
    /// `businessRepository` with the new "my businesses"/media/analytics
    /// data sources this chunk shipped. See `IOS_BUILD_PLAN.md`'s Chunk 8a
    /// log entry: 3b-2's `ExternalBusinessDiscoveryRepository`/
    /// `ExternalEventDiscoveryRepository` slice is still unwritten and does
    /// not block this.
    let businessManagementRepository: BusinessManagementRepository
    /// Added in Chunk 9a (Trips Core data layer) — the `3c`-scoped Trip/
    /// TripItem data layer Chunk 5's own handoff flagged as still unwritten
    /// (independent of Chunk 8's `3b-2`). See `IOS_BUILD_PLAN.md`'s Chunk 9a
    /// log entry.
    let tripRepository: TripRepository
    /// Added in Chunk 10 (Gemini event discovery data layer) — the real,
    /// source-backed `ExternalEventDiscoveryRepository` this chunk shipped
    /// (`GEMINI_EVENT_DISCOVERY.md`), replacing `NoOpLocationDiscoveryTrigger`
    /// as `locationDiscoveryTrigger`'s backing implementation below. Calls
    /// Gemini directly from the client (never a Cloud Function — this
    /// project has no deployed Functions, Spark plan), same architecture as
    /// Android's own `ExternalEventDiscoveryRepositoryImpl`. Not yet
    /// consumed by any Trips UI (Chunk 9b is unwritten) — available for that
    /// future chunk via `GeminiExternalEventDiscoveryService`.
    let externalEventDiscoveryRepository: ExternalEventDiscoveryRepository
    /// Added in the business-discovery chunk — Gemini-powered discovery of
    /// businesses not yet on LocalBuzz (direct client calls, no Cloud
    /// Function; same architecture as `externalEventDiscoveryRepository`).
    let externalBusinessDiscoveryRepository: ExternalBusinessDiscoveryRepository
    /// Added in Chunk 7 (Detail screens) — fire-and-forget client for the
    /// `recordEngagement` callable (not deployed: Spark plan, same as
    /// Android), used by Event/Special/Business detail.
    let engagementRepository: EngagementRepository
    /// Added in Chunk 7 — carries a Universal Link / deep-link destination
    /// from `onOpenURL` to the Home tab's navigation stack.
    let deepLinkCoordinator: DeepLinkCoordinator
    /// Added in Chunk 14 (Account) — profile/account reads+writes and the
    /// profile-photo upload/delete repository promoted from onboarding.
    let publicProfileRepository: PublicProfileRepository
    let accountRepository: AccountRepository
    let profileImageRepository: ProfileImageRepository
    /// Added in Chunk 14b — feedback, data export and account deletion.
    let privacyRepository: PrivacyRepository
    let dataExportRepository: DataExportRepository
    let accountDeletionRepository: AccountDeletionRepository
    /// Added in Chunk 12 — the real RevenueCat-backed entitlement source.
    /// `entitlementRepository` (the thin protocol Home/Gemini quota read) is
    /// this same instance unless a test injects another.
    let revenueCatRepository: RevenueCatEntitlementRepository
    /// Added in Chunk 13 — notification feed, FCM token and preferences, plus
    /// the push token service and tap router.
    let notificationRepository: NotificationRepository
    let fcmTokenRepository: FcmTokenRepository
    let notificationPreferencesRepository: NotificationPreferencesRepository
    let pushTokenService: PushTokenService
    let notificationRouter: NotificationRouter
    /// Added in 3c-remainder — Buzz channel/message/reaction data and blocks.
    let buzzRepository: BuzzRepository
    let blockRepository: BlockRepository
    /// Added in Chunk 11 — moderator-claim check backing Buzz's moderator actions.
    let buzzModeratorStatus: BuzzModeratorStatusDataSource
    /// Added in Chunk 15 — the privacy-guarded 19-event logger and the Remote Config snapshot.
    let privacyAnalyticsLogger: PrivacyAnalyticsLogger
    let appConfigRepository: AppConfigRepository

    init(
        firebaseAvailability: FirebaseAvailability = DefaultFirebaseAvailability(),
        authRepository: AuthRepository? = nil,
        userRepository: UserRepository? = nil,
        eventRepository: EventRepository? = nil,
        specialRepository: SpecialRepository? = nil,
        businessRepository: BusinessRepository? = nil,
        locationRepository: LocationRepository? = nil,
        savedItemRepository: SavedItemRepository? = nil,
        analyticsLogger: AnalyticsLogger? = nil,
        locationDiscoveryTrigger: LocationDiscoveryTrigger? = nil,
        exploreRepository: ExploreRepository? = nil,
        exploreDestinationController: ExploreDestinationController? = nil,
        recentSearchesStore: RecentSearchesStore? = nil,
        reportRepository: ReportRepository? = nil,
        entitlementRepository: EntitlementRepository? = nil,
        homeLocationStore: HomeLocationStore? = nil,
        businessManagementRepository: BusinessManagementRepository? = nil,
        tripRepository: TripRepository? = nil,
        externalEventDiscoveryRepository: ExternalEventDiscoveryRepository? = nil,
        externalBusinessDiscoveryRepository: ExternalBusinessDiscoveryRepository? = nil,
        engagementRepository: EngagementRepository? = nil,
        deepLinkCoordinator: DeepLinkCoordinator? = nil,
        publicProfileRepository: PublicProfileRepository? = nil,
        accountRepository: AccountRepository? = nil,
        profileImageRepository: ProfileImageRepository? = nil,
        privacyRepository: PrivacyRepository? = nil,
        dataExportRepository: DataExportRepository? = nil,
        accountDeletionRepository: AccountDeletionRepository? = nil,
        revenueCatClient: RevenueCatClient? = nil,
        notificationRepository: NotificationRepository? = nil,
        fcmTokenRepository: FcmTokenRepository? = nil,
        notificationPreferencesRepository: NotificationPreferencesRepository? = nil,
        buzzRepository: BuzzRepository? = nil,
        blockRepository: BlockRepository? = nil,
        buzzModeratorStatus: BuzzModeratorStatusDataSource? = nil,
        privacyAnalyticsLogger: PrivacyAnalyticsLogger? = nil,
        appConfigRepository: AppConfigRepository? = nil
    ) {
        self.firebaseAvailability = firebaseAvailability
        self.authRepository = authRepository ?? FirebaseAuthRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.userRepository = userRepository ?? UserRepositoryImpl(firebaseAvailability: firebaseAvailability)
        let resolvedEventRepository = eventRepository ?? EventRepositoryImpl(firebaseAvailability: firebaseAvailability)
        let resolvedSpecialRepository = specialRepository ?? SpecialRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.eventRepository = resolvedEventRepository
        self.specialRepository = resolvedSpecialRepository
        let resolvedBusinessRepository = businessRepository ?? BusinessRepositoryImpl(
            firebaseAvailability: firebaseAvailability,
            eventRepository: resolvedEventRepository,
            specialRepository: resolvedSpecialRepository
        )
        self.businessRepository = resolvedBusinessRepository
        let resolvedLocationRepository = locationRepository ?? DefaultOnboardingLocationService()
        self.locationRepository = resolvedLocationRepository
        self.savedItemRepository = savedItemRepository ?? SavedItemRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.analyticsLogger = analyticsLogger ?? DefaultAnalyticsLogger(firebaseAvailability: firebaseAvailability)
        self.exploreRepository = exploreRepository ?? ExploreRepositoryImpl(
            searchDataSource: FirestoreExploreSearchDataSource(
                eventRepository: resolvedEventRepository,
                specialRepository: resolvedSpecialRepository,
                businessRepository: resolvedBusinessRepository
            )
        )
        self.exploreDestinationController = exploreDestinationController ?? ExploreDestinationController(
            locationRepository: resolvedLocationRepository,
            exploreDestinationStore: UserDefaultsExploreDestinationStore(),
            userRepository: self.userRepository
        )
        self.recentSearchesStore = recentSearchesStore ?? UserDefaultsRecentSearchesStore()
        self.reportRepository = reportRepository ?? ReportRepositoryImpl(firebaseAvailability: firebaseAvailability)
        // Chunk 12: real RevenueCat-backed repository replaces the no-op stub.
        let publicApiKey = RevenueCatAvailability.publicApiKey
        let resolvedRevenueCatClient = revenueCatClient ?? LiveRevenueCatClient()
        let resolvedRevenueCatRepository = RevenueCatEntitlementRepository(
            client: resolvedRevenueCatClient,
            identityCoordinator: RevenueCatIdentityCoordinator(
                client: resolvedRevenueCatClient,
                authRepository: self.authRepository,
                publicApiKey: publicApiKey
            ),
            publicApiKey: publicApiKey
        )
        self.revenueCatRepository = resolvedRevenueCatRepository
        self.entitlementRepository = entitlementRepository ?? resolvedRevenueCatRepository
        self.homeLocationStore = homeLocationStore ?? UserDefaultsHomeLocationStore()
        self.businessManagementRepository = businessManagementRepository ?? BusinessManagementRepositoryImpl(
            firebaseAvailability: firebaseAvailability,
            businessRepository: resolvedBusinessRepository,
            myBusinessesDataSource: DefaultMyBusinessesDataSource(firebaseAvailability: firebaseAvailability),
            businessMediaDataSource: DefaultBusinessMediaDataSource(firebaseAvailability: firebaseAvailability),
            businessAnalyticsDataSource: DefaultBusinessAnalyticsDataSource(firebaseAvailability: firebaseAvailability)
        )
        self.tripRepository = tripRepository ?? TripRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.engagementRepository = engagementRepository ?? EngagementRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.deepLinkCoordinator = deepLinkCoordinator ?? DeepLinkCoordinator()
        let resolvedPublicProfileRepository = publicProfileRepository ?? PublicProfileRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.publicProfileRepository = resolvedPublicProfileRepository
        self.accountRepository = accountRepository ?? AccountRepositoryImpl(
            firebaseAvailability: firebaseAvailability,
            userRepository: self.userRepository,
            publicProfileRepository: resolvedPublicProfileRepository
        )
        self.profileImageRepository = profileImageRepository ?? ProfileImageRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.privacyRepository = privacyRepository ?? PrivacyRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.dataExportRepository = dataExportRepository ?? DataExportRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.accountDeletionRepository = accountDeletionRepository ?? AccountDeletionRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.notificationRepository = notificationRepository ?? NotificationRepositoryImpl(firebaseAvailability: firebaseAvailability)
        let resolvedFcmTokenRepository = fcmTokenRepository ?? FcmTokenRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.fcmTokenRepository = resolvedFcmTokenRepository
        self.notificationPreferencesRepository = notificationPreferencesRepository
            ?? NotificationPreferencesRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.pushTokenService = PushTokenService(
            authRepository: self.authRepository,
            fcmTokenRepository: resolvedFcmTokenRepository,
            tokenProvider: { firebaseAvailability.isConfigured ? (try? await Messaging.messaging().token()) : nil }
        )
        self.buzzRepository = buzzRepository ?? BuzzRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.blockRepository = blockRepository ?? BlockRepositoryImpl(firebaseAvailability: firebaseAvailability)
        self.buzzModeratorStatus = buzzModeratorStatus ?? FirebaseBuzzModeratorStatusDataSource(firebaseAvailability: firebaseAvailability)
        self.privacyAnalyticsLogger = privacyAnalyticsLogger ?? DefaultPrivacyAnalyticsLogger(analyticsLogger: self.analyticsLogger)
        self.appConfigRepository = appConfigRepository ?? DefaultAppConfigRepository(firebaseAvailability: firebaseAvailability)
        let resolvedAuthRepository = self.authRepository
        self.notificationRouter = NotificationRouter(
            deepLinkCoordinator: self.deepLinkCoordinator,
            isSignedIn: { resolvedAuthRepository.currentUser() != nil }
        )
        // Begin identity tracking + the first CustomerInfo refresh at launch.
        // Skipped when Firebase isn't configured (previews/tests): the
        // coordinator listens to Firebase Auth.
        if firebaseAvailability.isConfigured { resolvedRevenueCatRepository.start() }
        let resolvedExternalEventDiscoveryRepository = externalEventDiscoveryRepository ?? ExternalEventDiscoveryRepositoryImpl(
            firebaseAvailability: firebaseAvailability,
            quotaClient: EventDiscoveryQuotaClient(entitlementRepository: self.entitlementRepository),
            eventRepository: resolvedEventRepository,
            // Reuses the same `DefaultOnboardingLocationService` instance
            // already held for `locationRepository` when possible (avoids a
            // second live `CLLocationManager`); falls back to a fresh one
            // for a test double that only implements `LocationRepository`.
            locationService: resolvedLocationRepository as? OnboardingLocationService ?? DefaultOnboardingLocationService()
        )
        self.externalEventDiscoveryRepository = resolvedExternalEventDiscoveryRepository
        self.externalBusinessDiscoveryRepository = externalBusinessDiscoveryRepository ?? ExternalBusinessDiscoveryRepositoryImpl(
            firebaseAvailability: firebaseAvailability,
            quotaClient: BusinessDiscoveryQuotaClient(entitlementRepository: self.entitlementRepository),
            businessRepository: resolvedBusinessRepository,
            locationService: resolvedLocationRepository as? OnboardingLocationService ?? DefaultOnboardingLocationService(),
            eventDiscoveryRepository: resolvedExternalEventDiscoveryRepository
        )
        self.locationDiscoveryTrigger = locationDiscoveryTrigger ?? DefaultLocationDiscoveryTrigger(
            firebaseAvailability: firebaseAvailability,
            discoveryRepository: resolvedExternalEventDiscoveryRepository
        )
    }
}
