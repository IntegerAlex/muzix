# Muzix Android: YouTube-backed, cache-first, fully local Kotlin + Compose app

Date: 2026-12-15
Status: Draft for approval
Supersedes: the earlier drafts of the same date (API-backed, then local-library)

## Intent and why

Muzix's frontend today is an Expo/React Native app (`web/muzix`) that talks to a FastAPI backend. The owner wants an Android-native app in Kotlin with Jetpack Compose, fully local at runtime: no API, no login or registration, a name-only profile, no share links. The music itself comes entirely from YouTube: catalog, search, discovery, home and recommendations. Everything the app fetches is cached, indexed and hashed on device, and playback is cache-first.

Development experience is explicitly not a goal. The code is written, read and executed by an agent; only the shipped APK is used by the human. Distribution is source on GitHub, sideloaded onto a personal arm64 device, not the Play Store. iOS and web are dropped: Jetpack Compose is an Android UI toolkit.

The backend is no longer a runtime dependency. Deleting it from the repo is a separate request; this design leaves `backend/` untouched.

## Goals

- A self-contained Android music app where YouTube is the only content source: search, mixes, home sections, playback and discovery.
- Cache-first playback: every track played is downloaded once to local storage, hashed, indexed in Room, and played from disk thereafter. Network is used to fetch new tracks and re-check availability, not to stream repeatedly.
- Explicit downloads that are pinned and never evicted, plus an automatic LRU cache.
- A local ranker over the user's own history (completion, skips, repeats, likes, recency, artist affinity) to order discovery, alongside YouTube mixes.
- No auth. A name-only profile stored on device.
- No sharing: no share-link generation, no share landing page, no share buttons.
- Kotlin + Jetpack Compose, dark glass design ported token for token from `design.md`.
- YouTube extraction via a Java extractor (NewPipeExtractor). No embedded Python.
- Release APK substantially smaller than the 67 MB universal baseline. Measured target: **≤ 20 MB for an arm64-v8a release APK**.

## Non-goals

- iOS and web targets.
- Any backend call at runtime. `backend/` is not modified by this work.
- Login, registration, JWT, user accounts, YouTube account sign-in, subscriptions.
- Share links or share landing pages.
- Sentry or any crash telemetry upload.
- Play Store publishing, AAB delivery, production signing.
- On-device ALS or any model claiming Spotify-level recommendations. With one user there is no collaborative signal to learn from.
- DRM, content locking, or license expiry. There is no key server, so there is nothing to lock.
- A literal "10X" claim. Size and responsiveness improve; that number is not promised.

## Anti-goals

The migration fails even if it builds if any of these happen:

- The cache is corrupted or a partially written file is ever played as a valid track.
- Playlists, likes or history can be lost by a migration, a reinstall or a crash mid-write.
- Listening history double-counts or under-counts tracks, which corrupts analytics and ranking.
- Background playback, media notification, headphone-unplug pause, or queue persistence regress.
- A kept screen or flow silently disappears (playlist editing, lyrics, downloads, search).
- The release APK ends up larger than the React Native one.
- The app crashes in the background-playback path on a real arm64 device.

## Constraints

- No backend contract. Network is used only for YouTube (extraction, thumbnails) and nothing else.
- Visual language: dark-only, glass-forward, accent `#1DB954`, tokens from `design.md`.
- Distribution: GitHub source, sideloaded APK. No Play Store policies apply. Note that downloading YouTube audio conflicts with YouTube's terms; the owner has already accepted that risk for a personal build.
- Repository conventions: `AGENTS.md` applies; no build artifacts committed; commits only when explicitly requested.
- License: repo is AGPL-3.0. NewPipeExtractor is GPL-3.0; GPL-3.0 code may be combined into an AGPL-3.0 work, the combined result under AGPL-3.0. Attribution stays in `COPYRIGHT.md`.

## Decisions made by the owner

- Kotlin + Jetpack Compose, Android only.
- Fully local at runtime: no API, no login/register, name only, no share.
- YouTube is the only content source, for catalog, recommendations and home.
- Cache everything, index it, hash it; verify when online, play from cache.
- No ALS; YouTube recommendations are enough.
- A Java/Kotlin extractor instead of embedded Python.

## Decisions made by the builder (check these)

