package com.android.purebilibili.feature.video.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.android.purebilibili.core.player.policy.PlaybackQualityMode
import com.android.purebilibili.core.plugin.PluginManager
import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.data.model.VideoLoadError
import com.android.purebilibili.data.model.response.Dash
import com.android.purebilibili.data.model.response.DashVideo
import com.android.purebilibili.data.model.response.Durl
import com.android.purebilibili.data.model.response.Page
import com.android.purebilibili.data.model.response.PlayUrlData
import com.android.purebilibili.data.model.response.VideoTag
import com.android.purebilibili.data.model.response.ViewInfo
import com.android.purebilibili.data.repository.VideoRepository
import com.android.purebilibili.feature.video.usecase.VideoPlaybackUseCase
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkObject
import io.mockk.unmockkStatic
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A page two or more levels down leaves composition and releases its player, but keeps this
 * ViewModel. When it is returned to, it builds a new player that is attached only once the entry
 * gate opens, so the loaded video must not be restored before that.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VideoPlaybackViewModelReturnRestoreTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setup() { Dispatchers.setMain(dispatcher) }
    @AfterTest fun teardown() { Dispatchers.resetMain() }

    @Test fun rebuiltPageRestoresItsVideoIntoTheNewPlayer() = runTest(dispatcher) {
        withLoadedPage { owner, releasedPlayer ->
            val newPlayer = player()

            owner.setPlaybackPreparationAllowed(false)
            owner.reload()
            runCurrent()
            owner.attachPlayer(newPlayer)
            owner.setPlaybackPreparationAllowed(true)
            runCurrent()

            verify(exactly = 0) { releasedPlayer.setMediaItem(any<MediaItem>()) }
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
            verify { newPlayer.prepare() }
        }
    }

    @Test fun pageThatIsCoveredAgainDoesNotStartItsVideo() = runTest(dispatcher) {
        withLoadedPage { owner, _ ->
            val newPlayer = player()

            owner.setPlaybackPreparationAllowed(false)
            owner.reload()
            runCurrent()
            owner.cancelPendingVideoLoad()
            owner.attachPlayer(newPlayer)
            owner.setPlaybackPreparationAllowed(true)
            runCurrent()

            verify(exactly = 0) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun repeatedReturnsRestoreTheVideoOnlyOnce() = runTest(dispatcher) {
        withLoadedPage { owner, _ ->
            val newPlayer = player()

            owner.setPlaybackPreparationAllowed(false)
            owner.reload()
            owner.reload()
            runCurrent()
            owner.attachPlayer(newPlayer)
            owner.setPlaybackPreparationAllowed(true)
            runCurrent()

            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun pageThatKeptItsPlayerRestoresAtOnce() = runTest(dispatcher) {
        withLoadedPage { owner, keptPlayer ->
            owner.setPlaybackPreparationAllowed(true)
            owner.reload()

            verify(exactly = 1) { keptPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun lateReturnGetsNewLinksAndKeepsThePage() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS)
            val newPlayer = player()

            returnToNewPlayer(owner, newPlayer)

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals(NEW_URL, state.playUrl)
            assertEquals(listOf("tag"), state.videoTags.map { it.tag_name })
            assertEquals("en", state.currentAudioLang)
            assertEquals("zh", state.subtitlePrimaryLanguage)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
            coVerify(exactly = 1) { VideoRepository.getPlayUrlDataForPlaybackTransition(BVID, CID, 32, "en") }
        }
    }

    @Test fun lateReturnWithoutNetworkKeepsThePage() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(null)
            val newPlayer = player()

            returnToNewPlayer(owner, newPlayer)

            assertEquals(EXPIRED_URL, (owner.uiState.value as VideoPlaybackUiState.Success).playUrl)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun expiredLinksDoNotInterruptAPlayerThatIsStillFine() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, keptPlayer ->
            answerPlayUrlWith(null)
            every { keptPlayer.playbackState } returns Player.STATE_READY
            every { keptPlayer.mediaItemCount } returns 1
            owner.setPlaybackPreparationAllowed(true)
            owner.reload()
            runCurrent()

            coVerify(exactly = 0) { VideoRepository.getPlayUrlDataForPlaybackTransition(any(), any(), any(), any()) }
            verify(exactly = 0) { keptPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun qualityMissingFromTheGeneralAnswerIsAskedForByItself() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL, quality = 125) { owner, _ ->
            answerPlayUrlWith(PlayUrlData(quality = 80, durl = listOf(Durl(url = "https://example.com/80.mp4"))))
            coEvery { VideoRepository.getPlayUrlData(BVID, CID, 125, "en") } returns
                PlayUrlData(quality = 125, durl = listOf(Durl(url = "https://example.com/125.mp4")))

            returnToNewPlayer(owner, player())

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals(125, state.currentQuality)
            assertEquals("https://example.com/125.mp4", state.playUrl)
        }
    }

    @Test fun qualityChosenWhileTheLinksAreFetchedStays() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            val dash = Dash(video = listOf(80, 32).map { DashVideo(id = it, baseUrl = "https://example.com/$it.m4s") })
            answerPlayUrlWith(PlayUrlData(quality = 80, dash = dash), afterMs = 1_000L)
            returnToNewPlayer(owner, player())

            owner.show((owner.uiState.value as VideoPlaybackUiState.Success).copy(currentQuality = 80))
            advanceTimeBy(1_001L)

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals(80, state.currentQuality)
            assertEquals("https://example.com/80.m4s", state.playUrl)
        }
    }

    @Test fun qualityThatBroughtItsOwnLinksIsNotReplaced() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            answerHdrWith(HDR_LINKS)
            val newPlayer = loadingPlayer()
            returnToNewPlayer(owner, newPlayer)

            owner.chooseHdr()
            advanceTimeBy(1_001L)

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals(125, state.currentQuality)
            assertEquals(HDR_URL, state.playUrl)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun qualityChosenAfterARetryIsLoadedOnlyOnce() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            answerHdrWith(HDR_LINKS)
            val failedPlayer = loadingPlayer()
            owner.setPlaybackPreparationAllowed(true)
            owner.attachPlayer(failedPlayer)
            owner.reload()
            owner.retry()
            runCurrent()

            owner.chooseHdr()
            advanceTimeBy(1_001L)

            assertEquals(HDR_URL, (owner.uiState.value as VideoPlaybackUiState.Success).playUrl)
            verify(exactly = 1) { failedPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun newLinksWaitForAQualityThatIsStillLoading() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            answerHdrWith(HDR_LINKS, afterMs = 2_000L)
            val newPlayer = loadingPlayer()
            returnToNewPlayer(owner, newPlayer)

            owner.chooseHdr()
            advanceTimeBy(1_500L)
            verify(exactly = 0) { newPlayer.setMediaItem(any<MediaItem>()) }
            advanceTimeBy(1_000L)

            assertEquals(HDR_URL, (owner.uiState.value as VideoPlaybackUiState.Success).playUrl)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun failedQualityChangeStillGetsTheNewLinks() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            answerHdrWith(null, afterMs = 2_000L)
            val newPlayer = loadingPlayer()
            returnToNewPlayer(owner, newPlayer)

            owner.chooseHdr()
            advanceTimeBy(2_001L)

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals(NEW_URL, state.playUrl)
            assertEquals(32, state.currentQuality)
            assertEquals(PlaybackQualityMode.AUTO, state.playbackQualityMode)
            assertFalse(state.isQualitySwitching)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun returnWithValidLinksDoesNotWaitForAQuality() = runTest(dispatcher) {
        withLoadedPage { owner, _ ->
            answerHdrWith(HDR_LINKS, afterMs = 2_000L)
            owner.chooseHdr()
            runCurrent()
            val newPlayer = loadingPlayer()

            returnToNewPlayer(owner, newPlayer)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
            advanceTimeBy(2_001L)

            assertEquals(HDR_URL, (owner.uiState.value as VideoPlaybackUiState.Success).playUrl)
        }
    }

    @Test fun qualityOfAnExpiredListIsAskedForAgain() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            answerHdrWith(HDR_LINKS)
            returnToNewPlayer(owner, loadingPlayer())

            owner.chooseHdr(cached = listOf(125, 32).map {
                DashVideo(id = it, baseUrl = "https://example.com/old$it.m4s?deadline=1")
            })
            runCurrent()

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals(125, state.currentQuality)
            assertEquals(HDR_URL, state.playUrl)
        }
    }

    @Test fun qualityChangeKeepsTheAudioLanguage() = runTest(dispatcher) {
        withLoadedPage { owner, _ ->
            answerHdrWith(HDR_LINKS)
            owner.setPlaybackPreparationAllowed(true)
            owner.reload()

            owner.chooseHdr()
            runCurrent()

            coVerify(exactly = 1) { VideoRepository.getPlayUrlData(BVID, CID, 125, "en") }
        }
    }

    @Test fun pauseWhileAQualityLoadsCounts() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            answerHdrWith(HDR_LINKS, afterMs = 2_000L)
            val newPlayer = loadingPlayer()
            var playWhenReady = false
            every { newPlayer.playWhenReady } answers { playWhenReady }
            every { newPlayer.playWhenReady = any() } answers { playWhenReady = firstArg() }
            every { newPlayer.play() } answers { playWhenReady = true }
            returnToNewPlayer(owner, newPlayer)

            owner.chooseHdr()
            runCurrent()
            newPlayer.playWhenReady = false
            advanceTimeBy(2_001L)

            assertEquals(125, (owner.uiState.value as VideoPlaybackUiState.Success).currentQuality)
            assertFalse(playWhenReady)
        }
    }

    @Test fun audioQualityChosenWhileTheLinksAreFetchedKeepsThePosition() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, releasedPlayer ->
            every { releasedPlayer.currentPosition } returns 90_000L
            every { releasedPlayer.mediaItemCount } returns 1
            owner.saveCurrentPosition()
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            coEvery { VideoRepository.getPlayUrlData(BVID, CID, 32, any()) } returns NEW_LINKS
            val newPlayer = loadingPlayer()
            returnToNewPlayer(owner, newPlayer)

            owner.setAudioQuality(30280)
            runCurrent()

            verify { newPlayer.seekTo(90_000L) }
        }
    }

    @Test fun pauseWhileTheLinksAreFetchedCounts() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            val newPlayer = player()
            var playWhenReady = false
            every { newPlayer.playWhenReady } answers { playWhenReady }
            every { newPlayer.playWhenReady = any() } answers { playWhenReady = firstArg() }
            returnToNewPlayer(owner, newPlayer)
            assertTrue(playWhenReady)

            newPlayer.playWhenReady = false
            advanceTimeBy(1_001L)

            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
            assertFalse(playWhenReady)
        }
    }

    @Test fun failedPartSwitchStillBringsThePageBack() = runTest(dispatcher) {
        withLoadedPage(EXPIRED_URL) { owner, _ ->
            answerPlayUrlWith(NEW_LINKS, afterMs = 1_000L)
            coEvery { VideoRepository.getPlayUrlDataForPlaybackTransition(BVID, 8L, any(), any()) } coAnswers {
                delay(2_000L)
                null
            }
            val newPlayer = player()
            returnToNewPlayer(owner, newPlayer)

            owner.switchPage(1)
            advanceTimeBy(1_500L)
            verify(exactly = 0) { newPlayer.setMediaItem(any<MediaItem>()) }
            advanceTimeBy(1_000L)

            assertEquals(NEW_URL, (owner.uiState.value as VideoPlaybackUiState.Success).playUrl)
            verify(exactly = 1) { newPlayer.setMediaItem(any<MediaItem>()) }
        }
    }

    @Test fun retryAfterAFailedLoadIgnoresThePreviousVideosPosition() = runTest(dispatcher) {
        withLoadedPage { owner, player ->
            owner.setPlaybackPreparationAllowed(true)
            owner.reload()
            // The next video failed to load, so the player still holds the one before it.
            owner.show(VideoPlaybackUiState.Error(VideoLoadError.NetworkError))
            every { player.currentPosition } returns 600_000L

            owner.retry()

            assertEquals(0L, owner.playbackUseCase().getCachedPosition(BVID, CID))
        }
    }

    @Test fun retryContinuesWhereTheVideoFailed() = runTest(dispatcher) {
        withLoadedPage { owner, player ->
            owner.setPlaybackPreparationAllowed(true)
            owner.reload()
            every { player.playerError } returns mockk(relaxed = true)
            every { player.currentPosition } returns 120_000L

            owner.retry()
            runCurrent()

            verify { player.seekTo(120_000L) }
        }
    }

    private fun answerHdrWith(data: PlayUrlData?, afterMs: Long = 0L) = coEvery {
        VideoRepository.getPlayUrlData(BVID, CID, 125, any())
    } coAnswers {
        delay(afterMs)
        data
    }

    private fun VideoPlaybackViewModel.chooseHdr(cached: List<DashVideo> = emptyList()) {
        show((uiState.value as VideoPlaybackUiState.Success).copy(
            isLoggedIn = true, isVip = true, qualityIds = listOf(125, 32), cachedDashVideos = cached,
        ))
        changeQuality(125)
    }

    private fun answerPlayUrlWith(data: PlayUrlData?, afterMs: Long = 0L) = coEvery {
        VideoRepository.getPlayUrlDataForPlaybackTransition(any(), any(), any(), any())
    } coAnswers {
        delay(afterMs)
        data
    }

    private fun TestScope.returnToNewPlayer(owner: VideoPlaybackViewModel, newPlayer: ExoPlayer) {
        owner.setPlaybackPreparationAllowed(false)
        owner.reload()
        runCurrent()
        owner.attachPlayer(newPlayer)
        owner.setPlaybackPreparationAllowed(true)
        runCurrent()
    }

    private suspend fun TestScope.withLoadedPage(
        playUrl: String = "https://example.com/video.mp4",
        quality: Int = 32,
        block: suspend TestScope.(VideoPlaybackViewModel, ExoPlayer) -> Unit,
    ) {
        mockkObject(SettingsManager, PluginManager, VideoRepository)
        mockkStatic(Uri::class)
        every { Uri.parse(any()) } returns mockk(relaxed = true)
        val application = mockk<Application>(relaxed = true)
        every { application.applicationContext } returns application
        every { SettingsManager.getPlaybackCdnPreference(application) } returns flowOf("base_url")
        every { PluginManager.pluginsFlow } returns MutableStateFlow(emptyList())
        every { PluginManager.getEnabledPlayerPlugins() } returns emptyList()
        val owner = VideoPlaybackViewModel(application)
        try {
            val firstPlayer = player()
            owner.attachPlayer(firstPlayer)
            owner.show(loadedVideo(playUrl, quality))
            runCurrent()
            block(owner, firstPlayer)
        } finally {
            owner.viewModelScope.cancel()
            unmockkObject(SettingsManager, PluginManager, VideoRepository)
            unmockkStatic(Uri::class)
        }
    }

    private fun player() = mockk<ExoPlayer>(relaxed = true).also { player ->
        every { player.playbackState } returns Player.STATE_IDLE
        every { player.playerError } returns null
        every { player.mediaItemCount } returns 0
    }

    /** A player that reports its media once it has been prepared. */
    private fun loadingPlayer() = player().also { player ->
        var prepared = false
        every { player.prepare() } answers { prepared = true }
        every { player.playbackState } answers { if (prepared) Player.STATE_BUFFERING else Player.STATE_IDLE }
        every { player.mediaItemCount } answers { if (prepared) 1 else 0 }
    }

    private fun VideoPlaybackViewModel.reload() = loadVideo(bvid = BVID, cid = CID, autoPlay = true)

    @Suppress("UNCHECKED_CAST")
    private fun VideoPlaybackViewModel.show(state: VideoPlaybackUiState) {
        val field = javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
        (field.get(this) as MutableStateFlow<VideoPlaybackUiState>).value = state
    }

    private fun VideoPlaybackViewModel.playbackUseCase() =
        javaClass.getDeclaredField("playbackUseCase").apply { isAccessible = true }.get(this) as VideoPlaybackUseCase

    private fun loadedVideo(playUrl: String, quality: Int) = VideoPlaybackUiState.Success(
        info = ViewInfo(bvid = BVID, cid = CID, pages = listOf(Page(cid = CID), Page(cid = 8L))),
        playUrl = playUrl,
        currentQuality = quality,
        currentAudioLang = "en",
        subtitlePrimaryLanguage = "zh",
        videoTags = listOf(VideoTag(tag_name = "tag")),
    )

    private companion object {
        const val BVID = "BV1return"
        const val CID = 7L
        const val EXPIRED_URL = "https://example.com/video.mp4?deadline=1"
        const val NEW_URL = "https://example.com/new.mp4"
        const val HDR_URL = "https://example.com/125.mp4"
        val NEW_LINKS = PlayUrlData(quality = 32, durl = listOf(Durl(url = NEW_URL)))
        val HDR_LINKS = PlayUrlData(quality = 125, durl = listOf(Durl(url = HDR_URL)))
    }
}
