import SwiftUI

private struct GuidelineItem {
    let title: String
    let body: String
}

private let guidelines: [GuidelineItem] = [
    GuidelineItem(title: "Be kind and keep it local", body: "The Buzz is for your neighbors — keep the conversation friendly and relevant to your area."),
    GuidelineItem(title: "No harassment or hate", body: "Personal attacks, threats, and hateful language aren't allowed and will be removed."),
    GuidelineItem(title: "No spam or scams", body: "Don't post repetitive content, unsolicited promotions, or anything designed to defraud others."),
    GuidelineItem(title: "Protect your privacy", body: "Avoid sharing your own or anyone else's phone number, address, or other personal information."),
    GuidelineItem(title: "Keep it legal and safe", body: "Don't post explicit content or anything that references violence."),
    GuidelineItem(title: "Reports are reviewed", body: "Every report is reviewed by our team. Messages may be hidden automatically pending review."),
]

/// Static screen. Ported from `BuzzGuidelinesScreen.kt`; reached from the
/// channel header and Account → Privacy → Community Guidelines.
struct BuzzGuidelinesScreen: View {
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: LocalBuzzDimens.space20) {
                ForEach(guidelines, id: \.title) { guideline in
                    VStack(alignment: .leading, spacing: LocalBuzzDimens.space4) {
                        Text(guideline.title).font(LocalBuzzTextStyles.titleMedium).foregroundStyle(LocalBuzzColors.onSurface)
                        Text(guideline.body).font(LocalBuzzTextStyles.bodyMedium).foregroundStyle(LocalBuzzColors.onSurfaceVariant)
                    }
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(LocalBuzzDimens.space16)
        }
        .background(LocalBuzzColors.surface)
        .navigationTitle("Community guidelines")
        .navigationBarTitleDisplayMode(.inline)
    }
}
