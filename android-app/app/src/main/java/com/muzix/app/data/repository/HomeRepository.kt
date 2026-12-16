package com.muzix.app.data.repository

import com.muzix.app.data.db.LikeDao
import com.muzix.app.data.db.ListeningEventDao
import com.muzix.app.data.db.ListeningEventEntity
import com.muzix.app.data.db.TrackDao
import com.muzix.app.data.db.TrackEntity
import com.muzix.app.data.youtube.YoutubeFacade
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ranking.CandidateGenerator
import com.muzix.app.ranking.CoOccurrenceIndex
import com.muzix.app.ranking.DiversityReranker
import com.muzix.app.ranking.HistoryRanker
import com.muzix.app.ranking.OnlineRanker
import com.muzix.app.ranking.RankedItem
import com.muzix.app.ranking.SessionModel
import com.muzix.app.ranking.TrackStats
import com.muzix.app.ranking.recencyWeight
import kotlin.math.exp
import kotlinx.coroutines.CancellationException

/** One Home carousel: a title, an optional explanation of why it is there, and its tracks. */
data class HomeSection(
    val title: String,
    val reason: String? = null,
    val items: List<YoutubeItem>,
)

/**
 * Builds the six Home carousels from what this device knows: listening history, likes,
 * the local catalog and YouTube seeds. Rows come out in display order with empty ones
 * dropped, so a cold install gets an empty Home instead of blank shelves.
 *
 * This is the single-user recommender the spec describes: no collaborative signal,
 * just history, co-occurrence inside the sessions actually played, and YouTube's
 * related videos.
 */
