package no.oterbust.ekko.data

/** Fetches image files ahead of being shown, so that they are there offline. */
fun interface PhotoPrefetcher {
    fun prefetch(urls: List<String>)
}
