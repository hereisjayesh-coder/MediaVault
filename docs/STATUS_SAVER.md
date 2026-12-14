# WhatsApp Status: local, explicit access

## Flow
Home has one WhatsApp Status card. It opens a separate Photos/Videos thumbnail grid. Tap an item for preview, then use the large Save or Share buttons. Connect WhatsApp asks Android's folder picker to open directly at the expected on-device .Statuses folder. If Android opens it, confirm with **Use this folder**. Android controls whether the hint is honored and whether the folder is visible. The exact read permission is remembered until Disconnect. No account sign-in or message access. Status functionality adds no network requests and works offline with files already on the phone; an independently selected cloud document provider may need its own connection, so Connect should target the on-device WhatsApp folder. It does not fetch unviewed remote statuses.

## Privacy and storage
- Only the explicitly chosen folder's first 200 immediate entries are enumerated, on this screen's load or user Refresh. The starter location is only a picker hint, not a filesystem read or permission grant. No recursive/background scan, broad storage permission or access-control workaround.
- Connect accepts only an external-storage document tree whose decoded ID exactly matches a known WhatsApp or WhatsApp Business .Statuses path. Broader trees and other providers are rejected before a persisted read grant is taken. Existing recognized connections remain valid; any previous broader connection must be disconnected and is not loaded. Its URI is saved in private `status_connection` preferences, excluded from cloud backup and device transfer. Disconnect releases that exact read grant, verifies it is gone, and removes the saved connection record. Revoked grants lead to reconnect guidance, not hidden retries.
- Android/provider restrictions can hide `.Statuses` or ignore the starter URI. Cancel if the picker opens elsewhere. Help offers WhatsApp Business and alternate folder layouts; if none work, choose one sender-shared media file instead. The folder may not exist until WhatsApp has cached a viewed status. Single-file picks are not remembered.
- MediaVault may retain local settings, downloads/history and thumbnail/cache data. This feature adds no uploads, ads, telemetry or remote collection. Android may back up other eligible app data according to device settings; it is not a claim that nothing is stored.
- Share opens native ACTION_SEND chooser with only the selected document URI and temporary read flag/ClipData. No tree/root URI, write grant or automatic recipient/send. The receiving app controls any later upload/sharing. Preview closes before handoff.

## Limits and reliability
- JPG, PNG, GIF, WEBP, MP4 and WEBM. Save requires nonempty content, up to 50 MB; actual streaming bytes and basic file signature are checked. Fixed 32 KiB copy buffer on IO.
- A cancelled provider operation must finish before another starts. Blocking provider/native calls may not stop immediately. Cancellation during final gallery publication can still leave a completed copy; the UI says so.
- Android10+: new scoped pending MediaStore output, published only after copy; failures before commit roll back only that exact new app-created output. No source/existing gallery file is changed.
- Android8–9: user-selected Save As, no legacy broad permission. A failed save may leave a partial new destination, and Gallery visibility depends on provider.
- Grid is lazy, image target 240px, video thumbnail extraction limited to two concurrent operations at 240x180 on API27+; API26 shows a video icon. Preview targets 720px images and pauses video on background/close. Unknown-size items are not decoded for preview. Provider metadata can be false; copy byte cap is not a decoder-input sandbox, and hostile-provider/real2GB tests remain release gates.
- Selection is in-memory only, while the deliberately connected folder read grant persists. Saved gallery copies and shares survive Disconnect.

## Updates
Settings displays BuildConfig's installed version/build and first shows a version-review dialog when Check for updates is tapped. Only its Open GitHub Releases button opens the official page. No automatic check, download, installation or invented latest-version result. The browser needs connectivity to load that page.

## Verification
Previous checkpoint `f344d13`: 343 app +91 domain JVM tests passed; debug built. Its Home layout was checked on Pixel7a/Android17; [historical screenshot](HOME_VISUAL_VERIFICATION.md) is not evidence for this redesigned screen. Current redesign/debug source: offline debug build succeeded; 349 app + 91 domain = 440 JVM tests passed, zero failures/errors/skips. This includes tab rules, official update URL, cross-screen cancellation serialization and synthetic fixture-ID rejection. Synthetic redesigned-screen/preview/save/share/video-remux device verification is recorded below; user-consented folder connection/reopening verification is recorded below; revocation testing remains pending.

Required synthetic device tests: connect/reopen/disconnect/revoked grant, file fallback, Photos/Videos filtering, preview rotation/background, Save, Share chooser cancel (no send), empty/oversized/unavailable media, disk full, blocked-provider cancel, process death, API28 Save As, screen-reader labels/font scaling. Do not browse personal WhatsApp/gallery data for QA. No2GB claim or all-platform guarantee.

Instagram public-post/Reel adapters already exist (yt-dlp, anonymous Instaloader fallback); live success is not verified. Authentication/private/DRM restrictions are not bypassed; public visibility is not permission.

