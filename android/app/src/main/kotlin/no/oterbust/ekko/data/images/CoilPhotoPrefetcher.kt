package no.oterbust.ekko.data.images

import android.content.Context
import coil3.ImageLoader
import coil3.annotation.ExperimentalCoilApi
import coil3.decode.BlackholeDecoder
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import no.oterbust.ekko.data.PhotoPrefetcher

class CoilPhotoPrefetcher @Inject constructor(
    @ApplicationContext private val context: Context,
    private val imageLoader: ImageLoader
) : PhotoPrefetcher {
    override fun prefetch(urls: List<String>) = urls.forEach(::prefetchFile)

    // Only the disk cache is wanted: nothing is kept in memory or decoded.
    // https://coil-kt.github.io/coil/faq/#how-do-i-preload-an-image
    @OptIn(ExperimentalCoilApi::class)
    private fun prefetchFile(url: String) {
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .decoderFactory(BlackholeDecoder.Factory())
            .build()
        imageLoader.enqueue(request)
    }
}
