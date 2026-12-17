import SwiftUI

/// Business-management destinations — mirrors Android's
/// `BusinessManagementRoutes` + `businessManagementGraph`. Pushed onto the
/// enclosing tab's `NavigationPath`; the **Account tab (Chunk 14)** is the
/// entry point and appends `.list` (Android reaches this graph from Account →
/// "My Businesses", `feature/business/INTEGRATION_REQUIREMENTS.md`).
///
/// The host stack must ALSO register `.detailDestinations(...)` — the
/// dashboard's "View listing"/"View public page" push `DetailRoute`s (Chunk 7).
enum BusinessManagementRoute: Hashable {
    case list
    case register
    /// Reached from business discovery's "Claim this business" — the same wizard, seeded from the candidate.
    case registerPrefilled(RegisterBusinessPrefill)
    case dashboard(businessId: String)
    case edit(businessId: String)
    case verification(businessId: String)
    case createEvent(businessId: String)
    case editEvent(businessId: String, eventId: String)
    case createSpecial(businessId: String)
    case editSpecial(businessId: String, specialId: String)
    case analytics(businessId: String)
}

extension View {
    /// Registers the business-management destinations on the enclosing
    /// `NavigationStack`. `path` is that stack's own `NavigationPath`.
    func businessManagementDestinations(dependencies: AppDependencies, path: Binding<NavigationPath>) -> some View {
        navigationDestination(for: BusinessManagementRoute.self) { route in
            BusinessManagementDestinationView(route: route, dependencies: dependencies, path: path)
        }
    }
}

private struct BusinessManagementDestinationView: View {
    let route: BusinessManagementRoute
    let dependencies: AppDependencies
    @Binding var path: NavigationPath

    var body: some View {
        switch route {
        case .list:
            MyBusinessesContainer(dependencies: dependencies, path: $path)
        case .register:
            RegisterBusinessContainer(dependencies: dependencies, prefill: nil, path: $path)
        case .registerPrefilled(let prefill):
            RegisterBusinessContainer(dependencies: dependencies, prefill: prefill, path: $path)
        case .dashboard(let id):
            BusinessDashboardContainer(businessId: id, dependencies: dependencies, path: $path)
        case .edit(let id):
            EditBusinessContainer(businessId: id, dependencies: dependencies, path: $path)
        case .verification(let id):
            BusinessVerificationContainer(businessId: id, dependencies: dependencies, path: $path)
        case .createEvent(let businessId):
            EventEditorContainer(businessId: businessId, eventId: nil, dependencies: dependencies, path: $path)
        case .editEvent(let businessId, let eventId):
            EventEditorContainer(businessId: businessId, eventId: eventId, dependencies: dependencies, path: $path)
        case .createSpecial(let businessId):
            SpecialEditorContainer(businessId: businessId, specialId: nil, dependencies: dependencies, path: $path)
        case .editSpecial(let businessId, let specialId):
            SpecialEditorContainer(businessId: businessId, specialId: specialId, dependencies: dependencies, path: $path)
        case .analytics(let id):
            BusinessAnalyticsContainer(businessId: id, dependencies: dependencies, path: $path)
        }
    }
}

// Each container owns its ViewModel via `@StateObject` so it is created once per
// pushed stack entry (not on every parent re-render).

private struct MyBusinessesContainer: View {
    @StateObject private var viewModel: MyBusinessesViewModel
    @Binding var path: NavigationPath

    init(dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: MyBusinessesViewModel(dependencies: dependencies))
        _path = path
    }

    var body: some View {
        MyBusinessesScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onRegisterBusiness: { path.append(BusinessManagementRoute.register) },
            onOpenBusiness: { path.append(BusinessManagementRoute.dashboard(businessId: $0)) }
        )
    }
}

private struct RegisterBusinessContainer: View {
    @StateObject private var viewModel: RegisterBusinessViewModel
    @Binding var path: NavigationPath

    init(dependencies: AppDependencies, prefill: RegisterBusinessPrefill?, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: RegisterBusinessViewModel(dependencies: dependencies, prefill: prefill))
        _path = path
    }

    var body: some View {
        RegisterBusinessScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            // `popUpTo(Register) { inclusive }` then navigate to the dashboard.
            onFinished: { businessId in
                path.removeLast()
                path.append(BusinessManagementRoute.dashboard(businessId: businessId))
            }
        )
    }
}

