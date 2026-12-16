# Muzix Android (Kotlin + Compose) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking. Subagents write code only in their owned paths; the coordinator runs Gradle.

**Goal:** Build an Android-only Kotlin + Jetpack Compose music app that uses YouTube as its only content source, caches every played track locally with hash verification, ranks discovery from local history and co-occurrence, and needs no backend, no account and no sharing.

**Architecture:** Single `app` module at `android-app/`, package `com.muzix.app`. Media3 `MediaSessionService` owns playback; Room owns tracks, playlists, likes, listening events and the audio-cache index; DataStore owns preferences. NewPipeExtractor is the only content source. Compose screens talk to ViewModels, ViewModels to repositories.

**Tech Stack:** Kotlin, Jetpack Compose (Material3), Navigation Compose, Hilt, Room, DataStore, Media3 (ExoPlayer + MediaSession), Coil, OkHttp, kotlinx.serialization, NewPipeExtractor, WorkManager, JUnit.

**Spec:** `docs/superpowers/specs/2026-12-15-kotlin-compose-migration-design.md`

## Global Constraints

- Android only; no iOS, no web code.
- Package `com.muzix.app`; project root `android-app/`.
- minSdk 26; targetSdk 36; device under test is Android 15 (SDK 35), arm64-v8a.
- No backend calls, no auth, no share, no ALS, no Sentry, no embedded Python.
- YouTube is the only content source, via NewPipeExtractor.
- Cache cap 2 GB default; pinned downloads exempt from eviction.
- Dark-only design from `design.md`; accent `#1DB954`.
- Do not commit unless the owner asks. Leave changes in the working tree.
- Do not commit build outputs, `local.properties`, keystores or `.gradle/`.
- Subagents never edit shared build files (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `AndroidManifest.xml`) outside their assigned task, and never run Gradle concurrently.

## Review Focus

- A truncated or hash-mismatched cache file is played as audio: expected, it is rejected and re-fetched.
- YouTube stream URL has expired or extraction fails mid-download: expected, `.part` is deleted, no cache row, queue skips with a message.
- Storage fills up: expected, LRU evicts unpinned rows but never the current or next tracks.
- Process death while playing: expected, queue and listening events are restored, one terminal event per track.
- Notification permission denied: expected, playback and the service still work, no crash.
- Offline: expected, cached tracks play, uncached ones are skipped with a message.

---

## Phase 0: Scaffold (sequential, blocks everything)

### Task 0.1: Gradle project that assembles

**Files:** Create `android-app/settings.gradle.kts`, `android-app/build.gradle.kts`, `android-app/gradle/libs.versions.toml`, `android-app/app/build.gradle.kts`, `android-app/app/src/main/AndroidManifest.xml`, `android-app/gradle.properties`, `android-app/local.properties` (SDK dir, gitignored), Gradle wrapper.

- [ ] Use the cached Gradle 9.7.1 distribution (`~/.gradle/wrapper/dists/gradle-9.7.1-bin`); copy the wrapper from `web/muzix/android` and point `distributionUrl` at 9.7.1.
- [ ] Pick AGP + Kotlin + Compose compiler versions compatible with Gradle 9.7.1 and the installed SDK (`~/Android/Sdk/platforms/android-37.0`, build-tools 36.0.0). If AGP rejects compileSdk 37, install platform 36 with `sdkmanager` (network is available) instead of downgrading tools.
- [ ] Dependencies: Compose BOM, Material3, Navigation Compose, Hilt + KSP, Room + KSP, DataStore, Media3 (exoplayer, session, ui), Coil Compose, OkHttp, kotlinx.serialization, NewPipeExtractor, WorkManager, JUnit + Robolectric (unit tests only).
- [ ] `./gradlew :app:assembleDebug` passes.
- [ ] `adb install -r app/build/outputs/apk/debug/app-debug.apk` succeeds on the attached Xiaomi.

### Task 0.2: Theme and design tokens

**Files:** `ui/theme/Color.kt`, `Type.kt`, `Spacing.kt`, `Theme.kt`, `GlassSurface.kt`.

- [ ] Port every token from `design.md` (backgrounds, text, accent, danger, border, glass tints, input colors, spacing 4..32, radius 8..24, type patterns).
- [ ] `MuzixTheme` is dark-only; `Modifier.glassSurface()` is translucent with blur on API 31+ and a solid fallback below.
- [ ] A Compose preview compiles.

### Task 0.3: Database and preferences

**Files:** `data/db/Entities.kt`, `Daos.kt`, `MuzixDatabase.kt`, `data/prefs/UserPreferences.kt`, `di/DatabaseModule.kt`.

