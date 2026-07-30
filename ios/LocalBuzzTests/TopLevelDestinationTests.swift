import XCTest
@testable import LocalBuzz

final class TopLevelDestinationTests: XCTestCase {
    func testTabOrderMatchesAndroid() {
        // Mirrors Android's TopLevelDestination.kt enum order exactly
        // (Home, Explore, Buzz, Trips, Account per APP_SPEC.md §3.1).
        XCTAssertEqual(
            TopLevelDestination.allCases,
            [.home, .explore, .buzz, .trips, .account]
        )
    }

    func testEveryTabHasATitle() {
        for destination in TopLevelDestination.allCases {
            XCTAssertFalse(destination.title.isEmpty)
        }
    }
}
