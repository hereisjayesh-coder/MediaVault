# Status Saver: explicit-selection MVP

## Entry point
Home > WhatsApp Status Saver. Choose **Pick folder** or **Pick file**, select one media item, preview, then explicitly save. This is a local-media copy tool, not a WhatsApp account integration. There are no ads or analytics added by this feature.

## Privacy and access
- Android's system picker supplies every input URI. No hardcoded WhatsApp path, message/account access, hidden search, recursive scan, background scan, all-files access or new storage permission.
- No persistable URI permission is requested. Selection lasts only in memory; Clear selection cancels work and forgets the displayed URIs. The OS may retain temporary picker access until app/process lifetime ends; clearing UI is not an OS permission-revocation claim.
- Folder loading checks at most 200 immediate entries and lists only declared supported media. Provider enumeration order is used; pick an individual file if it falls outside the first 200.
- Android/provider restrictions can hide or reject `.Statuses`. Do not work around those restrictions: ask the sender to share the file, then use Pick file. Visibility does not confer permission to save someone else's content.

## Copy behavior
- JPG, PNG, GIF, WEBP, MP4 and WEBM; nonempty, maximum 50 MB. Unknown metadata size is accepted only with a streaming byte cap. A lightweight signature check rejects obvious MIME/content mismatch, but is not a full media integrity/security scanner.
- Copy uses a fixed 32 KiB buffer on IO, checks cancellation each read, and never alters the source. A cancelled provider operation must finish before a new operation is admitted. Provider calls can still block until the provider returns; no unbounded in-memory media copy.
- Android 10+: a new app-owned pending MediaStore row under Pictures/MediaVault Status or Movies/MediaVault Status; publish only after copy. Failure before publication rolls back only that exact new output URI, never existing media. Publication is the commit point: a cancellation arriving during that provider call may still leave a completed gallery copy; the UI warns about this race. If provider rollback itself fails, an unpublished pending row may remain.
- Android 8–9: system Save As instead of broad legacy permission. Gallery visibility is provider-dependent. A failed export may leave a partial newly created destination; no pre-existing/source file is deleted. Android's Create Document picker does not overwrite an existing name.
- Preview is explicit, image decode requests a 720px output target, video starts paused and pauses on background/ends on dialog disposal. Preview is disabled for unknown/oversize metadata. The 50 MB streaming cap is enforced during copy, not during Coil/VideoView decoding; provider metadata can be wrong, so hostile-provider preview hardening and real low-RAM measurements remain release gates. Selection is not persisted across process death; user picks again. No automatic gallery save.

## Verification / outstanding device QA
Pure JVM tests cover MIME/size rules, actual container signatures, exact bytes, streaming cap, cancellation, empty stream, safe output names and bounded header reads. Android picker/provider/MediaStore behavior and preview remain **device-unverified** until tested using synthetic files only. No user's phone content has been accessed to implement this feature.

Required manual synthetic tests: picker cancel, denied/revoked grant, hidden status folder, >200 entries, selected JPG/MP4 preview, leave app while previewing, save success in Gallery, zero/oversized/misdeclared files, source disappears, full disk, cancel during copy, process death, API28 Save As. Confirm original bytes unchanged and no broad permission prompt. 2 GB device performance remains an open release gate.

## Instagram
Home's normal URL analysis already routes public post/Reel videos through yt-dlp and image-only/carousel fallback through anonymous Instaloader. No login/cookie import or private-account bypass. Source code existence is **not** a successful live Instagram test; not verified in this checkpoint. User needs an owned/authorized public test URL before a real source test. Recognition/support changes with the platform.

## Official references
- [Android Storage Access Framework](https://developer.android.com/training/data-storage/shared/documents-files)
- [Android shared-media storage](https://developer.android.com/training/data-storage/shared/media)
- [yt-dlp included extractors and availability warning](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md)

Build verification: offline app JVM suite passed 343 tests, zero failures/errors; domain baseline remains 91 passed (434 JVM total). The 11 StatusMediaPolicy tests include a cancellation-insensitive provider-work simulation. Debug assemble succeeded. This is build/unit verification, not Android picker or gallery end-to-end verification.
