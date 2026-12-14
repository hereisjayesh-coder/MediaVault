# Privacy Policy

_Last updated: 2026-12-14_

MediaVault is a local-first Android app. It has no MediaVault-operated backend,
does not require a MediaVault account, and does not include advertising, analytics,
crash reporting, or tracking SDKs. MediaVault does not sell your data.

## What the app accesses

- **Links you provide.** When you analyze or download a URL, magnet link, or torrent
  file, MediaVault contacts the relevant source or torrent peers and trackers. Those
  services can see the requests and apply their own privacy policies.
- **Online previews and icons.** Media and source previews may load images remotely. Source catalog icons can be requested from Google using the source domain; these are not analytics and do not include WhatsApp media.
- **WhatsApp Status Saver.** Only if you tap **Connect WhatsApp** and choose
  the status folder in Android's folder picker does MediaVault get read access.
  MediaVault can suggest the starting folder, but Android controls and confirms access.
  Android keeps this exact folder grant between sessions, and MediaVault stores the
  folder's Android content URI (its local identifier) on this device only. MediaVault
  lists supported photos and videos directly in that folder when you connect, open, or refresh
  Status Saver. It does not scan in the background, look in subfolders, access your
  chats, messages, or contacts, or upload any status media. Preview, Save, and Share
  work on the item you select. You can also pick a single photo or video without
  connecting a folder. **Disconnect** releases the saved Android grant for
  that folder and removes its saved identifier. This does not remove copies you
  already saved or undo shares you already made.
- **Storage and backup.** The app stores settings, download history, library metadata,
  and playback state on your device. Downloads, imported files, thumbnails, and
  temporary files may use local storage or the app's cache. Copies you export are
  stored where you choose. Android may back up or transfer eligible app data,
  depending on your device settings and Android version. The WhatsApp folder
  connection record is excluded from Android app backup and device transfer.
- **Sharing.** When you tap **Share** on status media, MediaVault opens Android's
  share chooser. Only the selected item is handed over with temporary read access;
  no folder access is shared. You decide which app receives it. MediaVault does not
  upload it or send a message for you. After handoff, the receiving app's privacy
  policy applies; it may read, keep, upload, or send the item.
- **Update links.** Tapping **Settings > Updates > Check for updates** shows your installed version.
  Only choosing **Open GitHub Releases** opens the project's page outside MediaVault. You can compare the releases
  listed there with the installed version shown in Settings. MediaVault does not
  check automatically or make its own request to GitHub for update checks.
- **Optional App Lock.** If enabled, a salted, hashed PIN verifier (not the PIN) is
  stored using Android's Keystore-backed encrypted preferences. If you turn on
  biometric unlock, Android handles it; MediaVault does not receive or store your
  fingerprint or face data. App Lock also blocks screenshots and recent-apps
  previews and hides video titles in download-progress notifications.

## Your responsibility

Only access, save, or share media you have the right to use, and respect other
people's privacy. See the Terms of Use for more information.

## Changes to this policy

Material changes to how MediaVault handles data will be noted in the project's
changelog.