Interfaces (produced):
```kotlin
@Entity(tableName = "tracks") data class TrackEntity(
  @PrimaryKey val videoId: String, val title: String, val channel: String,
  val channelId: String, val durationMs: Long, val thumbnailUrl: String,
  val firstSeenAt: Long, val lastSeenAt: Long)
@Entity(tableName = "audio_cache") data class AudioCacheEntity(
  @PrimaryKey val videoId: String, val filePath: String, val bytes: Long,
  val sha256: String, val durationMs: Long, val pinned: Boolean,
  val lastPlayedAt: Long, val playCount: Int, val fetchedAt: Long)
@Entity(tableName = "listening_events") data class ListeningEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0, val videoId: String,
  val startedAt: Long, val playedMs: Long, val durationMs: Long,
  val terminal: String, val source: String)
```
- [ ] Also `PlaylistEntity`, `PlaylistTrackEntity`, `LikeEntity`, `SearchHistoryEntity`.
- [ ] DAOs expose `Flow` reads and suspend writes. Preferences: profile name, autoplay, volume, cache cap, prefetch on cellular, last tab.
- [ ] Room schema export is off; a DAO test passes.

### Task 0.4: Navigation shell and app entry

**Files:** `MainActivity.kt`, `MuzixApplication.kt`, `ui/navigation/Routes.kt`, `MuzixNavHost.kt`, `ui/screens/stubs/Stubs.kt`, `di/AppModule.kt`.

- [ ] Four tabs (Home, Search, Library, Profile) plus `nowPlaying`, `playlist/{id}`, `album/{id}`, `artist/{id}`, `browse`, `notFound`; `muzix://` deep links.
- [ ] Stub screens compile and the app launches on the device without crashing.

---

## Phase 1: Parallel workstreams

These run concurrently only after Task 0.1 assembles. Each owns disjoint paths.

### Workstream A: YouTube extractor facade

**Owner paths:** `extractor/`, `data/youtube/`, `test/.../extractor/`.
```kotlin
data class YoutubeItem(val videoId: String, val title: String, val channel: String,
  val channelId: String, val durationMs: Long, val thumbnailUrl: String)
data class AudioStream(val url: String, val mimeType: String, val durationMs: Long)
interface YoutubeFacade {
  suspend fun search(query: String, kind: SearchKind = SearchKind.TRACKS): List<YoutubeItem>
  suspend fun resolveAudio(videoId: String): AudioStream
  suspend fun related(videoId: String, limit: Int = 25): List<YoutubeItem>
  suspend fun playlist(playlistId: String): List<YoutubeItem>
}
```
- [ ] NewPipeExtractor implementation on `Dispatchers.IO`; map `YouTubeService` search, stream, related and playlist results.
- [ ] Errors become a typed `ExtractionException(kind: BOT_CHECK | AGE_GATE | UNAVAILABLE | NETWORK, cause)`.
- [ ] Pure mapping functions unit-tested with fixture data; no network in tests.

### Workstream B: Cache-first audio pipeline

**Owner paths:** `playback/AudioCache.kt`, `AudioResolver.kt`, `PrefetchWorker.kt`, `DownloadWorker.kt`.
```kotlin
class AudioCache(private val dao: AudioCacheDao, private val dir: File) {
  suspend fun get(videoId: String): File?              // verifies SHA-256
  suspend fun put(videoId: String, temp: File, durationMs: Long): File  // atomic rename + row
  suspend fun setPinned(videoId: String, pinned: Boolean)
  suspend fun evictIfNeeded(capBytes: Long, protected: Set<String>)
  fun totalBytes(): Flow<Long>
}
class AudioResolver(private val cache: AudioCache, private val youtube: YoutubeFacade) {
  suspend fun resolve(videoId: String): File             // deduped via Deferred map
}
```
- [ ] Downloads go to `<videoId>.part`, are hashed, then atomically renamed; a failed or expired URL leaves no row.
- [ ] Concurrent resolves for one id share one `Deferred`.
- [ ] LRU eviction never removes pinned rows or the `protected` set.
- [ ] `PrefetchWorker` fetches the next 3 queue ids; `DownloadWorker` fetches pinned ids. Both use a `CoroutineWorker` with network constraint.
- [ ] Unit tests: corrupt file rejection, atomic put, LRU, dedupe.

### Workstream C: Ranking and search ordering

**Owner paths:** `ranking/`, `test/.../ranking/`.
```kotlin
class HistoryRanker { fun score(stats: TrackStats): Double }
class CoOccurrenceIndex {
  fun record(session: List<String>)                    // consecutive pairs, weighted by completion
  fun neighbors(videoId: String, limit: Int): List<Pair<String, Double>>
}
class CandidateGenerator(history: HistoryRanker, co: CoOccurrenceIndex) {
  fun rank(candidates: List<YoutubeItem>, played: Set<String>): List<YoutubeItem> // per-channel cap 2, novelty penalty
}
class SearchRanker { fun order(query: String, local: List<YoutubeItem>, remote: List<YoutubeItem>): List<YoutubeItem> }
```
- [ ] Weights in one `RankingWeights` object with comments.
- [ ] Unit tests: completion/skip/repeat ordering, co-occurrence counting, channel cap, merge de-duplication by video id.

