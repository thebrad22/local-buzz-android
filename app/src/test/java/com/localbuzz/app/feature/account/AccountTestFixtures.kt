package com.localbuzz.app.feature.account

import android.net.Uri
import com.localbuzz.app.domain.error.DomainResult
import com.localbuzz.app.domain.model.AccountDeletionRequest
import com.localbuzz.app.domain.model.AccountDeletionStatus
import com.localbuzz.app.domain.model.AccountStatus
import com.localbuzz.app.domain.model.AccountSummary
import com.localbuzz.app.domain.model.AuthState
import com.localbuzz.app.domain.model.AuthUser
import com.localbuzz.app.domain.model.Block
import com.localbuzz.app.domain.model.Business
import com.localbuzz.app.domain.model.BusinessDispositionChoice
import com.localbuzz.app.domain.model.BusinessHours
import com.localbuzz.app.domain.model.BusinessStatus
import com.localbuzz.app.domain.model.BusinessVerificationMethod
import com.localbuzz.app.domain.model.BusinessVerificationStatus
import com.localbuzz.app.domain.model.DataExportRequest
import com.localbuzz.app.domain.model.DataExportStatus
import com.localbuzz.app.domain.model.GeoLocation
import com.localbuzz.app.domain.model.LocationFetchResult
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.NotificationPreferences
import com.localbuzz.app.domain.model.PrivateProfile
import com.localbuzz.app.domain.model.PublicProfile
import com.localbuzz.app.domain.model.SignInMethod
import com.localbuzz.app.domain.model.SocialLinks
import com.localbuzz.app.domain.model.UserAccount
import com.localbuzz.app.domain.model.UserRole
import com.localbuzz.app.domain.repository.AccountDeletionRepository
import com.localbuzz.app.domain.repository.AccountRepository
import com.localbuzz.app.domain.repository.AuthRepository
import com.localbuzz.app.domain.repository.BlockRepository
import com.localbuzz.app.domain.repository.DataExportRepository
import com.localbuzz.app.domain.repository.FeedbackCategory
import com.localbuzz.app.domain.repository.LocationRepository
import com.localbuzz.app.domain.repository.PrivacyRepository
import com.localbuzz.app.domain.repository.ProfileImageRepository
import com.localbuzz.app.domain.repository.PublicProfileRepository
import com.localbuzz.app.domain.repository.UserRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.time.Instant

fun testUserAccount(
    uid: String = "uid-1",
    displayName: String? = "Jordan",
    isBusinessOwner: Boolean = false,
    roles: Set<UserRole> = setOf(UserRole.USER),
    accountStatus: AccountStatus = AccountStatus.ACTIVE,
) = UserAccount(
    uid = uid, schemaVersion = 1, email = "jordan@example.com", displayName = displayName, photoUrl = null,
    roles = roles, onboardingComplete = true, accountStatus = accountStatus, isBusinessOwner = isBusinessOwner,
    createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, lastActiveAt = Instant.EPOCH,
)

fun testPublicProfile(
    uid: String = "uid-1",
    displayName: String? = "Jordan",
    bio: String? = null,
    approximateAreaLabel: String? = "Denver, CO",
    supporterBadge: Boolean = false,
) = PublicProfile(
    uid = uid, schemaVersion = 1, displayName = displayName, photoUrl = null, bio = bio,
    approximateAreaLabel = approximateAreaLabel, supporterBadge = supporterBadge,
    createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
)

fun testPrivateProfile(
    uid: String = "uid-1",
    dateOfBirth: String? = null,
    gender: String? = null,
    searchRadiusMiles: Int = 25,
    interests: List<String> = emptyList(),
    homeLocationLabel: String? = "Denver, CO",
    recentLocationLabels: List<String> = emptyList(),
    notificationPreferences: NotificationPreferences = NotificationPreferences(),
) = PrivateProfile(
    uid = uid, schemaVersion = 1, dateOfBirth = dateOfBirth, gender = gender,
    homeLocationLabel = homeLocationLabel, homeGeo = null, homeGeohash = null, homeCity = "Denver",
    homeState = "CO", homeCountry = "US", timezone = "America/Denver", searchRadiusMiles = searchRadiusMiles,
    interests = interests, notificationPreferences = notificationPreferences,
    recentLocationLabels = recentLocationLabels, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
)

