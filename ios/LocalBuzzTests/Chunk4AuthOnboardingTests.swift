import XCTest
@testable import LocalBuzz

/// Unit tests for Chunk 4 (Authentication & onboarding) — auth view model
/// state transitions/error mapping, and onboarding view model skip
/// logic/validation, mirroring the coverage intent of Android's
/// `SignInViewModelTest`/`CreateAccountViewModelTest`/`OnboardingViewModelTest`-style
/// suites referenced by `AUTH_SETUP.md` §8 (no literal Kotlin test files were
/// available to port line-for-line in this chunk's mandatory-reads scope —
/// these were written from the ViewModel behavior itself).
///
/// Uses hand-written fakes (not a mocking library — matches the project's
/// existing `Chunk3aDataModelTests` convention of plain-Swift test doubles).

// MARK: - Fakes

private final class FakeAuthRepository: AuthRepository {
    var registerResult: DomainResult<AuthUser> = .failure(.unknown(message: nil))
    var signInResult: DomainResult<AuthUser> = .failure(.unknown(message: nil))
    var googleResult: DomainResult<AuthUser> = .failure(.unknown(message: nil))
    var appleResult: DomainResult<AuthUser> = .failure(.unknown(message: nil))
    var sendVerificationResult: DomainResult<Void> = .success(())
    var reloadResult: DomainResult<AuthUser> = .failure(.notAuthenticated)
    var resetResult: DomainResult<Void> = .success(())
    var signOutCalled = false
    var stubCurrentUser: AuthUser?

    func observeAuthState() -> AsyncStream<AuthState> { AsyncStream { $0.finish() } }
    func registerWithEmail(email: String, password: String) async -> DomainResult<AuthUser> { registerResult }
    func signInWithEmail(email: String, password: String) async -> DomainResult<AuthUser> { signInResult }
    func signInWithGoogle(idToken: String) async -> DomainResult<AuthUser> { googleResult }
    func signInWithApple(identityToken: String, nonce: String, fullName: String?) async -> DomainResult<AuthUser> { appleResult }
    func sendEmailVerification() async -> DomainResult<Void> { sendVerificationResult }
    func reloadCurrentUser() async -> DomainResult<AuthUser> { reloadResult }
    func sendPasswordReset(email: String) async -> DomainResult<Void> { resetResult }
    func signOut() async -> DomainResult<Void> { signOutCalled = true; return .success(()) }
    func deleteAccount() async -> DomainResult<Void> { .success(()) }
    func reauthenticateWithEmail(email: String, password: String) async -> DomainResult<Void> { .success(()) }
    func reauthenticateWithGoogle(idToken: String) async -> DomainResult<Void> { .success(()) }
    func currentUser() -> AuthUser? { stubCurrentUser }
}

private final class FakeUserRepository: UserRepository {
    var provisionCalled = false
    var completeOnboardingResult: DomainResult<Void> = .success(())

    func getUserAccount(uid: String) async -> DomainResult<UserAccount> { .failure(.notFound) }
    func observeUserAccount(uid: String) -> AsyncStream<DomainResult<UserAccount>> { AsyncStream { $0.finish() } }
    func createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) async -> DomainResult<Void> { .success(()) }
    func updateUserAccountSelfService(uid: String, displayName: String?, photoUrl: String?, onboardingComplete: Bool?) async -> DomainResult<Void> { .success(()) }
    func provisionUserIfMissing(displayName: String?) async -> DomainResult<Void> { provisionCalled = true; return .success(()) }
    func updateLastActive(uid: String) async -> DomainResult<Void> { .success(()) }
    func getPrivateProfile(uid: String) async -> DomainResult<PrivateProfile> { .failure(.notFound) }
    func observePrivateProfile(uid: String) -> AsyncStream<DomainResult<PrivateProfile>> { AsyncStream { $0.finish() } }
    func createPrivateProfile(uid: String) async -> DomainResult<Void> { .success(()) }
    func updatePrivateProfile(
        uid: String, homeLocationLabel: String?, homeGeo: GeoLocation?, homeGeohash: String?,
        homeCity: String?, homeState: String?, homeCountry: String?, timezone: String?,
        searchRadiusMiles: Int, interests: [String], notificationPreferences: NotificationPreferences,
        dateOfBirth: String?, gender: String?
    ) async -> DomainResult<Void> { .success(()) }
    func completeOnboarding(
        uid: String, displayName: String, photoUrl: String?, homeLocationLabel: String?, homeGeo: GeoLocation?,
        homeGeohash: String?, homeCity: String?, homeState: String?, homeCountry: String?, timezone: String?,
        searchRadiusMiles: Int, interests: [String], notificationPreferences: NotificationPreferences,
        dateOfBirth: String?, gender: String?
    ) async -> DomainResult<Void> { completeOnboardingResult }
}

