import PhotosUI
import SwiftUI

/// Ported from `feature/onboarding/NamePhotoScreen.kt`. Uses `PhotosPicker`
/// (iOS's Photo Picker, the same "no broad photo-library permission needed"
/// primitive Android's `PickVisualMedia` contract uses) instead of a full
/// media-library permission request.
struct NamePhotoView: View {
    @ObservedObject var viewModel: OnboardingViewModel
    let onBack: () -> Void
    let onContinue: () -> Void

    @State private var pickerItem: PhotosPickerItem?

    private var photoToShow: URL? { viewModel.photoLocalURL }

    var body: some View {
        OnboardingStepScaffold(
            step: .namePhoto,
            title: "What should we call you?",
            subtitle: "Your name and photo help businesses and neighbors recognize you in Buzz.",
            onBack: onBack,
            onContinue: onContinue,
            continueEnabled: viewModel.canContinue
        ) {
            VStack(spacing: LocalBuzzDimens.space16) {
                PhotosPicker(selection: $pickerItem, matching: .images) {
                    Group {
                        if let photoToShow, let data = try? Data(contentsOf: photoToShow), let uiImage = UIImage(data: data) {
                            Image(uiImage: uiImage).resizable().scaledToFill()
                        } else if let remote = viewModel.photoRemoteURL, let url = URL(string: remote) {
                            AsyncImage(url: url) { $0.resizable().scaledToFill() } placeholder: { ProgressView() }
                        } else {
                            Image(systemName: "camera.fill")
                                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        }
                    }
                    .frame(width: 88, height: 88)
                    .background(LocalBuzzColors.surfaceVariant)
                    .clipShape(Circle())
                }
                .onChange(of: pickerItem) { _, newItem in
                    Task {
                        guard let newItem, let data = try? await newItem.loadTransferable(type: Data.self) else { return }
                        let tempURL = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".jpg")
                        try? data.write(to: tempURL)
                        viewModel.photoSelected(tempURL)
                    }
                }

                if photoToShow != nil || viewModel.photoRemoteURL != nil {
                    Button("Remove photo", action: viewModel.photoRemoved)
                        .font(LocalBuzzTextStyles.bodyMedium)
                }

                LocalBuzzTextField(
                    value: $viewModel.displayName,
                    label: "Display name",
                    placeholder: "e.g. Jordan",
                    supportingText: "Required — up to \(AuthValidation.maxDisplayNameLength) characters."
                )
            }
        }
    }
}
