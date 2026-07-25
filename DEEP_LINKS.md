# LocalBuzz — Deep Links (Chunk 6)

## 1. URL structure

Centralized in `core/navigation/DeepLinks.kt` (`LocalBuzzDeepLinks`) — the
only place a `localbuzz.app` URL is ever built:

```text
https://localbuzz.app/events/{eventId}
https://localbuzz.app/specials/{specialId}
https://localbuzz.app/businesses/{businessId}
```

`LocalBuzzDeepLinks.eventUrl(id)`/`.specialUrl(id)`/`.businessUrl(id)` build
these; `.EVENT_PATTERN`/`.SPECIAL_PATTERN`/`.BUSINESS_PATTERN` are the
matching `{param}`-style patterns passed to `navDeepLink { uriPattern = ... }`.
Every share text builder (`feature.details.format.DetailShareTextBuilder`)
reads from here — no feature file inlines the URL shape.

## 2. Navigation mapping

Each detail route's `composable<...>(deepLinks = listOf(navDeepLink { uriPattern = ... }))`
registration (`feature/details/event/EventDetailNavigation.kt`,
`.../special/SpecialDetailNavigation.kt`, `.../business/BusinessDetailNavigation.kt`)
uses Navigation Compose 2.8+'s typed-route `navDeepLink` support — the
`{eventId}`/`{specialId}`/`{businessId}` path segment is parsed directly
into the route's own `@Serializable` data class field, the same type the
ViewModel's `SavedStateHandle.toRoute<...>()` call already reads.

## 3. Future domain verification (Android App Links)

**Not configured this chunk.** A real Android App Link needs:

1. A hosted `https://localbuzz.app/.well-known/assetlinks.json` Digital
   Asset Links file, listing this app's package name + signing certificate
   SHA-256 fingerprint (both debug and release).
2. `<intent-filter android:autoVerify="true">` entries in
   `AndroidManifest.xml` for each pattern above (not added yet — the
   `navDeepLink` registrations above only enable *internal* Navigation
   Compose resolution, they do not by themselves make Android route an
   external `https://localbuzz.app/...` tap into this app).
3. Actually hosting `localbuzz.app` at all — it doesn't exist as a live
   domain yet.

Until all three exist, tapping a shared LocalBuzz link **outside the app**
opens a browser to a domain that doesn't resolve. This mirrors Chunk 5's
`HomeShareTextBuilder` doc comment, extended: the link is now included in
detail-screen share text (unlike Home's card-level share text, which still
omits it, `HOME_FEED.md` §10), but it's only actionable from inside the app
until the above is done.

## 4. What works today

- **Internal resolution**: `navController.navigate(EventDetailRoute(id))`
  (etc.) — every card tap, saved-item tap, organizer-card tap, and
  similar-content tap already goes through this, verified by normal
  navigation (not deep-link-specific) testing.
- **`navDeepLink` pattern matching**: if a `NavController` is ever handed an
  `https://localbuzz.app/events/{id}` URI directly (e.g. a future FCM
  notification's pending intent, or — once App Links are configured — a
  real external tap), it resolves to the correct `EventDetailRoute`/etc.
  destination with the ID parsed out. This is what the (written, not yet
  executed — see `PROJECT_STATE.md`'s pre-existing instrumented-test gap)
  navigation tests would exercise directly via
  `navController.navigate("https://localbuzz.app/events/sample-event-1".toUri())`.

## 5. Testing commands

Once the instrumented-test AAPT gap (`PROJECT_STATE.md`, Chunk 4) is
resolved, deep-link resolution can be verified with:

```text
./gradlew :app:connectedDebugAndroidTest --tests "*DeepLink*"
```

or, against a running emulator/device with the debug APK installed:

```text
adb shell am start -a android.intent.action.VIEW \
  -d "https://localbuzz.app/events/sample-event-today-food" \
  com.localbuzz.app.debug
```

This only resolves *inside* the app (Android doesn't know to route the URI
to this app from outside it without the App Links setup in §3) — useful for
confirming the `navDeepLink` pattern itself is correct, not a substitute for
real App Links verification.
