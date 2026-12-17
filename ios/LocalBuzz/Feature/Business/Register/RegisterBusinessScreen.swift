import SwiftUI

/// Mirrors Android's `RegisterBusinessScreen` (6-step stepper).
struct RegisterBusinessScreen: View {
    @ObservedObject var viewModel: RegisterBusinessViewModel
    let onNavigateBack: () -> Void
    let onFinished: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoadingDraft {
                LoadingScreen(message: "Loading your draft…")
            } else {
                content(uiState)
            }
        }
        .navigationTitle("Register Business")
        .navigationBarTitleDisplayMode(.inline)
        .onChange(of: uiState.didSubmit) { didSubmit in
            if didSubmit, let id = uiState.businessId { onFinished(id) }
        }
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func content(_ uiState: RegisterBusinessUiState) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            ProgressView(value: Double(uiState.step + 1) / Double(uiState.stepCount))
            Spacer().frame(height: LocalBuzzDimens.space8)
            Text("Step \(uiState.step + 1) of \(uiState.stepCount)").font(LocalBuzzTextStyles.bodySmall)
            Spacer().frame(height: LocalBuzzDimens.space16)

            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    switch uiState.step {
                    case RegisterBusinessUiState.stepIdentity: identityStep(uiState)
                    case RegisterBusinessUiState.stepContact: contactStep(uiState)
                    case RegisterBusinessUiState.stepLocation: locationStep(uiState)
                    case RegisterBusinessUiState.stepHours: hoursStep(uiState)
                    case RegisterBusinessUiState.stepImages: imagesStep(uiState)
                    case RegisterBusinessUiState.stepReview: reviewStep(uiState)
                    default: EmptyView()
                    }
                    if !uiState.stepErrors.isEmpty {
                        Spacer().frame(height: LocalBuzzDimens.space8)
                        FormErrorList(errors: uiState.stepErrors)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }

            Spacer().frame(height: LocalBuzzDimens.space16)
            HStack(spacing: LocalBuzzDimens.space12) {
                if uiState.step > 0 {
                    SecondaryButton(text: "Back", onClick: { viewModel.onAction(.previousStep) })
                }
                if uiState.step == RegisterBusinessUiState.stepReview {
                    SecondaryButton(text: "Save Draft", onClick: { viewModel.onAction(.saveDraftAndExit) })
                    PrimaryButton(text: "Submit", onClick: { viewModel.onAction(.submit) }, isLoading: uiState.isSavingStep)
                } else {
                    PrimaryButton(text: "Continue", onClick: { viewModel.onAction(.nextStep) }, isLoading: uiState.isSavingStep)
                }
            }
        }
        .padding(LocalBuzzDimens.space16)
    }

    private func field(_ label: String, _ get: @escaping () -> String, _ make: @escaping (String) -> RegisterBusinessAction) -> some View {
        LocalBuzzTextField(value: Binding(get: get, set: { viewModel.onAction(make($0)) }), label: label)
    }

    private func gap(_ height: CGFloat) -> some View { Spacer().frame(height: height) }

    // MARK: Steps

    @ViewBuilder
    private func identityStep(_ s: RegisterBusinessUiState) -> some View {
        Text("Business identity").font(BusinessTextStyles.titleLarge)
        gap(LocalBuzzDimens.space16)
        field("Business name", { s.name }, { .nameChanged($0) })
        gap(LocalBuzzDimens.space12)
        BusinessCategoryDropdown(selected: s.category) { viewModel.onAction(.categorySelected($0)) }
        gap(LocalBuzzDimens.space12)
        field("Description", { s.description }, { .descriptionChanged($0) })
    }

    @ViewBuilder
    private func contactStep(_ s: RegisterBusinessUiState) -> some View {
        Text("Contact information").font(BusinessTextStyles.titleLarge)
        gap(LocalBuzzDimens.space16)
        field("Email (optional)", { s.email }, { .emailChanged($0) })
        gap(LocalBuzzDimens.space12)
        field("Phone (optional)", { s.phone }, { .phoneChanged($0) })
        gap(LocalBuzzDimens.space12)
        field("Website (optional)", { s.websiteUrl }, { .websiteChanged($0) })
        gap(LocalBuzzDimens.space12)
        Text("Social links (optional)").font(LocalBuzzTextStyles.titleSmall)
        field("Facebook", { s.socialLinks.facebook ?? "" }, { .socialLinkChanged(.facebook, $0) })
        field("Instagram", { s.socialLinks.instagram ?? "" }, { .socialLinkChanged(.instagram, $0) })
        field("X", { s.socialLinks.x ?? "" }, { .socialLinkChanged(.x, $0) })
        field("TikTok", { s.socialLinks.tiktok ?? "" }, { .socialLinkChanged(.tiktok, $0) })
        field("YouTube", { s.socialLinks.youtube ?? "" }, { .socialLinkChanged(.youtube, $0) })
        field("LinkedIn", { s.socialLinks.linkedin ?? "" }, { .socialLinkChanged(.linkedin, $0) })
    }

    @ViewBuilder
    private func locationStep(_ s: RegisterBusinessUiState) -> some View {
        Text("Location").font(BusinessTextStyles.titleLarge)
        gap(LocalBuzzDimens.space16)
        field("Address line 1", { s.addressLine1 }, { .addressLine1Changed($0) })
        gap(LocalBuzzDimens.space8)
        field("Address line 2 (optional)", { s.addressLine2 }, { .addressLine2Changed($0) })
        gap(LocalBuzzDimens.space8)
        field("City", { s.city }, { .cityChanged($0) })
        gap(LocalBuzzDimens.space8)
        field("State or region", { s.state }, { .stateChanged($0) })
        gap(LocalBuzzDimens.space8)
        field("Postal code", { s.postalCode }, { .postalCodeChanged($0) })
        gap(LocalBuzzDimens.space8)
        field("Country", { s.country }, { .countryChanged($0) })
    }

    @ViewBuilder
    private func hoursStep(_ s: RegisterBusinessUiState) -> some View {
        Text("Hours").font(BusinessTextStyles.titleLarge)
        gap(LocalBuzzDimens.space16)
        ForEach(BusinessHours.weekdays, id: \.self) { day in
            if let dayHours = s.weeklyHours[day] {
                VStack(alignment: .leading, spacing: 0) {
                    HStack {
                        Text(day.firstUppercased).font(LocalBuzzTextStyles.titleSmall).frame(maxWidth: .infinity, alignment: .leading)
                        Text("Closed").font(LocalBuzzTextStyles.bodySmall)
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
                        SecondaryButton(
                            text: "Copy to all days",
                            onClick: {
                                viewModel.onAction(.copyToOtherDays(sourceDay: day, targetDays: BusinessHours.weekdays.filter { $0 != day }))
                            },
                            fullWidth: false
                        )
                    }
                }
                .padding(.vertical, LocalBuzzDimens.space8)
            }
        }
    }

    @ViewBuilder
    private func imagesStep(_ s: RegisterBusinessUiState) -> some View {
        Text("Images").font(BusinessTextStyles.titleLarge)
        gap(LocalBuzzDimens.space16)
        Text("Logo").font(LocalBuzzTextStyles.titleSmall)
        BusinessImagePickerRow(
            localURL: s.logoLocalURL, remoteUrl: s.logoRemoteUrl, uploadProgress: s.logoUploadProgress, uploadError: s.logoUploadError,
            onPicked: { viewModel.onAction(.logoSelected($0)) },
            onRemove: { viewModel.onAction(.removeLogo) },
            onRetry: { viewModel.onAction(.retryLogoUpload) }
        )
        gap(LocalBuzzDimens.space16)
        Text("Cover image").font(LocalBuzzTextStyles.titleSmall)
        BusinessImagePickerRow(
            localURL: s.coverLocalURL, remoteUrl: s.coverRemoteUrl, uploadProgress: s.coverUploadProgress, uploadError: s.coverUploadError,
            onPicked: { viewModel.onAction(.coverSelected($0)) },
            onRemove: { viewModel.onAction(.removeCover) },
            onRetry: { viewModel.onAction(.retryCoverUpload) }
        )
    }

    @ViewBuilder
    private func reviewStep(_ s: RegisterBusinessUiState) -> some View {
        Text("Review").font(BusinessTextStyles.titleLarge)
        gap(LocalBuzzDimens.space16)
        reviewSection("Identity", step: RegisterBusinessUiState.stepIdentity) {
            Text("\(s.name) · \(s.category?.displayName ?? "")")
            Text(s.description)
        }
        reviewSection("Contact", step: RegisterBusinessUiState.stepContact) {
            Text(s.email.blankToNil ?? "No email")
            Text(s.phone.blankToNil ?? "No phone")
            Text(s.websiteUrl.blankToNil ?? "No website")
        }
        reviewSection("Location", step: RegisterBusinessUiState.stepLocation) {
            Text("\(s.addressLine1), \(s.city), \(s.state) \(s.postalCode), \(s.country)")
        }
        reviewSection("Hours", step: RegisterBusinessUiState.stepHours) {
            Text("\(s.weeklyHours.values.filter { !$0.closed }.count) day(s) with hours set")
        }
        reviewSection("Images", step: RegisterBusinessUiState.stepImages) {
            Text(s.logoRemoteUrl != nil ? "Logo added" : "No logo")
            Text(s.coverRemoteUrl != nil ? "Cover added" : "No cover")
        }
    }

    private func reviewSection<Content: View>(
        _ title: String, step: Int, @ViewBuilder content: () -> Content
    ) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text(title).font(LocalBuzzTextStyles.titleSmall).frame(maxWidth: .infinity, alignment: .leading)
                SecondaryButton(text: "Edit", onClick: { viewModel.onAction(.editStep(step)) }, fullWidth: false)
            }
            content()
        }
        .padding(.vertical, LocalBuzzDimens.space8)
    }
}

