import Foundation

/// Pure, dependency-free validation rules shared by Create Account/Sign In —
/// kept out of any view model so they're trivially unit-testable and so the
/// exact same rule is never re-implemented slightly differently in two
/// places. Mirrors Android's `AuthValidation` (`domain/validation/AuthValidation.kt`).
///
/// Kept chunk-local under `Feature/Auth/` rather than promoted to a
/// `Domain/Validation/` package: Chunk 4's file-ownership boundary excludes
/// `Domain/` except for narrow, genuinely-missing `AuthRepository` additions,
/// and this is net-new pure logic, not an `AuthRepository` extension. A later
/// chunk can promote it if another feature needs the same rules.
enum AuthValidation {
    /// Firebase Auth itself enforces a 6-character minimum; this app asks for
    /// a little more without being "excessively restrictive" (`APP_SPEC.md`).
    static let minPasswordLength = 8

    /// Mirrors Android's `PublicProfile.MAX_DISPLAY_NAME_LENGTH`, reusing
    /// Chunk 3a's already-ported `PublicProfile.maxDisplayNameLength`.
    static let maxDisplayNameLength = PublicProfile.maxDisplayNameLength

    private static let emailRegex = try? NSRegularExpression(pattern: "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    static func isValidEmail(_ email: String) -> Bool {
        let trimmed = email.trimmingCharacters(in: .whitespaces)
        guard let emailRegex else { return false }
        let range = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)
        return emailRegex.firstMatch(in: trimmed, range: range) != nil
    }

    static func isValidPassword(_ password: String) -> Bool { password.count >= minPasswordLength }

    static func passwordsMatch(_ password: String, _ confirmPassword: String) -> Bool { password == confirmPassword }

    static func isValidDisplayName(_ displayName: String) -> Bool {
        let trimmed = displayName.trimmingCharacters(in: .whitespaces)
        return !trimmed.isEmpty && trimmed.count <= maxDisplayNameLength
    }
}
