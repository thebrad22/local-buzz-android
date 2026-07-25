package com.localbuzz.app.feature.home.ranking

/**
 * Transparent, deterministic sponsored-content placement — a separate step
 * from [HomeFeedRanker], never a hidden boost baked into the ranking score
 * itself (`APP_SPEC.md`: "no hidden preference for sponsored items").
 *
 * Policy (`HOME_FEED.md`): insert at most one sponsored item after every
 * [MAX_ORGANIC_BEFORE_SPONSORED] organic items, walking [sponsoredRanked] in
 * order and never repeating an item within one placement call — if
 * [sponsoredRanked] runs out, no further sponsored slots are filled (never
 * loops back to the start). Sponsored organic-displacement never happens:
 * every organic item in [organicRanked] is kept, sponsored items are only
 * ever inserted between them. If there is no organic content at all (e.g. a
 * sparsely-covered area), eligible sponsored items are still shown on their
 * own — "must not displace all organic results" means sponsored can't crowd
 * out organic content that exists, not that it must be hidden when organic
 * content doesn't.
 */
object SponsoredPlacementPolicy {
    /** "Maximum one sponsored card per six organic cards" (`APP_SPEC.md`). */
    const val MAX_ORGANIC_BEFORE_SPONSORED = 6

    fun <T> place(
        organicRanked: List<T>,
        sponsoredRanked: List<T>,
        isSponsoredEligible: Boolean,
    ): List<T> {
        if (!isSponsoredEligible || sponsoredRanked.isEmpty()) return organicRanked
        if (organicRanked.isEmpty()) return sponsoredRanked
        val result = ArrayList<T>(organicRanked.size + sponsoredRanked.size)
        var sponsoredIndex = 0
        organicRanked.forEachIndexed { index, item ->
            result.add(item)
            val isBoundary = (index + 1) % MAX_ORGANIC_BEFORE_SPONSORED == 0
            if (isBoundary && sponsoredIndex < sponsoredRanked.size) {
                result.add(sponsoredRanked[sponsoredIndex])
                sponsoredIndex++
            }
        }
        return result
    }
}
