import GoogleMaps
import SwiftUI

private let defaultZoom: Float = 12
private let worldZoom: Float = 2

/// `UIViewRepresentable` wrapper around `GMSMapView` — the SwiftUI
/// equivalent of Android's `com.google.maps.android.compose.GoogleMap`.
/// Ported here (Chunk 6 owns "integrate GoogleMaps SPM package... render
/// markers via a Swift port of `ExploreCardSupport.toMapMarkers()`" per
/// `IOS_CHUNK_STEPS.md`). `GMSServices.provideAPIKey(_:)` is expected to
/// already have been called at app launch (see `MapsAvailability`'s doc
/// comment for where the key itself is wired — a follow-up, see this
/// chunk's Known Issues) before this view is ever shown.
struct ExploreGoogleMapView: UIViewRepresentable {
    let markers: [ExploreMapMarker]
    let onMarkerTap: (String?) -> Void
    /// Reports the settled camera center after a user-driven pan/zoom (never
    /// the initial placement) — the caller decides whether/when to actually
    /// re-search (Android's "Search this area" button gate), this view never
    /// triggers a search itself.
    let onCameraMoved: (Double, Double) -> Void
    /// Bumped by the caller to force a recenter on the initial/active location.
    let recenterToken: Int

    func makeUIView(context: Context) -> GMSMapView {
        let initial = markers.first?.position
        let camera = GMSCameraPosition.camera(
            withLatitude: initial?.latitude ?? 0, longitude: initial?.longitude ?? 0,
            zoom: initial != nil ? defaultZoom : worldZoom
        )
        let mapView = GMSMapView(frame: .zero, camera: camera)
        mapView.delegate = context.coordinator
        return mapView
    }

    func updateUIView(_ mapView: GMSMapView, context: Context) {
        mapView.clear()
        for marker in markers {
            let gmsMarker = GMSMarker(position: CLLocationCoordinate2D(latitude: marker.position.latitude, longitude: marker.position.longitude))
            gmsMarker.title = marker.title
            gmsMarker.icon = GMSMarker.markerImage(with: hueColor(for: marker.type))
            gmsMarker.userData = marker.id
            gmsMarker.map = mapView
        }
        if context.coordinator.lastRecenterToken != recenterToken, let target = markers.first?.position {
            context.coordinator.lastRecenterToken = recenterToken
            mapView.animate(to: GMSCameraPosition.camera(withLatitude: target.latitude, longitude: target.longitude, zoom: defaultZoom))
        }
    }

    func makeCoordinator() -> Coordinator { Coordinator(onMarkerTap: onMarkerTap, onCameraMoved: onCameraMoved) }

    private func hueColor(for type: ExploreResultType) -> UIColor {
        switch type {
        case .events: return .systemBlue // azure
        case .specials: return .systemOrange
        case .businesses: return .systemPurple // violet
        }
    }

    final class Coordinator: NSObject, GMSMapViewDelegate {
        let onMarkerTap: (String?) -> Void
        let onCameraMoved: (Double, Double) -> Void
        var lastRecenterToken = 0
        private var isFirstIdle = true

        init(onMarkerTap: @escaping (String?) -> Void, onCameraMoved: @escaping (Double, Double) -> Void) {
            self.onMarkerTap = onMarkerTap
            self.onCameraMoved = onCameraMoved
        }

        func mapView(_ mapView: GMSMapView, didTap marker: GMSMarker) -> Bool {
            onMarkerTap(marker.userData as? String)
            return true
        }

        /// Skips the very first idle callback (the initial camera placement),
        /// same as Android's `hasMovedFromInitial` flag — only a user-driven
        /// pan/zoom should surface "Search this area".
        func mapView(_ mapView: GMSMapView, idleAt position: GMSCameraPosition) {
            if isFirstIdle { isFirstIdle = false; return }
            onCameraMoved(position.target.latitude, position.target.longitude)
        }

        func mapView(_ mapView: GMSMapView, didTapAt coordinate: CLLocationCoordinate2D) {
            onMarkerTap(nil)
        }
    }
}
