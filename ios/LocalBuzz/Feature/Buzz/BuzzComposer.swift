import PhotosUI
import SwiftUI

/// Ported from `BuzzComposer.kt`: text field, character counter, image
/// attachment, send, loading, slow-mode countdown, draft preservation.
struct BuzzComposer: View {
    let text: String
    let onTextChanged: (String) -> Void
    let pendingImageURL: URL?
    let isUploadingImage: Bool
    let onImageSelected: (URL?) -> Void
    let onClearImage: () -> Void
    let isSending: Bool
    let canSend: Bool
    let slowModeRemainingSeconds: Int
    let isEditing: Bool
    let onCancelEdit: () -> Void
    let onSend: () -> Void

    @State private var pickerItem: PhotosPickerItem?

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if isEditing {
                HStack {
                    Text("Editing message").font(LocalBuzzTextStyles.label).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    Spacer()
                    Button(action: onCancelEdit) {
                        Image(systemName: "xmark").foregroundStyle(LocalBuzzColors.onSurface)
                            .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                    }
                    .accessibilityLabel("Cancel edit")
                }
            }
            if let pendingImageURL {
                HStack {
                    Group {
                        if let data = try? Data(contentsOf: pendingImageURL), let image = UIImage(data: data) {
                            Image(uiImage: image).resizable().scaledToFill()
                        } else {
                            LocalBuzzColors.surfaceVariant
                        }
                    }
                    .frame(width: 64, height: 64)
                    .clipShape(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium))
                    .accessibilityLabel("Attached image preview")
                    if isUploadingImage {
                        ProgressView().padding(.leading, LocalBuzzDimens.space8)
                    } else {
                        Button(action: onClearImage) {
                            Image(systemName: "xmark").foregroundStyle(LocalBuzzColors.onSurface)
                                .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                        }
                        .accessibilityLabel("Remove image")
                    }
                }
            }
            if slowModeRemainingSeconds > 0 {
                Text("Slow mode: wait \(slowModeRemainingSeconds)s before sending again")
                    .font(LocalBuzzTextStyles.labelSmall)
                    .foregroundStyle(BuzzColors.tertiary)
                    .padding(.bottom, LocalBuzzDimens.space4)
            }
            HStack(alignment: .bottom, spacing: LocalBuzzDimens.space8) {
                PhotosPicker(selection: $pickerItem, matching: .images) {
                    Image(systemName: "photo.badge.plus").foregroundStyle(LocalBuzzColors.onSurface)
                        .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                }
                .disabled(isSending || pendingImageURL != nil)
                .accessibilityLabel("Attach image")
                .onChange(of: pickerItem) { item in
                    guard let item else { return }
                    Task {
                        defer { pickerItem = nil }
                        guard let data = try? await item.loadTransferable(type: Data.self) else { return }
                        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + ".jpg")
                        try? data.write(to: url)
                        onImageSelected(url)
                    }
                }

                LocalBuzzTextField(
                    value: Binding(get: { text }, set: onTextChanged),
                    label: "Message",
                    supportingText: text.count > BuzzMessage.maxTextLength - 100 ? "\(text.count)/\(BuzzMessage.maxTextLength)" : nil,
                    enabled: !isSending
                )

                if isSending {
                    ProgressView().frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                } else {
                    Button(action: onSend) {
                        Image(systemName: "paperplane.fill")
                            .foregroundStyle(canSend ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant.opacity(0.4))
                            .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
                    }
                    .disabled(!canSend)
                    .accessibilityLabel("Send message")
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(LocalBuzzDimens.space8)
    }
}
