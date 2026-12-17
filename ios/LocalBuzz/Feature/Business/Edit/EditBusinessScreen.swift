import SwiftUI

/// Mirrors Android's `EditBusinessScreen`.
struct EditBusinessScreen: View {
    @ObservedObject var viewModel: EditBusinessViewModel
    let onNavigateBack: () -> Void
    let onSaved: () -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if uiState.error != nil {
                ErrorState(message: "Couldn't load this business.", onRetry: { viewModel.onAction(.retry) })
            } else {
                form(uiState)
            }
        }
        .navigationTitle("Edit Business")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: uiState.didSave) { didSave in
            if didSave { onSaved() }
        }
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func text(_ keyPath: KeyPath<EditBusinessUiState, String>, _ make: @escaping (String) -> EditBusinessAction) -> Binding<String> {
        Binding(get: { viewModel.uiState[keyPath: keyPath] }, set: { viewModel.onAction(make($0)) })
    }

    private func form(_ uiState: EditBusinessUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Identity").font(LocalBuzzTextStyles.titleMedium)
                LocalBuzzTextField(value: text(\.name, { .nameChanged($0) }), label: "Business name")
                LocalBuzzTextField(value: text(\.description, { .descriptionChanged($0) }), label: "Description")
                Spacer().frame(height: LocalBuzzDimens.space16)

                Text("Contact").font(LocalBuzzTextStyles.titleMedium)
                LocalBuzzTextField(value: text(\.email, { .emailChanged($0) }), label: "Email")
                LocalBuzzTextField(value: text(\.phone, { .phoneChanged($0) }), label: "Phone")
                LocalBuzzTextField(value: text(\.websiteUrl, { .websiteChanged($0) }), label: "Website")
                LocalBuzzTextField(
                    value: Binding(get: { uiState.socialLinks.facebook ?? "" }, set: { viewModel.onAction(.socialLinkChanged(.facebook, $0)) }),
                    label: "Facebook"
                )
                LocalBuzzTextField(
                    value: Binding(get: { uiState.socialLinks.instagram ?? "" }, set: { viewModel.onAction(.socialLinkChanged(.instagram, $0)) }),
                    label: "Instagram"
                )
                Spacer().frame(height: LocalBuzzDimens.space16)

                Text("Location").font(LocalBuzzTextStyles.titleMedium)
                LocalBuzzTextField(value: text(\.addressLine1, { .addressLine1Changed($0) }), label: "Address line 1")
                LocalBuzzTextField(value: text(\.city, { .cityChanged($0) }), label: "City")
                LocalBuzzTextField(value: text(\.state, { .stateChanged($0) }), label: "State or region")
                LocalBuzzTextField(value: text(\.postalCode, { .postalCodeChanged($0) }), label: "Postal code")
                LocalBuzzTextField(value: text(\.country, { .countryChanged($0) }), label: "Country")
                Spacer().frame(height: LocalBuzzDimens.space16)

                Text("Hours").font(LocalBuzzTextStyles.titleMedium)
                ForEach(BusinessHours.weekdays, id: \.self) { day in
                    if let dayHours = uiState.weeklyHours[day] {
                        hoursDay(day, dayHours)
                    }
                }
                Spacer().frame(height: LocalBuzzDimens.space16)

                Text("Images").font(LocalBuzzTextStyles.titleMedium)
                HStack(spacing: LocalBuzzDimens.space8) {
                    PickImageButton(text: "Change logo") { viewModel.onAction(.logoSelected($0)) }
                    if uiState.logoUrl != nil {
                        SecondaryButton(text: "Remove logo", onClick: { viewModel.onAction(.removeLogo) }, fullWidth: false)
                    }
                }
                HStack(spacing: LocalBuzzDimens.space8) {
                    PickImageButton(text: "Change cover") { viewModel.onAction(.coverSelected($0)) }
                    if uiState.coverImageUrl != nil {
                        SecondaryButton(text: "Remove cover", onClick: { viewModel.onAction(.removeCover) }, fullWidth: false)
                    }
                }

                if !uiState.fieldErrors.isEmpty {
                    Spacer().frame(height: LocalBuzzDimens.space12)
                    FormErrorList(errors: uiState.fieldErrors)
                }
                Spacer().frame(height: LocalBuzzDimens.space16)
                PrimaryButton(text: "Save changes", onClick: { viewModel.onAction(.save) }, isLoading: uiState.isSaving)
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    @ViewBuilder
    private func hoursDay(_ day: String, _ dayHours: DayHours) -> some View {
        HStack {
            Text(day.firstUppercased).font(LocalBuzzTextStyles.bodyLarge).frame(maxWidth: .infinity, alignment: .leading)
            Text("Closed").font(LocalBuzzTextStyles.bodyLarge)
            CheckboxButton(isOn: dayHours.closed) { viewModel.onAction(.toggleDayClosed(day)) }
        }
        if !dayHours.closed {
            ForEach(Array(dayHours.intervals.enumerated()), id: \.offset) { index, interval in
                HoursIntervalRow(
                    interval: interval,
                    onChange: { opens, closes in
                        viewModel.onAction(.updateInterval(day: day, index: index, opensAt: opens, closesAt: closes))
                    },
                    onRemove: { viewModel.onAction(.removeInterval(day: day, index: index)) }
                )
            }
            SecondaryButton(text: "Add interval", onClick: { viewModel.onAction(.addInterval(day)) }, fullWidth: false)
        }
    }
}
