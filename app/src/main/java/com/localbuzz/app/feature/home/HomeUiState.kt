package com.localbuzz.app.feature.home

import com.localbuzz.app.domain.model.LocationAccuracyCategory
import com.localbuzz.app.domain.model.LocationPermissionState
import com.localbuzz.app.domain.model.LocationSelection
import com.localbuzz.app.domain.model.LocationSource
import com.localbuzz.app.domain.model.ReportEntityType
import com.localbuzz.app.domain.model.SavedItemEntityType
import com.localbuzz.app.feature.home.model.FeedItem
import com.localbuzz.app.feature.home.model.HomeCategoryChip
import com.localbuzz.app.feature.home.model.HomeOfflineState
import com.localbuzz.app.feature.home.model.SectionUiState
import java.time.Instant

/** Which named Home section an action ([HomeUiAction.LoadMore],
 * [HomeUiAction.RetrySection]) applies to. */
enum class HomeSection { RECOMMENDED, TODAY, WEEKEND, SPECIALS, NEW_BUSINESSES }

/** Presentation-facing summary of the active discovery location — never
 * exposes raw coordinates (`APP_SPEC.md`: "do not show exact latitude and
 * longitude in normal UI"). */
data class ActiveLocationUi(
    val label: String,
    val source: LocationSource,
    val accuracyCategory: LocationAccuracyCategory,
    val isDefault: Boolean,
) {
    /** One of the exact state strings `APP_SPEC.md` calls for. */
    val sourceDescription: String
        get() = when (source) {
            LocationSource.DEVICE -> if (accuracyCategory == LocationAccuracyCategory.PRECISE) {
                "Using your precise device location"
            } else {
                "Using approximate device location"
            }
            LocationSource.GEOCODER, LocationSource.MANUAL -> "Using your selected location"
            LocationSource.DEFERRED -> "Location not configured"
        }
}

/** The location-selector bottom sheet's own content state — kept as a
 * nested object rather than flattening every field into [HomeUiState], per
 * the same "explicit section states" spirit `APP_SPEC.md` asks for. */
data class LocationSheetUiState(
    val radiusMiles: Int = 25,
    val isCurrentLocationDefault: Boolean = false,
    val recentLocations: List<LocationSelection> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<LocationSelection> = emptyList(),
    val isSearching: Boolean = false,
    val isFetchingDeviceLocation: Boolean = false,
    val showManualEntry: Boolean = false,
    val manualCity: String = "",
    val manualState: String = "",
    val manualCountry: String = "",
    val manualPostalCode: String = "",
    val showRadiusPicker: Boolean = false,
    val permissionState: LocationPermissionState = LocationPermissionState.NOT_REQUESTED,
    val errorMessage: String? = null,
)

data class ReportSheetUiState(
    val entityType: ReportEntityType,
    val entityId: String,
    val selectedReason: String? = null,
    val details: String = "",
    val isSubmitting: Boolean = false,
    val didSubmit: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Home's full, typed, immutable UI state (`APP_SPEC.md`'s suggested
 * structure, realized with domain-specific types rather than generic maps).
 * Every feed section is independently [SectionUiState] — one section's
 * `Error`/`Empty` never implies anything about another section's state.
 */
data class HomeUiState(
    val isSignedIn: Boolean = true,
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val activeLocation: ActiveLocationUi? = null,
    val activeRadiusMiles: Int = 25,
    /** The resolved active-location timezone (falls back to the device
     * zone) — cards format event/special/business times in this zone
     * rather than each recomputing its own resolution logic. */
    val activeTimezoneId: String = java.time.ZoneId.systemDefault().id,
    val selectedCategory: HomeCategoryChip = HomeCategoryChip.ALL,
    val recommended: SectionUiState<FeedItem> = SectionUiState.Loading,
    val today: SectionUiState<FeedItem.EventItem> = SectionUiState.Loading,
    val weekend: SectionUiState<FeedItem.EventItem> = SectionUiState.Loading,
    val specials: SectionUiState<FeedItem.SpecialItem> = SectionUiState.Loading,
    val newBusinesses: SectionUiState<FeedItem.BusinessItem> = SectionUiState.Loading,
    val savedItemIds: Set<String> = emptySet(),
    val pendingSaveIds: Set<String> = emptySet(),
    val offlineState: HomeOfflineState = HomeOfflineState.ONLINE_FRESH,
    val lastSuccessfulRefresh: Instant? = null,
    val errorMessage: String? = null,
    val isLocationSheetOpen: Boolean = false,
    val locationSheet: LocationSheetUiState = LocationSheetUiState(),
    val reportSheet: ReportSheetUiState? = null,
    val transientMessage: String? = null,
) {
    val hidesTodaySection: Boolean get() = selectedCategory.hidesTodayWeekendSections
    val hidesWeekendSection: Boolean get() = selectedCategory.hidesTodayWeekendSections
    val hidesSpecialsSection: Boolean get() = selectedCategory.hidesSpecialsSection
    val hidesNewBusinessesSection: Boolean get() = selectedCategory.hidesNewBusinessesSection
}