## References
- [Android Storage Access Framework: initial folder hint and exact user-selected access](https://developer.android.com/training/data-storage/shared/documents-files)
- [AOSP external-storage provider: authority and root:path document IDs](https://android.googlesource.com/platform/frameworks/base/+/6d035f15d5c8c67d97a4d5b6ed44f8cca0772e1f/packages/ExternalStorageProvider/src/com/android/externalstorage/ExternalStorageProvider.java). This format is provider-specific, so the initial location remains a hint.
- [Android all-files access: broad access including Android/media, not used here](https://developer.android.com/training/data-storage/manage-all-files)
- [Independent StatusSaver example: initial folder hint and Android confirmation](https://github.com/ridhozahrann/StatusSaver). MediaVault uses its own code.
- [Android shared-media storage](https://developer.android.com/training/data-storage/shared/media)
- [yt-dlp extractor availability warning](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md)

## Debug-only synthetic device QA entry
The verified debug build contains `StatusSaverQaActivity` protected by `android.permission.DUMP`, and a **non-exported** read-only private content provider. It supplies the document-query URI contract to the real StatusSaverScreen and StatusSaverViewModel, without becoming a system-wide document provider. Production pickers/flow are unchanged; release has neither component.

Controlled commands (root tester only):
```
adb shell am start -n com.mediavault.app.debug/com.mediavault.app.qa.StatusSaverQaActivity --es fixture png
adb shell am start -n com.mediavault.app.debug/com.mediavault.app.qa.StatusSaverQaActivity --es fixture mp4
adb shell am start -n com.mediavault.app.debug/com.mediavault.app.qa.StatusSaverQaActivity --es fixture folder
```
Only these fixed enum values are accepted. No caller paths/URIs. The PNG is an app-generated 96x96 blue/yellow checkerboard. MP4 is a silent remux of the existing generated 14-second QA asset's H.264 track, with fixed sample/memory/output limits. Runtime uses only a fixed app-owned synthetic cache directory, no storage enumeration. Generation failure is surfaced rather than faking success; PNG can be tested separately if the device's Matroska extractor cannot remux the video.

Tap Preview, close it, then Save to Gallery. This exercises the real picker-result handler, selection, preview and MediaStore copy path, but **not the Android system picker itself**. Gallery save uses the normal unique `Status_<UUID>` filename; only generated source content is used. No existing gallery/media query or deletion is needed for this test. The provider rejects all writes and unknown IDs. It is non-exported; temporary exact-document read sharing is allowed only after the user taps Share. This synthetic provider does not exercise a real persistable system-folder grant. Fixtures/cache/copies are not deleted automatically. A successful UI message means the real MediaStore insert/stream-copy/publish calls completed; visual Gallery enumeration is intentionally outside this test.

## Pixel 7a / Android 17 synthetic device verification
Verified against `46a3aca`: protected QA folder returned two generated items; Photos/Videos tabs separated them; checkerboard PNG and generated MP4 previews opened; Save for each returned the real gallery-copy success message with source unchanged. Native Share chooser opened and was dismissed without selecting a recipient or sending anything. Normal Home card and Connect screen also opened correctly. No personal WhatsApp folder or existing gallery content was browsed.

![Synthetic image preview and Save/Share controls](images/status-synthetic-photo-preview.png)
![Synthetic video saved through the real MediaStore flow](images/status-synthetic-video-save.png)
![Normal one-time Connect screen](images/status-connect-screen.png)

These visually inspected crops contain only app UI/generated media, no notification icons or private data, and no PNG text/EXIF metadata chunks. Grant revocation, large-font/rotation stress, API28 export, online Instagram/captions and 2GB performance remain unverified. No latest-version result is claimed.

Final popup polish: offline tests and debug assemble passed (1m34s build). The installed-version dialog text test passed; the popup device check is recorded below. No automatic network request or latest-version claim was added.

## Responsive layout follow-up (unreleased)

The actual Status Saver keeps its header, connection/help controls, tabs, adaptive thumbnails and actions inside one lazy scrolling surface. Opening Help in a short window no longer consumes the entire grid viewport. The Save/Share and Refresh/Disconnect groups wrap on narrow screens; preview height is bounded relative to the available window. The regular app keeps content within safe drawing insets and the keyboard, while fullscreen video still fills the screen with controls inset separately. The protected QA activity shows the same Status Saver layout with generated files and no extra test header, footer or storage access.

Android reference: [Compose window insets](https://developer.android.com/develop/ui/compose/system/insets) and [safe inset setup and consumption](https://developer.android.com/develop/ui/compose/system/insets-ui). On Pixel 7a / Android 17 both Compose regression cases passed: a short 2×-font viewport scrolled past tall help to gallery/actions, and a narrow action row wrapped inside injected safe insets. The actual debug gallery also displayed generated media and scrolled to its thumbnail inside 290×190 dp at 2× font, without changing phone settings. Normal preview exposed Save, Share and Close. These checks do not establish compatibility with every screen or OEM. A separate opt-in device test opened the exact production Android picker intent and found the .Statuses breadcrumb and enabled Use this folder on the Pixel. It canceled without granting any access and did not capture or inspect status media. A user-confirmed grant had already been renewed and verified from the exact stored URI.

## Final device confirmation
On Pixel 7a / Android 17, the installed update-review dialog displayed `0.1.1-audio-test (build 2)` with Close and Open GitHub Releases. Opening the dialog did not open a browser; browser dispatch requires the deliberate second action.

A user-consented real status-folder connection was verified: reopening reused the saved permission without another picker, and Photos/Videos tabs switched correctly. No private content was opened or exported for this check; no status counts, filenames, personal screenshots or other private information are included here. This does not establish access on every Android/provider version or verify revocation.

![Verified installed-version review popup](images/update-review-popup.png)

The crop was visually reviewed and contains only app UI, no personal data or system notification icons. Its PNG has no text/EXIF metadata chunks. This final evidence update is documentation-only; the tested APK and code are unchanged.
