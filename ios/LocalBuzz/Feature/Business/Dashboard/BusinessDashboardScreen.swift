import SwiftUI

/// Mirrors Android's `BusinessDashboardScreen`.
struct BusinessDashboardScreen: View {
    @ObservedObject var viewModel: BusinessDashboardViewModel
    let onNavigateBack: () -> Void
    let onEditBusiness: (String) -> Void
    let onVerification: (String) -> Void
    let onAnalytics: (String) -> Void
    let onCreateEvent: (String) -> Void
    let onEditEvent: (String, String) -> Void
    let onCreateSpecial: (String) -> Void
    let onEditSpecial: (String, String) -> Void
    let onOpenPublishedEvent: (String) -> Void
    let onOpenPublishedSpecial: (String) -> Void
    let onOpenPublicBusiness: (String) -> Void

    var body: some View {
        let uiState = viewModel.uiState
        Group {
            if uiState.isLoading {
                LoadingScreen()
            } else if uiState.error != nil {
                ErrorState(message: "We couldn't load this business.", onRetry: { viewModel.onAction(.retry) })
            } else if let business = uiState.business {
                content(uiState, business)
            }
        }
        .navigationTitle(uiState.business?.name ?? "Dashboard")
        .navigationBarTitleDisplayMode(.inline)
        .businessTransientMessage(uiState.transientMessage) { viewModel.onAction(.transientMessageShown) }
    }

    private func content(_ uiState: BusinessDashboardUiState, _ business: Business) -> some View {
        VStack(spacing: 0) {
            headerCard(uiState, business)
                .padding(LocalBuzzDimens.space16)

            Picker("Content tab", selection: Binding(
                get: { uiState.selectedTab },
                set: { viewModel.onAction(.selectTab($0)) }
            )) {
                ForEach(ContentTab.allCases, id: \.self) { tab in Text(tab.label).tag(tab) }
            }
            .pickerStyle(.segmented)

            ScrollView {
                LazyVStack(spacing: LocalBuzzDimens.space8) {
                    ForEach(uiState.events, id: \.id) { event in eventRow(event) }
                    ForEach(uiState.specials, id: \.id) { special in specialRow(special) }
                }
                .padding(LocalBuzzDimens.space16)
            }
        }
    }

    private func headerCard(_ uiState: BusinessDashboardUiState, _ business: Business) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(business.name).font(BusinessTextStyles.headlineSmall)
            Text(business.category).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            Spacer().frame(height: LocalBuzzDimens.space8)
            Text(BusinessFormatting.dashboardVerificationText(business.verificationStatus)).font(LocalBuzzTextStyles.bodyMedium)
            Spacer().frame(height: LocalBuzzDimens.space8)
            Text("Profile \(uiState.profileCompleteness)% complete").font(LocalBuzzTextStyles.bodySmall)
            ProgressView(value: Double(uiState.profileCompleteness) / 100.0)
            Spacer().frame(height: LocalBuzzDimens.space12)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: LocalBuzzDimens.space8) {
                    SecondaryButton(text: "Edit business", onClick: { onEditBusiness(viewModel.businessId) }, fullWidth: false)
                    SecondaryButton(text: "Verification", onClick: { onVerification(viewModel.businessId) }, fullWidth: false)
                    SecondaryButton(text: "Analytics", onClick: { onAnalytics(viewModel.businessId) }, fullWidth: false)
                    if business.status == .active {
                        SecondaryButton(text: "View public page", onClick: { onOpenPublicBusiness(viewModel.businessId) }, fullWidth: false)
                    }
                }
            }
            Spacer().frame(height: LocalBuzzDimens.space12)
            HStack(spacing: LocalBuzzDimens.space8) {
                PrimaryButton(text: "Create event", onClick: { onCreateEvent(viewModel.businessId) }, fullWidth: false)
                PrimaryButton(text: "Create special", onClick: { onCreateSpecial(viewModel.businessId) }, fullWidth: false)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(LocalBuzzDimens.space16)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }

    private func eventRow(_ event: Event) -> some View {
        contentCard(title: event.title, statusText: event.status.rawValue) {
            SecondaryButton(text: "Edit", onClick: { onEditEvent(viewModel.businessId, event.id) }, fullWidth: false)
            if event.status == .published {
                SecondaryButton(text: "View listing", onClick: { onOpenPublishedEvent(event.id) }, fullWidth: false)
            }
            if ContentLifecycle.canPublishEvent(event.status) {
                SecondaryButton(text: "Publish", onClick: { viewModel.onAction(.publishEvent(event.id)) }, fullWidth: false)
            }
            if ContentLifecycle.canUnpublishEvent(event.status) {
                SecondaryButton(text: "Unpublish", onClick: { viewModel.onAction(.unpublishEvent(event.id)) }, fullWidth: false)
            }
            if ContentLifecycle.canDuplicateEvent(event.status) {
                SecondaryButton(text: "Duplicate", onClick: { viewModel.onAction(.duplicateEvent(event)) }, fullWidth: false)
            }
            if ContentLifecycle.canDeleteEvent(event.status) {
                SecondaryButton(text: "Delete", onClick: { viewModel.onAction(.deleteEvent(event.id)) }, fullWidth: false)
            }
        }
    }

    private func specialRow(_ special: Special) -> some View {
        contentCard(title: special.title, statusText: special.status.rawValue) {
            SecondaryButton(text: "Edit", onClick: { onEditSpecial(viewModel.businessId, special.id) }, fullWidth: false)
            if special.status == .published {
                SecondaryButton(text: "View listing", onClick: { onOpenPublishedSpecial(special.id) }, fullWidth: false)
            }
            if ContentLifecycle.canPublishSpecial(special.status) {
                SecondaryButton(text: "Publish", onClick: { viewModel.onAction(.publishSpecial(special.id)) }, fullWidth: false)
            }
            if ContentLifecycle.canUnpublishSpecial(special.status) {
                SecondaryButton(text: "Unpublish", onClick: { viewModel.onAction(.unpublishSpecial(special.id)) }, fullWidth: false)
            }
            if ContentLifecycle.canDuplicateSpecial(special.status) {
                SecondaryButton(text: "Duplicate", onClick: { viewModel.onAction(.duplicateSpecial(special)) }, fullWidth: false)
            }
            if ContentLifecycle.canDeleteSpecial(special.status) {
                SecondaryButton(text: "Delete", onClick: { viewModel.onAction(.deleteSpecial(special.id)) }, fullWidth: false)
            }
        }
    }

    /// Android's content `Card`: title, raw status, then a row of action buttons
    /// (horizontally scrollable here, since Android's row simply clips).
    private func contentCard<Actions: View>(
        title: String, statusText: String, @ViewBuilder actions: () -> Actions
    ) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(title).font(LocalBuzzTextStyles.titleSmall)
            Text(statusText).font(LocalBuzzTextStyles.bodySmall).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: LocalBuzzDimens.space8) { actions() }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(LocalBuzzDimens.space12)
        .background(LocalBuzzColors.surface)
        .clipShape(.localBuzzMedium)
        .overlay(RoundedRectangle(cornerRadius: LocalBuzzShapes.medium, style: .continuous).stroke(LocalBuzzColors.outline))
    }
}