- **Project location:** standalone Gradle project at `android-app/`; `web/muzix` is untouched until parity and its deletion is a separate request.
- **Catalog:** YouTube only. Search results, related/mix entries and playlist entries are stored as tracks keyed by video id. No MediaStore scan, no folder import. The channel is the artist; a YouTube playlist or upload collection is the album.
- **Playback core:** Media3 `ExoPlayer` + `MediaSessionService` is the single source of truth for playback, queue and lock-screen controls. App-only state (likes, recent, autoplay, sleep timer) lives in a `PlayerRepository`.
- **Extractor:** NewPipeExtractor (`YouTubeService`), no Python fallback. On failure (bot check, age gate, unavailable), surface the error and skip.
- **Cache-first policy:** described below. Default cap 2 GB, pinned downloads exempt, LRU eviction among unpinned entries.
- **Ranking:** a layered local ranker: history score, item-to-item co-occurrence from listening sequences, and content similarity. No ALS.
- **Storage:** Room for tracks, playlists, likes, listening events and the audio cache index; DataStore for profile name and preferences; no encrypted storage since there are no secrets.
- **HTTP:** OkHttp + kotlinx.serialization where raw HTTP is needed (thumbnails); extraction goes through NewPipeExtractor.
- **Images:** Coil. **Navigation:** Navigation Compose with `muzix://` deep links. **DI:** Hilt.
- **SDK levels:** minSdk 26, targetSdk 36 (builder may adjust with a reason).
- **Weather and mood grid:** dropped. The Home screen is YouTube content only, which also removes the location permission.
- **Sentry:** dropped.

## Architecture

Single `app` module, package-per-concern.

```
android-app/app/src/main/java/com/muzix/app/
├── MainActivity.kt              // single activity, Compose, deep links, splash
├── MuzixApplication.kt          // Hilt, notification channel
├── di/                          // Hilt modules (Room, DataStore, Media3, extractor)
├── data/
│   ├── db/                      // Room: tracks, playlists, likes, listening_events, audio_cache,
│   │                            //       search_history
│   ├── prefs/                   // DataStore: profile name, autoplay, volume, cache cap, recent searches
│   ├── youtube/                 // Extractor facade: search, resolveAudioUrl, related, playlist
│   └── repository/              // MusicRepository, HomeRepository, AnalyticsRepository, ProfileRepository
├── playback/
│   ├── MusicService.kt          // MediaSessionService + notification
│   ├── PlayerRepository.kt      // queue/shuffle/repeat/sleep/autoplay, likes, recent
│   ├── AudioResolver.kt         // cache hit → YouTube extraction → cache write
│   ├── AudioCache.kt            // files dir + hash + Room index + LRU eviction
│   ├── PrefetchWorker.kt        // WorkManager prefetch of upcoming queue
│   ├── ListeningRecorder.kt     // accrual, terminal event, session rows (local)
│   └── DownloadWorker.kt        // WorkManager for pinned downloads
├── ranking/                     // HistoryRanker, CoOccurrenceIndex, CandidateGenerator, SearchRanker
└── ui/
    ├── theme/                   // colors, type, spacing, radius, glass surface (design.md)
    ├── components/              // Artwork, GlassCard, SongRow, Skeleton, Toast, MiniPlayer
    ├── navigation/              // NavHost, routes, bottom bar / wide rail
    └── screens/                 // one package per screen + ViewModel
```

Layer flow: Compose screen → ViewModel (`StateFlow<UiState>`) → Repository → Room / Media3 / NewPipeExtractor.

## Cache-first playback

This is the core of the app, and it replaces `PlayerBridge` plus `audioCache`.

- **`audio_cache` row:** `video_id` (unique), `file_path`, `bytes`, `sha256`, `duration_ms`, `pinned`, `last_played_at`, `play_count`, `fetched_at`, `stream_expires_hint`.
- **Resolve:** if a row exists and the file passes its hash check, play it. Otherwise extract the best audio stream URL, download to a temp file, compute SHA-256, atomically rename into the cache directory, then insert the row. Concurrent resolves for the same video share one `Deferred`.
- **Never play a partial file:** writes go to `.part`, and a row is inserted only after the rename succeeds.
- **Verification:** the local hash is the integrity check. When online, a best-effort re-resolve can detect removed or region-blocked videos and mark them stale; cached tracks still play offline. There is no DRM and no key server, so nothing can be "locked" as Spotify's are.
- **Prefetch:** `PrefetchWorker` downloads the next tracks in the queue (default 3) on unmetered or any network, per preference.
- **Eviction:** when the cache exceeds the cap (default 2 GB), evict unpinned rows by `last_played_at` (LRU), never the currently playing track or the next few queued. Pinned downloads are exempt and only removed explicitly from the Downloads screen.
- **Player integration:** the queue is `MediaItem`s pointing at cached files. A track that cannot be resolved is skipped with a toast, and the queue continues.
- **Playback:** `MusicService : MediaSessionService` owns the `ExoPlayer`, publishes a `MediaSession`, shows the media notification with the current actions, and pauses on headphone unplug via the audio-becoming-noisy callback.
- **Listening history:** `ListeningRecorder` accrues listened milliseconds from position deltas, clamps to duration, emits exactly one terminal `complete` or `skip` per track, and writes session rows to Room in batches. It survives process death. There is no network flush.

