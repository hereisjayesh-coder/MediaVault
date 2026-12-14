# MediaVault

MediaVault is a local-first Android app for choosing, downloading, organizing, and playing media you have permission to save. No account or ads are required.

## Install on Android

1. On your Android phone, open the [v0.2.1 signed preview](https://github.com/hereisjayesh-coder/MediaVault/releases/tag/v0.2.1).
2. Under **Assets**, download **MediaVault-v0.2.1.apk** and open the downloaded file. Do not choose the source-code ZIP.
3. If Android asks, allow APK installation from the app that opened the file, install MediaVault, then turn that permission off again. Keep Play Protect enabled.

Requires **Android 8.0+** and a 64-bit ARM or x86_64 Android system. If Android says the APK is incompatible, do not force the install. The v0.2.1 package and signing certificate match the prior release and its build number is higher, but the in-place upgrade has not been device-tested for this build. If an existing installation will not update, do not uninstall it just to force the upgrade.

## Use MediaVault

- **Downloads:** Paste a link you have permission to save, or share it to MediaVault. Tap **Analyze Link**, choose **Video** or **Audio only**, pick an offered quality and any available audio language, then tap **Download**. Completed items appear in **Library**. Links and available formats depend on the source.
- **WhatsApp Status:** Open **WhatsApp Status → Connect WhatsApp** and approve only the status folder in Android. Browse **Photos** or **Videos**, then open an item to **Save** a copy or **Share** through Android. It works offline with statuses WhatsApp already cached, and doesn't upload them. Android may not show the folder on every phone.
- **Update:** Open **Settings → Updates → Check for updates** to see the installed version, then choose **Open GitHub Releases**. The app does not silently check, download or install an update.

Downloads and remote previews need an internet connection and contact the relevant sites. MediaVault has no account, app-operated backend or analytics SDK. Android may back up eligible app data. The local Status Saver folder grant is read-only and can be revoked with **Disconnect**. See [Privacy](PRIVACY.md), [Terms](TERMS.md), and [third-party notices](THIRD-PARTY-NOTICES.md).

## What's new in v0.2.1

- **Easier WhatsApp Status setup:** Connect WhatsApp asks Android to start in the on-device status folder. Android still needs your confirmation, and some phones ignore or hide the suggested location. There is no broad file permission.
- **Better on smaller screens:** Status Saver help, tabs and thumbnails share one scroll; actions can wrap at large text sizes. App controls stay clear of Android's system bars and keyboard, and the download bar no longer covers Home content.

- **Extractor update:** bundles [yt-dlp 2026.12.12](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12). Its [upstream list](https://github.com/yt-dlp/yt-dlp/blob/2026.12.12/supportedsites.md) has 1,735 entries and includes several link types or aliases for some services. These are not 1,735 verified sites. Links can break or be restricted, and YouTube formats that need an external JavaScript runtime may be unavailable.

### Also available in this preview

- **Audio only:** choose the actual formats the source returns, with bitrate, codec, container and language. No upscaling or MP3 conversion.
- **Playback:** compact landscape controls, labeled audio tracks and subtitle controls. Individual videos can request authored VTT/SRT captions; online caption retrieval is not yet device-verified.
- **WhatsApp Status Saver:** connect an Android folder explicitly, browse local Photos and Videos, and preview, save a copy, or open Android's Share chooser. It doesn't sign in to WhatsApp, read messages, or bypass Android's storage restrictions.
- **Reliability and updates:** improved Wi-Fi queue waiting and source-format error messages, and a Settings dialog showing the installed version with a link to official GitHub releases.

| Connect Status Saver | Preview, save or share | Switch audio tracks |
| :---: | :---: | :---: |
| <img src="docs/images/status-connect-0.2.1.png" width="240" alt="Status Saver folder connection screen"> | <img src="docs/images/status-preview-0.2.1.png" width="240" alt="Preview of a synthetic checkerboard with Save and Share controls"> | <img src="docs/images/player-tracks-0.2.1.png" width="240" alt="English, Hindi and Tamil tracks in the generated test clip"> |

Screenshots show the same UI in the Pixel 7a test build, using generated media, not personal WhatsApp content. Both compact/large-text and safe-inset UI regressions passed on that Pixel; this does not guarantee every Android screen or device. See [what was tested](docs/FEATURE_CHECKPOINT.md), [Status Saver privacy and verification](docs/STATUS_SAVER.md), and the [changelog](CHANGELOG.md). Live Instagram support, low-memory performance, and compatibility with every source are not verified.

## Product goals

- Analyze and download media from a broad range of sources through a modular
  extraction engine, without the app being tightly coupled to any specific extractor
  implementation.
- Give users real control over mobile-data usage: per-download limits, a daily budget,
  actual transferred-byte tracking, and smart quality recommendations that respect the
  remaining budget.
- Provide a genuine local media library and built-in player (multi-audio, subtitles,
  playback resume, PiP) — not just a downloader.
- Support magnet links and `.torrent` files through a dedicated torrent engine.
- Stay local-first: no ads, no required accounts, no unnecessary server infrastructure.

## Architecture

MediaVault follows Clean Architecture / MVVM, split into Gradle modules so the app and
UI layers can only depend on stable interfaces, not concrete backends:

```
app                     Compose UI, navigation, Hilt wiring, screens, view models
core/model              Pure Kotlin data models shared across modules (no Android deps)
core/common             Cross-cutting utilities (dispatcher provider, result types)
core/domain             The engine interfaces described below (pure Kotlin)
core/database           Room database, entities, DAOs
core/extractor-ytdlp    ExtractorEngine implementation: yt-dlp via Chaquopy
```

Backend implementations live in their own modules that implement the interfaces in
`core/domain` — the UI never references a backend (yt-dlp, and eventually FFmpeg and
libtorrent) directly; it only ever depends on `core/domain`.

### Core engine interfaces

| Interface | Responsibility | Backend |
|---|---|---|
| [`ExtractorEngine`](core/domain/src/main/java/com/mediavault/core/domain/extractor/ExtractorEngine.kt) | Analyze a source URL into metadata, formats, and tracks; drive extraction-based downloads | **Implemented** — `YtDlpExtractorEngine` and `InstaloaderExtractorEngine` (Instagram), composed behind `CompositeExtractorEngine`, both analysis and download |
| [`DownloadEngine`](core/domain/src/main/java/com/mediavault/core/domain/download/DownloadEngine.kt) | Queue, transfer, pause/resume/cancel/retry downloads | **Implemented** — `MediaVaultDownloadEngine`, including multi-audio-track split downloads remuxed via FFmpegKit |
| [`TorrentEngine`](core/domain/src/main/java/com/mediavault/core/domain/torrent/TorrentEngine.kt) | Magnet/`.torrent` handling, metadata, file selection, progress | Not implemented — planned libtorrent |
| [`NetworkPolicyManager`](core/domain/src/main/java/com/mediavault/core/domain/network/NetworkPolicyManager.kt) | Wi-Fi/mobile decisions, daily budget, quality recommendation | **Implemented** |
| [`UpdateManager`](core/domain/src/main/java/com/mediavault/core/domain/update/UpdateManager.kt) | GitHub release/version checks | Not implemented — Settings' "Check for updates" currently just opens the GitHub Releases page in the browser |
| [`PlayerEngine`](core/domain/src/main/java/com/mediavault/core/domain/player/PlayerEngine.kt) | Playback control surface for the UI | **Implemented** — `Media3PlayerEngine` (multi-audio, subtitles, Picture-in-Picture, gesture controls) |

Media processing (remux/mux via FFmpegKit, `-c copy` only — MediaVault never
transcodes) is implemented behind `MediaProcessor`/`FFmpegMediaProcessor` in `app`.

### Why yt-dlp runs via Chaquopy, not a prebuilt wrapper

yt-dlp is a Python project. The common way to run it on Android is
`youtubedl-android`, a ready-made Kotlin wrapper around a bundled yt-dlp binary — but
that wrapper is GPLv3-licensed, and combining it into MediaVault would effectively force
the whole project to relicense under the GPL to be distributed. Instead, MediaVault
embeds a Python interpreter via [Chaquopy](https://chaquo.com/chaquopy/) (MIT-licensed
as of v12.0.1) and `pip install`s yt-dlp (Unlicense) directly, keeping every dependency
on the extraction path permissively licensed. The tradeoff is that MediaVault owns a
small Kotlin↔Python bridge itself (`core/extractor-ytdlp/src/main/python/`) instead of
using an off-the-shelf Kotlin API. See
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) for details.

Why this matters: the app version, the extraction-engine version, and the
media-processing version can evolve independently — upgrading yt-dlp or FFmpeg should
never require an app release, and an app release should never be blocked on a backend
upgrade.

## Technology

- **Language:** Kotlin
- **UI:** Jetpack Compose, Material 3
- **Architecture:** MVVM / Clean Architecture, modular Gradle project
- **Async:** Kotlin Coroutines + Flow
- **Persistence:** Room
- **DI:** Hilt
- **Playback:** Media3
- **Extraction:** yt-dlp, embedded via Chaquopy (see above)
- **Images:** Coil (thumbnail loading)
- **Storage:** app-private storage (`getExternalFilesDir()`) by default for new
  downloads — nothing is written to shared/public storage without the user explicitly
  choosing to Export or Share a file via the Storage Access Framework

See [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md) for the full list of dependencies
and their licenses, including planned integrations (libtorrent) that are not yet part
of the codebase.

## Setup

This project assumes an existing Android Studio + Android SDK + JDK setup — open the
repository root in Android Studio and let Gradle sync, or build from the command line:

```
./gradlew build
./gradlew test
```

No project-specific SDK components beyond a standard Android Studio install are
required at this stage.

## Project limitations

Being upfront about the current state:

- No torrent backend is implemented — `TorrentEngine` has no concrete implementation
  yet; magnet/`.torrent` support remains a product goal, not a shipped feature.
- `UpdateManager` has no concrete implementation — Settings' "Check for updates" opens
  the GitHub Releases page in the browser rather than querying an API in-app.
- Some known upstream source-extraction gaps exist and are documented, not hidden — see
  CHANGELOG.md/PROJECT_MASTER.md's per-source compatibility notes (e.g. TikTok video
  extraction is currently broken upstream in the pinned yt-dlp version; Vimeo video
  requires login on yt-dlp's default API client).
- There is no Compose UI test suite; test coverage is JVM unit tests across all
  modules plus targeted on-device verification for UI/device-specific behavior (see
  PROJECT_MASTER.md's decision log for what's been verified live and how).
- Signing credentials are intentionally outside this repository. A fresh checkout builds
  an unsigned release unless a local signing configuration is supplied. See GitHub
  Releases for the APKs actually published.

## User responsibility

MediaVault is a tool, not a source of content. You are responsible for ensuring you
have the right to access, download, store, and use any content you retrieve with it.
MediaVault does not implement DRM circumvention and is not intended for copyright
infringement. See [TERMS.md](TERMS.md).

## Privacy

MediaVault is local-first: no ads, no required accounts, no analytics SDKs as of this
writing. See [PRIVACY.md](PRIVACY.md) for the full, honestly-maintained policy.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for architecture rules, commit conventions, and
how to get set up.

## License

MediaVault's own source code is licensed under the [MIT License](LICENSE). It depends
on and will bundle third-party open-source components under their own licenses — see
[THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
