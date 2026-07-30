import SwiftUI

struct CreateTripScreen: View {
    @ObservedObject var viewModel: CreateTripViewModel
    let onNavigateBack: () -> Void
    let onTripCreated: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        let onBack = { uiState.canGoBack ? viewModel.onAction(.previousStep) : onNavigateBack() }
        let onContinue = { uiState.step == .review ? viewModel.onAction(.submit) : viewModel.onAction(.nextStep) }

        Group {
            switch uiState.step {
            case .basics:
                TripStepScaffold(step: uiState.step, title: "Where are you headed?", subtitle: "Give your trip a name and destination.", onBack: onBack, onContinue: onContinue, continueEnabled: true) {
                    basicsStep(uiState)
                }
            case .dates:
                TripStepScaffold(step: uiState.step, title: "When's your trip?", subtitle: "Choose your start and end dates.", onBack: onBack, onContinue: onContinue, continueEnabled: true) {
                    datesStep(uiState)
                }
            case .interests:
                TripStepScaffold(step: uiState.step, title: "What are you interested in?", subtitle: "Optional — helps us suggest events later.", onBack: onBack, onContinue: onContinue, continueEnabled: true) {
                    interestsStep(uiState)
                }
            case .budget:
                TripStepScaffold(step: uiState.step, title: "Who's traveling, and your budget?", subtitle: "Optional — helps tailor recommendations.", onBack: onBack, onContinue: onContinue, continueEnabled: true) {
                    budgetStep(uiState)
                }
            case .pace:
                TripStepScaffold(step: uiState.step, title: "What pace works for you?", subtitle: "You can change this any time.", onBack: onBack, onContinue: onContinue, continueEnabled: true) {
                    paceStep(uiState)
                }
            case .transport:
                TripStepScaffold(step: uiState.step, title: "How will you get around?", subtitle: "Used for Basic Optimization and distance estimates.", onBack: onBack, onContinue: onContinue, continueEnabled: true) {
                    transportStep(uiState)
                }
            case .review:
                TripStepScaffold(
                    step: uiState.step, title: "Review your trip", subtitle: "Looks good? Create it to start planning.",
                    onBack: onBack, onContinue: onContinue, continueEnabled: !uiState.isSubmitting,
                    continueLabel: "Create trip", isContinueLoading: uiState.isSubmitting
                ) {
                    reviewStep(uiState)
                }
            }
        }
        .onChange(of: uiState.createdTripId) { tripId in
            if let tripId { onTripCreated(tripId) }
        }
    }

    @ViewBuilder
    private func basicsStep(_ uiState: CreateTripUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
            LocalBuzzTextField(value: Binding(get: { uiState.name }, set: { viewModel.onAction(.nameChanged($0)) }), label: "Trip name", placeholder: "Weekend in Denver", errorText: uiState.fieldErrors["name"])
            LocalBuzzTextField(
                value: Binding(get: { uiState.destinationQuery }, set: { viewModel.onAction(.destinationQueryChanged($0)) }),
                label: "Destination", placeholder: "City, state, or country", errorText: uiState.fieldErrors["destination"],
                trailingIcon: "magnifyingglass", onTrailingIconClick: { viewModel.onAction(.searchDestination) }
            )
            if uiState.isSearchingDestination {
                Text("Searching…").font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            ForEach(Array(uiState.destinationResults.enumerated()), id: \.offset) { _, result in
                Button(action: { viewModel.onAction(.destinationSelected(result)) }) {
                    Text(result.label)
                        .padding(LocalBuzzDimens.space12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(LocalBuzzColors.surface)
                        .clipShape(.localBuzzSmall)
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private func datesStep(_ uiState: CreateTripUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
            dateField(label: "Start date", date: uiState.startDate) { viewModel.onAction(.startDateChanged($0)) }
            dateField(label: "End date", date: uiState.endDate) { viewModel.onAction(.endDateChanged($0)) }
            if let error = uiState.fieldErrors["startDate"] { Text(error).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error) }
            if let error = uiState.fieldErrors["endDate"] { Text(error).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error) }
        }
    }

    private func dateField(label: String, date: CalendarDate?, onChange: @escaping (CalendarDate) -> Void) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(label).font(LocalBuzzTextStyles.titleSmall)
            DatePicker(
                "",
                selection: Binding(
                    get: { date?.asUTCDate ?? Date() },
                    set: { onChange(CalendarDate.from(date: $0, zone: TimeZone(identifier: "UTC")!)) }
                ),
                displayedComponents: .date
            )
            .labelsHidden()
            .environment(\.timeZone, TimeZone(identifier: "UTC")!)
        }
    }

    @ViewBuilder
    private func interestsStep(_ uiState: CreateTripUiState) -> some View {
        VStack(alignment: .leading) {
            FilterChipRow(
                options: InterestCategory.allCases.map { FilterChipOption(id: $0.rawValue, label: $0.displayName) },
                selectedIds: uiState.selectedInterests,
                onToggle: { viewModel.onAction(.interestToggled($0.id)) }
            )
            if let error = uiState.fieldErrors["interests"] {
                Text(error).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error).padding(.top, LocalBuzzDimens.space8)
            }
        }
    }

    @ViewBuilder
    private func budgetStep(_ uiState: CreateTripUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space20) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                Text("Traveler type").font(LocalBuzzTextStyles.titleSmall)
                singleChoiceRow(TravelerType.allCases, selected: uiState.travelerType, label: { $0.label }) { viewModel.onAction(.travelerTypeChanged($0)) }
            }
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                Text("Budget").font(LocalBuzzTextStyles.titleSmall)
                singleChoiceRow(BudgetLevel.allCases, selected: uiState.budget, label: { $0.label }) { viewModel.onAction(.budgetChanged($0)) }
            }
        }
    }

    @ViewBuilder
    private func paceStep(_ uiState: CreateTripUiState) -> some View {
        let options: [(TripPace, String)] = [
            (.relaxed, "Relaxed — a few things per day"),
            (.balanced, "Balanced — a full but comfortable day"),
            (.packed, "Packed — see as much as possible"),
        ]
        VStack(spacing: LocalBuzzDimens.space12) {
            ForEach(options, id: \.0) { pace, label in
                Button(action: { viewModel.onAction(.paceChanged(pace)) }) {
                    Text(label)
                        .fontWeight(uiState.pace == pace ? .bold : .regular)
                        .foregroundStyle(uiState.pace == pace ? LocalBuzzColors.primary : LocalBuzzColors.onSurface)
                        .padding(LocalBuzzDimens.space16)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(LocalBuzzColors.surface)
                        .clipShape(.localBuzzMedium)
                }
                .buttonStyle(.plain)
            }
        }
    }

    @ViewBuilder
    private func transportStep(_ uiState: CreateTripUiState) -> some View {
        let options: [(TransportMode, String)] = [(.walking, "Walking"), (.driving, "Driving"), (.transit, "Transit"), (.mixed, "Mixed")]
        singleChoiceRow(options.map { $0.0 }, selected: uiState.transportMode, label: { mode in options.first { $0.0 == mode }?.1 ?? "" }) {
            viewModel.onAction(.transportModeChanged($0))
        }
    }

    @ViewBuilder
    private func reviewStep(_ uiState: CreateTripUiState) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            reviewRow("Name", uiState.name)
            reviewRow("Destination", uiState.selectedDestination?.label ?? uiState.destinationQuery)
            reviewRow("Dates", "\(uiState.startDate?.isoString ?? "—") – \(uiState.endDate?.isoString ?? "—")")
            reviewRow("Interests", uiState.selectedInterests.compactMap { InterestCategory(rawValue: $0)?.displayName }.joined(separator: ", ").isEmpty ? "None selected" : uiState.selectedInterests.compactMap { InterestCategory(rawValue: $0)?.displayName }.joined(separator: ", "))
            reviewRow("Traveler type", uiState.travelerType?.label ?? "Not set")
            reviewRow("Budget", uiState.budget?.label ?? "Not set")
            reviewRow("Pace", uiState.pace.rawValue.capitalized)
            reviewRow("Transportation", uiState.transportMode.rawValue.capitalized)
            if let error = uiState.submitError {
                Text(error).foregroundStyle(LocalBuzzColors.error).font(LocalBuzzTextStyles.bodyMedium)
            }
        }
    }

    private func reviewRow(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(label).font(LocalBuzzTextStyles.label).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Text(value).font(LocalBuzzTextStyles.bodyLarge)
        }
        .padding(.vertical, LocalBuzzDimens.space4)
    }

    private func singleChoiceRow<T: Hashable>(_ options: [T], selected: T?, label: (T) -> String, onSelect: @escaping (T) -> Void) -> some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            ForEach(options, id: \.self) { option in
                let isSelected = option == selected
                Button(action: { onSelect(option) }) {
                    Text(label(option))
                        .font(LocalBuzzTextStyles.label)
                        .padding(.horizontal, LocalBuzzDimens.space16)
                        .padding(.vertical, LocalBuzzDimens.space8)
                        .background(isSelected ? LocalBuzzColors.secondaryContainer : LocalBuzzColors.surfaceVariant)
                        .foregroundStyle(isSelected ? LocalBuzzColors.onSecondaryContainer : LocalBuzzColors.onSurfaceVariant)
                        .clipShape(Capsule())
                }
            }
        }
    }
}
