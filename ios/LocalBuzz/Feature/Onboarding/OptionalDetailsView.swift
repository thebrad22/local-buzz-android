import SwiftUI

/// Ported from `feature/onboarding/OptionalDetailsScreen.kt`: optional date
/// of birth (via a native date picker) and gender selection with a custom
/// free-text option.
struct OptionalDetailsView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void

    @State private var showDatePicker = false
    @State private var pickerDate = Date()

    private static let isoFormatter: DateFormatter = {
        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"
        formatter.calendar = Calendar(identifier: .gregorian)
        formatter.timeZone = TimeZone(identifier: "UTC")
        return formatter
    }()

    var body: some View {
        OnboardingStepScaffold(
            step: .optionalDetails,
            title: "Anything else?",
            subtitle: "These help us personalize your experience. Both are completely optional and never shown publicly.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue
        ) {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                Text("Date of birth").font(LocalBuzzTextStyles.titleSmall)
                Button(viewModel.dateOfBirth.isEmpty ? "Choose a date" : viewModel.dateOfBirth) {
                    showDatePicker = true
                }
                if !viewModel.dateOfBirth.isEmpty, !OnboardingValidation.isValidDateOfBirth(viewModel.dateOfBirth) {
                    Text("That doesn't look like a valid date of birth.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.error)
                }
                if !viewModel.dateOfBirth.isEmpty {
                    Button("Prefer not to say") { viewModel.dateOfBirth = "" }
                }

                Spacer().frame(height: LocalBuzzDimens.space24)
                Text("Gender").font(LocalBuzzTextStyles.titleSmall)
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 140), spacing: 4)]) {
                    ForEach([GenderOption.woman, .man, .nonBinary, .preferNotToSay, .custom], id: \.rawValue) { option in
                        FilterChip(
                            label: option.displayName,
                            isSelected: viewModel.gender == option,
                            onTap: { viewModel.gender = viewModel.gender == option ? nil : option }
                        )
                    }
                }
                if viewModel.gender == .custom {
                    LocalBuzzTextField(
                        value: $viewModel.customGenderText,
                        label: "Custom gender",
                        errorText: OnboardingValidation.isValidCustomGenderText(viewModel.customGenderText) ? nil : "Keep it under 40 characters."
                    )
                }
            }
        }
        .sheet(isPresented: $showDatePicker) {
            NavigationStack {
                DatePicker("Date of birth", selection: $pickerDate, in: ...Date(), displayedComponents: .date)
                    .datePickerStyle(.graphical)
                    .padding()
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Cancel") { showDatePicker = false }
                        }
                        ToolbarItem(placement: .confirmationAction) {
                            Button("OK") {
                                viewModel.dateOfBirth = Self.isoFormatter.string(from: pickerDate)
                                showDatePicker = false
                            }
                        }
                    }
            }
            .presentationDetents([.medium])
        }
    }
}
