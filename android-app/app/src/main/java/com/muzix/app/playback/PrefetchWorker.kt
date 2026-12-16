package com.muzix.app.playback

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.WorkerParameters
import java.io.File

/**
 * What WorkManager cannot inject: workers are created reflectively with only a Context and
 * WorkerParameters, so the app graph assigns these once at startup.
 */
object AudioWorkerDependencies {
    @Volatile var resolver: AudioResolver? = null
    @Volatile var cache: AudioCache? = null
}

/** Downloads the next few queue entries in the background so playback starts from disk. */
class PrefetchWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val resolver = AudioWorkerDependencies.resolver ?: return Result.failure()
        val ids = inputData.getNullableStringArray(KEY_VIDEO_IDS)?.filterNotNull()
            ?: return Result.success()
        prefetch(ids, resolver::resolve)
        return Result.success()
    }

    companion object {
        const val KEY_VIDEO_IDS = "video_ids"
        const val MAX_PREFETCH = 3
        val CONSTRAINTS: Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}

/** Resolves at most [limit] distinct ids, skipping any that fail to download. */
internal suspend fun prefetch(
    ids: List<String>,
    resolve: suspend (String) -> File,
    limit: Int = PrefetchWorker.MAX_PREFETCH,
) {
    ids.filter { it.isNotBlank() }.distinct().take(limit).forEach { id ->
        runCatching { resolve(id) }
    }
}