class HomeRepository(
    private val youtube: YoutubeFacade,
    private val trackDao: TrackDao,
    private val listeningDao: ListeningEventDao,
    private val likeDao: LikeDao,
    private val history: HistoryRanker = HistoryRanker(),
    private val ranker: OnlineRanker = OnlineRanker(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val diversity = DiversityReranker()

    suspend fun sections(): List<HomeSection> {
        val timestamp = now()
        val events = listeningDao.getAll() // oldest first
        val tracks = trackDao.getAll()
            .filter { it.durationMs in MIN_HOME_TRACK_MS..MAX_HOME_TRACK_MS }
            .associateBy { it.videoId }
        val likes = likeDao.getAll() // newest first
        val stats = statsOf(events, tracks, likes.map { it.videoId }.toSet())
        val played = stats.keys
        val co = coOccurrenceOf(events)
        val session = sessionModelOf(events)
        val transitions = transitionsInto(events, session)
        val liked = likes.map { it.videoId }.toSet()
        val share = channelShare(stats)
        trainRanker(stats, co, transitions, liked, timestamp)
        val generator = CandidateGenerator(history, co)

        val sections = mutableListOf<HomeSection>()
        val claimed = HashSet<String>()

        fun add(title: String, reason: String?, items: List<YoutubeItem>, unique: Boolean = true) {
            val fresh = items.asSequence()
                .distinctBy { it.videoId }
                .filter { !unique || it.videoId !in claimed }
                .take(SECTION_LIMIT)
                .toList()
            if (fresh.isEmpty()) return
            // MMR + channel cap: a carousel should not be one artist repeated.
            val diverse = diversity.rerank(
                fresh.mapIndexed { position, item -> RankedItem(item, (fresh.size - position).toDouble()) },
                SECTION_LIMIT,
            )
            claimed += diverse.map { it.videoId }
            sections += HomeSection(title, reason, diverse)
        }

        // 1. Continue listening: started but not finished, most recent first.
        add(
            title = CONTINUE_LISTENING,
            reason = null,
            items = events.asReversed()
                .filter { it.completionRatio() < CONTINUE_RATIO }
                .mapNotNull { tracks[it.videoId]?.toYoutubeItem() },
        )

        // 2. For you: around the strongest seed, blending YouTube related with co-occurrence.
        val seedId = stats.values.maxByOrNull { history.score(it, timestamp) }?.videoId
        if (seedId != null) {
            val candidates = relatedOrEmpty(seedId) +
                co.neighbors(seedId, CO_NEIGHBOURS).mapNotNull { tracks[it.first]?.toYoutubeItem() } +
                session.nextProbabilities(seedId, timestamp, CO_NEIGHBOURS)
                    .mapNotNull { tracks[it.first]?.toYoutubeItem() }
            // The learned ranker orders what the generator retrieved.
            val ranked = generator.rank(candidates, stats, setOf(seedId), timestamp)
                .sortedByDescending {
                    ranker.score(featuresOf(it.videoId, stats, co, transitions, liked, share, timestamp))
                }
            add(
                title = FOR_YOU,
                reason = tracks[seedId]?.let { "Because you played ${it.title}" },
                items = ranked,
            )
        }

        // 3. New for you: related to the newest track we know but have never played.
        val unplayedSeed = tracks.values
            .filter { it.videoId !in played }
            .maxByOrNull { it.lastSeenAt }
        if (unplayedSeed != null) {
            add(
                title = NEW_FOR_YOU,
                reason = "New from ${unplayedSeed.channel}",
                items = relatedOrEmpty(unplayedSeed.videoId)
                    .filter { it.videoId != unplayedSeed.videoId && it.videoId !in played },
            )
        }

        // 4. Because you liked X: more from the newest liked track.
        val newestLike = likes.firstOrNull()
        if (newestLike != null) {
            val liked = tracks[newestLike.videoId]
            add(
                title = liked?.let { "Because you liked ${it.title}" } ?: "Because you liked",
                reason = liked?.let { "More from ${it.channel}" },
                items = relatedOrEmpty(newestLike.videoId),
            )
        }

        // 5. Top picks: the local ranker over everything we have heard.
        add(
            title = TOP_PICKS,
            reason = null,
            items = tracks.values
                .filter { it.videoId in stats }
                .map { it to ranker.score(featuresOf(it.videoId, stats, co, transitions, liked, share, timestamp)) }
                .sortedWith(
                    compareByDescending<Pair<TrackEntity, Double>> { it.second }
                        .thenByDescending { it.first.lastSeenAt },
                )
                .map { it.first.toYoutubeItem() },
        )

        // 6. Recently played: mirrors history on purpose, so it is not filtered by `claimed`.
        add(
            title = RECENTLY_PLAYED,
            reason = null,
            items = events.asReversed().mapNotNull { tracks[it.videoId]?.toYoutubeItem() },
            unique = false,
        )

        return sections
    }

    /**
     * One failed extraction hides one row, never the whole screen; the other
     * sections still build from local data.
     */
    private suspend fun relatedOrEmpty(videoId: String): List<YoutubeItem> = try {
        youtube.related(videoId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        emptyList()
    }

    /** Per-track aggregates from the raw event log, the likes and the catalog. */
    private fun statsOf(
        events: List<ListeningEventEntity>,
        tracks: Map<String, TrackEntity>,
        liked: Set<String>,
    ): Map<String, TrackStats> {
        val repeats = HashMap<String, Int>()
        for (session in sessions(events)) {
            session.zipWithNext().forEach { (a, b) ->
                if (a.videoId == b.videoId) repeats.merge(b.videoId, 1, Int::plus)
            }
        }
        return events.groupBy { it.videoId }.mapValues { (videoId, rows) ->
            TrackStats(
                videoId = videoId,
                plays = rows.size,
                completions = rows.count { it.terminal.isComplete() },
                skips = rows.count { it.terminal.isSkip() },
                repeats = repeats[videoId] ?: 0,
                liked = videoId in liked,
                lastPlayedAt = rows.maxOf { it.startedAt },
                channelId = tracks[videoId]?.channelId.orEmpty(),
            )
        }
    }

    /**
     * Rebuilds the pair index from the event log on every Home load.
     * ponytail: O(events), fine for one user; persist the pairs in Room if a long
     * history ever makes this noticeable.
     */
    private fun coOccurrenceOf(events: List<ListeningEventEntity>): CoOccurrenceIndex {
        val co = CoOccurrenceIndex()
        for (session in sessions(events)) {
            co.record(session.map { it.videoId }, session.map { it.completionRatio() }.average())
        }
        return co
    }

    /** Splits the log into listening sessions: a gap longer than [SESSION_GAP_MS] starts a new one. */    private fun sessions(events: List<ListeningEventEntity>): List<List<ListeningEventEntity>> {
        val result = mutableListOf<List<ListeningEventEntity>>()
        var current = mutableListOf<ListeningEventEntity>()
        for (event in events) {
            val previous = current.lastOrNull()
            if (previous != null && event.startedAt - previous.startedAt > SESSION_GAP_MS) {
                result += current
                current = mutableListOf()
            }
            current += event
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun sessionModelOf(events: List<ListeningEventEntity>): SessionModel {
        val model = SessionModel()
        for (session in sessions(events)) {
            val ratio = session.map { it.completionRatio() }.average().takeIf { !it.isNaN() } ?: 0.0
            model.observe(session.map { it.videoId }, ratio, session.last().startedAt)
        }
        return model
    }

    /** Strongest observed transition into each track, from the last touch of each session. */
    private fun transitionsInto(
        events: List<ListeningEventEntity>,
        session: SessionModel,
    ): Map<String, Double> {
        val result = mutableMapOf<String, Double>()
        for (entries in sessions(events)) {
            val at = entries.last().startedAt
            entries.zipWithNext().forEach { (a, b) ->
                val probability = session.probability(a.videoId, b.videoId, at)
                result[b.videoId] = maxOf(result[b.videoId] ?: 0.0, probability)
            }
        }
        return result
    }

    private fun channelShare(stats: Map<String, TrackStats>): Map<String, Double> {
        val plays = stats.values
            .groupBy { it.channelId }
            .mapValues { (_, rows) -> rows.sumOf { it.plays }.toDouble() }
        val total = plays.values.sum().takeIf { it > 0.0 } ?: 1.0
        return plays.mapValues { it.value / total }
    }

    /** Feature order must match [RankFeature]'s declaration order. */
    private fun featuresOf(
        videoId: String,
        stats: Map<String, TrackStats>,
        co: CoOccurrenceIndex,
        transitions: Map<String, Double>,
        liked: Set<String>,
        channelShare: Map<String, Double>,
        timestamp: Long,
    ): DoubleArray {
        val track = stats[videoId]
        val historyScore = track?.let { history.score(it, timestamp) } ?: 0.0
        return doubleArrayOf(
            1.0 - exp(-historyScore),
            co.neighbors(videoId, 1).firstOrNull()?.second ?: 0.0,
            transitions[videoId] ?: 0.0,
            track?.channelId?.let { channelShare[it] } ?: 0.0,
            if (track == null) 1.0 else 1.0 / (1.0 + track.plays),
            if (track == null || track.lastPlayedAt <= 0) 0.0 else recencyWeight(timestamp - track.lastPlayedAt),
            if (videoId in liked) 1.0 else 0.0,
        )
    }

    /** A few SGD epochs over the local history; the weights are persisted by the caller. */
    private fun trainRanker(
        stats: Map<String, TrackStats>,
        co: CoOccurrenceIndex,
        transitions: Map<String, Double>,
        liked: Set<String>,
        timestamp: Long,
    ) {
        if (stats.isEmpty()) return
        val share = channelShare(stats)
        repeat(TRAIN_EPOCHS) {
            for ((videoId, track) in stats) {
                val features = featuresOf(videoId, stats, co, transitions, liked, share, timestamp)
                val reward = when {
                    track.liked -> 1.0
                    track.plays == 0 -> 0.0
                    else -> (track.completions.toDouble() / track.plays).coerceIn(0.0, 1.0)
                }
                ranker.update(features, reward)
            }
        }
    }

    private companion object {
        const val TRAIN_EPOCHS = 3
        // Home only surfaces things that look like songs, even if an older search cached junk.
        const val MIN_HOME_TRACK_MS = 30_000L
        const val MAX_HOME_TRACK_MS = 3L * 60 * 60 * 1000
        const val SECTION_LIMIT = 12
        const val CONTINUE_RATIO = 0.9
        const val CO_NEIGHBOURS = 10
        const val SESSION_GAP_MS = 30 * 60 * 1000L
        const val CONTINUE_LISTENING = "Continue listening"
        const val FOR_YOU = "For you"
        const val NEW_FOR_YOU = "New for you"
        const val TOP_PICKS = "Top picks"
        const val RECENTLY_PLAYED = "Recently played"
    }
}
