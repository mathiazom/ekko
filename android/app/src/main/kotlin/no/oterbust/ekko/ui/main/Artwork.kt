package no.oterbust.ekko.ui.main

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import no.oterbust.ekko.R

// Faces tend to sit above the middle, so that is what a low crop keeps.
private val cropTowardTop = BiasAlignment(horizontalBias = 0f, verticalBias = -0.4f)

// The prototype's filter, `sepia(.25) contrast(1.05) brightness(.95)`, as one color matrix.
private val warmTone = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            0.846f, 0.192f, 0.047f, 0f, -6f,
            0.087f, 0.917f, 0.042f, 0f, -6f,
            0.068f, 0.133f, 0.781f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

/** The photo at [url], or the logo while there are no photos. */
@Composable
fun Artwork(url: String?, modifier: Modifier = Modifier, cornerRadius: Int = 24) {
    Box(modifier = modifier) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(cornerRadius.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
        ) {
            Icon(
                painterResource(R.drawable.ic_logo),
                contentDescription = null,
                tint = Color.Unspecified,
                modifier = Modifier.fillMaxSize(0.4f).alpha(0.4f)
            )
            Crossfade(targetState = url, animationSpec = tween(240)) { shownUrl ->
                if (shownUrl != null) {
                    AsyncImage(
                        model = shownUrl,
                        contentDescription = stringResource(R.string.artwork_description),
                        contentScale = ContentScale.Crop,
                        alignment = cropTowardTop,
                        colorFilter = warmTone,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
