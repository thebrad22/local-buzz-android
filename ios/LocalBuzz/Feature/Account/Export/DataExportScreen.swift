import SwiftUI

/// Mirrors Android's `DataExportScreen`.
struct DataExportScreen: View {
    @ObservedObject var viewModel: DataExportViewModel

    private static let formatter: DateFormatter = {
        let f = DateFormatter()
        f.dateFormat = "MMM d, yyyy 'at' h:mm a"
        return f
    }()

    var body: some View {
        let state = viewModel.uiState
        Group {
            if state.isLoading {
                LoadingScreen()
            } else {
                content(state)
            }
        }
        .navigationTitle("Export my data")
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { viewModel.start() }
        .onChange(of: state.downloadUrlToOpen) { url in
            guard let url else { return }
            ExternalIntents.launchWebsite(url)
            viewModel.downloadUrlOpened()
        }
        .localBuzzConfirmationDialog(
            isPresented: Binding(get: { state.pendingDeleteRequestId != nil }, set: { if !$0 { viewModel.dismissDelete() } }),
            title: "Delete this export?",
            text: "This removes the export record and its downloadable file.",
            confirmLabel: "Delete",
            isDestructive: true,
            onConfirm: viewModel.confirmDelete,
            onDismiss: viewModel.dismissDelete
        )
    }

    private func content(_ state: DataExportUiState) -> some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text("Your export includes your account and private profile, saved items, trips, businesses you own or manage, events/specials you authored, Buzz messages, blocked users, and notification preferences. It never includes other users' data, moderation notes, or payment details.")
                    .font(LocalBuzzTextStyles.bodyMedium)
                PrimaryButton(
                    text: "Request export",
                    onClick: viewModel.requestExport,
                    enabled: state.canRequestExport,
                    isLoading: state.isRequesting
                )
                .padding(.top, LocalBuzzDimens.space16)
                if let message = state.errorMessage {
                    Text(message).foregroundStyle(LocalBuzzColors.error).padding(.top, LocalBuzzDimens.space8)
                }
                Divider().padding(.vertical, LocalBuzzDimens.space16)
                Text("Export history").font(LocalBuzzTextStyles.titleSmall)
                if state.requests.isEmpty {
                    Text("No export requests yet.")
                        .font(LocalBuzzTextStyles.bodySmall)
                        .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                        .padding(.top, LocalBuzzDimens.space8)
                } else {
                    ForEach(state.requests) { request in row(request, state) }
                }
            }
            .padding(LocalBuzzDimens.space16)
        }
    }

    private func row(_ request: DataExportRequest, _ state: DataExportUiState) -> some View {
        HStack(alignment: .center) {
            VStack(alignment: .leading, spacing: 2) {
                Text(request.status.displayLabel).font(LocalBuzzTextStyles.bodyLarge)
                Text(request.requestedAt.map { "Requested \(Self.formatter.string(from: $0))" } ?? "")
                    .font(LocalBuzzTextStyles.bodyMedium)
                    .foregroundStyle(LocalBuzzColors.onSurfaceVariant)
            }
            Spacer()
            VStack(alignment: .trailing) {
                if request.status == .ready {
                    let resolving = state.requestIdResolvingDownload == request.id
                    Button(resolving ? "Preparing…" : "Download") { viewModel.download(request.id) }
                        .disabled(resolving)
                }
                Button("Delete") { viewModel.requestDelete(request.id) }
            }
            .font(LocalBuzzTextStyles.labelLarge)
            .foregroundStyle(LocalBuzzColors.primary)
        }
        .padding(.vertical, LocalBuzzDimens.space8)
    }
}
