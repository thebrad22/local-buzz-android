import Foundation

/// Standard base32 geohash encode/decode, plus geohash-based radius query
/// bounds for Firestore range queries (`where(geohash >= start).where(geohash
/// < end)`).
///
/// This intentionally does **not** try to build the minimal set of merged
/// geohash ranges the way Firebase's own GeoFire library does (bit-level
/// neighbor-range coalescing) — `queryBounds` returns one prefix-range bound
/// per cell in the 3x3 neighborhood around the search center (center cell +
/// up to 8 neighbors, deduplicated), which is still correct (every matching
/// document's geohash falls in exactly one of these ranges) — just not
/// range-count-optimal. Mirrors Android's `Geohash`.
///
/// Every query built from these bounds is a **superset** of the true result
/// (a geohash "false positive" — see `GeoDistance.isWithinRadiusMiles`).
/// Callers MUST post-filter by exact Haversine distance; never trust geohash
/// membership alone as the final radius check.
enum Geohash {
    private static let base32 = Array("0123456789bcdefghjkmnpqrstuvwxyz")
    private static let defaultPrecision = 9
    private static let maxPrecision = 9
    private static let minPrecision = 1

    /// Encodes a coordinate into a base32 geohash string. Interleaves
    /// longitude/latitude bits (longitude first, standard geohash bit
    /// order), 5 bits per output character.
    static func encode(latitude: Double, longitude: Double, precision: Int = defaultPrecision) -> String {
        precondition(GeoDistance.isValidLatitude(latitude), "Invalid latitude: \(latitude)")
        precondition(GeoDistance.isValidLongitude(longitude), "Invalid longitude: \(longitude)")
        precondition((minPrecision...maxPrecision).contains(precision), "precision must be 1..9, was \(precision)")

        var latRange = -90.0...90.0
        var lonRange = -180.0...180.0
        var result = ""
        var bit = 0
        var charBits = 0
        var evenBit = true // longitude first

        while result.count < precision {
            if evenBit {
                let mid = (lonRange.lowerBound + lonRange.upperBound) / 2.0
                if longitude >= mid {
                    charBits = (charBits << 1) | 1
                    lonRange = mid...lonRange.upperBound
                } else {
                    charBits <<= 1
                    lonRange = lonRange.lowerBound...mid
                }
            } else {
                let mid = (latRange.lowerBound + latRange.upperBound) / 2.0
                if latitude >= mid {
                    charBits = (charBits << 1) | 1
                    latRange = mid...latRange.upperBound
                } else {
                    charBits <<= 1
                    latRange = latRange.lowerBound...mid
                }
            }
            evenBit.toggle()
            bit += 1
            if bit == 5 {
                result.append(base32[charBits])
                bit = 0
                charBits = 0
            }
        }
        return result
    }

    /// The lat/lon bounding box a geohash string covers.
    struct BoundingBox {
        let latRange: ClosedRange<Double>
        let lonRange: ClosedRange<Double>

        var centerLatitude: Double { (latRange.lowerBound + latRange.upperBound) / 2.0 }
        var centerLongitude: Double { (lonRange.lowerBound + lonRange.upperBound) / 2.0 }
    }

    static func decode(_ geohash: String) -> BoundingBox {
        precondition(!geohash.isEmpty, "geohash must not be empty")
        var latRange = -90.0...90.0
        var lonRange = -180.0...180.0
        var evenBit = true

        for char in geohash {
            guard let charIndex = base32.firstIndex(of: char) else {
                preconditionFailure("Invalid geohash character: \(char)")
            }
            for bitIndex in stride(from: 4, through: 0, by: -1) {
                let bitValue = (charIndex >> bitIndex) & 1
                if evenBit {
                    let mid = (lonRange.lowerBound + lonRange.upperBound) / 2.0
                    lonRange = bitValue == 1 ? mid...lonRange.upperBound : lonRange.lowerBound...mid
                } else {
                    let mid = (latRange.lowerBound + latRange.upperBound) / 2.0
                    latRange = bitValue == 1 ? mid...latRange.upperBound : latRange.lowerBound...mid
                }
                evenBit.toggle()
            }
        }
        return BoundingBox(latRange: latRange, lonRange: lonRange)
    }

