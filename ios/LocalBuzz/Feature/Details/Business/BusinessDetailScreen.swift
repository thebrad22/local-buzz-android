import SwiftUI

/// Mirrors Android's `BusinessDetailScreen`: cover, name/category/verification
/// badge (tappable explainer), open-status text, contact action row, weekly
/// hours card, action bar, and active events/specials lists.
struct BusinessDetailScreen: View {
    @ObservedObject var viewModel: BusinessDetailViewModel
    let onNavigateBack: () -> Void
    let onOpenEvent: (String) -> Void
    let onOpenSpecial: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        content(uiState)
            .navigationTitle(uiState.business?.name ?? "Business")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if let business = uiState.business {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        HStack {
                            Button {
                                viewModel.onAction(.share)
                                ExternalIntents.launchShare(text: DetailShareTextBuilder.forBusiness(business))
                            } label: { Image(systemName: LocalBuzzIcons.share) }
                                .accessibilityLabel("Share")
                            Button { viewModel.onAction(.toggleSave) } label: {
                                Image(systemName: uiState.isSaved ? LocalBuzzIcons.saved : LocalBuzzIcons.unsaved)
                            }
                            .accessibilityLabel(uiState.isSaved ? "Unsave" : "Save")
                            Button { viewModel.onAction(.openReportSheet) } label: { Image(systemName: LocalBuzzIcons.report) }
                                .accessibilityLabel("Report")
                        }
                    }
                }
            }
            .alert(
                "",
                isPresented: Binding(get: { uiState.transientMessage != nil }, set: { if !$0 { viewModel.onAction(.transientMessageShown) } })
            ) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(uiState.transientMessage ?? "")
            }
            .alert(
                uiState.business.map { Self.verificationLabel($0.verificationStatus) } ?? "",
                isPresented: Binding(
                    get: { uiState.showVerificationExplanation && uiState.business != nil },
                    set: { if !$0 { viewModel.onAction(.dismissVerificationExplanation) } }
                )
            ) {
                Button("Got it", role: .cancel) {}
            } message: {
                Text(uiState.business.map { Self.verificationExplanation($0.verificationStatus) } ?? "")
            }
            .sheet(isPresented: Binding(get: { uiState.reportSheet != nil }, set: { if !$0 { viewModel.onAction(.dismissReportSheet) } })) {
                if let sheet = uiState.reportSheet {
                    ReportContentSheet(
                        state: sheet,
                        onReasonSelected: { viewModel.onAction(.reportReasonSelected($0)) },
                        onDetailsChanged: { viewModel.onAction(.reportDetailsChanged($0)) },
                        onSubmit: { viewModel.onAction(.submitReport) }
                    )
                }
            }
    }

    @ViewBuilder
    private func content(_ uiState: BusinessDetailUiState) -> some View {
        if uiState.isLoading && uiState.business == nil {
            LoadingScreen()
        } else if uiState.business == nil, let error = uiState.error {
            if error.isPermanentlyUnavailable {
                DetailUnavailableState(
                    title: "This business is unavailable",
                    description: "It may have closed or been suspended."
                )
            } else {
                ErrorState(
                    message: error.toDetailErrorMessage(),
                    onRetry: { viewModel.onAction(.retry) },
                    debugDetails: error.debugDetailsOrNull()
                )
            }
        } else if let business = uiState.business {
            businessBody(business, uiState: uiState)
        }
    }

    private func businessBody(_ business: Business, uiState: BusinessDetailUiState) -> some View {
        let hasLocation = business.geo != nil || business.address != nil
        let directions: (() -> Void)? = hasLocation ? {
            viewModel.onAction(.openDirections)
            ExternalIntents.launchDirections(geo: business.geo, address: business.address, label: business.name)
        } : nil
        let socialUrls = Self.socialUrls(business.socialLinks)

        return ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                AsyncImageCard(
                    contentDescription: "\(business.name) cover photo",
                    imageUrl: business.coverImageUrl.flatMap { URL(string: $0) },
                    height: LocalBuzzDimens.heroImageHeight
                )
                if uiState.isShowingCachedData {
                    OfflineBanner(message: "Showing saved information")
                }

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    Text(business.name).font(LocalBuzzTextStyles.headlineMedium)
                    HStack(spacing: LocalBuzzDimens.space8) {
                        Text(business.category).font(LocalBuzzTextStyles.bodyMedium)
                        VerificationBadge(
                            label: Self.verificationLabel(business.verificationStatus),
                            isVerified: business.verificationStatus == .verified,
                            onClick: { viewModel.onAction(.showVerificationExplanation) }
                        )
                    }
                    Text(uiState.openStatusText)
                        .font(LocalBuzzTextStyles.bodyMedium)
                        .foregroundStyle(uiState.openState == .open ? LocalBuzzColors.primary : LocalBuzzColors.onSurfaceVariant)
                    if let distance = uiState.distanceMiles {
                        Text("\(DistanceFormatter.format(distance)) away").font(LocalBuzzTextStyles.bodySmall)
                    }
                    if let description = business.description, !description.isEmpty {
                        Text(description).font(LocalBuzzTextStyles.bodyMedium)
                    }
                    if let address = business.address {
                        Text(EventDetailScreen.addressLine(address))
                            .font(LocalBuzzTextStyles.bodyMedium)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                }
                .padding(LocalBuzzDimens.space16)
                .frame(maxWidth: .infinity, alignment: .leading)

                contactRow(business, directions: directions, socialUrls: socialUrls)
                    .padding(.horizontal, LocalBuzzDimens.space16)

                if let hours = business.hours {
                    hoursCard(hours)
                        .padding(.horizontal, LocalBuzzDimens.space16)
                        .padding(.vertical, LocalBuzzDimens.space8)
                }

                EngagementActionBar(
                    isSaved: uiState.isSaved,
                    onToggleSave: { viewModel.onAction(.toggleSave) },
                    onShare: {
                        viewModel.onAction(.share)
                        ExternalIntents.launchShare(text: DetailShareTextBuilder.forBusiness(business))
                    },
                    onDirections: directions,
                    onReport: { viewModel.onAction(.openReportSheet) }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)

                Text("Active Events").font(LocalBuzzTextStyles.titleSmall).padding(LocalBuzzDimens.space16)
                if uiState.activeEvents.isEmpty && !uiState.isContentLoading {
                    emptyListText("No active events right now.")
                } else {
                    ForEach(uiState.activeEvents) { event in
                        listRow(event.title) {
                            viewModel.onAction(.openEvent(event.id))
                            onOpenEvent(event.id)
                        }
                    }
                }

                Text("Active Specials").font(LocalBuzzTextStyles.titleSmall).padding(LocalBuzzDimens.space16)
                if uiState.activeSpecials.isEmpty && !uiState.isContentLoading {
                    emptyListText("No active specials right now.")
                } else {
                    ForEach(uiState.activeSpecials) { special in
                        listRow(special.title) {
                            viewModel.onAction(.openSpecial(special.id))
                            onOpenSpecial(special.id)
                        }
                    }
                }
            }
            .padding(.bottom, LocalBuzzDimens.space24)
        }
    }

    private func contactRow(_ business: Business, directions: (() -> Void)?, socialUrls: [String]) -> some View {
        HStack(spacing: LocalBuzzDimens.space8) {
            if let phone = business.phone, !phone.isEmpty {
                iconButton(LocalBuzzIcons.call, label: "Call") {
                    viewModel.onAction(.call)
                    ExternalIntents.launchCall(phoneNumber: phone)
                }
            }
            if let website = SafeUrl.sanitize(business.websiteUrl) {
                iconButton(LocalBuzzIcons.website, label: "Website") {
                    viewModel.onAction(.openWebsite)
                    ExternalIntents.launchWebsite(website)
                }
            }
            if let directions {
                iconButton(LocalBuzzIcons.directions, label: "Directions", action: directions)
            }
            ForEach(socialUrls, id: \.self) { url in
                iconButton(LocalBuzzIcons.website, label: "Social link") {
                    viewModel.onAction(.openSocial(url))
                    ExternalIntents.launchWebsite(url)
                }
            }
            Spacer(minLength: 0)
        }
    }

    private func iconButton(_ systemName: String, label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: systemName)
                .frame(minWidth: LocalBuzzDimens.minTouchTarget, minHeight: LocalBuzzDimens.minTouchTarget)
        }
        .accessibilityLabel(label)
    }

    private func hoursCard(_ hours: BusinessHours) -> some View {
        let rows = hours.toWeeklyRows(todayIndex: hours.todayIndex(now: Date()))
        return VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
            Text("Hours").font(LocalBuzzTextStyles.titleSmall)
            ForEach(rows, id: \.dayLabel) { row in
                HStack {
                    Text(row.dayLabel)
                        .font(row.isToday ? LocalBuzzTextStyles.bodyMedium : LocalBuzzTextStyles.bodySmall)
                    Spacer()
                    Text(Self.hoursText(row.dayHours))
                        .font(row.isToday ? LocalBuzzTextStyles.bodyMedium : LocalBuzzTextStyles.bodySmall)
                }
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }

    private func emptyListText(_ text: String) -> some View {
        Text(text)
            .font(LocalBuzzTextStyles.bodySmall)
            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            .padding(.horizontal, LocalBuzzDimens.space16)
    }

    private func listRow(_ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Text(title)
                .font(LocalBuzzTextStyles.bodyMedium)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.horizontal, LocalBuzzDimens.space16)
                .padding(.vertical, LocalBuzzDimens.space8)
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .foregroundStyle(LocalBuzzColors.onSurface)
    }

    // MARK: Pure helpers (unit-tested in Chunk7DetailTests)

    static func verificationLabel(_ status: BusinessVerificationStatus) -> String {
        switch status {
        case .verified: return "Verified business"
        case .pending: return "Pending verification"
        case .unverified, .rejected, .suspended, .unknown: return "Unverified business"
        }
    }

    static func verificationExplanation(_ status: BusinessVerificationStatus) -> String {
        switch status {
        case .verified: return "Ownership confirmed by LocalBuzz."
        case .pending: return "The owner has submitted verification information."
        default: return "Ownership has not yet been confirmed."
        }
    }

    /// Social links in Android's fixed order, safe-URL-sanitized, nil/unsafe dropped.
    static func socialUrls(_ links: SocialLinks) -> [String] {
        [links.facebook, links.instagram, links.x, links.tiktok, links.youtube, links.linkedin]
            .compactMap { SafeUrl.sanitize($0) }
    }

    static func hoursText(_ day: DayHours) -> String {
        if day.closed || day.intervals.isEmpty { return "Closed" }
        return day.intervals.map { "\($0.opensAt)–\($0.closesAt)" }.joined(separator: ", ")
    }
}
