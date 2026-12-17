import Foundation

/// Merges the live message list with the live block list and drops messages
/// authored by a blocked uid (BUZZ.md §6) — always client-side. Mirrors
/// Android's `ObserveVisibleBuzzMessagesUseCase`.
struct ObserveVisibleBuzzMessagesUseCase {
    let buzzRepository: BuzzRepository
    let blockRepository: BlockRepository

    /// Pure filter, split out for testing.
    static func filter(_ page: BuzzMessagePage, blockedUids: Set<String>) -> BuzzMessagePage {
        BuzzMessagePage(messages: page.messages.filter { !blockedUids.contains($0.authorUid) }, isFromCache: page.isFromCache)
    }

    func callAsFunction(channelId: String, uid: String?, limit: Int = 50) -> AsyncStream<DomainResult<BuzzMessagePage>> {
        let buzzRepository = buzzRepository
        let blockRepository = blockRepository
        return AsyncStream { continuation in
            let state = BlockedState()
            let blocksTask = Task {
                guard let uid else { return }
                for await result in blockRepository.observeBlockedUsers(uid: uid) {
                    // A failed block list degrades to "no blocks" (Android's `as? Success ... orEmpty()`).
                    if case .success(let blocks) = result { await state.setBlocked(Set(blocks.map(\.blockedUid))) } else { await state.setBlocked([]) }
                    if let latest = await state.latestPage { continuation.yield(.success(Self.filter(latest, blockedUids: await state.blocked))) }
                }
            }
            let messagesTask = Task {
                for await result in buzzRepository.observeMessages(channelId: channelId, limit: limit) {
                    switch result {
                    case .failure(let error): continuation.yield(.failure(error))
                    case .success(let page):
                        await state.setPage(page)
                        continuation.yield(.success(Self.filter(page, blockedUids: await state.blocked)))
                    }
                }
                continuation.finish()
            }
            continuation.onTermination = { _ in blocksTask.cancel(); messagesTask.cancel() }
        }
    }
}

private actor BlockedState {
    private(set) var blocked: Set<String> = []
    private(set) var latestPage: BuzzMessagePage?
    func setBlocked(_ value: Set<String>) { blocked = value }
    func setPage(_ page: BuzzMessagePage) { latestPage = page }
}

/// Resolves the nearest existing `buzzChannels` document (BUZZ.md §1) — never
/// fabricates one. Mirrors Android's `ResolveNearestBuzzChannelUseCase`.
struct ResolveNearestBuzzChannelUseCase {
    static let defaultRadiusMiles = 50.0
    let buzzRepository: BuzzRepository

    func callAsFunction(center: GeoLocation, radiusMiles: Double = ResolveNearestBuzzChannelUseCase.defaultRadiusMiles) async -> DomainResult<BuzzChannel> {
        switch await buzzRepository.findNearestChannels(centerLatitude: center.latitude, centerLongitude: center.longitude, radiusMiles: radiusMiles, limit: 1) {
        case .success(let channels): return channels.first.map { .success($0) } ?? .failure(.notFound)
        case .failure(let error): return .failure(error)
        }
    }
}
