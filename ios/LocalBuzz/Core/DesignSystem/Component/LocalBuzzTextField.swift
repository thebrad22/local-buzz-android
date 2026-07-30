import SwiftUI

/// LocalBuzz's standard text field — ported from
/// `core/designsystem/component/LocalBuzzTextField.kt`: label, placeholder,
/// supporting/error text, optional leading/trailing icon, and built-in
/// password visibility toggling when `isPassword` is set (so screens don't
/// each reimplement it).
struct LocalBuzzTextField: View {
    @Binding var value: String
    let label: String
    var placeholder: String?
    var supportingText: String?
    var errorText: String?
    var leadingIcon: String?
    var trailingIcon: String?
    var onTrailingIconClick: (() -> Void)?
    var isPassword: Bool = false
    var keyboardType: UIKeyboardType = .default
    var enabled: Bool = true

    @State private var passwordVisible = false

    private var isError: Bool { errorText != nil }

    var body: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text(label)
                .font(LocalBuzzTextStyles.label)
                .foregroundStyle(LocalBuzzColors.onSurfaceVariant)

            HStack(spacing: LocalBuzzDimens.space8) {
                if let leadingIcon {
                    Image(systemName: leadingIcon)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                }

                Group {
                    if isPassword && !passwordVisible {
                        SecureField(placeholder ?? "", text: $value)
                    } else {
                        TextField(placeholder ?? "", text: $value)
                            .keyboardType(keyboardType)
                    }
                }
                .disabled(!enabled)

                if isPassword {
                    Button {
                        passwordVisible.toggle()
                    } label: {
                        Image(systemName: passwordVisible ? "eye.slash" : "eye")
                    }
                    .accessibilityLabel(passwordVisible ? "Hide password" : "Show password")
                } else if let trailingIcon {
                    if let onTrailingIconClick {
                        Button(action: onTrailingIconClick) {
                            Image(systemName: trailingIcon)
                        }
                    } else {
                        Image(systemName: trailingIcon)
                    }
                }
            }
            .padding(LocalBuzzDimens.space12)
            .overlay(
                RoundedRectangle(cornerRadius: LocalBuzzShapes.small, style: .continuous)
                    .stroke(isError ? LocalBuzzColors.error : LocalBuzzColors.outline)
            )

            if let text = errorText ?? supportingText {
                Text(text)
                    .font(LocalBuzzTextStyles.bodySmall)
                    .foregroundStyle(isError ? LocalBuzzColors.error : LocalBuzzColors.onSurfaceVariant)
            }
        }
    }
}

#Preview {
    VStack {
        LocalBuzzTextField(value: .constant("user@example.com"), label: "Email", keyboardType: .emailAddress)
        LocalBuzzTextField(value: .constant(""), label: "Password", isPassword: true, errorText: "Enter a password with at least 8 characters")
    }
    .padding()
}
