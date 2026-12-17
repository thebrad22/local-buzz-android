import Foundation
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

// MARK: Type-scale roles with no LocalBuzz alias

/// Android's business screens use Material's default `titleLarge` /
/// `headlineSmall` roles, which `Typography.kt` does not override (so they are
/// the stock 22sp / 24sp regular styles).
enum BusinessTextStyles {
    static var titleLarge: Font { .system(size: 22) }
    static var headlineSmall: Font { .system(size: 24) }
}

// MARK: Repository convenience (Kotlin default arguments)

extension BusinessManagementRepository {
    /// Android's `getEventsForBusiness(..., limit = 50)`.
    func getEventsForBusiness(businessId: String, statuses: [EventStatus]) async -> DomainResult<[Event]> {
        await getEventsForBusiness(businessId: businessId, statuses: statuses, limit: 50)
    }

    /// Android's `getSpecialsForBusiness(..., limit = 50)`.
    func getSpecialsForBusiness(businessId: String, statuses: [SpecialStatus]) async -> DomainResult<[Special]> {
        await getSpecialsForBusiness(businessId: businessId, statuses: statuses, limit: 50)
    }

    /// `updateBusinessProfile` with Kotlin-style defaulted (unchanged) fields.
    func patchBusinessProfile(
        businessId: String, name: String? = nil, description: String? = nil, email: String? = nil,
        phone: String? = nil, websiteUrl: String? = nil, socialLinks: SocialLinks? = nil,
        address: Address? = nil, logoUrl: String? = nil, coverImageUrl: String? = nil
    ) async -> DomainResult<Void> {
        await updateBusinessProfile(
            businessId: businessId, name: name, description: description, email: email, phone: phone,
            websiteUrl: websiteUrl, socialLinks: socialLinks, address: address, logoUrl: logoUrl,
            coverImageUrl: coverImageUrl
        )
    }

    /// `updateBusinessLocation` with Kotlin-style defaulted (unchanged) fields.
    func patchBusinessLocation(
        businessId: String, category: String? = nil, address: Address? = nil, geo: GeoLocation? = nil,
        geohash: String? = nil, city: String? = nil, state: String? = nil, country: String? = nil,
        timezone: String? = nil
    ) async -> DomainResult<Void> {
        await updateBusinessLocation(
            businessId: businessId, category: category, address: address, geo: geo, geohash: geohash,
            city: city, state: state, country: country, timezone: timezone
        )
    }
}

// MARK: Shared small helpers

enum SocialPlatform {
    case facebook, instagram, x, tiktok, youtube, linkedin
}

extension SocialLinks {
    /// Blank clears the platform (Android's `withPlatform`/`with`).
    func with(_ platform: SocialPlatform, _ value: String) -> SocialLinks {
        var copy = self
        let stored: String? = value.isEmpty || value.allSatisfy(\.isWhitespace) ? nil : value
        switch platform {
        case .facebook: copy.facebook = stored
        case .instagram: copy.instagram = stored
        case .x: copy.x = stored
        case .tiktok: copy.tiktok = stored
        case .youtube: copy.youtube = stored
        case .linkedin: copy.linkedin = stored
        }
        return copy
    }
}

extension String {
    /// Kotlin `trim().ifBlank { null }`.
    var trimmedOrNil: String? {
        let trimmed = trimmingCharacters(in: .whitespacesAndNewlines)
        return trimmed.isEmpty ? nil : trimmed
    }

    /// Kotlin `ifBlank { null }` (no trimming of the kept value).
    var blankToNil: String? {
        trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? nil : self
    }

    /// Kotlin `replaceFirstChar { it.uppercase() }`.
    var firstUppercased: String {
        guard let first else { return self }
        return first.uppercased() + dropFirst()
    }
}

enum BusinessFormatting {
    /// Verification label on a My Businesses card.
    static func cardVerificationLabel(_ status: BusinessVerificationStatus) -> String {
        switch status {
        case .unverified: return "Unverified"
        case .pending: return "Verification pending"
        case .verified: return "Verified"
        case .rejected: return "Verification rejected"
        case .suspended: return "Suspended"
        case .unknown: return "Unknown"
        }
    }

