package no.oterbust.ekko.playback

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.guava.future

/**
 * The media session's images, through Coil: the photo the screen shows is already in Coil's
 * disk cache, so the lock screen has it offline too.
 */
@OptIn(UnstableApi::class)
class CoilBitmapLoader(
    private val context: Context,
    private val imageLoader: ImageLoader,
    private val scope: CoroutineScope
) : BitmapLoader {
    override fun supportsMimeType(mimeType: String): Boolean =
        Util.isBitmapFactorySupportedMimeType(mimeType)

    // For artwork embedded as bytes. Ours has an address, but the interface asks for both.
    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
            ?: return Futures.immediateFailedFuture(IllegalArgumentException("Not an image"))
        return Futures.immediateFuture(bitmap)
    }

    // The system draws the bitmap in another process, which a hardware bitmap does not allow.
    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = scope.future {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .allowHardware(false)
            .build()
        val image = imageLoader.execute(request).image
        // Thrown here, it fails the future.
        checkNotNull(image) { "Could not load the artwork" }.toBitmap()
    }
}