sealed interface HomeUiAction {
    data object Refresh : HomeUiAction
    data class SelectCategory(val chip: HomeCategoryChip) : HomeUiAction

    data object OpenLocationSelector : HomeUiAction
    data object DismissLocationSelector : HomeUiAction
    data object UseCurrentLocation : HomeUiAction
    data class LocationPermissionResult(val state: LocationPermissionState) : HomeUiAction
    data class SearchLocationQueryChanged(val query: String) : HomeUiAction
    data class SelectLocation(val selection: LocationSelection) : HomeUiAction
    data object ShowManualLocationEntry : HomeUiAction
    data class ManualCityChanged(val value: String) : HomeUiAction
    data class ManualStateChanged(val value: String) : HomeUiAction
    data class ManualCountryChanged(val value: String) : HomeUiAction
    data class ManualPostalCodeChanged(val value: String) : HomeUiAction
    data object SubmitManualLocation : HomeUiAction
    data object ClearTemporaryLocation : HomeUiAction
    data object SetDefaultLocation : HomeUiAction
    data object OpenRadiusPicker : HomeUiAction
    data object DismissRadiusPicker : HomeUiAction
    data class ChangeRadius(val radiusMiles: Int) : HomeUiAction

    data class OpenEvent(val eventId: String) : HomeUiAction
    data class OpenSpecial(val specialId: String) : HomeUiAction
    data class OpenBusiness(val businessId: String) : HomeUiAction
    data object OpenNotifications : HomeUiAction

    data class SaveItem(val entityType: SavedItemEntityType, val entityId: String) : HomeUiAction
    data class UnsaveItem(val entityType: SavedItemEntityType, val entityId: String) : HomeUiAction

    /** Analytics-only — the actual Sharesheet/map `Intent` is fired by the
     * Composable (needs a `Context`, which `HomeViewModel` deliberately
     * never holds). */
    data class ShareItem(val entityType: SavedItemEntityType, val entityId: String) : HomeUiAction
    data class OpenDirections(val entityType: SavedItemEntityType, val entityId: String) : HomeUiAction

    data class OpenReportSheet(val entityType: ReportEntityType, val entityId: String) : HomeUiAction
    data object DismissReportSheet : HomeUiAction
    data class ReportReasonSelected(val reason: String) : HomeUiAction
    data class ReportDetailsChanged(val value: String) : HomeUiAction
    data object SubmitReport : HomeUiAction

    data class LoadMore(val section: HomeSection) : HomeUiAction
    data class RetrySection(val section: HomeSection) : HomeUiAction

    data object ErrorMessageShown : HomeUiAction
    data object TransientMessageShown : HomeUiAction
}

/** The report-reason vocabulary (`APP_SPEC.md`) — stable strings written to
 * `reports/{reportId}.reason`, not a raw enum, since the report reads back
 * as plain English on any future moderator tooling. */
object ReportReasons {
    const val INCORRECT_INFORMATION = "Incorrect information"
    const val CANCELLED_OR_EXPIRED = "Cancelled or expired"
    const val SPAM = "Spam"
    const val MISLEADING_PROMOTION = "Misleading promotion"
    const val INAPPROPRIATE_CONTENT = "Inappropriate content"
    const val DUPLICATE = "Duplicate"
    const val OTHER = "Other"

    val ALL = listOf(
        INCORRECT_INFORMATION, CANCELLED_OR_EXPIRED, SPAM,
        MISLEADING_PROMOTION, INAPPROPRIATE_CONTENT, DUPLICATE, OTHER,
    )
}
