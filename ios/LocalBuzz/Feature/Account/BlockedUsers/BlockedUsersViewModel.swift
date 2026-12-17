import Foundation

struct BlockedUserUi: Equatable, Identifiable {
    var id: String { blockedUid }
    let blockedUid: String
    let displayName: String
    let photoUrl: String?
    let approximateAreaLabel: String?
    let blockedAt: Date?
    /// The blocked account's public profile could no longer be resolved — still
    /// shown so Unblock stays available.
    var isUnresolvable = false

    /// "Area · Blocked MMM d, yyyy" (Android's `parts.joinToString(" · ")`).
    func supportingText(formatter: DateFormatter) -> String? {
        var parts: [String] = []
        if let approximateAreaLabel { parts.append(approximateAreaLabel) }
        if let blockedAt { parts.append("Blocked \(formatter.string(from: blockedAt))") }
        return parts.isEmpty ? nil : parts.joined(separator: " · ")
    }
}

struct BlockedUsersUiState: Equatable {
    var isLoading = true
    var blockedUsers: [BlockedUserUi] = []
    var pendingUnblockUid: String?
    var errorMessage: String?
}

/// Mirrors Android's `BlockedUsersViewModel`.
@MainActor
final class BlockedUsersViewModel: ObservableObject {
    @Published private(set) var uiState = BlockedUsersUiState()

    private let blockRepository: BlockRepository
    private let publicProfileRepository: PublicProfileRepository
    private let uid: String?
    private var observeTask: Task<Void, Never>?

    init(dependencies: AppDependencies) {
        blockRepository = dependencies.blockRepository
        publicProfileRepository = dependencies.publicProfileRepository
        uid = dependencies.authRepository.currentUser()?.uid
        guard let uid else {
            uiState.isLoading = false
            uiState.errorMessage = "Not signed in."
            return
        }
        observeTask = Task { [weak self] in
            guard let self else { return }
            for await result in self.blockRepository.observeBlockedUsers(uid: uid) {
                if Task.isCancelled { return }
                switch result {
                case .success(let blocks): await self.resolve(blocks)
                case .failure:
                    self.uiState.isLoading = false
                    self.uiState.errorMessage = "Couldn't load blocked users."
                }
            }
        }
    }

    deinit { observeTask?.cancel() }

    private func resolve(_ blocks: [Block]) async {
        let repository = publicProfileRepository
        let resolved = await withTaskGroup(of: (Int, BlockedUserUi).self) { group -> [BlockedUserUi] in
            for (index, block) in blocks.enumerated() {
                group.addTask {
                    switch await repository.getPublicProfile(uid: block.blockedUid) {
                    case .success(let profile):
                        let name = profile.displayName?.trimmingCharacters(in: .whitespacesAndNewlines)
                        return (index, BlockedUserUi(
                            blockedUid: block.blockedUid,
                            displayName: (name?.isEmpty == false ? name : nil) ?? "LocalBuzz member",
                            photoUrl: profile.photoUrl,
                            approximateAreaLabel: profile.approximateAreaLabel,
                            blockedAt: block.createdAt
                        ))
                    case .failure:
                        return (index, BlockedUserUi(
                            blockedUid: block.blockedUid, displayName: "Unavailable user", photoUrl: nil,
                            approximateAreaLabel: nil, blockedAt: block.createdAt, isUnresolvable: true
                        ))
                    }
                }
            }
            var collected: [(Int, BlockedUserUi)] = []
            for await item in group { collected.append(item) }
            return collected.sorted { $0.0 < $1.0 }.map(\.1)
        }
        uiState.isLoading = false
        uiState.blockedUsers = resolved
        uiState.errorMessage = nil
    }

    func unblockRequested(_ blockedUid: String) { uiState.pendingUnblockUid = blockedUid }
    func unblockDismissed() { uiState.pendingUnblockUid = nil }
    func errorShown() { uiState.errorMessage = nil }

    func unblockConfirmed() {
        guard let uid, let target = uiState.pendingUnblockUid else { return }
        uiState.pendingUnblockUid = nil
        Task { [weak self] in
            guard let self else { return }
            if case .failure = await self.blockRepository.unblockUser(uid: uid, blockedUid: target) {
                self.uiState.errorMessage = "Couldn't unblock — try again."
            }
        }
    }
}
