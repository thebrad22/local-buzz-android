import SwiftUI

/// Mirrors Android's `SpecialDetailScreen`.
struct SpecialDetailScreen: View {
    @ObservedObject var viewModel: SpecialDetailViewModel
    let onNavigateBack: () -> Void
    let onOpenBusiness: (String) -> Void
    let onOpenSpecial: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        let zone = uiState.special?.timezone.flatMap { TimeZone(identifier: $0) } ?? .current
        let now = Date()
        content(uiState, zone: zone, now: now)
            .navigationTitle(uiState.special?.title ?? "Special")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                if let special = uiState.special {
                    ToolbarItem(placement: .navigationBarTrailing) {
                        HStack {
                            Button {
                                viewModel.onAction(.share)
                                ExternalIntents.launchShare(
                                    text: DetailShareTextBuilder.forSpecial(special, businessName: uiState.business?.name, zone: zone, now: now)
                                )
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
                isPresented: Binding(
                    get: { uiState.transientMessage != nil || uiState.couponCopiedMessage != nil },
                    set: { if !$0 { viewModel.onAction(.transientMessageShown); viewModel.onAction(.couponCopiedMessageShown) } }
                )
            ) {
                Button("OK", role: .cancel) {}
            } message: {
                Text(uiState.couponCopiedMessage ?? uiState.transientMessage ?? "")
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
    private func content(_ uiState: SpecialDetailUiState, zone: TimeZone, now: Date) -> some View {
        if uiState.isLoading && uiState.special == nil {
            LoadingScreen()
        } else if uiState.special == nil, let error = uiState.error {
            if error.isPermanentlyUnavailable {
                DetailUnavailableState()
            } else {
                ErrorState(
                    message: error.toDetailErrorMessage(),
                    onRetry: { viewModel.onAction(.retry) },
                    debugDetails: error.debugDetailsOrNull()
                )
            }
        } else if let special = uiState.special {
            specialBody(special, uiState: uiState, zone: zone, now: now)
        }
    }

    private func specialBody(_ special: Special, uiState: SpecialDetailUiState, zone: TimeZone, now: Date) -> some View {
        let availability = uiState.availability(now: now)
        let price = SpecialPriceFormatter.format(
            originalPrice: special.originalPrice, offerPrice: special.offerPrice, currencyCode: special.currency
        )
        let hasLocation = special.geo != nil || special.address != nil
        let addressLine = special.address.map(EventDetailScreen.addressLine)
        let directions: (() -> Void)? = hasLocation ? {
            viewModel.onAction(.openDirections)
            ExternalIntents.launchDirections(geo: special.geo, address: special.address, label: special.title)
        } : nil
        let hasRedeemInfo = !(special.couponCode ?? "").isEmpty
            || !(special.redemptionInstructions ?? "").isEmpty || !(special.terms ?? "").isEmpty

        return ScrollView {
            LazyVStack(alignment: .leading, spacing: 0) {
                AsyncImageCard(
                    contentDescription: special.title,
                    imageUrl: special.imageUrl.flatMap { URL(string: $0) },
                    height: LocalBuzzDimens.heroImageHeight
                )
                if uiState.isShowingCachedData {
                    OfflineBanner(message: "Showing saved information")
                }
                if let banner = Self.statusBannerText(availability) {
                    DetailStatusBanner(text: banner, tone: .warning)
                }

                VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
                    Text(special.title).font(LocalBuzzTextStyles.headlineMedium)
                    if let name = uiState.business?.name, !name.isEmpty {
                        Text(name).font(LocalBuzzTextStyles.bodyMedium)
                    }
                    if special.sponsored { Text("Sponsored").font(LocalBuzzTextStyles.bodySmall) }
                    if price.hasPriceInfo {
                        HStack(spacing: LocalBuzzDimens.space8) {
                            if let original = price.originalPriceText {
                                Text(original).font(LocalBuzzTextStyles.bodyMedium)
                            }
                            if let offer = price.offerPriceText { Text(offer).font(LocalBuzzTextStyles.titleMedium) }
                            if let discount = price.discountLabel { Text(discount).font(LocalBuzzTextStyles.bodyMedium) }
                        }
                    }
                    if availability != .expired {
                        Text(SpecialExpirationFormatter.format(expiresAt: special.expiresAt, now: now, zone: zone))
                            .font(LocalBuzzTextStyles.bodyMedium)
                    }
                    HStack(spacing: LocalBuzzDimens.space8) {
                        if special.inStore { Text("In-store").font(LocalBuzzTextStyles.bodySmall) }
                        if special.online { Text("Online").font(LocalBuzzTextStyles.bodySmall) }
                    }
                    if let cap = special.quantityCap {
                        Text("Limit \(cap) per customer").font(LocalBuzzTextStyles.bodySmall)
                    }
                }
                .padding(LocalBuzzDimens.space16)
                .frame(maxWidth: .infinity, alignment: .leading)

                if hasRedeemInfo {
                    redeemCard(special, availability: availability)
                        .padding(.horizontal, LocalBuzzDimens.space16)
                        .padding(.bottom, LocalBuzzDimens.space8)
                }

                LocationInformationCard(
                    venueName: uiState.business?.name,
                    addressLine: addressLine,
                    distanceText: uiState.distanceMiles.map { "\(DistanceFormatter.format($0)) away" },
                    onDirections: directions,
                    onCopyAddress: addressLine.map { line in { ExternalIntents.copyToClipboard(line) } }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)

                OrganizerBusinessCard(
                    businessName: uiState.business?.name,
                    businessLogoUrl: uiState.business?.logoUrl,
                    businessCategory: uiState.business?.category,
                    isBusinessVerified: uiState.business?.verificationStatus == .verified,
                    onViewBusiness: { viewModel.onAction(.openBusiness); onOpenBusiness(special.businessId) }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)
                .padding(.top, LocalBuzzDimens.space8)

                EngagementActionBar(
                    isSaved: uiState.isSaved,
                    onToggleSave: { viewModel.onAction(.toggleSave) },
                    onShare: {
                        viewModel.onAction(.share)
                        ExternalIntents.launchShare(
                            text: DetailShareTextBuilder.forSpecial(special, businessName: uiState.business?.name, zone: zone, now: now)
                        )
                    },
                    onDirections: directions,
                    onReport: { viewModel.onAction(.openReportSheet) }
                )
                .padding(.horizontal, LocalBuzzDimens.space16)

                if case .content(let matches) = uiState.similarSpecials {
                    Text("Similar Specials")
                        .font(LocalBuzzTextStyles.titleSmall)
                        .padding(LocalBuzzDimens.space16)
                    ForEach(matches, id: \.item.id) { match in
                        SecondaryButton(text: match.item.title, onClick: {
                            viewModel.onAction(.openSimilarSpecial(match.item.id))
                            onOpenSpecial(match.item.id)
                        }, fullWidth: false)
                            .padding(.horizontal, LocalBuzzDimens.space16)
                            .padding(.vertical, LocalBuzzDimens.space4)
                    }
                }
            }
            .padding(.bottom, LocalBuzzDimens.space24)
        }
    }

    private func redeemCard(_ special: Special, availability: SpecialAvailability) -> some View {
        VStack(alignment: .leading, spacing: LocalBuzzDimens.space8) {
            Text("How to redeem").font(LocalBuzzTextStyles.titleSmall)
            if let instructions = special.redemptionInstructions, !instructions.isEmpty {
                Text(instructions).font(LocalBuzzTextStyles.bodyMedium)
            }
            if let code = special.couponCode, !code.isEmpty {
                HStack(spacing: LocalBuzzDimens.space8) {
                    Text(code).font(LocalBuzzTextStyles.titleMedium)
                    Button {
                        viewModel.onAction(.copyCoupon)
                        ExternalIntents.copyToClipboard(code)
                    } label: {
                        Image(systemName: LocalBuzzIcons.copy)
                            .frame(minWidth: LocalBuzzDimens.minTouchTarget, minHeight: LocalBuzzDimens.minTouchTarget)
                    }
                    .accessibilityLabel("Copy code")
                }
            }
            if let terms = special.terms, !terms.isEmpty {
                Text(terms).font(LocalBuzzTextStyles.bodySmall)
            }
            if availability == .active, let offerUrl = SafeUrl.sanitize(special.redemptionUrl) {
                PrimaryButton(text: "Open Offer", onClick: {
                    viewModel.onAction(.openOffer)
                    ExternalIntents.launchWebsite(offerUrl)
                }, fullWidth: false, icon: LocalBuzzIcons.coupon)
            }
        }
        .padding(LocalBuzzDimens.space16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }

    static func statusBannerText(_ availability: SpecialAvailability) -> String? {
        switch availability {
        case .expired: return "This offer has expired"
        case .unpublished: return "This offer is no longer available"
        case .startsSoon: return "This offer hasn't started yet"
        case .active: return nil
        }
    }
}
