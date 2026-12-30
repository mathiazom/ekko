package no.oterbust.ekko

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import no.oterbust.ekko.backup.scheduleBackups

// WorkManager numbers its jobs from this range. The default starts at 0 and could collide with
// other users of JobScheduler, such as the download service's PlatformScheduler.
private val workManagerJobIds = 10_000..20_000

@HiltAndroidApp
class EkkoApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    // Lets workers have Hilt dependencies. The manifest turns off the default initializer.
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .setJobSchedulerJobIdRange(workManagerJobIds.first, workManagerJobIds.last)
            .build()

    override fun onCreate() {
        super.onCreate()
        scheduleBackups(WorkManager.getInstance(this))
    }
}
