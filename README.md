<p align="center">
  <img src="logo.png" alt="Muzix" width="120" />
</p>

<h1 align="center">Muzix</h1>

<p align="center">
  <img src="https://img.shields.io/badge/Kotlin-7F52FF?style=flat&logo=kotlin&logoColor=white" alt="Kotlin" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-4285F4?style=flat&logo=jetpackcompose&logoColor=white" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Media3-000000?style=flat&logo=android&logoColor=white" alt="Media3" />
  <img src="https://img.shields.io/badge/Room-003B57?style=flat&logo=sqlite&logoColor=white" alt="Room" />
  <img src="https://img.shields.io/badge/Hilt-1A73E8?style=flat&logo=google&logoColor=white" alt="Hilt" />
  <img src="https://img.shields.io/badge/NewPipeExtractor-FF0000?style=flat&logo=youtube&logoColor=white" alt="NewPipeExtractor" />
  <img src="https://img.shields.io/badge/Android_8%2B-3DDC84?style=flat&logo=android&logoColor=white" alt="Android" />
</p>

<p align="center">
  Local-first music player for Android, backed by YouTube. No account, no server, no tracking.
</p>

---

## What it is

Muzix is an Android-only music app written in Kotlin with Jetpack Compose. YouTube is the only
content source, via [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor): search,
related tracks and playlists all come from YouTube, and there is no login.

Everything else happens on the device:

- **Local library.** Tracks, playlists, likes, listening history and analytics live in Room;
  preferences live in DataStore. There is no backend and no account.
- **Cache-first playback.** Every track played is downloaded once, hashed with SHA-256, indexed
  and played from disk. A file that fails its hash check is discarded and re-fetched. Pinned
  downloads are never evicted; the rest is LRU under a 2 GB cap.
- **Native player.** Media3 `ExoPlayer` inside a `MediaSessionService` gives background playback,
  lock-screen controls and headphone-unplug pause.
- **Adaptive Home.** A local ranker blends listening history, session transitions, item
  co-occurrence and YouTube related tracks. Its weights are learned from your own completion,
  skip and like signals and persisted across launches.
- **No sharing, no telemetry.** Nothing leaves the device except the YouTube requests needed to
  find and fetch music.

## Screens

Home · Search · Browse · Library · Profile · Playlist · Album · Artist · Now Playing · Queue · Lyrics

## Repository layout

```
muzix/
├── android-app/      # Kotlin + Jetpack Compose Android client
├── algorithms/       # legacy algorithm docs for the removed clients
├── design.md         # Design system spec (dark-first, glass-forward)
├── docs/             # Migration design, implementation plan, research notes
├── README.md
└── LICENSE
```

> The FastAPI backend and the Expo / React Native client were removed from the repository. They
> still exist in the git history.

## Requirements

- JDK 17
- Android SDK with platform 37 and build-tools 36
- An Android 8.0+ (API 26) device or emulator
- `adb` for installing on a device

## Build and test

```bash
cd android-app

./gradlew :app:assembleDebug        # debug APK
./gradlew :app:testDebugUnitTest    # unit tests
./gradlew :app:assembleRelease      # minified, arm64-only release APK

adb install -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
```

The release build enables R8 full mode, resource shrinking and an arm64-v8a split, which brings the
APK to roughly 3 MB.

## Permissions

| Permission | Why |
|---|---|
| `INTERNET` | YouTube search, extraction and thumbnails |
| `POST_NOTIFICATIONS` | Media notification controls |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Background playback |
| `WAKE_LOCK` | Keeping audio alive while the screen is off |

No storage, location or contacts permissions are requested.

## How playback works

1. A track is resolved from the cache, or extracted from YouTube and downloaded to a `.part` file
   with range-resume on retry.
2. The finished file is hashed, atomically renamed into the cache and indexed in Room.
3. Media3 plays the local file. The next three queue entries are prefetched, one download at a time.
4. Completion and skip events are recorded locally and feed the Home ranker.

Live streams are rejected: they have no end and would download forever.

## Documentation

- [`design.md`](design.md): visual design system
- [`docs/superpowers/specs/2026-12-15-kotlin-compose-migration-design.md`](docs/superpowers/specs/2026-12-15-kotlin-compose-migration-design.md): migration and product design
- [`docs/superpowers/plans/2026-12-15-muzix-android-kotlin.md`](docs/superpowers/plans/2026-12-15-muzix-android-kotlin.md): implementation plan
- [`docs/superpowers/research/2026-12-15-recommendation-research.md`](docs/superpowers/research/2026-12-15-recommendation-research.md): recommendation research

## Legal

Muzix is not affiliated with YouTube. Downloading audio from YouTube may violate its Terms of
Service; this project is distributed as source for personal use, not through an app store.

---

<p align="center">
  <strong>Designed and developed by <a href="https://www.akshatkotpalliwar.in/">Akshat Kotpalliwar</a></strong><br />
  Copyright © 2026 Akshat Kotpalliwar. All rights reserved. Licensed under the <a href="LICENSE">AGPL-3.0</a>.
</p>
