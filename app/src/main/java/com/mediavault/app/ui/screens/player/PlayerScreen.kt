package com.mediavault.app.ui.screens.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.content.pm.ActivityInfo
import android.os.Build
import android.util.Rational
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.compose.ui.viewinterop.AndroidView
import com.mediavault.app.R
import com.mediavault.app.player.SubtitleEdgeType
import com.mediavault.app.player.SubtitleStyle
import com.mediavault.app.player.SubtitleStyleSpec
import com.mediavault.app.player.toSpec
import com.mediavault.app.ui.components.EmptyStateCard
import com.mediavault.app.ui.components.MediaDetailsDialog
import com.mediavault.app.ui.components.MediaThumbnail
import com.mediavault.app.ui.components.MediaVaultTopBar
import com.mediavault.app.ui.screens.home.formatDurationLabel
import com.mediavault.core.model.MediaTrackInfo
import com.mediavault.core.model.MediaType
import com.mediavault.core.model.SubtitleTrackInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private val PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)
private const val DEFAULT_ASPECT_RATIO = 16f / 9f
private const val SEEK_FEEDBACK_DURATION_MS = 650L

@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel = hiltViewModel(),
    onBackToLibrary: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val isInPip = LocalIsInPictureInPicture.current

    DisposableEffect(Unit) {
        onDispose { viewModel.onScreenLeft() }
    }

    if (uiState.isAudioOnly) {
        // None of fullscreen/landscape-lock/auto-PiP apply to an audio-only presentation — there
        // is no video canvas for any of them to act on. Deliberately not called at all here
        // (rather than called with an always-false/no-op argument) so switching to an audio item
        // mid-playlist can't leave a stale landscape lock or PiP auto-enter request active from
        // whatever the previous (video) item last set — each effect's own `onDispose` already
        // resets it the moment its composable leaves composition.
        AudioPlayerContent(
            uiState = uiState,
            onBackToLibrary = onBackToLibrary,
            onPlayPauseToggled = viewModel::onPlayPauseToggled,
            onSeek = viewModel::onSeek,
            onSeekBy = viewModel::seekBy,
            onSpeedSelected = viewModel::onSpeedSelected,
            onAudioTrackSelected = viewModel::onAudioTrackSelected,
            onLoopToggled = viewModel::onLoopToggled,
            onDetailsToggled = viewModel::onDetailsToggled,
            onNext = viewModel::onNext,
            onPrevious = viewModel::onPrevious,
            onSleepTimerSelected = viewModel::onSleepTimerSelected,
        )
        return
    }

    // Fullscreen also applies inside PiP's own tiny window — no system bars to fight there anyway.
    ApplyFullscreen(uiState.isFullscreen || isInPip)
    // Landscape/square content rotates the device to landscape on entering fullscreen, like
    // mainstream video apps; portrait content never forces a rotation (it already uses the
    // available height in whatever orientation the device is already in — see VideoArea).
    val ratio = uiState.playback?.videoAspectRatio ?: DEFAULT_ASPECT_RATIO
    ApplyLandscapeLock(uiState.isFullscreen && !isInPip && ratio >= 1f)
    ApplyAutoPip(uiState.autoEnterPip, uiState.playback?.videoAspectRatio)

    PlayerScreenContent(
        uiState = uiState,
        onBackToLibrary = onBackToLibrary,
        onPlayPauseToggled = viewModel::onPlayPauseToggled,
        onSeek = viewModel::onSeek,
        onSeekBy = viewModel::seekBy,
        onSpeedSelected = viewModel::onSpeedSelected,
        onAudioTrackSelected = viewModel::onAudioTrackSelected,
        onSubtitleTrackSelected = viewModel::onSubtitleTrackSelected,
        onSubtitleStyleSelected = viewModel::onSubtitleStyleSelected,
        onFullscreenToggled = viewModel::onFullscreenToggled,
        onAttachSurface = viewModel::attachVideoSurface,
        onSurfaceTapped = viewModel::onSurfaceTapped,
        onLoopToggled = viewModel::onLoopToggled,
        onResizeModeSelected = viewModel::onResizeModeSelected,
        onDetailsToggled = viewModel::onDetailsToggled,
        onNext = viewModel::onNext,
        onPrevious = viewModel::onPrevious,
        onSleepTimerSelected = viewModel::onSleepTimerSelected,
        onLongPressSpeedEngaged = viewModel::onLongPressSpeedEngaged,
        onLongPressSpeedReleased = viewModel::onLongPressSpeedReleased,
    )
}

/**
 * Locks the device to landscape while [lockToLandscape] is true, restoring free rotation the
 * moment it isn't — e.g. exiting fullscreen, or switching to a portrait item. Safe against
 * Activity recreation: `MainActivity` already declares `orientation` in `android:configChanges`
 * for Picture-in-Picture, so this never tears down/recreates the player session.
 */
