package com.muzix.app.playback

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Downloads pinned tracks, the ones the user asked to keep, so they survive eviction. */
class DownloadWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val resolver = AudioWorkerDependencies.resolver ?: return Result.failure()
        val cache = AudioWorkerDependencies.cache
        val ids = inputData.getNullableStringArray(KEY_VIDEO_IDS)?.filterNotNull()
            ?: cache?.pinnedIds()
            ?: return Result.failure()

        var failed = 0
        ids.filter { it.isNotBlank() }.distinct().forEach { id ->
            runCatching { resolver.resolve(id) }
                .onSuccess { cache?.setPinned(id, true) }
                .onFailure { failed++ }
        }
        return if (failed == 0) Result.success() else Result.retry()
    }

    companion object {
        const val KEY_VIDEO_IDS = "video_ids"
        val CONSTRAINTS: Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}

/**
 * Schedules keep-offline downloads: one uniquely named [DownloadWorker] per video id, with
 * the cache row pinned for exactly as long as the download is wanted.
 */
@Singleton
class DownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cache: AudioCache,
) {

    /** Pins the row (if it exists) and queues the download; a second tap keeps the first job. */
    suspend fun enqueue(videoId: String) {
        if (videoId.isBlank()) return
        cache.setPinned(videoId, true)
        WorkManager.getInstance(context).enqueueUniqueWork(
            workName(videoId),
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .setConstraints(DownloadWorker.CONSTRAINTS)
                .setInputData(workDataOf(DownloadWorker.KEY_VIDEO_IDS to arrayOf(videoId)))
                .build(),
        )
    }

    /** Unpins the row and cancels its pending or running download. */
    suspend fun cancel(videoId: String) {
        if (videoId.isBlank()) return
        cache.setPinned(videoId, false)
        WorkManager.getInstance(context).cancelUniqueWork(workName(videoId))
    }

    companion object {
        fun workName(videoId: String): String = "download-$videoId"
    }
}
