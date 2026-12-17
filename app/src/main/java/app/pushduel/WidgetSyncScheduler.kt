package app.pushduel

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import java.util.concurrent.TimeUnit

object WidgetSyncScheduler {
    private const val JOB_ID = 1001

    fun schedule(context: Context) {
        val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
        if (scheduler.getPendingJob(JOB_ID) != null) return
        val info = JobInfo.Builder(
            JOB_ID,
            ComponentName(context, WidgetSyncJobService::class.java)
        )
            .setPeriodic(TimeUnit.MINUTES.toMillis(15))
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPersisted(true)
            .build()
        try {
            scheduler.schedule(info)
        } catch (e: Exception) {
            // widget will still update whenever the app is open
        }
    }
}