@Composable
private fun ApplyLandscapeLock(lockToLandscape: Boolean) {
    val view = LocalView.current
    val activity = view.context as? Activity ?: return
    DisposableEffect(lockToLandscape) {
        activity.requestedOrientation = if (lockToLandscape) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        onDispose {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
}

/**
 * `setAutoEnterEnabled` (Android 12/API 31+ only — see `PlayerPreferencesProvider`'s KDoc) lets
 * the OS enter Picture-in-Picture automatically when the user leaves the app while this screen
 * is showing, with no explicit `enterPictureInPictureMode()` call needed. Reset to `false` on
 * dispose so leaving the Player screen (without the preference ever being read again) can't
 * leave a stale auto-enter request active for whatever screen the user navigates to next — this
 * is a single-Activity app, so `PictureInPictureParams` are shared across every Compose screen.
 */
@Composable
private fun ApplyAutoPip(enabled: Boolean, videoAspectRatio: Float?) {
    val view = LocalView.current
    val activity = view.context as? Activity ?: return
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    DisposableEffect(enabled, videoAspectRatio) {
        val params = PictureInPictureParams.Builder()
            .setAutoEnterEnabled(enabled)
            .setAspectRatio(clampedPipRatio(videoAspectRatio ?: DEFAULT_ASPECT_RATIO))
            .build()
        activity.setPictureInPictureParams(params)
        onDispose {
            activity.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
        }
    }
}

/** Hides the system bars while the player is fullscreen (or in PiP), restoring them the moment it isn't. */
@Composable
private fun ApplyFullscreen(isFullscreen: Boolean) {
    val view = LocalView.current
    val window = (view.context as? Activity)?.window ?: return
    DisposableEffect(isFullscreen) {
        val controller = WindowInsetsControllerCompat(window, view)
        if (isFullscreen) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}

@Composable
private fun PlayerScreenContent(
    uiState: PlayerUiState,
    onBackToLibrary: () -> Unit,
    onPlayPauseToggled: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onAudioTrackSelected: (String) -> Unit,
    onSubtitleTrackSelected: (String?) -> Unit,
    onSubtitleStyleSelected: (SubtitleStyle) -> Unit,
    onFullscreenToggled: () -> Unit,
    onAttachSurface: (PlayerView) -> Unit,
    onSurfaceTapped: () -> Unit,
    onLoopToggled: () -> Unit,
    onResizeModeSelected: (VideoResizeMode) -> Unit,
    onDetailsToggled: (Boolean) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSleepTimerSelected: (SleepTimerOption) -> Unit,
    onLongPressSpeedEngaged: () -> Unit,
    onLongPressSpeedReleased: () -> Unit,
) {
    // This route intentionally receives none of Scaffold's inset padding (see MediaVaultNavHost)
    // so it can react to its own fullscreen state instead of the Scaffold's, which doesn't pick
    // up this screen's imperative system-bar hide/show calls. Every branch below is therefore
    // responsible for its own status/navigation-bar-safe padding.
    if (uiState.isLoading) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val item = uiState.item
    if (item == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            MediaVaultTopBar(title = stringResource(R.string.player_title))
            val errorMessage = uiState.errorMessage
            if (errorMessage != null) {
                EmptyStateCard(icon = Icons.Default.Warning, title = stringResource(R.string.player_empty_title), description = errorMessage)
            } else {
                EmptyStateCard(
                    icon = Icons.Default.PlayArrow,
                    title = stringResource(R.string.player_empty_title),
                    description = stringResource(R.string.player_empty_body),
                )
            }
        }
        return
    }

    val isInPip = LocalIsInPictureInPicture.current
    val overlayLayout = useOverlayPlayer(uiState.isFullscreen, LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE, isInPip)
    val ratio = uiState.playback?.videoAspectRatio ?: DEFAULT_ASPECT_RATIO

    if (uiState.showDetails) {
        MediaDetailsDialog(item = item, onDismiss = { onDetailsToggled(false) })
    }

    // Only fullscreen/PiP claim the whole screen as a black media surface — the embedded
    // layout keeps the normal light background outside the video's own (black) bounds, so
    // there is never a stray black area beyond what the video itself actually occupies.
    val rootBackground = if (overlayLayout) Color.Black else MaterialTheme.colorScheme.background
    // Fullscreen/PiP deliberately draw edge-to-edge with no inset padding — that's the entire
    // point of "true fullscreen." Embedded mode keeps real system bars visible, so its own
    // content must stay clear of them.
    val insetsModifier = if (uiState.isFullscreen || isInPip) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()
    Box(Modifier.fillMaxSize().background(rootBackground).then(insetsModifier)) {
        Column(Modifier.fillMaxSize()) {
            if (!overlayLayout) {
                PlayerTopBar(title = item.title, onBackToLibrary = onBackToLibrary)
            }

            VideoArea(
                ratio = ratio,
                isFullscreen = overlayLayout,
                resizeMode = uiState.resizeMode,
                subtitleStyle = uiState.subtitleStyle,
                subtitleBottomPadding = subtitleBottomPaddingFraction(overlayLayout, uiState.controlsVisible, isInPip),
                isInPip = isInPip,
                isLoadingFrame = uiState.playback == null,
                onAttachSurface = onAttachSurface,
                onSurfaceTapped = onSurfaceTapped,
                onSeekBy = onSeekBy,
                onLongPressSpeedEngaged = onLongPressSpeedEngaged,
                onLongPressSpeedReleased = onLongPressSpeedReleased,
            )

            val playbackErrorMessage = uiState.playback?.errorMessage
            if (!overlayLayout && playbackErrorMessage != null) {
                Text(
                    text = playbackErrorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }

            if (!overlayLayout) {
                PlayerControlsPanel(
                    uiState = uiState,
                    onPlayPauseToggled = onPlayPauseToggled,
                    onSeek = onSeek,
                    onSeekBy = onSeekBy,
                    onSpeedSelected = onSpeedSelected,
                    onAudioTrackSelected = onAudioTrackSelected,
                    onSubtitleTrackSelected = onSubtitleTrackSelected,
                    onSubtitleStyleSelected = onSubtitleStyleSelected,
                    onFullscreenToggled = onFullscreenToggled,
                    onLoopToggled = onLoopToggled,
                    onResizeModeSelected = onResizeModeSelected,
                    onDetailsToggled = onDetailsToggled,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onSleepTimerSelected = onSleepTimerSelected,
                    overlayStyle = false,
                )
            }
        }

        // Fullscreen: controls float over the video instead of pushing it into a smaller box,
        // and auto-hide a few seconds into playback — tap the video to bring them back. PiP
        // uses Media3's own built-in controller instead (see VideoSurface), never this overlay.
        // The video itself stays true edge-to-edge; only these control surfaces are inset-safe
        // (statusBars/navigationBars/displayCutout) so buttons never sit under a notch, punch
        // hole, or gesture-nav area in either portrait or landscape.
        if (overlayLayout && !isInPip) {
            AnimatedVisibility(
                visible = uiState.controlsVisible,
                enter = fadeIn(), exit = fadeOut(),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Surface(modifier = Modifier.width(280.dp), color = Color.Black.copy(alpha = 0.35f), shape = CircleShape) {
                    TransportRow(uiState, onPlayPauseToggled, onSeekBy, onNext, onPrevious, Color.White)
                }
            }
            AnimatedVisibility(
                visible = uiState.controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .systemBarsPadding()
                        .displayCutoutPadding(),
                ) {
                    PlayerTopBar(title = item.title, onBackToLibrary = onBackToLibrary, isOverlay = true)
                }
            }
            AnimatedVisibility(
                visible = uiState.controlsVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomStart),
            ) {
                Box(
                    Modifier.fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .systemBarsPadding()
                        .displayCutoutPadding(),
                ) {
                    PlayerControlsPanel(
                        uiState = uiState,
                        onPlayPauseToggled = onPlayPauseToggled,
                        onSeek = onSeek,
                        onSeekBy = onSeekBy,
                        onSpeedSelected = onSpeedSelected,
                        onAudioTrackSelected = onAudioTrackSelected,
                        onSubtitleTrackSelected = onSubtitleTrackSelected,
                        onSubtitleStyleSelected = onSubtitleStyleSelected,
                        onFullscreenToggled = onFullscreenToggled,
                        onLoopToggled = onLoopToggled,
                        onResizeModeSelected = onResizeModeSelected,
                        onDetailsToggled = onDetailsToggled,
                        onNext = onNext,
                        onPrevious = onPrevious,
                        onSleepTimerSelected = onSleepTimerSelected,
                        overlayStyle = true,
                    )
                }
            }
        }
    }
}

/**
 * The dedicated audio-only presentation — artwork/title in place of a video canvas, and none of
 * fullscreen, PiP, aspect-ratio/resize controls, or the video surface's tap/double-tap/long-press
 * gesture handling, per this milestone's product rule. Shares the loading/empty/error states and
 * top bar with [PlayerScreenContent] (same handling, just not extracted into a third shared
 * composable, since neither is more than a couple of composable calls) and shares the actual
 * transport controls via [ScrubberAndTimeRow]/[TransportRow]/[SpeedMenu]/[AudioTrackMenu]/
 * [SleepTimerMenu] with [PlayerControlsPanel] — nothing about playback logic itself is duplicated,
 * only which controls are shown.
 */
@Composable
private fun AudioPlayerContent(
    uiState: PlayerUiState,
    onBackToLibrary: () -> Unit,
    onPlayPauseToggled: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onAudioTrackSelected: (String) -> Unit,
    onLoopToggled: () -> Unit,
    onDetailsToggled: (Boolean) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSleepTimerSelected: (SleepTimerOption) -> Unit,
) {
    if (uiState.isLoading) {
        Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val item = uiState.item
    if (item == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            MediaVaultTopBar(title = stringResource(R.string.player_title))
            val errorMessage = uiState.errorMessage
            if (errorMessage != null) {
                EmptyStateCard(icon = Icons.Default.Warning, title = stringResource(R.string.player_empty_title), description = errorMessage)
            } else {
                EmptyStateCard(
                    icon = Icons.Default.PlayArrow,
                    title = stringResource(R.string.player_empty_title),
                    description = stringResource(R.string.player_empty_body),
                )
            }
        }
        return
    }

    if (uiState.showDetails) {
        MediaDetailsDialog(item = item, onDismiss = { onDetailsToggled(false) })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        PlayerTopBar(title = item.title, onBackToLibrary = onBackToLibrary)

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Same 16:9-boxed MediaThumbnail used by Library/Downloads — reused as-is rather than
            // adding a second, square-cropped artwork treatment purely for this one screen.
            MediaThumbnail(thumbnailUrl = item.thumbnailUrl, mediaType = MediaType.AUDIO, width = 240.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // MediaItemEntity carries no artist/uploader field today (see PROJECT_MASTER.md's
            // decision log) — showing one here would mean fabricating it, so this screen only
            // ever shows metadata that's actually stored, per this milestone's own "don't guess"
            // requirement extended to display, not just media-type detection.
        }

        val playbackErrorMessage = uiState.playback?.errorMessage
        if (playbackErrorMessage != null) {
            Text(
                text = playbackErrorMessage,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        }

        AudioControlsPanel(
            uiState = uiState,
            onPlayPauseToggled = onPlayPauseToggled,
            onSeek = onSeek,
            onSeekBy = onSeekBy,
            onSpeedSelected = onSpeedSelected,
            onAudioTrackSelected = onAudioTrackSelected,
            onLoopToggled = onLoopToggled,
            onDetailsToggled = onDetailsToggled,
            onNext = onNext,
            onPrevious = onPrevious,
            onSleepTimerSelected = onSleepTimerSelected,
        )
    }
}

/**
 * The audio equivalent of [PlayerControlsPanel] — same scrubber/transport row, but deliberately
 * omits every video-only control ([SubtitleMenu], [ResizeModeMenu], [PipButton], the fullscreen
 * toggle): there is no video canvas for any of them to act on. Speed is always shown rather than
 * hidden for music, since nothing in the current data model (`MediaItemEntity` has no genre/
 * content-type field) reliably distinguishes music from spoken-word audio — hiding it would mean
 * guessing, which this milestone's media-type rule specifically warns against; always showing it
 * is a harmless, ignorable extra for music while staying available for podcasts/audiobooks.
 */
@Composable
private fun AudioControlsPanel(
    uiState: PlayerUiState,
    onPlayPauseToggled: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onAudioTrackSelected: (String) -> Unit,
    onLoopToggled: () -> Unit,
    onDetailsToggled: (Boolean) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSleepTimerSelected: (SleepTimerOption) -> Unit,
) {
    val playback = uiState.playback
    val textColor = MaterialTheme.colorScheme.onSurface
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        ScrubberAndTimeRow(uiState, onSeek, subtleTextColor)
        TransportRow(uiState, onPlayPauseToggled, onSeekBy, onNext, onPrevious, textColor)

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SpeedMenu(playback?.playbackSpeed ?: 1f, onSpeedSelected, textColor)
            // Same gate as the video panel — only shown when the stream actually carries more
            // than one audio track, never speculatively.
            val audioTracks = playback?.availableAudioTracks.orEmpty()
            if (audioTracks.isNotEmpty()) {
                AudioTrackMenu(audioTracks, playback?.selectedAudioTrackId, onAudioTrackSelected, textColor)
            }
            IconButton(onClick = onLoopToggled) {
                Icon(
                    Icons.Default.Loop,
                    contentDescription = stringResource(R.string.player_loop),
                    tint = if (playback?.isLooping == true) MaterialTheme.colorScheme.primary else textColor,
                )
            }
            SleepTimerMenu(uiState.sleepTimer, onSleepTimerSelected, textColor)
            IconButton(onClick = { onDetailsToggled(true) }) {
                Icon(Icons.Default.Info, contentDescription = stringResource(R.string.player_details), tint = textColor)
            }
        }
    }
}

