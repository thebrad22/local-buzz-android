import SwiftUI
import XCTest
@testable import LocalBuzz

final class DesignSystemTests: XCTestCase {
    func testCornerRadiusScaleMatchesAndroid() {
        // dp/pt are both density-independent, so these are a direct numeric
        // copy of Shape.kt's LocalBuzzShapes, not a unit conversion.
        XCTAssertEqual(LocalBuzzShapes.small, 8)
        XCTAssertEqual(LocalBuzzShapes.medium, 16)
        XCTAssertEqual(LocalBuzzShapes.large, 24)
    }

    func testSpacingScaleMatchesAndroid() {
        XCTAssertEqual(LocalBuzzDimens.space4, 4)
        XCTAssertEqual(LocalBuzzDimens.space8, 8)
        XCTAssertEqual(LocalBuzzDimens.space12, 12)
        XCTAssertEqual(LocalBuzzDimens.space16, 16)
        XCTAssertEqual(LocalBuzzDimens.space20, 20)
        XCTAssertEqual(LocalBuzzDimens.space24, 24)
        XCTAssertEqual(LocalBuzzDimens.space32, 32)
    }

    func testMinTouchTargetMatchesAndroids48dpRule() {
        XCTAssertEqual(LocalBuzzDimens.minTouchTarget, 48)
    }

    func testHexColorInitializerIsOpaque() {
        let color = Color(hex: 0x2563EB)
        let uiColor = UIColor(color)
        var alpha: CGFloat = 0
        uiColor.getRed(nil, green: nil, blue: nil, alpha: &alpha)
        XCTAssertEqual(alpha, 1, accuracy: 0.001)
    }

    func testHexColorInitializerMatchesBuzzBluePrimary() {
        // BuzzBlue = Color(0xFF2563EB) in Android's Color.kt.
        let expected = UIColor(red: 0x25 / 255, green: 0x63 / 255, blue: 0xEB / 255, alpha: 1)
        let actual = UIColor(Color(hex: 0x2563EB))
        var er: CGFloat = 0, eg: CGFloat = 0, eb: CGFloat = 0
        var ar: CGFloat = 0, ag: CGFloat = 0, ab: CGFloat = 0
        expected.getRed(&er, green: &eg, blue: &eb, alpha: nil)
        actual.getRed(&ar, green: &ag, blue: &ab, alpha: nil)
        XCTAssertEqual(er, ar, accuracy: 0.001)
        XCTAssertEqual(eg, ag, accuracy: 0.001)
        XCTAssertEqual(eb, ab, accuracy: 0.001)
    }

    func testEveryTopLevelDestinationHasDistinctSelectedAndUnselectedIcons() {
        for destination in TopLevelDestination.allCases {
            XCTAssertNotEqual(destination.systemImage, destination.selectedSystemImage)
        }
    }
}
