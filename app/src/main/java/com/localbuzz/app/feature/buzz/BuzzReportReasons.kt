package com.localbuzz.app.feature.buzz

/** The chunk brief's exact Buzz message-report reason set — distinct from
 * `feature.details.component.DetailReportReasons` (BUZZ.md §6). */
object BuzzReportReasons {
    const val SPAM = "Spam"
    const val HARASSMENT = "Harassment"
    const val SCAM = "Scam"
    const val EXPLICIT_CONTENT = "Explicit content"
    const val PERSONAL_INFORMATION = "Personal information"
    const val VIOLENCE = "Violence"
    const val OTHER = "Other"

    val ALL = listOf(SPAM, HARASSMENT, SCAM, EXPLICIT_CONTENT, PERSONAL_INFORMATION, VIOLENCE, OTHER)
}
