package no.oterbust.ekko.debug

import android.content.ComponentName
import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.db.EkkoDatabase
import no.oterbust.ekko.model.SleepSetting
import no.oterbust.ekko.playback.PlaybackService
import no.oterbust.ekko.playback.SleepTimer

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DebugEntryPoint {
    fun database(): EkkoDatabase

    fun sleepTimer(): SleepTimer
}

/** Far enough back to hear the whole fade. */
private val beforeEnd = 40.seconds

/** Shortcuts to states that take long to reach by hand. */
@Composable
fun DebugActions() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val app = remember {
        EntryPointAccessors.fromApplication(context, DebugEntryPoint::class.java)
    }
    val controller = rememberMediaController(context)

    // Fake listening history, so that the lanes have something to work with before slice 10.
    TextButton(onClick = { scope.launch { seedHistory(app.database()) } }) {
        Text("debug: fyll inn historikk")
    }
    TextButton(onClick = { controller()?.seekNearEnd() }) {
        Text("debug: spol til 40 s før slutt")
    }
    TextButton(onClick = { app.sleepTimer().set(SleepSetting.Minutes(1.minutes)) }) {
        Text("debug: søvntimer 1 min")
    }
}

/** Returns a lookup that gives null until the controller has connected. */
@Composable
private fun rememberMediaController(context: Context): () -> MediaController? {
    val future = remember {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        MediaController.Builder(context, token).buildAsync()
    }
    DisposableEffect(future) {
        onDispose { MediaController.releaseFuture(future) }
    }
    return { if (future.isDone) future.get() else null }
}

private fun MediaController.seekNearEnd() {
    if (duration == C.TIME_UNSET) return
    seekTo(maxOf(0, duration - beforeEnd.inWholeMilliseconds))
}