fun testBlock(uid: String = "uid-1", blockedUid: String = "blocked-uid-1") =
    Block(uid = uid, blockedUid = blockedUid, schemaVersion = 1, createdAt = Instant.EPOCH)

fun testBusiness(id: String = "business-1", ownerUid: String = "uid-1", name: String = "Joe's Diner") = Business(
    id = id, schemaVersion = 1, ownerUid = ownerUid, managerUids = emptyList(), sourceType = com.localbuzz.app.domain.model.BusinessSourceType.USER_REGISTERED, name = name,
    normalizedName = name.lowercase(), slug = name.lowercase().replace(" ", "-"), category = "food_drink",
    description = null, email = null, phone = null, websiteUrl = null, socialLinks = SocialLinks(),
    address = null, geo = null, geohash = null, city = null, state = null, country = null, timezone = null,
    hours = null as BusinessHours?, logoUrl = null, coverImageUrl = null,
    verificationStatus = BusinessVerificationStatus.UNVERIFIED, verificationMethod = null as BusinessVerificationMethod?,
    status = BusinessStatus.ACTIVE, profileCompleteness = 0, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    publishedAt = null,
)

fun testDataExportRequest(
    id: String = "export-1",
    status: DataExportStatus = DataExportStatus.REQUESTED,
    downloadUrl: String? = null,
) = DataExportRequest(
    id = id, uid = "uid-1", schemaVersion = 1, status = status, downloadUrl = downloadUrl, failureReason = null,
    requestedAt = Instant.EPOCH, processedAt = null, expiresAt = null,
)

fun testAccountDeletionRequest(id: String = "deletion-1", status: AccountDeletionStatus = AccountDeletionStatus.SCHEDULED) =
    AccountDeletionRequest(
        id = id, uid = "uid-1", schemaVersion = 1, status = status, businessDispositions = emptyList(),
        acknowledgedSubscriptionWarning = true, failureReason = null, requestedAt = Instant.EPOCH, processedAt = null,
    )

class FakeAuthRepository(
    private val uid: String? = "uid-1",
    private val signInMethod: SignInMethod = SignInMethod.EMAIL,
) : AuthRepository {
    override fun observeAuthState(): Flow<AuthState> = MutableSharedFlow()
    override suspend fun registerWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithEmail(email: String, password: String) = error("not needed")
    override suspend fun signInWithGoogle(googleIdToken: String) = error("not needed")
    override suspend fun sendEmailVerification() = error("not needed")
    override suspend fun reloadCurrentUser() = error("not needed")
    override suspend fun sendPasswordReset(email: String) = error("not needed")
    override suspend fun signOut(): DomainResult<Unit> = DomainResult.Success(Unit)
    override suspend fun deleteAccount() = error("not needed")

    var reauthenticateWithEmailResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var reauthenticateWithGoogleResult: DomainResult<Unit> = DomainResult.Success(Unit)
    override suspend fun reauthenticateWithEmail(email: String, password: String) = reauthenticateWithEmailResult
    override suspend fun reauthenticateWithGoogle(googleIdToken: String) = reauthenticateWithGoogleResult

    override fun currentUser(): AuthUser? = uid?.let {
        AuthUser(uid = it, email = "jordan@example.com", isEmailVerified = true, displayName = "Jordan", photoUrl = null, signInMethods = setOf(signInMethod))
    }
}

class FakeAccountRepository : AccountRepository {
    var accountSummaryFlow = MutableStateFlow<DomainResult<AccountSummary>>(
        DomainResult.Success(
            AccountSummary(
                uid = "uid-1", displayName = "Jordan", photoUrl = null, bio = null,
                approximateAreaLabel = "Denver, CO", supporterBadge = false, roles = setOf(UserRole.USER),
                isBusinessOwner = false, accountStatus = AccountStatus.ACTIVE,
            ),
        ),
    )
    var updatePublicProfileDetailsResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updatePrivateDetailsResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var updateRecentLocationLabelsResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val recentLocationLabelUpdates = mutableListOf<List<String>>()

    override fun observeAccountSummary(uid: String): Flow<DomainResult<AccountSummary>> = accountSummaryFlow

    override suspend fun updatePublicProfileDetails(uid: String, displayName: String?, photoUrl: String?, bio: String?, approximateAreaLabel: String?) =
        updatePublicProfileDetailsResult

    override suspend fun updatePrivateDetails(uid: String, dateOfBirth: String?, gender: String?) = updatePrivateDetailsResult

