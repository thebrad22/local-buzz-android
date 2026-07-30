import SwiftUI

/// Mirrors Android's `ReportScreen`: a top bar over the shared
/// `ReportContentSheet`.
struct ReportScreen: View {
    @ObservedObject var viewModel: ReportViewModel
    let onNavigateBack: () -> Void

    var body: some View {
        ReportContentSheet(
            state: viewModel.uiState,
            onReasonSelected: viewModel.onReasonSelected,
            onDetailsChanged: viewModel.onDetailsChanged,
            onSubmit: viewModel.onSubmit
        )
        .navigationTitle("Report")
        .navigationBarTitleDisplayMode(.inline)
    }
}
