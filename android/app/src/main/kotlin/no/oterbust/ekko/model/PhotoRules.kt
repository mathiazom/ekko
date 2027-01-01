package no.oterbust.ekko.model

/** The id of the photo to show out of [ids], given the one [chosenId] last. */
fun shownPhoto(ids: List<String>, chosenId: String?): String? =
    if (chosenId in ids) chosenId else ids.firstOrNull()

/** The id to choose when the shown photo is tapped. */
fun nextPhoto(ids: List<String>, chosenId: String?): String? {
    if (ids.isEmpty()) return null
    val shownIndex = ids.indexOf(shownPhoto(ids, chosenId))
    return ids[(shownIndex + 1) % ids.size]
}
