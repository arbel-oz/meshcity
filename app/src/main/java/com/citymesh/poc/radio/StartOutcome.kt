package com.citymesh.poc.radio

/** Result of trying to start one advertising set. See SPEC §6.2. */
sealed interface StartOutcome {
    /** The set is advertising. */
    data object Started : StartOutcome

    /** The controller has no free set (`ADVERTISE_FAILED_TOO_MANY_ADVERTISERS`). */
    data object TooMany : StartOutcome

    /** Any other failure; [detail] goes to the ADV_ERROR log row and contains no commas. */
    data class Failed(
        val detail: String,
    ) : StartOutcome
}