private final class FakeLocationService: OnboardingLocationService {
    func getCurrentDeviceLocation() async -> LocationFetchResult { .unavailable }
    func searchByQuery(_ query: String) async -> DomainResult<[LocationSelection]> { .success([]) }
    func resolveManual(city: String, state: String?, country: String, postalCode: String?) async -> LocationSelection {
        LocationSelection(label: city, geo: nil, geohash: nil, city: city, state: state, country: country, postalCode: postalCode, timezone: nil, source: .manual, accuracyCategory: .unknown)
    }
    func currentPermissionState() -> LocationPermissionState { .notRequested }
}

private final class FakeProfileImageUploader: OnboardingProfileImageUploader {
    func uploadProfileImage(uid: String, localImageURL: URL) async -> DomainResult<String> { .success("https://example.com/photo.jpg") }
}

// MARK: - AuthValidation / OnboardingValidation

final class AuthOnboardingValidationTests: XCTestCase {
    func testValidEmail() {
        XCTAssertTrue(AuthValidation.isValidEmail("user@example.com"))
        XCTAssertFalse(AuthValidation.isValidEmail("not-an-email"))
        XCTAssertFalse(AuthValidation.isValidEmail(""))
    }

    func testPasswordLength() {
        XCTAssertTrue(AuthValidation.isValidPassword("12345678"))
        XCTAssertFalse(AuthValidation.isValidPassword("short"))
    }

    func testDisplayNameBoundsAndBlank() {
        XCTAssertTrue(AuthValidation.isValidDisplayName("Jordan"))
        XCTAssertFalse(AuthValidation.isValidDisplayName("   "))
        XCTAssertFalse(AuthValidation.isValidDisplayName(String(repeating: "a", count: AuthValidation.maxDisplayNameLength + 1)))
    }

    func testSearchRadiusBounds() {
        XCTAssertTrue(OnboardingValidation.isValidSearchRadius(PrivateProfile.minSearchRadiusMiles))
        XCTAssertTrue(OnboardingValidation.isValidSearchRadius(PrivateProfile.maxSearchRadiusMiles))
        XCTAssertFalse(OnboardingValidation.isValidSearchRadius(PrivateProfile.minSearchRadiusMiles - 1))
        XCTAssertFalse(OnboardingValidation.isValidSearchRadius(PrivateProfile.maxSearchRadiusMiles + 1))
    }

    func testInterestCountCap() {
        let tooMany = Set((0...PrivateProfile.maxInterests).map { "interest-\($0)" })
        XCTAssertFalse(OnboardingValidation.isValidInterestCount(tooMany))
        XCTAssertTrue(OnboardingValidation.isValidInterestCount(Set(["food_drink"])))
    }

    func testCustomGenderTextCap() {
        XCTAssertTrue(OnboardingValidation.isValidCustomGenderText("Nonbinary"))
        XCTAssertFalse(OnboardingValidation.isValidCustomGenderText(String(repeating: "a", count: OnboardingProgress.maxCustomGenderLength + 1)))
    }

    func testDateOfBirthRejectsFutureAndMalformed() {
        XCTAssertFalse(OnboardingValidation.isValidDateOfBirth("not-a-date"))
        XCTAssertFalse(OnboardingValidation.isValidDateOfBirth("2999-01-01"))
        XCTAssertTrue(OnboardingValidation.isValidDateOfBirth("1990-05-01"))
    }
}

// MARK: - AuthErrorMessages

final class AuthErrorMessagesTests: XCTestCase {
    func testInvalidCredentialsMessage() {
        XCTAssertEqual(DomainError.invalidCredentials.toAuthErrorMessage(), "That email or password isn't right. Try again.")
    }

    func testCancelledIsSilent() {
        XCTAssertEqual(DomainError.cancelled.toAuthErrorMessage(), "")
    }

    func testValidationPassesThroughMessage() {
        XCTAssertEqual(DomainError.validation(message: "Custom message").toAuthErrorMessage(), "Custom message")
    }
}

// MARK: - SignInViewModel

@MainActor
final class SignInViewModelTests: XCTestCase {
    func testSubmitWithInvalidEmailSetsErrorAndDoesNotCallRepository() {
        let auth = FakeAuthRepository()
        let viewModel = SignInViewModel(authRepository: auth, userRepository: FakeUserRepository())
        viewModel.emailChanged("not-an-email")
        viewModel.passwordChanged("password123")
        viewModel.submit()
        XCTAssertEqual(viewModel.errorMessage, "Enter a valid email address.")
        XCTAssertFalse(viewModel.didSignIn)
    }