    /// Verification banner on the dashboard header.
    static func dashboardVerificationText(_ status: BusinessVerificationStatus) -> String {
        switch status {
        case .unverified: return "Unverified — submit verification to build trust with customers."
        case .pending: return "Verification pending review."
        case .verified: return "Verified business."
        case .rejected: return "Verification rejected — review and resubmit."
        case .suspended: return "This business is suspended."
        case .unknown: return "Verification status unknown."
        }
    }

    /// Status line on the verification screen.
    static func verificationScreenLabel(_ status: BusinessVerificationStatus) -> String {
        switch status {
        case .unverified: return "Unverified"
        case .pending: return "Pending review"
        case .verified: return "Verified"
        case .rejected: return "Rejected — you may resubmit"
        case .suspended: return "Suspended"
        case .unknown: return "Unknown"
        }
    }

    static func epochDate(_ seconds: Int64) -> Date { Date(timeIntervalSince1970: TimeInterval(seconds)) }

    static func epochSeconds(_ date: Date) -> Int64 { Int64(date.timeIntervalSince1970) }

    /// Kotlin `Double.toString()` for a whole number prints "5.0"; Swift prints "5.0" too.
    static func priceText(_ value: Double?) -> String {
        value.map { String($0) } ?? ""
    }
}

// MARK: Picking images / documents → local file URLs

enum LocalPickedFile {
    /// Copies picked bytes to a temp file the repository can read.
    static func writeTemp(_ data: Data, fileExtension: String) -> URL? {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString + "." + fileExtension)
        do {
            try data.write(to: url)
            return url
        } catch {
            return nil
        }
    }
}

/// Outlined button that opens the system Photo Picker (Android's
/// `PickVisualMedia.ImageOnly`) and reports a temp-file URL for the picked image.
struct PickImageButton: View {
    let text: String
    let onPicked: (URL) -> Void

    @State private var item: PhotosPickerItem?

    var body: some View {
        PhotosPicker(selection: $item, matching: .images) {
            Text(text)
                .font(LocalBuzzTextStyles.labelLarge)
                .foregroundStyle(LocalBuzzColors.primary)
                .padding(.horizontal, LocalBuzzDimens.space16)
                .frame(height: LocalBuzzDimens.minTouchTarget)
                .overlay(
                    RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous)
                        .stroke(LocalBuzzColors.primary.opacity(0.4))
                )
        }
        .onChange(of: item) { newItem in
            guard let newItem else { return }
            Task {
                if let data = try? await newItem.loadTransferable(type: Data.self),
                   let url = LocalPickedFile.writeTemp(data, fileExtension: "jpg") {
                    onPicked(url)
                }
                item = nil
            }
        }
    }
}

/// Outlined button that opens the system document picker (Android's
/// `GetContent("*/*")`) and reports a temp-file copy plus its MIME type.
struct PickDocumentButton: View {
    let text: String
    let onPicked: (URL, String) -> Void

    @State private var isPresented = false

    var body: some View {
        SecondaryButton(text: text, onClick: { isPresented = true }, fullWidth: false)
            .fileImporter(isPresented: $isPresented, allowedContentTypes: [.item]) { result in
                guard case .success(let url) = result else { return }
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                guard let data = try? Data(contentsOf: url) else { return }
                let ext = url.pathExtension.isEmpty ? "bin" : url.pathExtension
                let mime = UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "application/octet-stream"
                if let local = LocalPickedFile.writeTemp(data, fileExtension: ext) { onPicked(local, mime) }
            }
    }
}

// MARK: Resume-draft pointer (Android's `BusinessRegistrationPointerStore`)

/// Which in-progress registration draft (its Firestore `businessId`) and step
/// a `uid` last left off on. Mirrors Android's `BusinessRegistrationPointer`.
struct BusinessRegistrationPointer: Equatable {
    let businessId: String
    let step: Int
}

protocol BusinessRegistrationPointerStore {
    func save(uid: String, businessId: String, step: Int)
    func load(uid: String) -> BusinessRegistrationPointer?
    func clear(uid: String)
}

