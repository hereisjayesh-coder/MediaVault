# Feature checkpoint: native media and playback

This feature branch is a tested development checkpoint, not a production release.

## What is implemented
- Native audio-only selection with actual container, codec, bitrate, size and language options; no MP3 conversion or upscaling.
- Serial queue reservation and event-driven Wi-Fi policy waiting.
- Adaptive landscape video canvas with compact controls, real language labels and subtitle controls.
- Optional authored VTT/SRT captions for individual video downloads, persisted as app-private sidecars. Exporting/sharing a video does not include its sidecar. No automatic-caption or playlist-caption claim.
- Additive Room7-to8 migration; separate debug application ID preserves the installed release.

## Verification (2026-12-13)
- 91 domain + 332 app JVM tests passed; 5 offline Python caption-helper tests passed.
- Generated Room8 table columns match the additive migration from exported Room7 schema in an in-memory SQL check. This does not replace an Android migration test.
- Pixel7a/Android17: licensed Blender-source WEBM/Opus audio and H.264+Opus video downloaded and played. Existing downloads survived debug upgrade. Synthetic14-second MKV: English/Hindi/Tamil audio choices shown, Tamil selected; Hindi subtitle visibly rendered in landscape. Compact full-canvas landscape verified.
- An offered49kbps M4A/HE-AAC format139 was rejected by the source. Listing a format is not a guarantee that a later request will succeed. No protection bypass or silent alternative download.
- External online caption-sidecar retrieval/playback has NOT been device-verified. Extractor-specific JVM suite was blocked by missing offline dependency cache, although extractor production code compiled.

## Release gates still open
No2GB-device claim. Require real64-bit2GB device/release-like measurement: cold start, peak/steady PSS, jank and repeated-cycle retention. Test rotation, duplicate enqueue, retry/cancel/resume, airplane/Wi-Fi changes, disk full, process death, foreground/notification permission denial and migration preservation. Record source, exact scenario, date and result; don't extrapolate one working clip to an entire platform.

## Public/authorized source capability matrix
| Source | Code path | Current verified scope | Boundary |
|---|---|---|---|
| YouTube | yt-dlp, native formats | Licensed Blender audio/video cases above; one M4A choice failed | No blanket availability; no DRM/login/private/restriction bypass |
| Instagram | yt-dlp plus Instaloader image fallback | Implemented, not reverified in this checkpoint | Public authorized items only; authentication walls remain unsupported |
| Facebook | yt-dlp + share-link resolution | Implemented, not reverified | No login/private access |
| Reddit | yt-dlp + single-image path, short links | Implemented, not reverified | Multi-image galleries explicitly unsupported |
| X/Twitter | yt-dlp + named host routing | Implemented, not reverified | Protected/login-gated items unsupported |
| Other extractor-recognized sites | Backend capability detection | Unverified until a lawful test succeeds | Recognition is not permission or guaranteed download support |

Only download content you own or have permission to save, where the source permits it. Public visibility alone is not a license. No cookie harvesting, account credential import, DRM circumvention or access-control bypass is implemented by this checkpoint.

## Showcase without personal screenshots
The debug-only generated QA fixture contains color/tone media and labeled multilingual tracks, not copyrighted or personal content. It is not included in release builds. No phone status-bar screenshots, private files, APKs or credentials are included in this checkpoint. See source/tests for reproducible behavior rather than marketing promises.

## Reliability checkpoint
- Confirmed Watch history reset clears only playback positions and last-watched timestamps. Downloads, local media, caption sidecars, favorites and Library rows are retained. The UI asks before applying it; this does not clear the Home recent-download list.
- Rejected source formats now identify the selected native format and offer re-analysis/another actual available choice. Format 139 availability itself is not repaired or guaranteed; no silent fallback or protection bypass.
- Home recent-download query is bounded at the database, and Home/Library/Downloads/Player hub collect UI state only while lifecycle-active.
- Reset preservation is covered by a JVM test and an exact DAO-SQL check against the exported schema. Device reset, lifecycle stress and low-RAM performance remain unverified.


## 0.2.1 release candidate: downloader compatibility

The official yt-dlp 2026.12.12 wheel was independently hashed against PyPI, and the Android package contains that exact distribution and matching catalog. Only the extractor pin changed; Instaloader and its resolved dependencies remained the same. No external JS runtime, auth cookies, access bypass or additional Android permissions were added.

Using the Blender Foundation's Creative Commons [Sintel](https://www.youtube.com/watch?v=eRsGyueVLvQ), the old 2026.8.19 and new 2026.12.12 pins each produced the same valid 7,289,284-byte WebM from native ID 250 on both the Windows bridge and Pixel 7a / Android 17. The Android parity test used the actual embedded extractor, the same canonical source and format, and only app-private test storage.

The latest Pixel build also completed a *new* run through **Home → Analyze Link → Audio only → format 250 → Download**. A read-only test matched only the new licensed test record, confirmed the exact canonical URL and format, reported Wi-Fi and Completed with no error, and measured the new app-private file at 7,289,284 bytes. An earlier Sintel attempt and the additional Creative Commons [Big Buck Bunny](https://www.youtube.com/watch?v=YE7VzlLtp-4) attempt were rejected by the source. No alternate format was quietly substituted. No successful current non-YouTube transfer was observed. Availability still varies by link and time. The successful row originally had a zero progress count despite the correct file. For completion of a single native stream, the app now backfills missing progress with the measured payload size. Unit tests cover missing progress, already larger progress, and unchanged merged-stream behavior. This is not a count of protocol overhead or a full qualification of mobile data accounting.

The Pixel 7a / Android 17 debug app analyzed the same title and showed its formats, but the source rejected ID 250 there. A separate check with Blender's Creative Commons [Big Buck Bunny](https://www.youtube.com/watch?v=YE7VzlLtp-4) also reached format selection, but that Android download failed. A mixed historical queue does not establish a fresh success for the additional Sintel 131 kbps attempt. No successful current non-YouTube transfer was observed. Do not claim improved Android download reliability until the same-link comparison is complete.

The Pixel's local synthetic fixtures continued to pass Status Saver scrolling, compact 2× font, safe insets and the actual Android picker navigation. Signed release packaging and in-place phone upgrade are separate; the latter has not been attempted.