    override suspend fun updateRecentLocationLabels(uid: String, labels: List<String>): DomainResult<Unit> {
        recentLocationLabelUpdates += labels
        return updateRecentLocationLabelsResult
    }
}

class FakeUserRepository : UserRepository {
    var privateProfileResult: DomainResult<PrivateProfile> = DomainResult.Success(testPrivateProfile())
    var updatePrivateProfileResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val updatePrivateProfileCalls = mutableListOf<Int>()

    override suspend fun getUserAccount(uid: String) = DomainResult.Success(testUserAccount(uid))
    override fun observeUserAccount(uid: String): Flow<DomainResult<UserAccount>> = flowOf(DomainResult.Success(testUserAccount(uid)))
    override suspend fun createUserAccount(uid: String, email: String?, displayName: String?, photoUrl: String?) = DomainResult.Success(Unit)
    override suspend fun updateUserAccountSelfService(uid: String, displayName: String?, photoUrl: String?, onboardingComplete: Boolean?) = DomainResult.Success(Unit)
    override suspend fun provisionUserIfMissing(displayName: String?) = DomainResult.Success(Unit)
    override suspend fun updateLastActive(uid: String) = DomainResult.Success(Unit)
    override suspend fun getPrivateProfile(uid: String) = privateProfileResult
    override fun observePrivateProfile(uid: String): Flow<DomainResult<PrivateProfile>> = flowOf(privateProfileResult)
    override suspend fun createPrivateProfile(uid: String) = DomainResult.Success(Unit)

    override suspend fun updatePrivateProfile(
        uid: String, homeLocationLabel: String?, homeGeo: GeoLocation?, homeGeohash: String?, homeCity: String?,
        homeState: String?, homeCountry: String?, timezone: String?, searchRadiusMiles: Int, interests: List<String>,
        notificationPreferences: NotificationPreferences, dateOfBirth: String?, gender: String?,
    ): DomainResult<Unit> {
        updatePrivateProfileCalls += 1
        return updatePrivateProfileResult
    }

    override suspend fun completeOnboarding(
        uid: String, displayName: String, photoUrl: String?, homeLocationLabel: String?, homeGeo: GeoLocation?,
        homeGeohash: String?, homeCity: String?, homeState: String?, homeCountry: String?, timezone: String?,
        searchRadiusMiles: Int, interests: List<String>, notificationPreferences: NotificationPreferences,
        dateOfBirth: String?, gender: String?,
    ) = DomainResult.Success(Unit)
}

class FakePublicProfileRepository : PublicProfileRepository {
    var publicProfileResult: DomainResult<PublicProfile> = DomainResult.Success(testPublicProfile())
    var updatePublicProfileResult: DomainResult<Unit> = DomainResult.Success(Unit)

    override suspend fun getPublicProfile(uid: String) = publicProfileResult
    override fun observePublicProfile(uid: String): Flow<DomainResult<PublicProfile>> = flowOf(publicProfileResult)
    override suspend fun createPublicProfile(uid: String, displayName: String?, photoUrl: String?) = DomainResult.Success(Unit)
    override suspend fun updatePublicProfile(uid: String, displayName: String?, photoUrl: String?, bio: String?, approximateAreaLabel: String?) =
        updatePublicProfileResult
}

class FakeProfileImageRepository : ProfileImageRepository {
    var uploadResult: DomainResult<String> = DomainResult.Success("https://example.com/new-photo.jpg")
    var deleteResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val deletedUrls = mutableListOf<String>()

    override suspend fun uploadProfileImage(uid: String, localImageUri: Uri, onProgress: (Float) -> Unit) = uploadResult
    override suspend fun deleteProfileImage(uid: String, downloadUrl: String): DomainResult<Unit> {
        deletedUrls += downloadUrl
        return deleteResult
    }
}

class FakeBlockRepository : BlockRepository {
    var blockedUsersFlow = MutableStateFlow<DomainResult<List<Block>>>(DomainResult.Success(emptyList()))
    var unblockResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val unblockCalls = mutableListOf<String>()

    override suspend fun blockUser(uid: String, blockedUid: String) = DomainResult.Success(Unit)
    override suspend fun unblockUser(uid: String, blockedUid: String): DomainResult<Unit> {
        unblockCalls += blockedUid
        return unblockResult
    }
    override fun observeBlockedUsers(uid: String): Flow<DomainResult<List<Block>>> = blockedUsersFlow
}

