package no.oterbust.ekko.ui.episodes

import java.time.YearMonth
import no.oterbust.ekko.model.EpisodeListItem

/** One row of the list: a month heading, or an episode under it. */
internal sealed interface ListEntry {
    val month: YearMonth

    data class Heading(override val month: YearMonth) : ListEntry

    data class Episode(val item: EpisodeListItem) : ListEntry {
        override val month: YearMonth = YearMonth.from(item.airDate)
    }
}

/** The list as rows, with where to find things in it. */
internal class ListEntries(items: List<EpisodeListItem>) {
    val entries: List<ListEntry> = items
        .groupBy { YearMonth.from(it.airDate) }
        .flatMap { (month, monthItems) ->
            listOf(ListEntry.Heading(month)) + monthItems.map(ListEntry::Episode)
        }

    private val headingIndices: Map<YearMonth, Int> = entries.withIndex()
        .filter { it.value is ListEntry.Heading }
        .associate { it.value.month to it.index }

    private val episodeIndices: Map<String, Int> = entries.withIndex()
        .mapNotNull { (index, entry) ->
            (entry as? ListEntry.Episode)?.let { it.item.id to index }
        }
        .toMap()

    val years: List<Int> = headingIndices.keys.map { it.year }.distinct()

    fun indexOf(episodeId: String?): Int? = episodeIndices[episodeId]

    fun indexOf(month: YearMonth): Int? = headingIndices[month]

    /** The first month of [year] that has episodes. */
    fun indexOfYear(year: Int): Int? =
        headingIndices.entries.firstOrNull { it.key.year == year }?.value

    fun item(episodeId: String?): EpisodeListItem? =
        indexOf(episodeId)?.let { (entries[it] as ListEntry.Episode).item }
}