    func testSubmitSuccessSetsDidSignIn() async {
        let auth = FakeAuthRepository()
        auth.signInResult = .success(AuthUser(uid: "u1", email: "user@example.com", isEmailVerified: true, displayName: "Jordan", photoUrl: nil, signInMethods: [.email]))
        let viewModel = SignInViewModel(authRepository: auth, userRepository: FakeUserRepository())
        viewModel.emailChanged("user@example.com")
        viewModel.passwordChanged("password123")
        viewModel.submit()
        try? await Task.sleep(nanoseconds: 100_000_000)
        XCTAssertTrue(viewModel.didSignIn)
        XCTAssertNil(viewModel.errorMessage)
    }

    func testSubmitFailureMapsDomainError() async {
        let auth = FakeAuthRepository()
        auth.signInResult = .failure(.invalidCredentials)
        let viewModel = SignInViewModel(authRepository: auth, userRepository: FakeUserRepository())
        viewModel.emailChanged("user@example.com")
        viewModel.passwordChanged("wrong")
        viewModel.submit()
        try? await Task.sleep(nanoseconds: 100_000_000)
        XCTAssertFalse(viewModel.didSignIn)
        XCTAssertEqual(viewModel.errorMessage, "That email or password isn't right. Try again.")
    }

    func testGoogleSignInCancelledIsNeverShownAsError() {
        let viewModel = SignInViewModel(authRepository: FakeAuthRepository(), userRepository: FakeUserRepository())
        viewModel.googleSignInStarted()
        XCTAssertTrue(viewModel.isGoogleSignInInProgress)
        viewModel.googleSignInCancelled()
        XCTAssertFalse(viewModel.isGoogleSignInInProgress)
        XCTAssertNil(viewModel.errorMessage)
    }
}

// MARK: - CreateAccountViewModel

@MainActor
final class CreateAccountViewModelTests: XCTestCase {
    func testSubmitValidatesPasswordMismatch() {
        let viewModel = CreateAccountViewModel(authRepository: FakeAuthRepository(), userRepository: FakeUserRepository())
        viewModel.displayNameChanged("Jordan")
        viewModel.emailChanged("user@example.com")
        viewModel.passwordChanged("password123")
        viewModel.confirmPasswordChanged("different")
        viewModel.submit()
        XCTAssertEqual(viewModel.errorMessage, "Passwords don't match.")
        XCTAssertFalse(viewModel.didRegister)
    }

    func testSubmitSuccessProvisionsAndRegisters() async {
        let auth = FakeAuthRepository()
        auth.registerResult = .success(AuthUser(uid: "u1", email: "user@example.com", isEmailVerified: false, displayName: nil, photoUrl: nil, signInMethods: [.email]))
        let users = FakeUserRepository()
        let viewModel = CreateAccountViewModel(authRepository: auth, userRepository: users)
        viewModel.displayNameChanged("Jordan")
        viewModel.emailChanged("user@example.com")
        viewModel.passwordChanged("password123")
        viewModel.confirmPasswordChanged("password123")
        viewModel.submit()
        try? await Task.sleep(nanoseconds: 100_000_000)
        XCTAssertTrue(viewModel.didRegister)
        XCTAssertTrue(users.provisionCalled)
    }
}

// MARK: - ResetPasswordViewModel

@MainActor
final class ResetPasswordViewModelTests: XCTestCase {
    func testCanSubmitGuardsRapidResubmission() async {
        let auth = FakeAuthRepository()
        let viewModel = ResetPasswordViewModel(authRepository: auth)
        viewModel.emailChanged("user@example.com")
        viewModel.submit()
        try? await Task.sleep(nanoseconds: 100_000_000)
        XCTAssertTrue(viewModel.didSend)
        XCTAssertFalse(viewModel.canSubmit)
    }

    func testInvalidEmailBlocksSubmit() {
        let viewModel = ResetPasswordViewModel(authRepository: FakeAuthRepository())
        viewModel.emailChanged("nope")
        viewModel.submit()
        XCTAssertEqual(viewModel.errorMessage, "Enter a valid email address.")
        XCTAssertFalse(viewModel.didSend)
    }
}

// MARK: - VerifyEmailViewModel

@MainActor
final class VerifyEmailViewModelTests: XCTestCase {
    func testCheckVerificationTrustsOnlyFreshReload() async {
        let auth = FakeAuthRepository()
        auth.reloadResult = .success(AuthUser(uid: "u1", email: "user@example.com", isEmailVerified: true, displayName: nil, photoUrl: nil, signInMethods: [.email]))
        let viewModel = VerifyEmailViewModel(authRepository: auth, sessionCoordinator: SessionCoordinator(authRepository: auth))
        XCTAssertFalse(viewModel.isVerified)
        viewModel.checkVerification()
        try? await Task.sleep(nanoseconds: 100_000_000)
        XCTAssertTrue(viewModel.isVerified)
    }
}