class FakePrivacyRepository : PrivacyRepository {
    var submitFeedbackResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val submittedSubjects = mutableListOf<String>()

    override suspend fun submitFeedback(
        uid: String, category: FeedbackCategory, subject: String, details: String,
        includeDiagnosticConsent: Boolean, appVersion: String, buildNumber: String,
    ): DomainResult<Unit> {
        submittedSubjects += subject
        return submitFeedbackResult
    }
}

class FakeDataExportRepository : DataExportRepository {
    var requestExportResult: DomainResult<String> = DomainResult.Success("export-1")
    var exportRequestsFlow = MutableStateFlow<DomainResult<List<DataExportRequest>>>(DomainResult.Success(emptyList()))
    var deleteExportRecordResult: DomainResult<Unit> = DomainResult.Success(Unit)
    var getDownloadUrlResult: DomainResult<String> = DomainResult.Success("https://example.com/download")
    val requestExportCallCount get() = _requestExportCallCount
    private var _requestExportCallCount = 0

    override suspend fun requestExport(uid: String): DomainResult<String> {
        _requestExportCallCount++
        return requestExportResult
    }
    override fun observeExportRequests(uid: String): Flow<DomainResult<List<DataExportRequest>>> = exportRequestsFlow
    override suspend fun deleteExportRecord(requestId: String) = deleteExportRecordResult
    override suspend fun getDownloadUrl(requestId: String) = getDownloadUrlResult
}

class FakeAccountDeletionRepository : AccountDeletionRepository {
    var ownedBusinessesResult: DomainResult<List<Business>> = DomainResult.Success(emptyList())
    var requestDeletionResult: DomainResult<String> = DomainResult.Success("deletion-1")
    var latestDeletionRequestFlow = MutableStateFlow<DomainResult<AccountDeletionRequest?>>(DomainResult.Success(null))
    var cancelDeletionResult: DomainResult<Unit> = DomainResult.Success(Unit)
    val requestDeletionCalls = mutableListOf<List<BusinessDispositionChoice>>()

    override suspend fun getOwnedBusinesses(uid: String) = ownedBusinessesResult
    override suspend fun requestDeletion(uid: String, businessDispositions: List<com.localbuzz.app.domain.model.BusinessDisposition>, acknowledgedSubscriptionWarning: Boolean): DomainResult<String> {
        requestDeletionCalls += businessDispositions.map { it.choice }
        return requestDeletionResult
    }
    override fun observeLatestDeletionRequest(uid: String): Flow<DomainResult<AccountDeletionRequest?>> = latestDeletionRequestFlow
    override suspend fun cancelDeletion(requestId: String) = cancelDeletionResult
}

class FakeLocationRepository : LocationRepository {
    var currentDeviceLocationResult: LocationFetchResult = LocationFetchResult.Success(testLocationSelection())
    var searchResult: DomainResult<List<LocationSelection>> = DomainResult.Success(emptyList())
    var resolveManualResult: LocationSelection = testLocationSelection(source = LocationSource.MANUAL)
    var permissionState: LocationPermissionState = LocationPermissionState.GRANTED_APPROXIMATE

    override suspend fun getCurrentDeviceLocation() = currentDeviceLocationResult
    override suspend fun searchByQuery(query: String) = searchResult
    override suspend fun resolveManual(city: String, state: String?, country: String, postalCode: String?) = resolveManualResult
    override fun currentPermissionState() = permissionState
}

class FakeOnboardingDraftStore : com.localbuzz.app.data.local.OnboardingDraftStore {
    val clearedUids = mutableListOf<String>()
    override suspend fun save(uid: String, progress: com.localbuzz.app.domain.model.OnboardingProgress) {}
    override suspend fun load(uid: String): com.localbuzz.app.domain.model.OnboardingProgress? = null
    override suspend fun clear(uid: String) {
        clearedUids += uid
    }
}

fun testLocationSelection(
    label: String = "Denver, CO",
    source: LocationSource = LocationSource.DEVICE,
) = LocationSelection(
    label = label, geo = GeoLocation(39.7392, -104.9903), geohash = "9xj64", city = "Denver", state = "CO",
    country = "US", postalCode = null, timezone = "America/Denver", source = source,
    accuracyCategory = LocationAccuracyCategory.APPROXIMATE,
)