/// `UserDefaults`-backed store (Android uses a Preferences DataStore).
struct UserDefaultsBusinessRegistrationPointerStore: BusinessRegistrationPointerStore {
    private let defaults: UserDefaults

    init(defaults: UserDefaults = .standard) {
        self.defaults = defaults
    }

    private func idKey(_ uid: String) -> String { "business_registration_pointer.business_id_\(uid)" }
    private func stepKey(_ uid: String) -> String { "business_registration_pointer.step_\(uid)" }

    func save(uid: String, businessId: String, step: Int) {
        defaults.set(businessId, forKey: idKey(uid))
        defaults.set(step, forKey: stepKey(uid))
    }

    func load(uid: String) -> BusinessRegistrationPointer? {
        guard let businessId = defaults.string(forKey: idKey(uid)) else { return nil }
        return BusinessRegistrationPointer(businessId: businessId, step: defaults.integer(forKey: stepKey(uid)))
    }

    func clear(uid: String) {
        defaults.removeObject(forKey: idKey(uid))
        defaults.removeObject(forKey: stepKey(uid))
    }
}

// MARK: Shared form pieces

/// Error lines under a form (Android's red `bodySmall` list).
struct FormErrorList: View {
    let errors: [String]

    var body: some View {
        if !errors.isEmpty {
            VStack(alignment: .leading, spacing: 0) {
                ForEach(Array(errors.enumerated()), id: \.offset) { _, message in
                    Text(message)
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.error)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

/// Transient message → `.alert` (Android Snackbar equivalent).
extension View {
    func businessTransientMessage(_ message: String?, onShown: @escaping () -> Void) -> some View {
        alert(
            "",
            isPresented: Binding(get: { message != nil }, set: { if !$0 { onShown() } })
        ) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(message ?? "")
        }
    }
}

/// Material-style checkbox (Android `Checkbox`).
struct CheckboxButton: View {
    let isOn: Bool
    let onToggle: () -> Void

    var body: some View {
        Button(action: onToggle) {
            Image(systemName: isOn ? "checkmark.square.fill" : "square")
                .foregroundStyle(isOn ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant)
                .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
        }
        .buttonStyle(.plain)
    }
}

/// Material-style radio button (Android `RadioButton`).
struct RadioButtonView: View {
    let isSelected: Bool
    let onSelect: () -> Void

    var body: some View {
        Button(action: onSelect) {
            Image(systemName: isSelected ? "largecircle.fill.circle" : "circle")
                .foregroundStyle(isSelected ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant)
                .frame(width: LocalBuzzDimens.minTouchTarget, height: LocalBuzzDimens.minTouchTarget)
        }
        .buttonStyle(.plain)
    }
}

// MARK: Opens/Closes interval row (Register + Edit hours)

struct HoursIntervalRow: View {
    let interval: OpeningInterval
    let onChange: (String, String) -> Void
    let onRemove: () -> Void

    var body: some View {
        HStack(alignment: .center, spacing: LocalBuzzDimens.space8) {
            LocalBuzzTextField(
                value: Binding(get: { interval.opensAt }, set: { onChange($0, interval.closesAt) }),
                label: "Opens"
            )
            LocalBuzzTextField(
                value: Binding(get: { interval.closesAt }, set: { onChange(interval.opensAt, $0) }),
                label: "Closes"
            )
            SecondaryButton(text: "Remove", onClick: onRemove, fullWidth: false)
        }
    }
}

/// Outlined button that opens a menu (Android's `SecondaryButton` + `DropdownMenu`).
struct MenuSecondaryButton<MenuContent: View>: View {
    let text: String
    @ViewBuilder let content: () -> MenuContent

    var body: some View {
        Menu {
            content()
        } label: {
            Text(text)
                .font(LocalBuzzTextStyles.labelLarge)
                .foregroundStyle(LocalBuzzColors.primary)
                .padding(.horizontal, LocalBuzzDimens.space16)
                .frame(height: LocalBuzzDimens.minTouchTarget)
                .overlay(
                    RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous)
                        .stroke(LocalBuzzColors.primary.opacity(0.4))
                )
        }
    }
}