private struct BusinessDashboardContainer: View {
    @StateObject private var viewModel: BusinessDashboardViewModel
    @Binding var path: NavigationPath

    init(businessId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: BusinessDashboardViewModel(businessId: businessId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        BusinessDashboardScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onEditBusiness: { path.append(BusinessManagementRoute.edit(businessId: $0)) },
            onVerification: { path.append(BusinessManagementRoute.verification(businessId: $0)) },
            onAnalytics: { path.append(BusinessManagementRoute.analytics(businessId: $0)) },
            onCreateEvent: { path.append(BusinessManagementRoute.createEvent(businessId: $0)) },
            onEditEvent: { path.append(BusinessManagementRoute.editEvent(businessId: $0, eventId: $1)) },
            onCreateSpecial: { path.append(BusinessManagementRoute.createSpecial(businessId: $0)) },
            onEditSpecial: { path.append(BusinessManagementRoute.editSpecial(businessId: $0, specialId: $1)) },
            onOpenPublishedEvent: { path.append(DetailRoute.event(id: $0)) },
            onOpenPublishedSpecial: { path.append(DetailRoute.special(id: $0)) },
            onOpenPublicBusiness: { path.append(DetailRoute.business(id: $0)) }
        )
    }
}

private struct EditBusinessContainer: View {
    @StateObject private var viewModel: EditBusinessViewModel
    @Binding var path: NavigationPath

    init(businessId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: EditBusinessViewModel(businessId: businessId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        EditBusinessScreen(viewModel: viewModel, onNavigateBack: { path.removeLast() }, onSaved: { path.removeLast() })
    }
}

private struct BusinessVerificationContainer: View {
    @StateObject private var viewModel: BusinessVerificationViewModel
    @Binding var path: NavigationPath

    init(businessId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: BusinessVerificationViewModel(businessId: businessId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        BusinessVerificationScreen(viewModel: viewModel, onNavigateBack: { path.removeLast() }, onSubmitted: { path.removeLast() })
    }
}

private struct BusinessAnalyticsContainer: View {
    @StateObject private var viewModel: BusinessAnalyticsViewModel
    @Binding var path: NavigationPath

    init(businessId: String, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        _viewModel = StateObject(wrappedValue: BusinessAnalyticsViewModel(businessId: businessId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        BusinessAnalyticsScreen(viewModel: viewModel, onNavigateBack: { path.removeLast() })
    }
}

private struct EventEditorContainer: View {
    @StateObject private var viewModel: EventEditorViewModel
    @Binding var path: NavigationPath
    let businessId: String

    init(businessId: String, eventId: String?, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        self.businessId = businessId
        _viewModel = StateObject(wrappedValue: EventEditorViewModel(businessId: businessId, eventId: eventId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        EventEditorScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onDeleted: { path.removeLast() },
            // Both the create and edit routes sit directly above the dashboard, so
            // Android's two `popUpTo` variants both reduce to "replace this route".
            onDuplicated: { newId in
                path.removeLast()
                path.append(BusinessManagementRoute.editEvent(businessId: businessId, eventId: newId))
            }
        )
    }
}

private struct SpecialEditorContainer: View {
    @StateObject private var viewModel: SpecialEditorViewModel
    @Binding var path: NavigationPath
    let businessId: String

    init(businessId: String, specialId: String?, dependencies: AppDependencies, path: Binding<NavigationPath>) {
        self.businessId = businessId
        _viewModel = StateObject(wrappedValue: SpecialEditorViewModel(businessId: businessId, specialId: specialId, dependencies: dependencies))
        _path = path
    }

    var body: some View {
        SpecialEditorScreen(
            viewModel: viewModel,
            onNavigateBack: { path.removeLast() },
            onDeleted: { path.removeLast() },
            onDuplicated: { newId in
                path.removeLast()
                path.append(BusinessManagementRoute.editSpecial(businessId: businessId, specialId: newId))
            }
        )
    }
}
