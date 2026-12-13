package com.mediavault.app.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mediavault.app.security.AppLockManager
import com.mediavault.app.security.FakeAppLockSettingsStore
import com.mediavault.app.ui.screens.player.PlayerViewModel
import com.mediavault.app.ui.screens.player.SleepTimerOption
import com.mediavault.app.ui.screens.player.VideoResizeMode
import com.mediavault.core.database.entity.MediaItemEntity
import com.mediavault.core.model.MediaTrackInfo
import com.mediavault.core.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [PlayerViewModel] runs an intentionally-infinite periodic position-save loop for the lifetime
 * of a real playback session, cancelled only by [PlayerViewModel.onCleared] (a real Android
 * ViewModelStore teardown). `runTest` checks for leftover active coroutines as part of the same
 * call that runs the test body, so every test here must call
 * [PlayerViewModel.cancelBackgroundWorkForTesting] itself as its last step, *inside* `runTest {}`
 * — doing it from `@After` is too late, since `runTest` has already finished (and thrown) by
 * the time `@After` runs. Also never call `advanceUntilIdle()`: with that loop always scheduling
 * more virtual-clock work, it would advance forever — `runCurrent()` runs only what's ready now.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var libraryRepository: FakeLibraryRepository
    private lateinit var engine: FakePlayerEngine
    private lateinit var engineFactory: FakePlayerEngineFactory
    private lateinit var lastPlayedProvider: FakeLastPlayedProvider
    private lateinit var audioPreferenceProvider: FakeAudioPreferenceProvider
    private lateinit var subtitleStyleProvider: FakeSubtitleStyleProvider
    private lateinit var playerPreferencesProvider: FakePlayerPreferencesProvider
    private lateinit var appLockManager: AppLockManager

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        libraryRepository = FakeLibraryRepository()
        engine = FakePlayerEngine()
        engineFactory = FakePlayerEngineFactory(engine)
        lastPlayedProvider = FakeLastPlayedProvider()
        audioPreferenceProvider = FakeAudioPreferenceProvider()
        subtitleStyleProvider = FakeSubtitleStyleProvider()
        playerPreferencesProvider = FakePlayerPreferencesProvider()
        appLockManager = AppLockManager(FakeAppLockSettingsStore())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun item(id: String, lastPositionMs: Long = 0L, mediaType: MediaType = MediaType.VIDEO) = MediaItemEntity(
        id = id,
        title = "${if (mediaType == MediaType.AUDIO) "Audio" else "Video"} $id",
        mediaUri = "file:///private/media/$id.${if (mediaType == MediaType.AUDIO) "mp3" else "mp4"}",
        mediaType = mediaType,
        durationMs = 60_000,
        sizeBytes = 1_000L,
        container = if (mediaType == MediaType.AUDIO) "mp3" else "mp4",
        isImported = false,
        sourceDownloadTaskId = null,
        lastPlaybackPositionMs = lastPositionMs,
        isFavorite = false,
        addedAtEpochMs = 0L,
    )

    private fun viewModel(requestedId: String?) = PlayerViewModel(
        savedStateHandle = SavedStateHandle(if (requestedId != null) mapOf(PlayerViewModel.MEDIA_ITEM_ID_ARG to requestedId) else emptyMap()),
        libraryRepository = libraryRepository,
        playerEngineFactory = engineFactory,
        lastPlayedProvider = lastPlayedProvider,
        audioPreferenceProvider = audioPreferenceProvider,
        subtitleStyleProvider = subtitleStyleProvider,
        playerPreferencesProvider = playerPreferencesProvider,
        appLockManager = appLockManager,
    )

    @Test
    fun `loading an item resumes from its last saved position`() = runTest {
        libraryRepository.setItems(listOf(item("a", lastPositionMs = 42_000L)))

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertEquals(listOf("file:///private/media/a.mp4"), engine.prepareCalls)
        assertEquals(listOf(42_000L), engine.seekCalls)
        assertTrue(engine.playCalled)
        assertEquals("a", viewModel.uiState.value.item?.id)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a fresh item with no saved position is never seeked`() = runTest {
        libraryRepository.setItems(listOf(item("a", lastPositionMs = 0L)))

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertTrue(engine.seekCalls.isEmpty())
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `pausing persists the current position immediately`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(isPlaying = true, positionMs = 15_000L)
        dispatcher.scheduler.runCurrent()

        viewModel.onPlayPauseToggled()
        dispatcher.scheduler.runCurrent()

        assertTrue(engine.pauseCalled)
        assertEquals(listOf("a" to 15_000L), libraryRepository.updatedPositions)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `seeking persists the new position immediately`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        viewModel.onSeek(30_000L)
        dispatcher.scheduler.runCurrent()

        assertEquals(30_000L, engine.seekCalls.last())
        assertEquals(listOf("a" to 30_000L), libraryRepository.updatedPositions)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a missing file surfaces an error and never creates a player engine`() = runTest {
        // Item exists in the DB but its backing file doesn't (fileExists returns false).
        libraryRepository.setItems(listOf(item("a")))
        libraryRepository.existingIds = emptySet()

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertEquals(0, engineFactory.createCalls)
        assertTrue(viewModel.uiState.value.errorMessage != null)
        assertNull(viewModel.uiState.value.item)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `no requested id and nothing ever played shows an empty, non-error state`() = runTest {
        val viewModel = viewModel(requestedId = null)
        dispatcher.scheduler.runCurrent()

        assertEquals(0, engineFactory.createCalls)
        assertNull(viewModel.uiState.value.errorMessage)
        assertNull(viewModel.uiState.value.item)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `no requested id falls back to the last-played item`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        lastPlayedProvider.id = "a"

        val viewModel = viewModel(requestedId = null)
        dispatcher.scheduler.runCurrent()

        assertEquals("a", viewModel.uiState.value.item?.id)
        assertEquals(listOf("file:///private/media/a.mp4"), engine.prepareCalls)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `opening an item remembers it as the last played one`() = runTest {
        libraryRepository.setItems(listOf(item("a")))

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertEquals("a", lastPlayedProvider.id)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Player -> Library navigation lifecycle ----------------------------------------------

    @Test
    fun `leaving the screen pauses playback and persists position but does not release the engine`() = runTest {
        // Mirrors PlayerScreen's onDispose call: the composable can leave composition (tab
        // switch, back navigation) while the ViewModel itself survives on a saved back-stack
        // entry, so this must stop audio/persist progress without tearing down the engine.
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(isPlaying = true, positionMs = 20_000L)
        dispatcher.scheduler.runCurrent()

        viewModel.onScreenLeft()
        dispatcher.scheduler.runCurrent()

        assertTrue(engine.pauseCalled)
        assertEquals(listOf("a" to 20_000L), libraryRepository.updatedPositions)
        assertTrue(!engine.released)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `clearing the view model releases the engine and persists the final position`() = runTest {
        // The real teardown (navController.popBackStack() destroying the entry once the
        // NavHost's exit transition finishes) reaches PlayerViewModel.onCleared via the
        // NavBackStackEntry's own ViewModelStore.clear() — not onScreenLeft, which only pauses.
        // ViewModel.clear() itself is internal to the lifecycle-viewmodel module, so a
        // same-module ViewModelStore is the only way to reach onCleared() from app code.
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(positionMs = 33_000L)
        dispatcher.scheduler.runCurrent()

        val store = ViewModelStore()
        store.put("player", viewModel)
        store.clear()

        assertTrue(engine.released)
        assertEquals(listOf("a" to 33_000L), libraryRepository.updatedPositions)
    }

    @Test
    fun `clearing the view model with no active playback does not persist a position`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        libraryRepository.existingIds = emptySet()
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        val store = ViewModelStore()
        store.put("player", viewModel)
        store.clear()

        assertTrue(libraryRepository.updatedPositions.isEmpty())
    }

    // --- -10s/+10s seek -----------------------------------------------------------------

    @Test
    fun `seekBy clamps within the item's duration bounds`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(positionMs = 5_000L, durationMs = 10_000L)
        dispatcher.scheduler.runCurrent()

        viewModel.seekBy(10_000L) // would overshoot past the end
        dispatcher.scheduler.runCurrent()
        assertEquals(10_000L, engine.seekCalls.last())

        viewModel.seekBy(-100_000L) // would undershoot past zero
        dispatcher.scheduler.runCurrent()
        assertEquals(0L, engine.seekCalls.last())
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Loop / resize mode ---------------------------------------------------------------

    @Test
    fun `toggling loop flips the engine's looping state`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        viewModel.onLoopToggled()
        dispatcher.scheduler.runCurrent()
        assertTrue(engine.state.value.isLooping)

        viewModel.onLoopToggled()
        dispatcher.scheduler.runCurrent()
        assertTrue(!engine.state.value.isLooping)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `selecting a resize mode updates ui state only, without touching the engine`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        viewModel.onResizeModeSelected(VideoResizeMode.ZOOM)
        dispatcher.scheduler.runCurrent()

        assertEquals(VideoResizeMode.ZOOM, viewModel.uiState.value.resizeMode)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Subtitle style -----------------------------------------------------------------------

    @Test
    fun `subtitle style defaults to Clean`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertEquals(SubtitleStyle.CLEAN, viewModel.uiState.value.subtitleStyle)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `selecting a subtitle style persists it and reflects back into ui state`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        viewModel.onSubtitleStyleSelected(SubtitleStyle.OUTLINED)
        dispatcher.scheduler.runCurrent()

        assertEquals(SubtitleStyle.OUTLINED, viewModel.uiState.value.subtitleStyle)
        assertEquals(SubtitleStyle.OUTLINED, subtitleStyleProvider.subtitleStyle.value)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a subtitle style already persisted from a previous session is reflected on load`() = runTest {
        subtitleStyleProvider = FakeSubtitleStyleProvider(initial = SubtitleStyle.CLASSIC)
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertEquals(SubtitleStyle.CLASSIC, viewModel.uiState.value.subtitleStyle)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Player preferences ---------------------------------------------------------------

    @Test
    fun `resume playback is skipped when the preference is disabled`() = runTest {
        playerPreferencesProvider = FakePlayerPreferencesProvider(PlayerPreferences(resumePlaybackEnabled = false))
        libraryRepository.setItems(listOf(item("a", lastPositionMs = 42_000L)))

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertTrue(engine.seekCalls.isEmpty())
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a configured default playback speed is applied when an item loads`() = runTest {
        playerPreferencesProvider = FakePlayerPreferencesProvider(PlayerPreferences(defaultPlaybackSpeed = 1.5f))
        libraryRepository.setItems(listOf(item("a")))

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertEquals(1.5f, engine.state.value.playbackSpeed)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `auto-fullscreen-on-landscape enters fullscreen once the real aspect ratio is known`() = runTest {
        playerPreferencesProvider = FakePlayerPreferencesProvider(PlayerPreferences(autoFullscreenLandscape = true))
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(videoAspectRatio = 16f / 9f)
        dispatcher.scheduler.runCurrent()

        assertTrue(viewModel.uiState.value.isFullscreen)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `auto-fullscreen-on-landscape does nothing for portrait content`() = runTest {
        playerPreferencesProvider = FakePlayerPreferencesProvider(PlayerPreferences(autoFullscreenLandscape = true))
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(videoAspectRatio = 9f / 16f)
        dispatcher.scheduler.runCurrent()

        assertTrue(!viewModel.uiState.value.isFullscreen)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `disabling auto-advance stops at the end of an item instead of loading the next one`() = runTest {
        playerPreferencesProvider = FakePlayerPreferencesProvider(PlayerPreferences(autoAdvancePlaylist = false))
        val a = item("a")
        val b = item("b")
        libraryRepository.setItems(listOf(a, b))
        libraryRepository.playlistSiblings = listOf(a, b)
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(isEnded = true, isPlaying = false)
        dispatcher.scheduler.runCurrent()

        assertEquals("a", viewModel.uiState.value.item?.id)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Preferred audio language -----------------------------------------------------------

    @Test
    fun `a stored preferred audio language is applied automatically when a matching track exists`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        audioPreferenceProvider.languageCode = "es"
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(
            availableAudioTracks = listOf(
                MediaTrackInfo(id = "0:0", languageCode = "en", label = null, isDefault = true),
                MediaTrackInfo(id = "0:1", languageCode = "es", label = null, isDefault = false),
            ),
            selectedAudioTrackId = "0:0",
        )
        dispatcher.scheduler.runCurrent()

        assertEquals("0:1", engine.state.value.selectedAudioTrackId)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `selecting an audio track with a language code persists it as the preferred language`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(
            availableAudioTracks = listOf(MediaTrackInfo(id = "0:0", languageCode = "ja", label = null, isDefault = true)),
        )
        dispatcher.scheduler.runCurrent()

        viewModel.onAudioTrackSelected("0:0")
        dispatcher.scheduler.runCurrent()

        assertEquals("ja", audioPreferenceProvider.languageCode)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Playlist previous/next -------------------------------------------------------------

    @Test
    fun `standalone media never exposes previous or next`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertTrue(!viewModel.uiState.value.hasPrevious)
        assertTrue(!viewModel.uiState.value.hasNext)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a playlist item exposes previous next and preserves order when navigating`() = runTest {
        val a = item("a")
        val b = item("b")
        val c = item("c")
        libraryRepository.setItems(listOf(a, b, c))
        libraryRepository.playlistSiblings = listOf(a, b, c)

        val viewModel = viewModel("b")
        dispatcher.scheduler.runCurrent()

        assertTrue(viewModel.uiState.value.hasPrevious)
        assertTrue(viewModel.uiState.value.hasNext)

        viewModel.onNext()
        dispatcher.scheduler.runCurrent()
        assertEquals("c", viewModel.uiState.value.item?.id)

        viewModel.onPrevious()
        dispatcher.scheduler.runCurrent()
        assertEquals("b", viewModel.uiState.value.item?.id)

        assertEquals(
            listOf("file:///private/media/b.mp4", "file:///private/media/c.mp4", "file:///private/media/b.mp4"),
            engine.prepareCalls,
        )
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Completed playback -----------------------------------------------------------------

    @Test
    fun `reaching the end of a playlist item auto-advances to the next one`() = runTest {
        val a = item("a")
        val b = item("b")
        libraryRepository.setItems(listOf(a, b))
        libraryRepository.playlistSiblings = listOf(a, b)

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(isEnded = true, isPlaying = false)
        dispatcher.scheduler.runCurrent()

        assertEquals("b", viewModel.uiState.value.item?.id)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `reaching the end of standalone media does not auto-advance`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(isEnded = true, isPlaying = false)
        dispatcher.scheduler.runCurrent()

        assertEquals("a", viewModel.uiState.value.item?.id)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `tapping play after standalone media ends replays from the start`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(isEnded = true, isPlaying = false, positionMs = 60_000L)
        dispatcher.scheduler.runCurrent()

        viewModel.onPlayPauseToggled()
        dispatcher.scheduler.runCurrent()

        assertEquals(0L, engine.seekCalls.last())
        assertTrue(engine.playCalled)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Sleep timer -------------------------------------------------------------------------

    @Test
    fun `selecting the end-of-media sleep timer option pauses without auto-advancing at the end`() = runTest {
        val a = item("a")
        val b = item("b")
        libraryRepository.setItems(listOf(a, b))
        libraryRepository.playlistSiblings = listOf(a, b)

        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        viewModel.onSleepTimerSelected(SleepTimerOption.END_OF_MEDIA)
        dispatcher.scheduler.runCurrent()

        engine.state.value = engine.state.value.copy(isEnded = true, isPlaying = false)
        dispatcher.scheduler.runCurrent()

        assertEquals("a", viewModel.uiState.value.item?.id)
        assertEquals(SleepTimerOption.OFF, viewModel.uiState.value.sleepTimer)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a fixed-duration sleep timer pauses playback once it elapses`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        viewModel.onSleepTimerSelected(SleepTimerOption.MIN_15)
        dispatcher.scheduler.advanceTimeBy(15 * 60_000L + 1_000L)
        dispatcher.scheduler.runCurrent()

        assertTrue(engine.pauseCalled)
        assertEquals(SleepTimerOption.OFF, viewModel.uiState.value.sleepTimer)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Long-press-to-2x gesture ------------------------------------------------------------

    @Test
    fun `engaging the long-press gesture jumps to 2x speed`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(playbackSpeed = 1.5f)
        dispatcher.scheduler.runCurrent()

        viewModel.onLongPressSpeedEngaged()
        dispatcher.scheduler.runCurrent()

        assertEquals(2f, engine.state.value.playbackSpeed)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `releasing the long-press gesture restores the exact speed from before it, not just 1x`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(playbackSpeed = 1.5f)
        dispatcher.scheduler.runCurrent()

        viewModel.onLongPressSpeedEngaged()
        dispatcher.scheduler.runCurrent()
        viewModel.onLongPressSpeedReleased()
        dispatcher.scheduler.runCurrent()

        assertEquals(1.5f, engine.state.value.playbackSpeed)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `engaging the long-press gesture twice in a row does not overwrite the remembered speed with 2x`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(playbackSpeed = 0.75f)
        dispatcher.scheduler.runCurrent()

        viewModel.onLongPressSpeedEngaged()
        dispatcher.scheduler.runCurrent()
        viewModel.onLongPressSpeedEngaged() // e.g. a duplicate call — must not clobber the remembered pre-boost speed with the current (2x) one
        dispatcher.scheduler.runCurrent()
        viewModel.onLongPressSpeedReleased()
        dispatcher.scheduler.runCurrent()

        assertEquals(0.75f, engine.state.value.playbackSpeed)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `releasing without a prior engage is a no-op`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        engine.state.value = engine.state.value.copy(playbackSpeed = 1f)
        dispatcher.scheduler.runCurrent()

        viewModel.onLongPressSpeedReleased()
        dispatcher.scheduler.runCurrent()

        assertEquals(1f, engine.state.value.playbackSpeed)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- App Lock ---------------------------------------------------------------------------

    @Test
    fun `playback pauses the moment the app lock engages`() = runTest {
        libraryRepository.setItems(listOf(item("a")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        assertTrue(engine.state.value.isPlaying)

        appLockManager.lockNow()
        dispatcher.scheduler.runCurrent()

        assertTrue(!engine.state.value.isPlaying)
        viewModel.cancelBackgroundWorkForTesting()
    }

    // --- Audio-only presentation --------------------------------------------------------------

    @Test
    fun `an audio item is audio-only before real track metadata arrives`() = runTest {
        libraryRepository.setItems(listOf(item("a", mediaType = MediaType.AUDIO)))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertTrue(viewModel.uiState.value.isAudioOnly)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `a video item is not audio-only`() = runTest {
        libraryRepository.setItems(listOf(item("a", mediaType = MediaType.VIDEO)))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()

        assertTrue(!viewModel.uiState.value.isAudioOnly)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `real engine track metadata overrides a stale stored media type`() = runTest {
        // The item claims AUDIO, but the engine reports a real video track once tracks are
        // known — the live stream should win, per this milestone's "don't just guess" rule.
        libraryRepository.setItems(listOf(item("a", mediaType = MediaType.AUDIO)))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        assertTrue(viewModel.uiState.value.isAudioOnly)

        engine.state.value = engine.state.value.copy(hasVideoTrack = true)
        dispatcher.scheduler.runCurrent()

        assertTrue(!viewModel.uiState.value.isAudioOnly)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `engine confirming no video track overrides a stale VIDEO media type`() = runTest {
        libraryRepository.setItems(listOf(item("a", mediaType = MediaType.VIDEO)))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        assertTrue(!viewModel.uiState.value.isAudioOnly)

        engine.state.value = engine.state.value.copy(hasVideoTrack = false)
        dispatcher.scheduler.runCurrent()

        assertTrue(viewModel.uiState.value.isAudioOnly)
        viewModel.cancelBackgroundWorkForTesting()
    }

    @Test
    fun `persisted authored sidecar is passed to actual playback preparation`() = runTest {
        libraryRepository.setItems(listOf(item("a").copy(subtitleUri = "file:///private/caption.vtt", subtitleMimeType = "text/vtt", subtitleLanguage = "hi")))
        val viewModel = viewModel("a")
        dispatcher.scheduler.runCurrent()
        assertEquals("file:///private/caption.vtt", engine.preparedSubtitle?.uri)
        assertEquals("hi", engine.preparedSubtitle?.language)
        viewModel.cancelBackgroundWorkForTesting()
    }
}
