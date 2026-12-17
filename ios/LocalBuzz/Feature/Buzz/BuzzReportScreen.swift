import SwiftUI

/// Ported from `BuzzReportScreen.kt`.
struct BuzzReportScreen: View {
    @ObservedObject var viewModel: BuzzReportViewModel

    var body: some View {
        ReportContentSheet(
            state: viewModel.uiState,
            onReasonSelected: viewModel.onReasonSelected,
            onDetailsChanged: viewModel.onDetailsChanged,
            onSubmit: viewModel.onSubmit,
            reasons: BuzzReportReasons.all
        )
        .navigationTitle("Report message")
        .navigationBarTitleDisplayMode(.inline)
    }
}
