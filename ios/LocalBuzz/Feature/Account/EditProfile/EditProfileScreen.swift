import PhotosUI
import SwiftUI

/// Mirrors Android's `EditProfileScreen`.
struct EditProfileScreen: View {
    @ObservedObject var viewModel: EditProfileViewModel
    let onNavigateBack: () -> Void

    @State private var photoItem: PhotosPickerItem?
    @State private var isDatePickerPresented = false
    @State private var pickedDate = Date()

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else {
                form(state)
            }
        }
        .navigationTitle("Edit profile")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.load() }
        .onChange(of: state.saveSucceeded) { done in
            if done { onNavigateBack() }
        }
        .businessTransientMessage(state.errorMessage, onShown: viewModel.errorShown)
        .sheet(isPresented: $isDatePickerPresented) { datePickerSheet }
    }

    private func form(_ state: EditProfileUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space12) {
                HStack {
                    Spacer()
                    PhotosPicker(selection: $photoItem, matching: .images) { avatar(state) }
                    Spacer()
                }
                if state.isUploadingPhoto { ProgressView().frame(maxWidth: .infinity) }
                if state.photoUrl != nil || state.pendingLocalPhotoUrl != nil {
                    HStack {
                        Spacer()
                        Button("Remove photo", action: viewModel.onRemovePhoto)
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(LocalBuzzColors.primary)
                        Spacer()
                    }
                }
                LocalBuzzTextField(
                    value: Binding(get: { state.displayName }, set: viewModel.onDisplayNameChanged),
                    label: "Display name",
                    errorText: state.displayNameError
                )
                LocalBuzzTextField(
                    value: Binding(get: { state.bio }, set: viewModel.onBioChanged),
                    label: "Bio",
                    supportingText: "\(state.bio.count)/\(PublicProfile.maxBioLength)",
                    errorText: state.bioError
                )
                LocalBuzzTextField(
                    value: Binding(get: { state.approximateAreaLabel }, set: viewModel.onAreaChanged),
                    label: "Approximate area",
                    placeholder: "e.g. Downtown Denver"
                )

                Text("Date of birth (private, never shown publicly)").font(LocalBuzzTextStyles.titleSmall)
                HStack {
                    SecondaryButton(
                        text: state.dateOfBirth.isEmpty ? "Choose a date" : state.dateOfBirth,
                        onClick: {
                            pickedDate = AccountLogic.parseIsoDate(state.dateOfBirth) ?? Date()
                            isDatePickerPresented = true
                        },
                        fullWidth: false
                    )
                    if !state.dateOfBirth.isEmpty {
                        Button("Clear") { viewModel.onDateOfBirthChanged("") }
                            .font(LocalBuzzTextStyles.labelLarge)
                            .foregroundStyle(LocalBuzzColors.primary)
                    }
                }

                Text("Gender (private, never shown publicly)").font(LocalBuzzTextStyles.titleSmall)
                genderChips(state)
                if state.gender == .custom {
                    LocalBuzzTextField(
                        value: Binding(get: { state.customGenderText }, set: viewModel.onCustomGenderChanged),
                        label: "Custom gender"
                    )
                }

                PrimaryButton(text: "Save", onClick: viewModel.onSave, enabled: state.canSave, isLoading: state.isSaving)
                Button("Cancel", action: onNavigateBack)
                    .font(LocalBuzzTextStyles.labelLarge)
                    .foregroundStyle(LocalBuzzColors.primary)
                    .frame(maxWidth: .infinity)
            }
            .padding(LocalBuzzDimens.space16)
        }
        .onChange(of: photoItem) { item in
            guard let item else { return }
            Task {
                if let data = try? await item.loadTransferable(type: Data.self),
                   let url = LocalPickedFile.writeTemp(data, fileExtension: "jpg") {
                    viewModel.onPhotoPicked(url)
                }
                photoItem = nil
            }
        }
    }

    @ViewBuilder
    private func avatar(_ state: EditProfileUiState) -> some View {
        Group {
            if let local = state.pendingLocalPhotoUrl, let image = UIImage(contentsOfFile: local.path) {
                Image(uiImage: image).resizable().scaledToFill()
            } else if let s = state.photoUrl, let url = URL(string: s) {
                AsyncImage(url: url) { $0.resizable().scaledToFill() } placeholder: { LocalBuzzColors.surfaceVariant }
            } else {
                ZStack {
                    LocalBuzzColors.surfaceVariant
                    Image(systemName: "camera.fill").foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }
            }
        }
        .frame(width: 96, height: 96)
        .clipShape(Circle())
    }

    private func genderChips(_ state: EditProfileUiState) -> some View {
        let options: [GenderOption] = [.woman, .man, .nonBinary, .preferNotToSay, .custom]
        return LazyVGrid(columns: [GridItem(.adaptive(minimum: 130), spacing: LocalBuzzDimens.space8)], alignment: .leading, spacing: LocalBuzzDimens.space8) {
            ForEach(options, id: \.self) { option in
                let selected = state.gender == option
                Button { viewModel.onGenderSelected(option) } label: {
                    Text(option.displayName)
                        .font(LocalBuzzTextStyles.labelLarge)
                        .foregroundStyle(selected ? LocalBuzzColors.onPrimary : LocalBuzzColors.onSurface)
                        .padding(.horizontal, LocalBuzzDimens.space12)
                        .frame(minHeight: 32)
                        .background(Capsule().fill(selected ? LocalBuzzColors.primary : Color.clear))
                        .overlay(Capsule().stroke(LocalBuzzColors.outline))
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var datePickerSheet: some View {
        NavigationStack {
            DatePicker("", selection: $pickedDate, in: ...Date(), displayedComponents: .date)
                .datePickerStyle(.graphical)
                .padding()
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { isDatePickerPresented = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("OK") {
                            viewModel.onDateOfBirthChanged(AccountLogic.isoDate(pickedDate))
                            isDatePickerPresented = false
                        }
                    }
                }
        }
    }
}
