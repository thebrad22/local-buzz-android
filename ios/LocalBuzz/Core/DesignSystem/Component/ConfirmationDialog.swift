import SwiftUI

/// Standard confirm/cancel dialog, with a destructive color variant for
/// irreversible actions (e.g. delete account, sign out) — ported from
/// `core/designsystem/component/ConfirmationDialog.kt`. SwiftUI alerts are
/// presented via a view modifier rather than being a freestanding view (no
/// `AlertDialog` composable equivalent exists as a value), so this ports as
/// a `View` extension instead of a `View` conformance.
extension View {
    func localBuzzConfirmationDialog(
        isPresented: Binding<Bool>,
        title: String,
        text: String,
        confirmLabel: String,
        dismissLabel: String = "Cancel",
        isDestructive: Bool = false,
        onConfirm: @escaping () -> Void,
        onDismiss: @escaping () -> Void = {}
    ) -> some View {
        alert(title, isPresented: isPresented) {
            Button(confirmLabel, role: isDestructive ? .destructive : nil, action: onConfirm)
            Button(dismissLabel, role: .cancel, action: onDismiss)
        } message: {
            Text(text)
        }
    }
}
