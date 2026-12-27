package no.oterbust.ekko.debug

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.launch
import no.oterbust.ekko.data.db.EkkoDatabase

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DebugEntryPoint {
    fun database(): EkkoDatabase
}

/** Fake listening history, so that the lanes have something to work with before slice 10. */
@Composable
fun DebugActions() {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    TextButton(
        onClick = {
            val database =
                EntryPointAccessors.fromApplication(context, DebugEntryPoint::class.java).database()
            scope.launch { seedHistory(database) }
        }
    ) {
        Text("debug: fyll inn historikk")
    }
}
