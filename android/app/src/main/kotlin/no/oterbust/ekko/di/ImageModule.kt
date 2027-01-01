package no.oterbust.ekko.di

import android.content.Context
import coil3.ImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import no.oterbust.ekko.data.PhotoPrefetcher
import no.oterbust.ekko.data.images.CoilPhotoPrefetcher
import okhttp3.OkHttpClient

@Module
@InstallIn(SingletonComponent::class)
object ImageModule {
    // One for the whole app: it owns the memory and disk caches.
    @Provides
    @Singleton
    fun imageLoader(@ApplicationContext context: Context, client: OkHttpClient): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                // Without the HTTP cache: Coil's disk cache already keeps the files, and
                // photos would crowd the catalog out of the small HTTP one.
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { client.newBuilder().cache(null).build() }
                    )
                )
            }
            .build()

    @Provides
    fun photoPrefetcher(prefetcher: CoilPhotoPrefetcher): PhotoPrefetcher = prefetcher
}
