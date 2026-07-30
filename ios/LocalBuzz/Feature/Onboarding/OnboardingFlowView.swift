import SwiftUI

/// All 8 steps share one `OnboardingViewModel` instance (a `@StateObject`
/// owned by this coordinator), so step data survives Back/Continue
/// navigation within the flow — the SwiftUI equivalent of Android's
/// nav-graph-scoped Hilt `ViewModel` (`onboardingGraph` in
/// `feature/onboarding/OnboardingNavigation.kt`). Completion is the only
/// step that performs a real write (triggered on that view's `onAppear`).
struct OnboardingFlowView: View {
    let dependencies: AppDependencies
    let onCompleted: () -> Void

    @StateObject private var viewModel: OnboardingViewModel
    @State private var path = NavigationPath()

    init(dependencies: AppDependencies, onCompleted: @escaping () -> Void) {
        self.dependencies = dependencies
        self.onCompleted = onCompleted
        _viewModel = StateObject(
            wrappedValue: OnboardingViewModel(
                authRepository: dependencies.authRepository,
                userRepository: dependencies.userRepository,
                profileImageUploader: DefaultOnboardingProfileImageUploader(firebaseAvailability: dependencies.firebaseAvailability)
            )
        )
    }

    var body: some View {
        NavigationStack(path: $path) {
            NamePhotoView(viewModel: viewModel, onBack: {}, onContinue: { advance(to: .location) })
                .navigationDestination(for: OnboardingStep.self) { step in
                    view(for: step)
                }
        }
    }

    private func advance(to step: OnboardingStep) {
        viewModel.moveForward()
        path.append(step)
    }

    private func goBack() {
        viewModel.moveBack()
        if !path.isEmpty { path.removeLast() }
    }

    @ViewBuilder
    private func view(for step: OnboardingStep) -> some View {
        switch step {
        case .namePhoto:
            NamePhotoView(viewModel: viewModel, onBack: goBack, onContinue: { advance(to: .location) })
        case .location:
            LocationView(viewModel: viewModel, onBack: goBack, onContinue: { advance(to: .searchRadius) })
        case .searchRadius:
            SearchRadiusView(viewModel: viewModel, onBack: goBack, onContinue: { advance(to: .interests) })
        case .interests:
            InterestsView(viewModel: viewModel, onBack: goBack, onContinue: { advance(to: .optionalDetails) })
        case .optionalDetails:
            OptionalDetailsView(viewModel: viewModel, onBack: goBack, onContinue: { advance(to: .notifications) })
        case .notifications:
            NotificationsView(viewModel: viewModel, onBack: goBack, onContinue: { advance(to: .review) })
        case .review:
            ReviewView(
                viewModel: viewModel,
                onBack: goBack,
                onContinue: { advance(to: .completion) },
                onEditStep: { editStep in
                    viewModel.editStep(editStep)
                    path.append(editStep)
                }
            )
        case .completion:
            CompletionView(viewModel: viewModel, onGetStarted: onCompleted)
        }
    }
}
