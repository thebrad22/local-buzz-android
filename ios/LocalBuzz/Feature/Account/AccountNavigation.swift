import SwiftUI

/// Account's own sub-destinations. Mirrors Android's `AccountRoutes`.
/// Routes whose screens depend on domains not yet ported (Blocks, Billing,
/// Notifications, feedback/export/deletion repositories, Buzz Guidelines)
/// are not listed — their rows show a "Coming soon" alert (see `AccountFlowView`).
enum AccountRoute: Hashable {
    case editProfile
    case location
    case interests
    case privacy
    case help
    case about
}

/// The Account tab. Owns its own `NavigationStack`; also hosts the
/// business-management graph ("My businesses" → `BusinessManagementRoute.list`)
/// and the shared detail destinations (Saved items).
struct AccountFlowView: View {
    let dependencies: AppDependencies
    let onOpenTrips: () -> Void
    let onSignedOut: () -> Void

    @StateObject private var viewModel: AccountViewModel
    @State private var path = NavigationPath()
    @State private var placeholderMessage: String?

    init(dependencies: AppDependencies, onOpenTrips: @escaping () -> Void, onSignedOut: @escaping () -> Void) {
        self.dependencies = dependencies
        self.onOpenTrips = onOpenTrips
        self.onSignedOut = onSignedOut
        _viewModel = StateObject(wrappedValue: AccountViewModel(dependencies: dependencies))
    }

    var body: some View {
        NavigationStack(path: $path) {
            AccountScreen(
                viewModel: viewModel,
                onEditProfile: { path.append(AccountRoute.editProfile) },
                onOpenSaved: { path.append(DetailRoute.saved) },
                onOpenTrips: onOpenTrips,
                onOpenBusinesses: { path.append(BusinessManagementRoute.list) },
                onOpenSubscription: { comingSoon("Subscription") },
                onOpenLocation: { path.append(AccountRoute.location) },
                onOpenInterests: { path.append(AccountRoute.interests) },
                onOpenNotifications: { comingSoon("Notification settings") },
                onOpenBlockedUsers: { comingSoon("Blocked users") },
                onOpenPrivacy: { path.append(AccountRoute.privacy) },
                onOpenHelp: { path.append(AccountRoute.help) },
                onOpenFeedback: { comingSoon("Send feedback") },
                onOpenAbout: { path.append(AccountRoute.about) },
                onOpenExport: { comingSoon("Export my data") },
                onOpenDelete: { comingSoon("Delete account") },
                onSignedOut: onSignedOut
            )
            .navigationDestination(for: AccountRoute.self) { route in
                destination(for: route)
            }
            .detailDestinations(dependencies: dependencies, path: $path)
            .businessManagementDestinations(dependencies: dependencies, path: $path)
        }
        .alert("Coming soon", isPresented: Binding(get: { placeholderMessage != nil }, set: { if !$0 { placeholderMessage = nil } })) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(placeholderMessage ?? "")
        }
    }

    private func comingSoon(_ feature: String) {
        placeholderMessage = "\(feature) isn't available in the iOS app yet."
    }

    @ViewBuilder
    private func destination(for route: AccountRoute) -> some View {
        switch route {
        case .editProfile:
            EditProfileScreen(
                viewModel: EditProfileViewModel(dependencies: dependencies),
                onNavigateBack: { path.removeLast() }
            )
        case .location:
            LocationSettingsScreen(viewModel: LocationSettingsViewModel(dependencies: dependencies))
        case .interests:
            InterestsScreen(
                viewModel: InterestsViewModel(dependencies: dependencies),
                onNavigateBack: { path.removeLast() }
            )
        case .privacy:
            PrivacyScreen(onOpenGuidelines: { comingSoon("Community Guidelines") })
        case .help:
            HelpScreen(onOpenFeedback: { comingSoon("Send feedback") })
        case .about:
            AboutScreen(onOpenPrivacy: { path.append(AccountRoute.privacy) })
        }
    }
}
