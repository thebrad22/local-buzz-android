import Foundation

/// Pure field-level validators for the business registration/edit forms —
/// `nil` means valid. Mirrors Android's `BusinessProfileValidation`.
enum BusinessProfileValidation {
    private static func matches(_ pattern: String, _ text: String) -> Bool {
        text.range(of: pattern, options: [.regularExpression, .caseInsensitive]) != nil
    }

    private static func isBlank(_ value: String?) -> Bool {
        (value ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    static func validateName(_ name: String) -> String? {
        if name.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty { return "Business name is required." }
        if name.count > Business.maxNameLength { return "Business name must be \(Business.maxNameLength) characters or fewer." }
        return nil
    }

    static func validateDescription(_ description: String?) -> String? {
        guard let description else { return nil }
        return description.count > Business.maxDescriptionLength
            ? "Description must be \(Business.maxDescriptionLength) characters or fewer."
            : nil
    }

    static func validateEmail(_ email: String?) -> String? {
        guard !isBlank(email), let email else { return nil }
        return matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", email.trimmingCharacters(in: .whitespacesAndNewlines))
            ? nil : "Enter a valid email address."
    }

    static func validatePhone(_ phone: String?) -> String? {
        guard !isBlank(phone), let phone else { return nil }
        return matches("^[0-9+()\\-.\\s]{7,25}$", phone.trimmingCharacters(in: .whitespacesAndNewlines))
            ? nil : "Enter a valid phone number."
    }

    /// Shared by website + every social link field — all are plain URLs.
    static func validateUrl(_ url: String?, fieldLabel: String = "URL") -> String? {
        guard !isBlank(url), let url else { return nil }
        return matches("^https?://.+", url.trimmingCharacters(in: .whitespacesAndNewlines))
            ? nil : "\(fieldLabel) must start with http:// or https://."
    }

    static func validateCategory(_ category: String?) -> String? {
        isBlank(category) ? "Choose a category." : nil
    }

    static func validateAddress(_ address: Address) -> [String] {
        func blank(_ s: String) -> Bool { s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }
        var errors: [String] = []
        if blank(address.line1) { errors.append("Street address is required.") }
        if blank(address.city) { errors.append("City is required.") }
        if blank(address.state) { errors.append("State or region is required.") }
        if blank(address.postalCode) { errors.append("Postal code is required.") }
        if blank(address.country) { errors.append("Country is required.") }
        return errors
    }
}
