package no.oterbust.ekko.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import no.oterbust.ekko.data.db.PhotoDao
import no.oterbust.ekko.data.db.PhotoEntity
import no.oterbust.ekko.data.network.PhotoRecord
import no.oterbust.ekko.data.network.ServerApiFactory
import no.oterbust.ekko.data.settings.PhotoSettings
import no.oterbust.ekko.data.settings.ServerSettings
import no.oterbust.ekko.model.nextPhoto
import no.oterbust.ekko.model.shownPhoto

// The artwork. Room holds which photos there are; the image library holds the files.
@Singleton
class PhotoRepository @Inject constructor(
    private val dao: PhotoDao,
    private val apiFactory: ServerApiFactory,
    private val settings: ServerSettings,
    private val auth: AuthRepository,
    private val photoSettings: PhotoSettings,
    private val prefetcher: PhotoPrefetcher
) {
    /** The address of the photo to show, or null without any. */
    val artwork: Flow<String?> =
        combine(dao.observeAll(), photoSettings.chosenId, settings.address) {
                photos,
                chosenId,
                address
            ->
            val shownId = shownPhoto(photos.map { it.id }, chosenId)
            photos.find { it.id == shownId }?.let { fileAddress(address, it.path) }
        }

    /**
     * Fetches the list of photos, stores it and fetches the files ahead. Does nothing when signed
     * out. A failure leaves the stored photos untouched, and a refused token also signs out.
     */
    suspend fun refresh(): Result<Unit> = try {
        val address = settings.address.first()
        // A stale token would get an empty list, not a 401 (docs/server.md#auth).
        auth.refresh()
        val token = auth.token(address) ?: return Result.success(Unit)
        val api = apiFactory.photos(address, token)
        val photos = api.photos().items.map { it.toEntity() }
        dao.replaceAll(photos)
        prefetcher.prefetch(photos.map { fileAddress(address, it.path) })
        Result.success(Unit)
    } catch (e: CancellationException) {
        // A canceled coroutine must stay canceled, so this is not a failed refresh.
        throw e
    } catch (e: Exception) {
        auth.signOutIfRejected(e)
        Result.failure(e)
    }

    suspend fun showNext() {
        val ids = dao.observeAll().first().map { it.id }
        nextPhoto(ids, photoSettings.chosenId.first())?.let { photoSettings.choose(it) }
    }
}

// The entered address may or may not end in a slash.
private fun fileAddress(serverAddress: String, path: String) = "${serverAddress.trimEnd('/')}/$path"

// https://pocketbase.io/docs/files-handling/#file-url
private fun PhotoRecord.toEntity() = PhotoEntity(
    id = id,
    path = "api/files/$collectionId/$id/$file"
)
