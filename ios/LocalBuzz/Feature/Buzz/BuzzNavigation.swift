import SwiftUI

/// The Buzz tab. Owns its own `NavigationStack`; also the target for Buzz
/// notification taps (`NotificationRouter.pendingBuzzThread`). Mirrors
/// Android's `buzzScreen()` (channel + thread + report + guidelines; the
/// paywall opens Chunk 12's subscription screen).
struct BuzzFlowView: View {
    let dependencies: AppDependencies
    @ObservedObject private var notificationRouter: NotificationRouter
    @StateObject private var viewModel: BuzzViewModel
    @State private var path = NavigationPath()

    init(dependencies: AppDependencies) {
        self.dependencies = dependencies
        _notificationRouter = ObservedObject(wrappedValue: dependencies.notificationRouter)
        _viewModel = StateObject(wrappedValue: BuzzViewModel(dependencies: dependencies))
    }

    var body: some View {
        NavigationStack(path: $path) {
            BuzzScreen(viewModel: viewModel)
                .navigationDestination(for: BuzzRoute.self) { route in
                    destination(for: route)
                }
        }
        .onReceive(viewModel.$pendingRoute.compactMap { $0 }) { route in
            path.append(route)
            viewModel.routeConsumed()
        }
        .onReceive(notificationRouter.$pendingBuzzThread.compactMap { $0 }) { target in
            path.append(BuzzRoute.thread(channelId: target.channelId, messageId: target.messageId))
            notificationRouter.consumeBuzzThread()
        }
    }

    @ViewBuilder
    private func destination(for route: BuzzRoute) -> some View {
        switch route {
        case .thread(let channelId, let messageId):
            StateObjectHost(BuzzThreadViewModel(channelId: channelId, messageId: messageId, dependencies: dependencies)) { vm in
                BuzzThreadScreen(viewModel: vm)
            }
        case .report(_, let messageId):
            StateObjectHost(BuzzReportViewModel(messageId: messageId, dependencies: dependencies)) { vm in
                BuzzReportScreen(viewModel: vm)
            }
        case .guidelines:
            BuzzGuidelinesScreen()
        case .paywall:
            StateObjectHost(SubscriptionViewModel(dependencies: dependencies)) { vm in
                SubscriptionScreen(viewModel: vm, onNavigateBack: { path.removeLast() })
            }
        }
    }
}