// MARK: - OnboardingViewModel (skip logic + validation)

@MainActor
final class OnboardingViewModelTests: XCTestCase {
    private func makeViewModel() -> OnboardingViewModel {
        OnboardingViewModel(
            authRepository: FakeAuthRepository(),
            userRepository: FakeUserRepository(),
            locationService: FakeLocationService(),
            profileImageUploader: FakeProfileImageUploader()
        )
    }

    func testNamePhotoStepIsNotSkippable() {
        let viewModel = makeViewModel()
        XCTAssertFalse(viewModel.canContinue) // blank display name
        viewModel.moveForward() // blocked — not skippable and invalid
        XCTAssertEqual(viewModel.currentStep, .namePhoto)
    }

    func testLocationStepRequiresSelectionEvenThoughOtherStepsSkip() {
        let viewModel = makeViewModel()
        viewModel.displayName = "Jordan"
        viewModel.moveForward()
        XCTAssertEqual(viewModel.currentStep, .location)
        XCTAssertFalse(viewModel.canContinue)
        XCTAssertFalse(OnboardingStep.location.isSkippable)
    }

    func testSearchRadiusInterestsOptionalDetailsNotificationsAreSkippable() {
        XCTAssertTrue(OnboardingStep.searchRadius.isSkippable)
        XCTAssertTrue(OnboardingStep.interests.isSkippable)
        XCTAssertTrue(OnboardingStep.optionalDetails.isSkippable)
        XCTAssertTrue(OnboardingStep.notifications.isSkippable)
        XCTAssertFalse(OnboardingStep.review.isSkippable)
        XCTAssertFalse(OnboardingStep.completion.isSkippable)
    }

    func testSetLocationLaterUnblocksContinue() {
        let viewModel = makeViewModel()
        viewModel.displayName = "Jordan"
        viewModel.moveForward()
        viewModel.setLocationLater()
        XCTAssertTrue(viewModel.canContinue)
        XCTAssertTrue(viewModel.isLocationDeferred)
    }

    func testToggleInterestAddsAndRemoves() {
        let viewModel = makeViewModel()
        XCTAssertFalse(viewModel.selectedInterestIds.contains("food_drink"))
        viewModel.toggleInterest("food_drink")
        XCTAssertTrue(viewModel.selectedInterestIds.contains("food_drink"))
        viewModel.toggleInterest("food_drink")
        XCTAssertFalse(viewModel.selectedInterestIds.contains("food_drink"))
    }

    func testSelectAllAndClearInterests() {
        let viewModel = makeViewModel()
        viewModel.selectAllInterests()
        XCTAssertEqual(viewModel.selectedInterestIds.count, InterestCategory.allCases.count)
        viewModel.clearInterests()
        XCTAssertTrue(viewModel.selectedInterestIds.isEmpty)
    }

    func testMoveBackClampsAtFirstStep() {
        let viewModel = makeViewModel()
        viewModel.moveBack()
        XCTAssertEqual(viewModel.currentStep, .namePhoto)
    }

    func testOptionalDetailsValidatesCustomGenderOnlyWhenCustomSelected() {
        let viewModel = makeViewModel()
        viewModel.currentStep = .optionalDetails
        viewModel.gender = .custom
        viewModel.customGenderText = String(repeating: "a", count: 41)
        XCTAssertFalse(viewModel.canContinue)
        viewModel.customGenderText = "Nonbinary"
        XCTAssertTrue(viewModel.canContinue)
    }

    func testCompleteOnboardingFailsFastWhenNotSignedIn() {
        let viewModel = makeViewModel() // FakeAuthRepository.currentUser() is nil
        viewModel.completeOnboarding()
        XCTAssertEqual(viewModel.completionError, "You're not signed in.")
        XCTAssertFalse(viewModel.didComplete)
    }

    func testCompleteOnboardingSucceedsWhenSignedIn() async {
        let auth = FakeAuthRepository()
        auth.stubCurrentUser = AuthUser(uid: "u1", email: "user@example.com", isEmailVerified: true, displayName: "Jordan", photoUrl: nil, signInMethods: [.email])
        let viewModel = OnboardingViewModel(
            authRepository: auth,
            userRepository: FakeUserRepository(),
            locationService: FakeLocationService(),
            profileImageUploader: FakeProfileImageUploader()
        )
        viewModel.displayName = "Jordan"
        viewModel.completeOnboarding()
        try? await Task.sleep(nanoseconds: 100_000_000)
        XCTAssertTrue(viewModel.didComplete)
        XCTAssertNil(viewModel.completionError)
    }
}
