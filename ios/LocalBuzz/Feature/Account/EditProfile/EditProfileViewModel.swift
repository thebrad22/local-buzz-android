import Foundation

struct EditProfileUiState {
    var isLoading = true
    var isSaving = false
    var displayName = ""
    var bio = ""
    var approximateAreaLabel = ""
    var photoUrl: String?
    var pendingLocalPhotoUrl: URL?
    var isUploadingPhoto = false
    var dateOfBirth = ""
    var gender: GenderOption?
    var customGenderText = ""
    var errorMessage: String?
    var saveSucceeded = false

    var displayNameError: String? { AccountLogic.displayNameError(displayName) }
    var bioError: String? { AccountLogic.bioError(bio) }
    var canSave: Bool { AccountLogic.canSaveProfile(isSaving: isSaving, displayName: displayName, bio: bio) }
}

/// Mirrors Android's `EditProfileViewModel` (+ `UpdateProfileImageUseCase`
/// folded into `save()`: upload new → write url → delete previous).
@MainActor
final class EditProfileViewModel: ObservableObject {
    @Published private(set) var uiState = EditProfileUiState()

    private let uid: String?
    private let publicProfileRepository: PublicProfileRepository
    private let userRepository: UserRepository
    private let accountRepository: AccountRepository
    private let profileImageRepository: ProfileImageRepository
    private var loadedState: EditProfileUiState?
    private var loadedPublicProfile: PublicProfile?

    init(dependencies: AppDependencies) {
        uid = dependencies.authRepository.currentUser()?.uid
        publicProfileRepository = dependencies.publicProfileRepository
        userRepository = dependencies.userRepository
        accountRepository = dependencies.accountRepository
        profileImageRepository = dependencies.profileImageRepository
    }

    func load() {
        guard loadedState == nil, uiState.isLoading else { return }
        guard let uid else {
            uiState.isLoading = false
            uiState.errorMessage = "Not signed in."
            return
        }
        Task { [weak self] in
            guard let self else { return }
            let publicResult = await self.publicProfileRepository.getPublicProfile(uid: uid)
            let privateResult = await self.userRepository.getPrivateProfile(uid: uid)
            guard case let .success(profile) = publicResult else {
                self.uiState.isLoading = false
                self.uiState.errorMessage = "Couldn't load your profile."
                return
            }
            self.loadedPublicProfile = profile
            var next = self.uiState
            next.isLoading = false
            next.displayName = profile.displayName ?? ""
            next.bio = profile.bio ?? ""
            next.approximateAreaLabel = profile.approximateAreaLabel ?? ""
            next.photoUrl = profile.photoUrl
            if case let .success(priv) = privateResult {
                next.dateOfBirth = priv.dateOfBirth ?? ""
                let parsed = AccountLogic.parseGender(priv.gender)
                next.gender = parsed.option
                next.customGenderText = parsed.custom
            }
            self.uiState = next
            self.loadedState = next
        }
    }

    func onDisplayNameChanged(_ v: String) { uiState.displayName = v }
    func onBioChanged(_ v: String) { uiState.bio = v }
    func onAreaChanged(_ v: String) { uiState.approximateAreaLabel = v }
    func onDateOfBirthChanged(_ v: String) { uiState.dateOfBirth = v }
    func onCustomGenderChanged(_ v: String) { uiState.customGenderText = String(v.prefix(AccountLogic.maxCustomGenderLength)) }
    func onPhotoPicked(_ url: URL) { uiState.pendingLocalPhotoUrl = url }
    func errorShown() { uiState.errorMessage = nil }

    /// Tapping the selected chip again clears it.
    func onGenderSelected(_ option: GenderOption) {
        uiState.gender = uiState.gender == option ? nil : option
    }

    func onRemovePhoto() {
        guard let uid else { return }
        let previous = uiState.photoUrl
        uiState.photoUrl = nil
        uiState.pendingLocalPhotoUrl = nil
        let s = uiState
        Task { [weak self] in
            guard let self else { return }
            let result = await self.accountRepository.updatePublicProfileDetails(
                uid: uid,
                displayName: s.displayName.trimmingCharacters(in: .whitespacesAndNewlines),
                photoUrl: nil,
                bio: s.bio.trimmedOrNil,
                approximateAreaLabel: s.approximateAreaLabel.trimmedOrNil
            )
            if case .failure = result {
                self.uiState.photoUrl = previous
                self.uiState.errorMessage = "Couldn't remove your photo."
                return
            }
            if let previous { _ = await self.profileImageRepository.deleteProfileImage(url: previous) }
        }
    }

    func onSave() {
        guard let uid, uiState.canSave else { return }
        uiState.isSaving = true
        uiState.errorMessage = nil
        let snapshot = uiState
        Task { [weak self] in
            guard let self else { return }
            var photoUrl = snapshot.photoUrl
            if let local = snapshot.pendingLocalPhotoUrl {
                self.uiState.isUploadingPhoto = true
                let upload = await self.profileImageRepository.uploadProfileImage(uid: uid, localImageURL: local)
                self.uiState.isUploadingPhoto = false
                guard case let .success(newUrl) = upload else {
                    self.uiState.isSaving = false
                    self.uiState.errorMessage = "Couldn't upload your photo."
                    return
                }
                photoUrl = newUrl
            }
            let publicResult = await self.accountRepository.updatePublicProfileDetails(
                uid: uid,
                displayName: snapshot.displayName.trimmingCharacters(in: .whitespacesAndNewlines),
                photoUrl: photoUrl,
                bio: snapshot.bio.trimmedOrNil,
                approximateAreaLabel: snapshot.approximateAreaLabel.trimmedOrNil
            )
            if case .failure = publicResult {
                var restored = self.loadedState ?? snapshot
                restored.errorMessage = "Couldn't save your profile — restoring your previous details."
                self.uiState = restored
                return
            }
            // Old image is cleaned up only after the new URL is saved; a
            // cleanup failure is swallowed.
            if snapshot.pendingLocalPhotoUrl != nil, let old = self.loadedPublicProfile?.photoUrl, old != photoUrl {
                _ = await self.profileImageRepository.deleteProfileImage(url: old)
            }
            let privateResult = await self.accountRepository.updatePrivateDetails(
                uid: uid,
                dateOfBirth: snapshot.dateOfBirth.trimmedOrNil,
                gender: AccountLogic.genderToStore(option: snapshot.gender, custom: snapshot.customGenderText)
            )
            if case .failure = privateResult {
                self.uiState.isSaving = false
                self.uiState.errorMessage = "Saved your profile, but couldn't save date of birth/gender."
                return
            }
            self.uiState.isSaving = false
            self.uiState.saveSucceeded = true
        }
    }
}