@Composable
private fun PlayerTopBar(title: String, onBackToLibrary: () -> Unit, isOverlay: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (isOverlay) Modifier else Modifier.background(MaterialTheme.colorScheme.background))
            .padding(horizontal = 12.dp, vertical = if (isOverlay) 0.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBackToLibrary) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.player_back_to_library),
                tint = if (isOverlay) Color.White else MaterialTheme.colorScheme.onSurface,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isOverlay) Color.White else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** One resolved seek gesture to show transient feedback for; `nonce` forces a fresh auto-hide timer even if the same [deltaMs] fires twice in a row. */
private data class SeekFeedback(val deltaMs: Long, val nonce: Long)

/**
 * Sizes the video surface to its real aspect ratio instead of a fixed box — see the player
 * milestone's layout requirement. Landscape/square content shrinks to a compact, width-driven
 * box (no reserved empty space below it); portrait content and fullscreen both use whatever
 * height is actually available, centered, so a 9:16 source never gets squeezed into a 16:9 box.
 *
 * Also owns the player's gesture contract: a single tap anywhere only shows/hides the fullscreen
 * overlay controls — it never seeks. Double-tapping the left/right third seeks -10s/+10s, triple
 * seeks -30s/+30s (both with transient on-screen feedback), and holding anywhere plays at 2x
 * until released, restoring the exact speed from before. One `awaitEachGesture` per touch cycle
 * — never a separate tap/double-tap/long-press detector — so counting additional taps toward a
 * double/triple only ever happens after ruling out a long-press on the first touch, and a real
 * long-press can never also be misread as a stray tap underneath it. See [resolveTapAction] for
 * the actual (unit-tested) tap-count-and-zone decision table this only feeds timing/position into.
 */