## Ranking, Home and Search

The goal is a Home screen and a recommender that feel like a mainstream music app, built only from data one device can observe. There is no collaborative signal from other users, so the design uses three honest signals instead: the user's own history, co-occurrence inside the sequences they actually play, and content similarity.

- **`HistoryRanker`:** scores a track as a weighted sum of completion rate, repeat count, skip penalty, like, recency decay and channel affinity. Weights live in one constants file.
- **`CoOccurrenceIndex`:** counts item-to-item pairs within a listening session (tracks played near each other, weighted by completion), giving "people who played this next played that" from one person's behavior. Rebuilt incrementally from `listening_events`, stored in Room.
- **`CandidateGenerator`:** gathers candidates from (a) YouTube related/mix for seed tracks, (b) co-occurrence neighbors, (c) same channel or same YouTube playlist, (d) liked-track neighbors. Each candidate is scored as `history + co-occurrence + content similarity - novelty penalty`, de-duplicated by video id, and capped per channel so one artist cannot fill the screen.
- **Explanations:** sections carry a reason ("Because you liked X", "More from Y") so recommendations are understandable rather than magic.

**Home sections**, in order: Continue listening, For you (mix from the strongest seed), New for you (related videos from seeds that have never been played), Because you liked X / More from Y, Top picks (local score), Recently played. Pull-to-refresh re-queries YouTube and recomputes.

**Search:** one field, two sources queried in parallel. Local matches (Room FTS over cached and seen tracks) render immediately; YouTube results merge in as they arrive, de-duplicated by video id. `SearchRanker` orders merged results by title match strength, channel match, then history boost. Suggestions come from recent searches plus local titles. Filters: tracks, playlists, channels. Each result offers play, queue and download.

**Queue continuation:** YouTube related/mix seeded by the current video id, falling back to a search on "{title} {channel}".

**Cold start:** YouTube search for the genres on the Browse screen and for whatever the user types.

The ceiling is stated plainly: this cannot match Spotify's recommendations, which learn from millions of listeners. It can be coherent, explainable and personalized to this one user, which is what a local app can honestly achieve.

## Screen mapping

| React Native | Compose destination | Notes |
|---|---|---|
| `app/_layout.tsx` | `MainActivity` + `MuzixApp` | Startup init (cache index load, player restore, extractor prep) inside a timeout race; global MiniPlayer/NowPlaying host; no auth gate |
| `(tabs)/_layout.tsx` | `HomeNavHost` + `NavigationBar`/`NavigationRail` | Four tabs; rail on wide; detail routes |
| `(tabs)/index.tsx` | `HomeScreen` | Greeting, Continue listening, For you, New for you, Because you liked, Top picks, Recently played. Weather/mood grid removed |
| `(tabs)/search.tsx` | `SearchScreen` | Merged local + YouTube search, ranked, suggestions, filters, recent searches, play/queue/download |
| `(tabs)/library.tsx` | `LibraryScreen` | Local playlists, liked, downloads, history; create-playlist dialog |
| `(tabs)/profile.tsx` | `ProfileScreen` | Editable name, local stats, top songs, likes, downloads and cache size. No sign out |
| `(tabs)/album/[id].tsx` | `AlbumScreen` | A YouTube playlist/upload collection; songs, shuffle, play |
| `(tabs)/artist/[id].tsx` | `ArtistScreen` | A YouTube channel; popular tracks from history, playlist grid |
| `(tabs)/playlist/[id].tsx` | `PlaylistScreen` | Play, edit (rename/reorder/remove), delete, add songs, per-song menu |
| `browse.tsx` | `BrowseScreen` | Genre cards become YouTube search seeds |
| `+not-found.tsx` | `NotFoundScreen` | |
| `login.tsx`, `register.tsx` | — | Removed: no accounts |
| `share/[token].tsx` | — | Removed: no sharing |
| `+html.tsx` | — | Web-only, dropped |

