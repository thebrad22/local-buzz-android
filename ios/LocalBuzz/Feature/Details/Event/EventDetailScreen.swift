import SwiftUI

/// Mirrors Android's `EventDetailScreen`: hero image, availability banner,
/// title/verification, full event-timezone date/time, location card, cost +
/// tickets, expandable description, organizer card, source disclosure for
/// externally-discovered events, action bar, add-to-calendar, similar events.
struct EventDetailScreen: View {
    @ObservedObject var viewModel: EventDetailViewModel
    let onNavigateBack: () -> Void
    let onOpenBusiness: (String) -> Void
    let onOpenEvent: (String) -> Void

    @State private var descriptionExpanded = false

    var body: some View {
        let uiState = viewModel.uiState
        let zone = uiState.event?.timezone.flatMap { TimeZone(identifier: $0) } ?? .current
        content(uiState, zone: zone)
            .navigationTitle(uiState.event?.title ?? "Event")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if let event = uiState.event {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        HStack {
                            Button {
                                viewModel.onAction(.share)
                                ExternalIntents.launchShare(text: DetailShareTextBuilder.forEvent(event, zone: zone))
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
    private func content(_ uiState: EventDetailUiState, zone: TimeZone) -> some View {
        if uiState.isLoading && uiState.event == nil {
            LoadingScreen()
        } else if uiState.event == nil, let error = uiState.error {
            if error.isPermanentlyUnavailable {
                DetailUnavailableState()
            } else {
                ErrorState(
                    message: error.toDetailErrorMessage(),
                    onRetry: { viewModel.onAction(.retry) },
                    debugDetails: error.debugDetailsOrNull()
                )
            }
        } else if let event = uiState.event {
            eventBody(event, uiState: uiState, zone: zone)
        }
    }

    private func eventBody(_ event: Event, uiState: EventDetailUiState, zone: TimeZone) -> some View {
        let timeDisplay = EventTimeFormatter.format(
            startAt: event.startAt, endAt: event.endAt, eventTimezoneId: event.timezone
        )
        let hasLocation = event.geo != nil || event.address != nil
        let addressLine = event.address.map(Self.addressLine)
        let safeTicketUrl = SafeUrl.sanitize(event.ticketUrl)
        let directions: (() -> Void)? = hasLocation ? {
            viewModel.onAction(.openDirections)
            ExternalIntents.launchDirections(geo: event.geo, address: event.address, label: event.title)
        } : nil

        return ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                AsyncImageCard(
                    contentDescription: event.title,
                    imageUrl: event.imageUrl.flatMap { URL(string: $0) },
                    height: LocalBuzzDimens.heroImageHeight
                )
                if uiState.isShowingCachedData {
                    OfflineBanner(message: "Showing saved information")
                }
                if let banner = Self.statusBannerText(uiState) {
                    DetailStatusBanner(text: banner, tone: .warning)
                }

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    Text(event.title).font(LocalBuzzTextStyles.headlineMedium)
                    HStack(spacing: LocalBuzzDimens.space8) {
                        Text(EventCategoryDisplay.label(event.category)).font(LocalBuzzTextStyles.bodyMedium)
                        if Self.isEventVerified(event.verificationStatus) {
                            VerificationBadge(label: Self.verificationLabel(event.verificationStatus))
                        }
                        if event.sponsored { Text("Sponsored").font(LocalBuzzTextStyles.bodySmall) }
                    }
                    if event.familyFriendly == true {
                        Text("Family-friendly").font(LocalBuzzTextStyles.bodySmall)
                    }
                    if let age = event.ageRestriction, !age.isEmpty {
                        Text("Age restriction: \(age)").font(LocalBuzzTextStyles.bodySmall)
                    }
                    if let capacity = event.capacity {
                        Text("Capacity: \(capacity)").font(LocalBuzzTextStyles.bodySmall)
                    }
                    Text(timeDisplay.startDateText).font(LocalBuzzTextStyles.bodyLarge)
                    Text(Self.timeRangeText(timeDisplay)).font(LocalBuzzTextStyles.bodyMedium)
                    if let endDate = timeDisplay.endDateText {
                        Text("Ends \(endDate)").font(LocalBuzzTextStyles.bodySmall)
                    }
                    if let note = timeDisplay.viewerZoneNote {
                        Text(note)
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                    if let recurrence = event.recurrence, !recurrence.isEmpty {
                        Text(recurrence).font(LocalBuzzTextStyles.bodySmall)
                    }
                }
                .padding(LocalBuzzDimens.space16)
                .frame(maxWidth: .infinity, alignment: .leading)

                LocationInformationCard(
                    venueName: event.venueName,
                    addressLine: addressLine,
                    distanceText: uiState.distanceMiles.map { "\(DistanceFormatter.format($0)) away" },
                    onDirections: directions,
                    onCopyAddress: addressLine.map { line in { ExternalIntents.copyToClipboard(line) } }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    Text("Cost").font(LocalBuzzTextStyles.titleSmall)
                    Text(EventCostFormatter.format(event.cost)).font(LocalBuzzTextStyles.bodyMedium)
                    if uiState.availability != .cancelled, let safeTicketUrl {
                        PrimaryButton(text: "Get Tickets", onClick: {
                            viewModel.onAction(.openTicket)
                            ExternalIntents.launchWebsite(safeTicketUrl)
                        }, fullWidth: false, icon: LocalBuzzIcons.ticket)
                    } else if event.sourceType != .business && event.sourceType != .admin {
                        Text("Verify price with organizer")
                            .font(LocalBuzzTextStyles.bodySmall)
                            .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                }
                .padding(LocalBuzzDimens.space16)
                .frame(maxWidth: .infinity, alignment: .leading)

                if let description = event.description, !description.isEmpty {
                    VStack(alignment: .leading, spacing: 0) {
                        Text(description)
                            .font(LocalBuzzTextStyles.bodyMedium)
                            .lineLimit(descriptionExpanded ? nil : 6)
                        Button(descriptionExpanded ? "Show less" : "Show more") { descriptionExpanded.toggle() }
                            .font(LocalBuzzTextStyles.labelLarge)
                            .frame(minHeight: LocalBuzzDimens.minTouchTarget, alignment: .leading)
                    }
                    .padding(.horizontal, LocalBuzzDimens.space16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                }

                OrganizerBusinessCard(
                    businessName: uiState.business?.name,
                    businessLogoUrl: uiState.business?.logoUrl,
                    businessCategory: uiState.business?.category,
                    isBusinessVerified: uiState.business?.verificationStatus == .verified,
                    organizerNameFallback: event.organizerName,
                    onViewBusiness: event.businessId.map { id in
                        { viewModel.onAction(.openBusiness); onOpenBusiness(id) }
                    }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)

                if event.sourceType == .external || event.sourceType == .userSubmitted {
                    SourceInformationCard(
                        verificationLabel: Self.verificationLabel(event.verificationStatus),
                        sourceName: event.sourceName,
                        retrievedAt: event.sourceRetrievedAt,
                        zone: zone,
                        onOpenSource: SafeUrl.sanitize(event.sourceUrl).map { url in
                            { viewModel.onAction(.openSource); ExternalIntents.launchWebsite(url) }
                        }
                    )
                    .padding(.horizontal, LocalBuzzDimens.space16)
                    .padding(.top, LocalBuzzDimens.space8)
                }

                EngagementActionBar(
                    isSaved: uiState.isSaved,
                    onToggleSave: { viewModel.onAction(.toggleSave) },
                    onShare: {
                        viewModel.onAction(.share)
                        ExternalIntents.launchShare(text: DetailShareTextBuilder.forEvent(event, zone: zone))
                    },
                    onDirections: directions,
                    onReport: { viewModel.onAction(.openReportSheet) }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)

                SecondaryButton(text: "Add to Calendar", onClick: {
                    viewModel.onAction(.addToCalendar)
                    ExternalIntents.launchAddToCalendar(event: event, zone: zone)
                }, fullWidth: false, icon: LocalBuzzIcons.calendar)
                    .padding(.horizontal, LocalBuzzDimens.space16)

                if case .content(let matches) = uiState.similarEvents {
                    Text("Similar Events")
                        .font(LocalBuzzTextStyles.titleSmall)
                        .padding(LocalBuzzDimens.space16)
                    ForEach(matches, id: \.item.id) { match in
                        SecondaryButton(text: match.item.title, onClick: {
                            viewModel.onAction(.openSimilarEvent(match.item.id))
                            onOpenEvent(match.item.id)
                        }, fullWidth: false)
                            .padding(.horizontal, LocalBuzzDimens.space16)
                            .padding(.vertical, LocalBuzzDimens.space4)
                    }
                }
            }
            .padding(.bottom, LocalBuzzDimens.space24)
        }
    }

    // MARK: Pure helpers (unit-tested in Chunk7DetailTests)

    static func statusBannerText(_ uiState: EventDetailUiState) -> String? {
        switch uiState.availability {
        case .cancelled: return "This event has been cancelled"
        case .expired: return "This event has ended"
        case .unpublished: return "This listing is no longer public"
        case .active:
            return uiState.event?.verificationStatus == .sourceBacked
                ? "Source-backed listing — information may have changed" : nil
        }
    }

    static func isEventVerified(_ status: EventVerificationStatus) -> Bool {
        status == .businessVerified || status == .adminVerified
    }

    static func verificationLabel(_ status: EventVerificationStatus) -> String {
        switch status {
        case .businessVerified: return "Verified by business"
        case .adminVerified: return "Verified by LocalBuzz"
        case .sourceBacked: return "Information from source"
        case .unverified, .rejected, .unknown: return "Not yet verified"
        }
    }

    static func timeRangeText(_ display: EventTimeFormatter.EventTimeDisplay) -> String {
        var text = display.startTimeText
        if let end = display.endTimeText { text += " – \(end)" }
        return text + " \(display.timezoneLabel)"
    }

    static func addressLine(_ address: Address) -> String {
        [address.line1, address.city, address.state].filter { !$0.isEmpty }.joined(separator: ", ")
    }
}