@Composable
private fun ColumnScope.VideoArea(
    ratio: Float,
    isFullscreen: Boolean,
    resizeMode: VideoResizeMode,
    subtitleStyle: SubtitleStyle,
    subtitleBottomPadding: Float,
    isInPip: Boolean,
    isLoadingFrame: Boolean,
    onAttachSurface: (PlayerView) -> Unit,
    onSurfaceTapped: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onLongPressSpeedEngaged: () -> Unit,
    onLongPressSpeedReleased: () -> Unit,
) {
    val useAvailableHeight = isFullscreen || isInPip || ratio < 1f
    var seekFeedback by remember { mutableStateOf<SeekFeedback?>(null) }
    var isSpeedBoosting by remember { mutableStateOf(false) }

    LaunchedEffect(seekFeedback?.nonce) {
        if (seekFeedback != null) {
            delay(SEEK_FEEDBACK_DURATION_MS)
            seekFeedback = null
        }
    }

    val gestureModifier = if (!isInPip) {
        // Unit key: these callbacks are stable method references bound to the same ViewModel
        // for this screen's whole lifetime, so there's nothing to re-key on — and re-keying on
        // the lambdas themselves would restart (and lose) any gesture already in flight every
        // time playback position recomposes this composable (every ~500ms while playing).
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val firstDown = awaitFirstDown(requireUnconsumed = false)
                val zone = tapZoneFor(firstDown.position.x, size.width.toFloat())
                val downTimeMs = System.currentTimeMillis()
                val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis
                // Races the up-event against the long-press threshold. `withTimeoutOrNull`
                // returning null is ambiguous by itself (timed out vs. waitForUpOrCancellation
                // legitimately returning null on a cancelled gesture) — elapsed wall-clock time
                // disambiguates the two below.
                val firstUp = withTimeoutOrNull(longPressTimeoutMs) { waitForUpOrCancellation() }
                val heldPastLongPressThreshold = firstUp == null && (System.currentTimeMillis() - downTimeMs) >= longPressTimeoutMs

                if (heldPastLongPressThreshold) {
                    isSpeedBoosting = true
                    onLongPressSpeedEngaged()
                    waitForUpOrCancellation()
                    isSpeedBoosting = false
                    onLongPressSpeedReleased()
                    return@awaitEachGesture
                }
                // Cancelled before either the up event or the long-press threshold (e.g. a second
                // pointer came down) — deliberately not treated as any gesture.
                if (firstUp == null) return@awaitEachGesture

                // A clean tap landed. Count how many more follow in the same third within the
                // platform's own double-tap window before committing, so a 2nd/3rd tap can
                // upgrade a plain toggle into a 10s/30s seek instead of acting the instant the
                // finger first lifts. Caps at 3 — nothing beyond triple-tap is defined. A next
                // tap landing in a *different* third, or held past the long-press threshold
                // itself, ends the count where it stands rather than trying to also start a
                // second overlapping gesture out of the same touch stream.
                var tapCount = 1
                val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis
                while (tapCount < 3) {
                    val nextDown = withTimeoutOrNull(doubleTapTimeoutMs) { awaitFirstDown(requireUnconsumed = false) } ?: break
                    if (tapZoneFor(nextDown.position.x, size.width.toFloat()) != zone) break
                    val nextUp = withTimeoutOrNull(longPressTimeoutMs) { waitForUpOrCancellation() } ?: break
                    tapCount++
                }

                when (val action = resolveTapAction(zone, tapCount)) {
                    PlayerTapAction.ToggleControls -> onSurfaceTapped()
                    is PlayerTapAction.SeekBy -> {
                        onSeekBy(action.deltaMs)
                        seekFeedback = SeekFeedback(action.deltaMs, System.nanoTime())
                    }
                }
            }
        }
    } else {
        Modifier
    }

    if (useAvailableHeight) {
        Box(
            modifier = Modifier.fillMaxWidth()
                .let { if (isFullscreen || isInPip) it.fillMaxSize() else it.weight(1f) }
                .background(Color.Black)
                .then(gestureModifier),
            contentAlignment = Alignment.Center,
        ) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val (width, height) = fitWithinBounds(maxWidth, maxHeight, ratio)
                VideoSurface(resizeMode, subtitleStyle, subtitleBottomPadding, isInPip, onAttachSurface, Modifier.width(width).height(height))
                if (isLoadingFrame) CircularProgressIndicator(color = Color.White)
            }
            SeekFeedbackOverlay(seekFeedback?.deltaMs)
            SpeedBoostOverlay(isSpeedBoosting)
        }
    } else {
        // Landscape/square, embedded: shrink to a compact, width-driven box — no space
        // reserved beyond what the video itself actually occupies. Black is scoped to this
        // exact box, never bleeding past the video's own bounds into the rest of the screen.
        //
        // weight(1f, fill = false) is load-bearing, not decorative: without it, aspectRatio()
        // receives an *unbounded* max-height constraint from the plain Column above (Column
        // only bounds a non-weighted child's height when something else forces it to), so a
        // wide landscape video's width-driven height (fillMaxWidth().aspectRatio(ratio)) can
        // legitimately exceed the real screen height once the device is actually landscape —
        // confirmed live on a Pixel 7a: a 16:9 embedded video in landscape orientation computed
        // a taller box than the screen itself, silently pushing PlayerTopBar above it and
        // PlayerControlsPanel below it both off-screen, leaving only a sliver of the scrubber
        // visible — exactly the reported "controls disappear on rotation" defect. weight(1f,
        // fill = false) caps the incoming max height at whatever the Column actually has left
        // after its other (non-weighted) children — the top bar and controls panel — take their
        // own real space first; aspectRatio() then correctly shrinks to fit within that real
        // bound instead of overflowing it, exactly like the useAvailableHeight branch above
        // already does via BoxWithConstraints/fitWithinBounds, just without needing the same
        // full-bleed treatment for a case that's supposed to stay a compact, non-fullscreen box.
        Box(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(ratio).background(Color.Black).then(gestureModifier),
            contentAlignment = Alignment.Center,
        ) {
            VideoSurface(resizeMode, subtitleStyle, subtitleBottomPadding, isInPip, onAttachSurface, Modifier.fillMaxSize())
            if (isLoadingFrame) CircularProgressIndicator(color = Color.White)
            SeekFeedbackOverlay(seekFeedback?.deltaMs)
            SpeedBoostOverlay(isSpeedBoosting)
        }
    }
}

