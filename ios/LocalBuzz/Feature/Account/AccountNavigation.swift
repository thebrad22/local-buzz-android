import SwiftUI

/// Account's own sub-destinations. Mirrors Android's `AccountRoutes`.
/// Routes whose screens depend on domains not yet ported (Buzz Guidelines)
/// are not listed — their rows show a "Coming soon" alert (see `AccountFlowView`).
enum AccountRoute: Hashable {
    case editProfile
    case location
    case interests
    case privacy
    case help
    case about
    case feedback
    case export
    case delete
    case subscriptionStatus
    case paywall
    case notificationSettings
    case blockedUsers
    case guidelines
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
                onOpenSubscription: { path.append(AccountRoute.subscriptionStatus) },
                onOpenLocation: { path.append(AccountRoute.location) },
                onOpenInterests: { path.append(AccountRoute.interests) },
                onOpenNotifications: { path.append(AccountRoute.notificationSettings) },
                onOpenBlockedUsers: { path.append(AccountRoute.blockedUsers) },
                onOpenPrivacy: { path.append(AccountRoute.privacy) },
                onOpenHelp: { path.append(AccountRoute.help) },
                onOpenFeedback: { path.append(AccountRoute.feedback) },
                onOpenAbout: { path.append(AccountRoute.about) },
                onOpenExport: { path.append(AccountRoute.export) },
                onOpenDelete: { path.append(AccountRoute.delete) },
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
            StateObjectHost(EditProfileViewModel(dependencies: dependencies)) { vm in
                EditProfileScreen(viewModel: vm, onNavigateBack: { path.removeLast() })
            }
        case .location:
            StateObjectHost(LocationSettingsViewModel(dependencies: dependencies)) { vm in
                LocationSettingsScreen(viewModel: vm)
            }
        case .interests:
            StateObjectHost(InterestsViewModel(dependencies: dependencies)) { vm in
                InterestsScreen(viewModel: vm, onNavigateBack: { path.removeLast() })
            }
        case .privacy:
            PrivacyScreen(onOpenGuidelines: { path.append(AccountRoute.guidelines) })
        case .help:
            HelpScreen(onOpenFeedback: { path.append(AccountRoute.feedback) })
        case .about:
            AboutScreen(onOpenPrivacy: { path.append(AccountRoute.privacy) })
        case .guidelines:
            BuzzGuidelinesScreen()
        case .blockedUsers:
            StateObjectHost(BlockedUsersViewModel(dependencies: dependencies)) { vm in
                BlockedUsersScreen(viewModel: vm)
            }
        case .notificationSettings:
            StateObjectHost(NotificationSettingsViewModel(dependencies: dependencies)) { vm in
                NotificationSettingsScreen(viewModel: vm)
            }
        case .subscriptionStatus:
            StateObjectHost(AccountSubscriptionViewModel(dependencies: dependencies)) { vm in
                AccountSubscriptionScreen(viewModel: vm, onUpgrade: { path.append(AccountRoute.paywall) })
            }
        case .paywall:
            StateObjectHost(SubscriptionViewModel(dependencies: dependencies)) { vm in
                SubscriptionScreen(viewModel: vm, onNavigateBack: { path.removeLast() })
            }
        case .feedback:
            StateObjectHost(FeedbackViewModel(dependencies: dependencies)) { vm in
                FeedbackScreen(viewModel: vm, onNavigateBack: { path.removeLast() })
            }
        case .export:
            StateObjectHost(DataExportViewModel(dependencies: dependencies)) { vm in
                DataExportScreen(viewModel: vm)
            }
        case .delete:
            StateObjectHost(AccountDeletionViewModel(dependencies: dependencies)) { vm in
                AccountDeletionScreen(
                    viewModel: vm,
                    onNavigateBack: { path.removeLast() },
                    onDeletionRequested: onSignedOut
                )
            }
        }
    }
}

/// Owns a destination's ViewModel via `@StateObject` so a re-render of the
/// host stack (e.g. the "Coming soon" alert state changing) doesn't recreate
/// it and drop in-progress form state.
struct StateObjectHost<VM: ObservableObject, Content: View>: View {
    @StateObject private var viewModel: VM
    private let content: (VM) -> Content

    init(_ make: @autoclosure @escaping () -> VM, @ViewBuilder content: @escaping (VM) -> Content) {
        _viewModel = StateObject(wrappedValue: make())
        self.content = content
    }

    var body: some View { content(viewModel) }
}
