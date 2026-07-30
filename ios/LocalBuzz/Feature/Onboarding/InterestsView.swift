import SwiftUI

/// Ported from `feature/onboarding/InterestsScreen.kt`.
struct InterestsView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void

    private static let columns = [GridItem(.adaptive(minimum: 160), spacing: 4)]

    private func icon(for category: InterestCategory) -> String {
        switch category {
        case .foodAndDrink: return "fork.knife"
        case .liveMusic: return "music.note"
        case .nightlife: return "moon.stars.fill"
        case .sports: return "sportscourt.fill"
        case .family: return "figure.2.and.child.holdinghands"
        case .outdoors: return "figure.walk"
        case .artsCulture: return "paintpalette.fill"
        case .shopping: return "bag.fill"
        case .community: return "person.3.fill"
        case .festivals: return "party.popper.fill"
        case .wellness: return "figure.mind.and.body"
        case .travel: return "airplane"
        }
    }

    var body: some View {
        OnboardingStepScaffold(
            step: .interests,
            title: "What are you into?",
            subtitle: "Pick a few to personalize Home. Skip if you'd rather see everything.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue
        ) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                HStack {
                    Button("Select all", action: viewModel.selectAllInterests)
                    Button("Clear", action: viewModel.clearInterests)
                }
                .font(LocalBuzzTextStyles.bodyMedium)

                LazyVGrid(columns: Self.columns, spacing: 4) {
                    ForEach(InterestCategory.allCases, id: \.rawValue) { category in
                        FilterChip(
                            label: category.displayName,
                            isSelected: viewModel.selectedInterestIds.contains(category.rawValue),
                            onTap: { viewModel.toggleInterest(category.rawValue) },
                            icon: icon(for: category)
                        )
                    }
                }
            }
        }
    }
}
