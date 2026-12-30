package no.oterbust.ekko.backup

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import kotlin.time.Duration.Companion.days
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BackupScheduleTest {
    private lateinit var workManager: WorkManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
    }

    private fun scheduled(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(BACKUP_WORK_NAME).get()

    @Test
    fun `a backup is scheduled daily, when there is a network`() {
        scheduleBackups(workManager)

        val work = scheduled().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(1.days.inWholeMilliseconds, work.periodicityInfo?.repeatIntervalMillis)
    }

    @Test
    fun `launching again keeps one schedule`() {
        scheduleBackups(workManager)
        val first = scheduled().single().id

        scheduleBackups(workManager)

        assertEquals(listOf(first), scheduled().map { it.id })
    }
}
