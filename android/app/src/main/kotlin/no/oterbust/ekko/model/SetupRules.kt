package no.oterbust.ekko.model

import java.time.LocalDate

// First launch: signing in, then saying where the listening is. SetupRulesTest spells out the
// rules.

enum class SetupStep {
    /** Not known yet: the stored login and lanes are being read. */
    LOADING,
    SIGN_IN,
    HISTORY,
    DONE
}

/**
 * What history is seeded from (SeedRules.kt): the marker's number, and the number that every
 * heard episode is below. [firstUnheard] is above all episodes when everything is heard.
 */
data class SeedNumbers(val marker: Int, val firstUnheard: Int)

/** What to show. A chosen marker means setup is behind us, also after the login has expired. */
fun setupStep(markerChosen: Boolean, signedIn: Boolean): SetupStep = when {
    markerChosen -> SetupStep.DONE
    signedIn -> SetupStep.HISTORY
    else -> SetupStep.SIGN_IN
}

/** The first episode aired on [date] or later, or null if there is none. */
fun firstAiredFrom(date: LocalDate, episodes: List<EpisodeListItem>): EpisodeListItem? = episodes
    .filter { it.airDate >= date }
    // By number too: two episodes can share a date.
    .minWithOrNull(compareBy({ it.airDate }, { it.number }))

/**
 * The numbers for a marker on [markerDate] and nothing heard from [unheardDate] on. Null if
 * there is no episode to put the marker on.
 */
fun seedNumbers(
    markerDate: LocalDate,
    unheardDate: LocalDate,
    episodes: List<EpisodeListItem>
): SeedNumbers? {
    val marker = firstAiredFrom(markerDate, episodes) ?: return null
    // Not the last number + 1: the list leaves out compilations, which may be newer.
    val firstUnheard = firstAiredFrom(unheardDate, episodes)?.number ?: Int.MAX_VALUE
    return SeedNumbers(marker.number, firstUnheard)
}
