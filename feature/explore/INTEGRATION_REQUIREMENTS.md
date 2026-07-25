# Explore — Integration Requirements

What a future session needs to do outside `feature/explore/`'s file
ownership to fully light up Explore in production. Nothing here was
required to get Explore compiling, testing, and running in list mode in
this environment -- see `EXPLORE.md` for why (the root `NavHost`
registration, Gradle dependency, and detail-screen navigation this chunk's
brief anticipated needing already exist from prior work in this tree).

## 1. Root navigation graph registration

**Not needed.** `core/navigation/MainScreen.kt` already calls
`exploreScreen(navController)` (unchanged signature, unchanged call site) --
this chunk's rewrite of `feature/explore/ExploreNavigation.kt` is a drop-in
replacement of the same function. No edit to `MainScreen.kt` or any other
central navigation file is required.

## 2. Gradle dependencies

**Not needed.** `com.google.maps.android:maps-compose` and
`com.google.android.gms:play-services-maps` are already declared in
`gradle/libs.versions.toml` (`mapsCompose = "6.7.0"`, `playServicesMaps = "19.0.0"`)
and wired into `app/build.gradle.kts` (`implementation(libs.play.services.maps)`,
`implementation(libs.maps.compose)`), from earlier work explicitly noted as
"prepared for the location/maps chunk."

## 3. Google Maps API key (Manifest metadata) -- genuinely needed

Map mode currently shows a "Map setup required" state
(`feature/explore/MapsAvailability.kt` detects this at runtime) because
`app/src/main/AndroidManifest.xml` has no
`com.google.android.geo.API_KEY` `<meta-data>` entry. To enable real map
rendering, add inside the `<application>` tag:

```xml
<meta-data
    android:name="com.google.android.geo.API_KEY"
    android:value="@string/google_maps_api_key" />
```

with `google_maps_api_key` defined in a *not-committed* properties-backed
resource (matching this project's existing "no secret ever committed"
convention -- see `SECRETS.md`) -- a real Google Maps SDK for Android API
key, restricted to this app's package name + signing certificate SHA-1 in
the Google Cloud Console. This chunk deliberately did not add this (out of
file-ownership bounds: `AndroidManifest.xml`) and did not fabricate/guess at
a key.

Location *permissions* (`ACCESS_FINE_LOCATION`/`ACCESS_COARSE_LOCATION`)
are **already present** in `AndroidManifest.xml` from Chunk 4's onboarding
work -- Explore's "Use current location" reuses the existing
`LocationRepository`/permission-request flow and needed no new permission.

## 4. Firestore rules

**No change needed.** Explore only reads already-public collections
(`events`/`specials`/`businesses`) through the existing
`EventRepository.queryPublishedEventsNear`/`SpecialRepository.queryPublishedSpecialsNear`/
`BusinessRepository.queryActiveBusinessesNear` methods -- the exact same
read paths Home's feed already exercises and that `firestore.rules` already
permits. No new field, collection, or write path was introduced.

## 5. Firestore indexes

**No new index is required for this chunk's actual query shapes** -- Explore
reuses Home's existing composite indexes (`status+geohash+...`,
`status+category+geohash+...`) via the same repository methods, unchanged.

**A genuinely deferred index need, if server-side text search is ever
added**: a composite index combining `status` (+`category`), a `geohash`
range, and a `normalizedTitle`/`normalizedName` range in one query is
**not possible** the way Firestore composite indexes work today for two
independent range/inequality filters in the general case some SDK versions
support only under specific conditions -- this would need real
investigation (and likely a dedicated search index, i.e. Algolia/Typesense/
Meilisearch, per `EXPLORE.md` §3/§9) rather than a `firestore.indexes.json`
tweak assumed safe. Flagging this rather than guessing at index JSON that
might not actually serve the query.

## 6. Deep links

No new deep-link requirement. Explore's own routes
(`ExploreRoutes.Results`/`.Filters`/`.Map`/`.Destination`) aren't deep-link
targets per `APP_SPEC.md` (only detail/channel screens are, per
`DEEP_LINKS.md`), and this chunk didn't add any `NavDeepLink` entries.

## 7. Resource conflicts

`app/src/main/res/values/strings_explore.xml` was added as a new file --
no existing string name collisions (checked against `strings.xml`'s
existing `nav_*`/`account_*` names; `explore_*` names are all new). No
drawable/layout/other resource files were added.

## 8. Exact post-merge tests to run

```text
cd functions && npm run lint && npm run build && npm test && npm run test:rules
./gradlew test lint assembleDebug
```

No Functions changes were made this chunk, so the `functions/` commands
above are expected to be a no-op verification (confirming nothing broke),
not a new-behavior check.

**`./gradlew test lint assembleDebug` could not be run to completion in
this environment** -- see `FEATURE_STATUS.md` for the exact reason
(unrelated, in-progress `feature/trips/` compile errors blocking the whole
module at the time of this chunk's verification pass). Re-run once Trips is
green; Explore's own code was independently confirmed to compile cleanly
and pass its own tests before that regression appeared.