/** [deltaMs] is signed — negative shows a "back" bubble on the left, positive a "forward" bubble on the right. Same Replay10/Forward10 icons for both the 10s and 30s cases (there's no bundled "30" variant of these icons) — the templated text label carries the actual magnitude. */
@Composable
private fun BoxScope.SeekFeedbackOverlay(deltaMs: Long?) {
    val isBack = (deltaMs ?: 0L) < 0L
    AnimatedVisibility(
        visible = deltaMs != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(if (isBack) Alignment.CenterStart else Alignment.CenterEnd),
    ) {
        Surface(
            modifier = Modifier.padding(32.dp),
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.6f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = if (isBack) Icons.Default.Replay10 else Icons.Default.Forward10,
                    contentDescription = null,
                    tint = Color.White,
                )
                val seconds = kotlin.math.abs(deltaMs ?: 0L) / 1000
                Text(
                    text = stringResource(if (isBack) R.string.player_seek_feedback_back else R.string.player_seek_feedback_forward, seconds),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun BoxScope.SpeedBoostOverlay(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
    ) {
        Surface(shape = CircleShape, color = Color.Black.copy(alpha = 0.6f)) {
            Text(
                text = stringResource(R.string.player_speed_boost_active),
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun VideoSurface(
    resizeMode: VideoResizeMode,
    subtitleStyle: SubtitleStyle,
    subtitleBottomPadding: Float,
    isInPip: Boolean,
    onAttachSurface: (PlayerView) -> Unit,
    modifier: Modifier,
) {
    AndroidView(
        factory = { context ->
            // Plain default (SurfaceView) construction. A prior attempt at forcing
            // surface_type="texture_view" via a themed ContextThemeWrapper (to fix a cosmetic
            // pop during the Library<->Player nav transition) turned out to silently break real
            // frame rendering instead — verified live on a Pixel 7a: the video area rendered
            // solid black in both embedded and fullscreen layouts, on multiple different videos
            // (including a colorful non-black source), while playback/audio/position continued
            // normally underneath. Correct video rendering matters far more than that cosmetic
            // pop, so this reverts to the known-working default rather than trying to patch the
            // TextureView path further. See PROJECT_MASTER.md's decision log for the full story.
            PlayerView(context).apply {
                useController = false
                // Our chosen style must always win over whatever a source's own embedded
                // subtitle styling/font size requests — otherwise CLASSIC/CLEAN/OUTLINED
                // wouldn't reliably apply to every subtitle track.
                subtitleView?.setApplyEmbeddedStyles(false)
                subtitleView?.setApplyEmbeddedFontSizes(false)
            }
        },
        update = { playerView ->
            onAttachSurface(playerView)
            // PiP's window is too small for Compose's own controls to be usable — hand
            // control to Media3's built-in minimal controller for the duration of PiP only.
            playerView.useController = isInPip
            playerView.resizeMode = resizeMode.toMedia3ResizeMode()
            playerView.subtitleView?.setBottomPaddingFraction(subtitleBottomPadding)
            playerView.subtitleView?.setStyle(subtitleStyle.toSpec().toCaptionStyleCompat())
        },
        modifier = modifier,
    )
}

/** The one place [SubtitleStyleSpec] becomes a real Media3 type — everything upstream of this is plain, Android-independent data. */
private fun SubtitleStyleSpec.toCaptionStyleCompat(): CaptionStyleCompat = CaptionStyleCompat(
    foregroundColor,
    backgroundColor,
    /* windowColor = */ android.graphics.Color.TRANSPARENT,
    when (edgeType) {
        SubtitleEdgeType.NONE -> CaptionStyleCompat.EDGE_TYPE_NONE
        SubtitleEdgeType.OUTLINE -> CaptionStyleCompat.EDGE_TYPE_OUTLINE
    },
    edgeColor,
    /* typeface = */ null,
)

/** Fits a box of the given aspect [ratio] inside [maxWidth]x[maxHeight], preserving it (letterbox/pillarbox as needed). */
private fun fitWithinBounds(maxWidth: Dp, maxHeight: Dp, ratio: Float): Pair<Dp, Dp> {
    if (ratio <= 0f) return maxWidth to maxHeight
    val heightAtFullWidth = maxWidth / ratio
    return if (heightAtFullWidth <= maxHeight) {
        maxWidth to heightAtFullWidth
    } else {
        (maxHeight * ratio) to maxHeight
    }
}

private fun VideoResizeMode.toMedia3ResizeMode(): Int = when (this) {
    VideoResizeMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    VideoResizeMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
    VideoResizeMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    VideoResizeMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
}

/** The scrub bar + position/duration/sleep-remaining labels — identical for video and audio, shared by [PlayerControlsPanel] and [AudioControlsPanel]. */
@Composable
private fun ScrubberAndTimeRow(uiState: PlayerUiState, onSeek: (Long) -> Unit, textColor: Color) {
    val playback = uiState.playback
    var isDragging by remember { mutableStateOf(false) }
    var dragPositionMs by remember { mutableFloatStateOf(0f) }

    val durationMs = (playback?.durationMs ?: 0L).coerceAtLeast(1L).toFloat()
    val livePositionMs = playback?.positionMs?.toFloat() ?: 0f
    val shownPositionMs = if (isDragging) dragPositionMs else livePositionMs

    Slider(
        value = shownPositionMs.coerceIn(0f, durationMs),
        valueRange = 0f..durationMs,
        onValueChange = { isDragging = true; dragPositionMs = it },
        onValueChangeFinished = { onSeek(dragPositionMs.toLong()); isDragging = false },
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = formatDurationLabel((shownPositionMs / 1000).toLong()) ?: "0:00", color = textColor, style = MaterialTheme.typography.labelMedium)
        val sleepRemaining = uiState.sleepTimerRemainingMs
        if (sleepRemaining != null) {
            Text(
                text = stringResource(R.string.player_sleep_timer_remaining, formatDurationLabel(sleepRemaining / 1000) ?: "0:00"),
                color = textColor,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Text(text = formatDurationLabel((durationMs / 1000).toLong()) ?: "0:00", color = textColor, style = MaterialTheme.typography.labelMedium)
    }
}

/** Prev / -10s / play-pause / +10s / Next — identical for video and audio, shared by [PlayerControlsPanel] and [AudioControlsPanel]. */
@Composable
private fun TransportRow(
    uiState: PlayerUiState,
    onPlayPauseToggled: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    textColor: Color,
) {
    val playback = uiState.playback
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (uiState.hasPrevious) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Default.SkipPrevious, contentDescription = stringResource(R.string.player_previous), tint = textColor)
            }
        }
        IconButton(onClick = { onSeekBy(-10_000L) }) {
            Icon(Icons.Default.Replay10, contentDescription = stringResource(R.string.player_seek_back_10), tint = textColor)
        }
        IconButton(
            onClick = onPlayPauseToggled,
            modifier = Modifier.size(56.dp),
            colors = IconButtonDefaults.iconButtonColors(contentColor = textColor),
        ) {
            Icon(
                imageVector = if (playback?.isPlaying == true) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        }
        IconButton(onClick = { onSeekBy(10_000L) }) {
            Icon(Icons.Default.Forward10, contentDescription = stringResource(R.string.player_seek_forward_10), tint = textColor)
        }
        if (uiState.hasNext) {
            IconButton(onClick = onNext) {
                Icon(Icons.Default.SkipNext, contentDescription = stringResource(R.string.player_next), tint = textColor)
            }
        }
    }
}

@Composable
private fun PlayerControlsPanel(
    uiState: PlayerUiState,
    onPlayPauseToggled: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSpeedSelected: (Float) -> Unit,
    onAudioTrackSelected: (String) -> Unit,
    onSubtitleTrackSelected: (String?) -> Unit,
    onSubtitleStyleSelected: (SubtitleStyle) -> Unit,
    onFullscreenToggled: () -> Unit,
    onLoopToggled: () -> Unit,
    onResizeModeSelected: (VideoResizeMode) -> Unit,
    onDetailsToggled: (Boolean) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSleepTimerSelected: (SleepTimerOption) -> Unit,
    overlayStyle: Boolean,
) {
    var extrasVisible by remember { mutableStateOf(false) }
    val playback = uiState.playback
    val textColor = if (overlayStyle) Color.White else MaterialTheme.colorScheme.onSurface
    val subtleTextColor = if (overlayStyle) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (overlayStyle) Modifier else Modifier.background(MaterialTheme.colorScheme.background))
            .padding(horizontal = 12.dp, vertical = if (overlayStyle) 0.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (overlayStyle) CompactScrubber(uiState, onSeek, subtleTextColor)
        else {
            ScrubberAndTimeRow(uiState, onSeek, textColor = subtleTextColor)
            TransportRow(uiState, onPlayPauseToggled, onSeekBy, onNext, onPrevious, textColor)
        }

        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val audioTracks = playback?.availableAudioTracks.orEmpty()
            val subtitleTracks = playback?.availableSubtitleTracks.orEmpty()
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SpeedMenu(playback?.playbackSpeed ?: 1f, onSpeedSelected, textColor)
                if (audioTracks.isNotEmpty()) {
                    AudioTrackMenu(audioTracks, playback?.selectedAudioTrackId, onAudioTrackSelected, textColor)
                }
                if (subtitleTracks.isNotEmpty()) {
                    SubtitleMenu(
                        tracks = subtitleTracks,
                        selectedTrackId = playback?.selectedSubtitleTrackId,
                        onTrackSelected = onSubtitleTrackSelected,
                        style = uiState.subtitleStyle,
                        onStyleSelected = onSubtitleStyleSelected,
                        tint = textColor,
                    )
                }
                if (subtitleTracks.isEmpty()) PopupMenuButton(Icons.Default.ClosedCaption, "Subtitles", textColor) { _ ->
                    DropdownMenuItem(text = { Text("No embedded subtitles in this file") }, onClick = {}, enabled = false)
                }
                if (overlayStyle) IconButton(onClick = { extrasVisible = !extrasVisible }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More player controls", tint = textColor)
                }
                if (!overlayStyle || extrasVisible) {
                ResizeModeMenu(uiState.resizeMode, onResizeModeSelected, textColor)
                IconButton(onClick = onLoopToggled) {
                    Icon(
                        Icons.Default.Loop,
                        contentDescription = stringResource(R.string.player_loop),
                        tint = if (playback?.isLooping == true) MaterialTheme.colorScheme.primary else textColor,
                    )
                }
                SleepTimerMenu(uiState.sleepTimer, onSleepTimerSelected, textColor)
                PipButton(playback?.videoAspectRatio ?: DEFAULT_ASPECT_RATIO, textColor)
                IconButton(onClick = { onDetailsToggled(true) }) {
                    Icon(Icons.Default.Info, contentDescription = stringResource(R.string.player_details), tint = textColor)
                }
                }
            }
            IconButton(onClick = onFullscreenToggled) {
                Icon(
                    imageVector = if (uiState.isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                    contentDescription = stringResource(if (uiState.isFullscreen) R.string.player_exit_fullscreen else R.string.player_fullscreen),
                    tint = textColor,
                )
            }
        }
    }
}

/**
 * One selectable row shared by every player popup menu: label on the left, a trailing check
 * icon (not appended text) when selected, consistent padding/typography throughout.
 */
@Composable
private fun MenuCheckItem(text: String, isSelected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(text) },
        trailingIcon = if (isSelected) {
            { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else {
            null
        },
        onClick = onClick,
    )
}

/**
 * A trigger [IconButton] plus its [DropdownMenu], wrapped together in one [Box] — the anchor
 * `DropdownMenu`/`Popup` positions itself against is the composable that hosts it, so trigger
 * and menu must share one parent for the popup to open next to the actual button pressed
 * rather than at a fixed screen corner. `DropdownMenu` already animates in/out (fade + scale)
 * and already clamps itself inside the screen bounds — both built into Material3, not added here.
 */
@Composable
private fun PopupMenuButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    menuContent: @Composable ColumnScope.(collapse: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(icon, contentDescription = contentDescription, tint = tint)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            menuContent { expanded = false }
        }
    }
}

