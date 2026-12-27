package dev.djabari.growingexpensetracker.transfer

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.AndroidEntryPoint
import dev.djabari.growingexpensetracker.AppScope
import dev.djabari.growingexpensetracker.Upkeep
import dev.djabari.growingexpensetracker.data.RepeatEvery
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The automatic backup into the user's own Google Drive: the same files by the same rules as in a folder on the phone, see
 * [AutoBackup]. There is no server of this app in between.
 */
class CloudBackup(stored: SharedPreferences, private val drive: Drive) {
    private val files = AutoBackup(stored, drive)

    /** Its folder is the email address of the Drive. */
    val state: StateFlow<AutoBackup.State> get() = files.state

    /** After the user allowed it. Returns why it isn't on. */
    suspend fun turnOn(): BackupProblem? = when (val account = drive.account()) {
        is Answer.Good -> null.also { files.useFolder(account.value) }
        is Answer.Bad -> account.why
    }

    suspend fun startNew(every: RepeatEvery) = files.startNew(every)

    /** What is in the Drive stays there. */
    suspend fun turnOff() = files.turnOff()

    suspend fun save(csv: String, today: LocalDate): BackupProblem? = files.save(csv, today)

    /** Also those of other phones, and also while the backup is off. */
    suspend fun list(): Answer<List<DriveFile>> = drive.files()
    suspend fun read(file: DriveFile): Answer<ByteArray> = drive.read(file.id)

    companion object {
        const val STORE = "cloud_backup"
    }
}

/** Uploads what changed as soon as there is a connection, also after the app was closed. */
@AndroidEntryPoint
class UploadService : JobService() {
    @Inject lateinit var upkeep: Upkeep
    @Inject @AppScope lateinit var scope: CoroutineScope
    private val running = ConcurrentHashMap<Int, Job>()

    override fun onStartJob(parameters: JobParameters): Boolean {
        running[parameters.jobId] = scope.launch {
            // Android waits longer each time.
            val again = upkeep.saveToCloud() == BackupProblem.LATER
            jobFinished(parameters, again)
        }
        return true
    }

    /** The connection is gone, or Android needs the phone for something else. */
    override fun onStopJob(parameters: JobParameters): Boolean {
        running.remove(parameters.jobId)?.cancel()
        return true
    }

    companion object {
        private const val ID = 1
        private const val WAIT = 5_000L

        /** Replaces an earlier one that hasn't started, so several changes in a row become one upload. */
        fun schedule(context: Context) {
            val job = JobInfo.Builder(ID, ComponentName(context, UploadService::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(WAIT).setPersisted(true).build()
            context.getSystemService(JobScheduler::class.java).schedule(job)
        }

        fun cancel(context: Context) = context.getSystemService(JobScheduler::class.java).cancel(ID)
    }
}
