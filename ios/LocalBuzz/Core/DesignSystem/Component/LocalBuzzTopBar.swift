import SwiftUI

/// Primary app bar used across LocalBuzz screens — ported from
/// `core/designsystem/component/LocalBuzzTopBar.kt`. Supports an optional
/// location subtitle (Home's tappable "current location" per APP_SPEC.md
/// §4.1) and an optional navigation icon for non-top-level screens. A plain
/// SwiftUI view (not a native `.toolbar` customization) so it can be dropped
/// into any screen's layout the same way Android's `TopAppBar` composable is
/// dropped into a `Scaffold`.
struct LocalBuzzTopBar<Actions: View>: View {
    let title: String
    var locationSubtitle: String?
    var onLocationClick: (() -> Void)?
    var onNavigateBack: (() -> Void)?
    let actions: () -> Actions

    init(
        title: String,
        locationSubtitle: String? = nil,
        onLocationClick: (() -> Void)? = nil,
        onNavigateBack: (() -> Void)? = nil,
        @ViewBuilder actions: @escaping () -> Actions = { EmptyView() }
    ) {
        self.title = title
        self.locationSubtitle = locationSubtitle
        self.onLocationClick = onLocationClick
        self.onNavigateBack = onNavigateBack
        self.actions = actions
    }

    var body: some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            if let onNavigateBack {
                Button(action: onNavigateBack) {
                    Image(systemName: "chevron.backward")
                }
                .accessibilityLabel("Navigate back")
                .frame(minWidth: LocalBuzzDimens.minTouchTarget, minHeight: LocalBuzzDimens.minTouchTarget)
            }

            VStack(alignment: .leading, spacing: 0) {
                Text(title)
                    .font(LocalBuzzTextStyles.headlineMedium)
                    .lineLimit(1)
                    .truncationMode(.tail)
                if let locationSubtitle {
                    Text(locationSubtitle)
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        .lineLimit(1)
                        .truncationMode(.tail)
                }
            }
            .contentShape(Rectangle())
            .onTapGesture {
                if let onLocationClick, locationSubtitle != nil {
                    onLocationClick()
                }
            }
            .accessibilityAddTraits(onLocationClick != nil && locationSubtitle != nil ? .isButton : [])

            Spacer()

            actions()
        }
        .padding(.horizontal, LocalBuzzDimens.space16)
        .frame(minHeight: LocalBuzzDimens.minTouchTarget)
    }
}

#Preview {
    LocalBuzzTopBar(title: "LocalBuzz", locationSubtitle: "Austin, TX", onLocationClick: {})
}