Components: `Artwork` → Coil `AsyncImage` with gradient placeholder and crossfade; `GlassCard` → `Modifier.glassSurface()` (translucent surface, blur on API 31+, solid fallback); `NowPlaying` → modal bottom sheet with drag-to-dismiss; `MiniPlayer` → persistent bottom bar; `QueuePanel` → sheet with reorderable `LazyColumn`; `LyricsPanel` → LRC parser + synchronized list; `Toast` → custom snackbar host; `AnimatedBackdrop` → animated gradient orbs honoring reduced motion.

## Local data model

Room tables:

- `tracks` (video_id PK, title, channel, channel_id, duration_ms, thumbnail_url, first_seen_at, last_seen_at).
- `playlists`, `playlist_tracks`.
- `likes` (video_id, timestamp).
- `listening_events` (video_id, started_at, played_ms, duration_ms, terminal `complete`/`skip`, source).
- `audio_cache` (as above).
- `search_history` (query, timestamp; max 8 shown).

Preferences in DataStore: profile name, autoplay, volume, cache cap, prefetch on cellular, last tab.

## Design system

Port `design.md` verbatim into `ui/theme`: color tokens (`BG`, `SURFACE`, `SURFACE_ELEVATED`, `SURFACE_ICON`, text colors, `ACCENT`, `DANGER`, `BORDER`, glass tints, input colors), spacing and radius scales, type patterns, and `GlassCard` variants (elevated default, glass with translucent overlay). System font, dark-only, no light mode.

## Size and performance plan

- Release: R8 full mode, `shrinkResources`, ABI splits with `arm64-v8a` only (universal APK for debug), pruned resource configurations.
- Dependencies only as needed: Media3, Room, DataStore, Coil, OkHttp, kotlinx.serialization, Hilt, NewPipeExtractor. No embedded Python, no QuickJS, no Hermes, no Sentry.
- Baseline profile for cold start.
- ProGuard keeps for Media3, NewPipeExtractor, Room, kotlinx.serialization.
- Measurement: compare the `unzip -v` breakdown of the old and new release APKs and record both numbers in the migration PR description. Success is the ≤ 20 MB target; the size claim is only made from the measured artifact.
- Responsiveness: instant track starts from cache, Compose `LazyColumn`/`LazyVerticalGrid` with stable keys, Coil memory/disk cache, no main-thread I/O, `collectAsStateWithLifecycle`.

## Permissions

`INTERNET`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `WAKE_LOCK`. No media read, no location.

## Testing

Minimal but load-bearing, per repo conventions:

- Unit: queue/shuffle/repeat transitions; sleep timer; listening accrual and terminal-event clamping; cache hash verification (corrupt file is rejected); LRU eviction (pinned rows survive); ranker score ordering; co-occurrence counting and channel cap; search merge de-duplication and ordering; audio resolver tier order; LRC parser.
- Room DAO tests for playlists, listening events and the cache index.
- A Compose UI smoke test for navigation and the NowPlaying sheet.
- Device checks run on the attached device: Xiaomi 25028PC03I, Android 15 (SDK 35), arm64-v8a, via adb. Checklist: background playback, notification controls, headphone unplug, YouTube search/extract, prefetch, cache eviction, pinned download, offline playback of cached tracks, lyrics, playlist editing, deep link.

## Migration order

1. Scaffold Gradle project, theme, navigation shell, Hilt, Room, DataStore.
2. Extractor facade (search, resolve, related) + cache-first resolver + cache index; Search screen.
3. Playback service, queue, MiniPlayer/NowPlaying, QueuePanel, LyricsPanel.
4. Playlist editing, likes, pinned downloads, prefetch and eviction.
5. Listening recorder + local analytics + ranker (Profile/Home).
6. Album/Artist/Browse mapping to YouTube playlists and channels; deep links.
7. Parity checklist against the inventory, release build, size measurement, then retire `web/muzix` (separate request).

## What is left to the builder

Compose component decomposition, exact dependency versions, icon mapping from Hugeicons to Material icons or vector assets, the LRC parser port, the exact glass implementation per API level, ranker weight tuning, and the parity checklist itself.

## Open questions

1. Album and artist screens: YouTube has playlists and channels, not albums. Mapping them as above is my call; the alternative is dropping those two screens.