/// Mirrors the Register screen's `CategoryDropdown` — a read-only field that
/// opens a menu of every `BusinessCategory`.
struct BusinessCategoryDropdown: View {
    let selected: BusinessCategory?
    let onSelected: (BusinessCategory) -> Void

    var body: some View {
        Menu {
            ForEach(BusinessCategory.allCases, id: \.self) { category in
                Button(category.displayName) { onSelected(category) }
            }
        } label: {
            LocalBuzzTextField(
                value: .constant(selected?.displayName ?? ""),
                label: "Category",
                trailingIcon: "chevron.down",
                enabled: false
            )
            .allowsHitTesting(false)
            .foregroundStyle(LocalBuzzColors.onSurface)
        }
    }
}

/// Mirrors the Register screen's `ImagePickerRow`.
struct BusinessImagePickerRow: View {
    let localURL: URL?
    let remoteUrl: String?
    let uploadProgress: Float?
    let uploadError: Bool
    let onPicked: (URL) -> Void
    let onRemove: () -> Void
    let onRetry: () -> Void

    private var hasImage: Bool { localURL != nil || remoteUrl != nil }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if hasImage {
                preview
                    .frame(maxWidth: .infinity)
                    .frame(height: LocalBuzzDimens.cardImageHeight)
                    .clipped()
            }
            if let uploadProgress {
                ProgressView(value: Double(uploadProgress))
            }
            if uploadError {
                Text("Upload failed.").font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.error)
            }
            HStack(spacing: LocalBuzzDimens.space8) {
                PickImageButton(text: hasImage ? "Replace" : "Choose image", onPicked: onPicked)
                if uploadError { SecondaryButton(text: "Retry", onClick: onRetry, fullWidth: false) }
                if hasImage { SecondaryButton(text: "Remove", onClick: onRemove, fullWidth: false) }
            }
        }
    }

    @ViewBuilder
    private var preview: some View {
        if let localURL, let data = try? Data(contentsOf: localURL), let image = UIImage(data: data) {
            Image(uiImage: image).resizable().scaledToFill()
        } else if let remoteUrl, let url = URL(string: remoteUrl) {
            AsyncImage(url: url) { $0.resizable().scaledToFill() } placeholder: { ProgressView() }
        }
    }
}