### Workstream D: Player core

**Owner paths:** `playback/MusicService.kt`, `PlayerRepository.kt`, `ListeningRecorder.kt`, `di/PlaybackModule.kt`.

- [ ] `MediaSessionService` with ExoPlayer, notification controls, audio-becoming-noisy pause, media button receiver.
- [ ] `PlayerRepository` exposes `StateFlow<PlayerState>` (current, queue, index, playing, shuffle, repeat, sleep timer, likes, recent) and actions (play, next, previous, addToQueue, playNext, reorder, remove, clear, toggleShuffle, toggleRepeat, setSleepTimer).
- [ ] Queue persists as `MediaItem` ids in DataStore; restored on start and reconciled with Room.
- [ ] `ListeningRecorder` accrues position deltas, clamps to duration, emits exactly one terminal `complete`/`skip`, writes session rows in batches, and survives process death.
- [ ] Unit tests for queue transitions, shuffle rebuild, repeat one, sleep timer, terminal-event clamping.

### Workstream E: Shared UI components and player sheets

**Owner paths:** `ui/components/`, `ui/screens/nowplaying/`, `queue/`, `lyrics/`.

- [ ] `Artwork`, `GlassCard`, `SongRow`, `Skeleton`, `Toast` host, `MiniPlayer`, `NowPlaying` sheet, `QueuePanel` (reorderable), `LyricsPanel` (LRC parser with plain-text fallback, active-line highlight, tap-to-seek), `AnimatedBackdrop`.
- [ ] The LRC parser is a pure function with unit tests (`[mm:ss.xx]`, multiple timestamps per line, plain text distribution).
- [ ] Screens use only `PlayerRepository` and ViewModels, never ExoPlayer directly.

### Workstream F: Content screens

**Owner paths:** `ui/screens/home/`, `search/`, `library/`, `profile/`, `playlist/`, `album/`, `artist/`, `browse/`, `notfound/`, `ui/navigation/`.

- [ ] Home: Continue listening, For you, New for you, Because you liked X, Top picks, Recently played, pull-to-refresh.
- [ ] Search: one field, local + YouTube merged, suggestions, filters, recent searches, play/queue/download.
- [ ] Library: playlists, liked, downloads, history; create-playlist dialog.
- [ ] Profile: editable name, stats, top songs, likes, downloads and cache size, clear cache.
- [ ] Playlist: play, rename, reorder, remove, delete, add songs.
- [ ] Album = YouTube playlist/upload collection; Artist = YouTube channel; Browse genre cards seed YouTube search.
- [ ] Each screen has loading, empty and error states.

### Workstream G: Repositories and analytics queries

**Owner paths:** `data/repository/`, `data/db/` query additions, `test/.../repository/`.

- [ ] `MusicRepository`: youtube search/related/playlist results upserted into `tracks`, cache-aware.
- [ ] `HomeRepository`: builds the six Home sections from `CandidateGenerator` + `CoOccurrenceIndex` + YouTube seeds.
- [ ] `AnalyticsRepository`: totals, top songs, recent activity, skip rate, completion rate, discovery, channel affinity from `listening_events`.
- [ ] `ProfileRepository`: name from DataStore, cache size from `AudioCache`.
- [ ] Unit tests with an in-memory Room database.

---

## Phase 2: Integration and verification (sequential)

### Task 2.1: Merge and build

- [ ] `./gradlew :app:assembleDebug` passes with all workstreams merged; fix interface mismatches.
- [ ] `./gradlew :app:testDebugUnitTest` passes.
- [ ] Wire real implementations into the navigation graph; remove stubs.

### Task 2.2: Device verification

Run on the attached Xiaomi 25028PC03I (Android 15, arm64-v8a):
- [ ] Launch, import nothing, search YouTube, play a track; confirm it downloads once and replays from cache with the network off.
- [ ] Background playback and notification controls; headphone unplug pauses.
- [ ] Prefetch fills the next 3; pinned download survives eviction; cache size matches the files.
- [ ] Process kill while playing: queue and history restored.
- [ ] Playlist create/edit/reorder/delete; likes; Home sections populate from history.
- [ ] `adb logcat` shows no crash for 10 minutes of mixed use.

### Task 2.3: Release size check

- [ ] `./gradlew :app:assembleRelease` with R8 full mode, resource shrinking and arm64-only splits.
- [ ] Record the APK size and the `unzip -v` breakdown; success is ≤ 20 MB for the arm64 APK.
- [ ] Compare against the existing 67 MB RN APK and put both numbers in the final report.
