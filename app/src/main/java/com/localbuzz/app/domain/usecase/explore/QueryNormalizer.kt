package com.localbuzz.app.domain.usecase.explore

/**
 * Normalizes free-text search input the exact same way `createEvent`/
 * `createSpecial`/`createBusiness`'s `normalizedTitle`/`normalizedName`
 * parameters are already normalized at write time (trim, lowercase, collapse
 * internal whitespace) -- so a typed query can be compared against those
 * already-stored fields with simple prefix matching. This is deliberately
 * **not** typo-tolerant, stemming, or fuzzy/semantic matching -- see
 * `EXPLORE.md` for why (Firestore isn't a real search engine and no external
 * provider is configured).
 */
object QueryNormalizer {
    fun normalize(text: String): String = text.trim().lowercase().replace(Regex("\\s+"), " ")

    fun isBlank(text: String): Boolean = normalize(text).isEmpty()

    /** True if [normalizedQuery] is empty (matches everything), or
     * [normalizedTitle] as a whole starts with it, or any individual
     * whitespace-separated word within [normalizedTitle] starts with it --
     * e.g. searching "jazz" matches "Downtown Jazz Night". */
    fun matches(normalizedTitle: String, normalizedQuery: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        if (normalizedTitle.startsWith(normalizedQuery)) return true
        return normalizedTitle.split(" ").any { it.startsWith(normalizedQuery) }
    }
}
