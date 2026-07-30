import Foundation

/// Firestore-`Codable` mirror of a nested `Address` object field — every DTO
/// in this package matches the exact field names Android's Firestore POJOs
/// use, so both clients write/read byte-identical documents. Mirrors
/// Android's `AddressDto`.
struct AddressDto: Codable {
    var line1: String = ""
    var line2: String?
    var city: String = ""
    var state: String = ""
    var postalCode: String = ""
    var country: String = ""
}
