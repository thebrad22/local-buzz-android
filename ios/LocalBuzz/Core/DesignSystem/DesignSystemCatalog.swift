import SwiftUI

/// Dev-only catalog of every design token and component, shown side by side
/// for visual QA against Android screenshots/emulator — the iOS equivalent
/// of Android's SwiftUI-preview-catalog step in `IOS_CHUNK_STEPS.md` Chunk 2.
/// Not part of any user-facing navigation graph; never shipped.
struct DesignSystemCatalog: View {
    @State private var textFieldValue = "user@example.com"
    @State private var confirmationVisible = false
    @State private var selectedChips: Set<String> = ["music"]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space24) {
                colorSwatches
                typographySamples
                shapeSamples
                componentSamples
            }
            .padding(.vertical, LocalBuzzDimens.space24)
        }
        .background(LocalBuzzColors.background)
    }

    private var colorSwatches: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            SectionHeader(title: "Colors")
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 100))], spacing: LocalBuzzDimens.space8) {
                swatch("primary", LocalBuzzColors.primary, LocalBuzzColors.onPrimary)
                swatch("secondary", LocalBuzzColors.secondary, LocalBuzzColors.onSecondary)
                swatch("primaryContainer", LocalBuzzColors.primaryContainer, LocalBuzzColors.onPrimaryContainer)
                swatch("secondaryContainer", LocalBuzzColors.secondaryContainer, LocalBuzzColors.onSecondaryContainer)
                swatch("tertiaryContainer", LocalBuzzColors.tertiaryContainer, LocalBuzzColors.onTertiaryContainer)
                swatch("background", LocalBuzzColors.background, LocalBuzzColors.onBackground)
                swatch("surface", LocalBuzzColors.surface, LocalBuzzColors.onSurface)
                swatch("surfaceVariant", LocalBuzzColors.surfaceVariant, LocalBuzzColors.onSurfaceVariant)
                swatch("outline", LocalBuzzColors.outline, LocalBuzzColors.onSurface)
                swatch("error", LocalBuzzColors.error, LocalBuzzColors.onError)
                swatch("errorContainer", LocalBuzzColors.errorContainer, LocalBuzzColors.onErrorContainer)
                swatch("sponsoredTint", LocalBuzzColors.sponsoredTint, LocalBuzzColors.onSurface)
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
        }
    }

    private func swatch(_ name: String, _ background: Color, _ foreground: Color) -> some View {
        Text(name)
            .font(LocalBuzzTextStyles.caption)
            .foregroundStyle(foreground)
            .frame(maxWidth: .infinity)
            .padding(LocalBuzzDimens.space8)
            .background(background)
            .clipShape(.localBuzzSmall)
    }

    private var typographySamples: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            SectionHeader(title: "Typography")
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                Text("Display heading").font(LocalBuzzTextStyles.displayHeading)
                Text("Screen title").font(LocalBuzzTextStyles.screenTitle)
                Text("Section heading").font(LocalBuzzTextStyles.sectionHeading)
                Text("Card title").font(LocalBuzzTextStyles.cardTitle)
                Text("Body").font(LocalBuzzTextStyles.body)
                Text("Body secondary").font(LocalBuzzTextStyles.bodySecondary)
                Text("LABEL").font(LocalBuzzTextStyles.label)
                Text("Button").font(LocalBuzzTextStyles.button)
                Text("Caption").font(LocalBuzzTextStyles.caption)
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
        }
    }

    private var shapeSamples: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            SectionHeader(title: "Shapes")
            HStack(spacing: LocalBuzzDimens.space16) {
                shapeSample("small", .localBuzzSmall)
                shapeSample("medium", .localBuzzMedium)
                shapeSample("large", .localBuzzLarge)
                Capsule()
                    .fill(LocalBuzzColors.primaryContainer)
                    .frame(width: 64, height: 32)
                    .overlay { Text("pill").font(LocalBuzzTextStyles.caption) }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
        }
    }

    private func shapeSample(_ name: String, _ shape: RoundedRectangle) -> some View {
        shape
            .fill(LocalBuzzColors.primaryContainer)
            .frame(width: 64, height: 64)
            .overlay { Text(name).font(LocalBuzzTextStyles.caption) }
    }

    private var componentSamples: some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space16) {
            SectionHeader(title: "Components", seeAllLabel: "See all", onSeeAllClick: {})

            VStack(spacing: LocalBuzzDimens.space12) {
                AsyncImageCard(contentDescription: "Sample card image", accent: .primary)
                PrimaryButton(text: "Primary action", onClick: {})
                SecondaryButton(text: "Secondary action", onClick: {})
                LocalBuzzTextField(value: $textFieldValue, label: "Email", keyboardType: .emailAddress)
                FilterChipRow(
                    options: [
                        FilterChipOption(id: "food", label: "Food & Drink"),
                        FilterChipOption(id: "music", label: "Live Music"),
                        FilterChipOption(id: "nightlife", label: "Nightlife", enabled: false),
                    ],
                    selectedIds: selectedChips,
                    onToggle: { option in
                        if selectedChips.contains(option.id) {
                            selectedChips.remove(option.id)
                        } else {
                            selectedChips.insert(option.id)
                        }
                    }
                )
                OfflineBanner(message: "You're offline — showing saved results from 2:14 PM")
                EmptyState(
                    title: "No events near you yet",
                    description: "Try changing your location or exploring another city.",
                    primaryActionLabel: "Change location",
                    onPrimaryAction: {}
                )
                ErrorState(message: "We couldn't load events right now.", onRetry: {}, debugDetails: "HTTP 503")
                LoadingScreen(message: "Loading your local buzz…")
                    .frame(height: 160)
                HStack(spacing: LocalBuzzDimens.space12) {
                    SkeletonCard()
                    SkeletonCard()
                }
                Button("Show confirmation dialog") { confirmationVisible = true }
            }
            .padding(.horizontal, LocalBuzzDimens.space16)
        }
        .localBuzzConfirmationDialog(
            isPresented: $confirmationVisible,
            title: "Delete this trip?",
            text: "This can't be undone.",
            confirmLabel: "Delete",
            isDestructive: true,
            onConfirm: {}
        )
    }
}

#Preview("Light") {
    DesignSystemCatalog()
}

#Preview("Dark") {
    DesignSystemCatalog()
        .preferredColorScheme(.dark)
}