    /// One Firestore range-query bound: `geohash >= start AND geohash < end`.
    struct QueryBound {
        let start: String
        let end: String
    }

    /// Query bounds covering every geohash cell within `radiusMiles` of
    /// (`centerLatitude`, `centerLongitude`) — see the type doc for why this
    /// is a 3x3-neighborhood approach rather than merged bit-ranges. Returns
    /// up to 9 bounds (fewer near the poles/antimeridian, where some
    /// neighbor cells coincide).
    static func queryBounds(centerLatitude: Double, centerLongitude: Double, radiusMiles: Double) -> [QueryBound] {
        precondition(GeoDistance.isValidLatitude(centerLatitude), "Invalid latitude: \(centerLatitude)")
        precondition(GeoDistance.isValidLongitude(centerLongitude), "Invalid longitude: \(centerLongitude)")
        precondition(radiusMiles > 0, "radiusMiles must be positive, was \(radiusMiles)")

        let radiusKm = GeoDistance.milesToKm(radiusMiles)
        let precisionValue = choosePrecision(radiusKm)
        let centerHash = encode(latitude: centerLatitude, longitude: centerLongitude, precision: precisionValue)
        let centerBox = decode(centerHash)

        let latStep = centerBox.latRange.upperBound - centerBox.latRange.lowerBound
        let lonStep = centerBox.lonRange.upperBound - centerBox.lonRange.lowerBound

        var hashes: [String] = []
        var seen = Set<String>()
        for latOffset in -1...1 {
            for lonOffset in -1...1 {
                let neighborLat = min(max(centerBox.centerLatitude + Double(latOffset) * latStep, -90.0 + epsilon), 90.0 - epsilon)
                let neighborLon = wrapLongitude(centerBox.centerLongitude + Double(lonOffset) * lonStep)
                let hash = encode(latitude: neighborLat, longitude: neighborLon, precision: precisionValue)
                if seen.insert(hash).inserted {
                    hashes.append(hash)
                }
            }
        }

        return hashes.map { hash in QueryBound(start: hash, end: hash + prefixRangeSentinel) }
    }

    /// Largest precision (finest cells) whose cell size is still >= the
    /// search radius in both dimensions, so the 3x3 neighborhood fully
    /// covers the radius from any point within the center cell. Falls back
    /// to precision 1 for radii larger than the widest cell.
    private static func choosePrecision(_ radiusKm: Double) -> Int {
        for precisionValue in stride(from: maxPrecision, through: minPrecision, by: -1) {
            let cellSizeKm = minCellSizeKmByPrecision[precisionValue]!
            if cellSizeKm >= radiusKm {
                return precisionValue
            }
        }
        return minPrecision
    }

    private static func wrapLongitude(_ longitude: Double) -> Double {
        var wrapped = longitude
        while wrapped > 180.0 { wrapped -= 360.0 }
        while wrapped < -180.0 { wrapped += 360.0 }
        return wrapped
    }

    // Sorts after every valid base32 character ('z' is the last one), so
    // `hash + "~"` is an exclusive upper bound matching every geohash with
    // `hash` as a prefix (i.e. every finer-precision descendant of that cell).
    private static let prefixRangeSentinel = "~"
    private static let epsilon = 1e-9

    // Conservative (smaller of height/width) cell size per precision, in km
    // — a standard, widely published geohash reference table.
    private static let minCellSizeKmByPrecision: [Int: Double] = [
        1: 4992.6, 2: 624.1, 3: 156.0, 4: 19.5, 5: 4.89,
        6: 0.61, 7: 0.153, 8: 0.0191, 9: 0.00477,
    ]
}