@Composable
private fun SpeedMenu(currentSpeed: Float, onSpeedSelected: (Float) -> Unit, tint: Color) {
    PopupMenuButton(Icons.Default.Speed, stringResource(R.string.player_speed), tint) { collapse ->
        PLAYBACK_SPEEDS.forEach { speed ->
            MenuCheckItem(
                text = "${speed}x",
                isSelected = speed == currentSpeed,
                onClick = { collapse(); onSpeedSelected(speed) },
            )
        }
    }
}

@Composable
private fun AudioTrackMenu(
    tracks: List<MediaTrackInfo>,
    selectedTrackId: String?,
    onTrackSelected: (String) -> Unit,
    tint: Color,
) {
    PopupMenuButton(Icons.Default.Audiotrack, stringResource(R.string.player_audio_track), tint) { collapse ->
        tracks.forEachIndexed { index, track ->
            MenuCheckItem(
                text = trackLabel(track.label, track.languageCode, index),
                isSelected = track.id == selectedTrackId,
                onClick = { collapse(); onTrackSelected(track.id) },
            )
        }
    }
}

@Composable
private fun SubtitleMenu(
    tracks: List<SubtitleTrackInfo>,
    selectedTrackId: String?,
    onTrackSelected: (String?) -> Unit,
    style: SubtitleStyle,
    onStyleSelected: (SubtitleStyle) -> Unit,
    tint: Color,
) {
    PopupMenuButton(Icons.Default.ClosedCaption, stringResource(R.string.player_subtitles), tint) { collapse ->
        MenuCheckItem(
            text = stringResource(R.string.player_subtitles_off),
            isSelected = selectedTrackId == null,
            onClick = { collapse(); onTrackSelected(null) },
        )
        tracks.forEachIndexed { index, track ->
            MenuCheckItem(
                text = trackLabel(track.label, track.languageCode, index),
                isSelected = track.id == selectedTrackId,
                onClick = { collapse(); onTrackSelected(track.id) },
            )
        }
        // Appearance is independent of which track (if any) is selected — always offered, not
        // gated behind "Off" vs. a real track, since the user may want to set it up front.
        HorizontalDivider()
        Text(
            text = stringResource(R.string.player_subtitle_style_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        val styleLabels = mapOf(
            SubtitleStyle.CLASSIC to R.string.player_subtitle_style_classic,
            SubtitleStyle.CLEAN to R.string.player_subtitle_style_clean,
            SubtitleStyle.OUTLINED to R.string.player_subtitle_style_outlined,
        )
        styleLabels.forEach { (candidate, labelRes) ->
            MenuCheckItem(
                text = stringResource(labelRes),
                isSelected = candidate == style,
                onClick = { collapse(); onStyleSelected(candidate) },
            )
        }
    }
}

@Composable
private fun ResizeModeMenu(current: VideoResizeMode, onSelected: (VideoResizeMode) -> Unit, tint: Color) {
    PopupMenuButton(Icons.Default.AspectRatio, stringResource(R.string.player_aspect_ratio), tint) { collapse ->
        val labels = mapOf(
            VideoResizeMode.FIT to R.string.player_resize_fit,
            VideoResizeMode.FILL to R.string.player_resize_fill,
            VideoResizeMode.ZOOM to R.string.player_resize_zoom,
            VideoResizeMode.ORIGINAL to R.string.player_resize_original,
        )
        labels.forEach { (mode, labelRes) ->
            MenuCheckItem(
                text = stringResource(labelRes),
                isSelected = mode == current,
                onClick = { collapse(); onSelected(mode) },
            )
        }
    }
}

@Composable
private fun SleepTimerMenu(current: SleepTimerOption, onSelected: (SleepTimerOption) -> Unit, tint: Color) {
    val activeTint = if (current != SleepTimerOption.OFF) MaterialTheme.colorScheme.primary else tint
    PopupMenuButton(Icons.Default.Bedtime, stringResource(R.string.player_sleep_timer), activeTint) { collapse ->
        val labels = mapOf(
            SleepTimerOption.OFF to R.string.player_sleep_timer_off,
            SleepTimerOption.MIN_15 to R.string.player_sleep_timer_15,
            SleepTimerOption.MIN_30 to R.string.player_sleep_timer_30,
            SleepTimerOption.MIN_60 to R.string.player_sleep_timer_60,
            SleepTimerOption.END_OF_MEDIA to R.string.player_sleep_timer_end_of_media,
        )
        labels.forEach { (option, labelRes) ->
            MenuCheckItem(
                text = stringResource(labelRes),
                isSelected = option == current,
                onClick = { collapse(); onSelected(option) },
            )
        }
    }
}

@Composable
private fun PipButton(videoAspectRatio: Float, tint: Color) {
    val view = LocalView.current
    val activity = view.context as? Activity
    IconButton(
        onClick = {
            activity?.enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(clampedPipRatio(videoAspectRatio)).build(),
            )
        },
    ) {
        Icon(Icons.Default.PictureInPictureAlt, contentDescription = stringResource(R.string.player_picture_in_picture), tint = tint)
    }
}

/** Android requires a PiP aspect ratio between 1:2.39 and 2.39:1; anything outside that range is rejected at the OS level. */
private fun clampedPipRatio(ratio: Float): Rational {
    val clamped = ratio.coerceIn(1f / 2.39f, 2.39f)
    return Rational((clamped * 1000).toInt(), 1000)
}

/** Never guesses a language — falls back to a plain index label when the source gave us no metadata. */
@Composable
private fun trackLabel(label: String?, languageCode: String?, index: Int): String =
    readableTrackLabel(label, languageCode, stringResource(R.string.player_track_generic, index + 1))

@Composable
private fun CompactScrubber(uiState: PlayerUiState, onSeek: (Long) -> Unit, tint: Color) {
    var dragging by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(0f) }
    val duration = (uiState.playback?.durationMs ?: 0L).coerceAtLeast(1L).toFloat()
    val shown = if (dragging) position else (uiState.playback?.positionMs ?: 0L).toFloat()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(formatDurationLabel((shown / 1000).toLong()) ?: "0:00", color = tint, style = MaterialTheme.typography.labelSmall)
        Slider(value = shown.coerceIn(0f, duration), valueRange = 0f..duration,
            onValueChange = { dragging = true; position = it },
            onValueChangeFinished = { onSeek(position.toLong()); dragging = false },
            modifier = Modifier.weight(1f))
        Text(formatDurationLabel((duration / 1000).toLong()) ?: "0:00", color = tint, style = MaterialTheme.typography.labelSmall)
    }
}
