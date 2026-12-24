package com.android.purebilibili.feature.video.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.android.purebilibili.core.plugin.PluginManager
import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.data.model.response.Durl
import com.android.purebilibili.data.model.response.PlayUrlData
import com.android.purebilibili.data.model.response.VideoTag
import com.android.purebilibili.data.model.response.ViewInfo
import com.android.purebilibili.data.repository.VideoRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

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
            answerPlayUrlWith(PlayUrlData(quality = 32, durl = listOf(Durl(url = "https://example.com/new.mp4"))))
            val newPlayer = player()

            returnToNewPlayer(owner, newPlayer)

            val state = owner.uiState.value as VideoPlaybackUiState.Success
            assertEquals("https://example.com/new.mp4", state.playUrl)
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

    private fun answerPlayUrlWith(data: PlayUrlData?) = coEvery {
        VideoRepository.getPlayUrlDataForPlaybackTransition(any(), any(), any(), any())
    } returns data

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
        block: suspend TestScope.(VideoPlaybackViewModel, ExoPlayer) -> Unit,
    ) {
        mockkObject(SettingsManager, PluginManager, VideoRepository)
        val application = mockk<Application>(relaxed = true)
        every { application.applicationContext } returns application
        every { SettingsManager.getPlaybackCdnPreference(application) } returns flowOf("base_url")
        every { PluginManager.pluginsFlow } returns MutableStateFlow(emptyList())
        every { PluginManager.getEnabledPlayerPlugins() } returns emptyList()
        val owner = VideoPlaybackViewModel(application)
        try {
            val firstPlayer = player()
            owner.attachPlayer(firstPlayer)
            owner.showLoadedVideo(playUrl)
            runCurrent()
            block(owner, firstPlayer)
        } finally {
            owner.viewModelScope.cancel()
            unmockkObject(SettingsManager, PluginManager, VideoRepository)
        }
    }

    private fun player() = mockk<ExoPlayer>(relaxed = true).also { player ->
        every { player.playbackState } returns Player.STATE_IDLE
        every { player.playerError } returns null
        every { player.mediaItemCount } returns 0
    }

    private fun VideoPlaybackViewModel.reload() = loadVideo(bvid = BVID, cid = CID, autoPlay = true)

    @Suppress("UNCHECKED_CAST")
    private fun VideoPlaybackViewModel.showLoadedVideo(playUrl: String) {
        val field = javaClass.getDeclaredField("_uiState").apply { isAccessible = true }
        (field.get(this) as MutableStateFlow<VideoPlaybackUiState>).value = VideoPlaybackUiState.Success(
            info = ViewInfo(bvid = BVID, cid = CID),
            playUrl = playUrl,
            currentQuality = 32,
            currentAudioLang = "en",
            subtitlePrimaryLanguage = "zh",
            videoTags = listOf(VideoTag(tag_name = "tag")),
        )
    }

    private companion object {
        const val BVID = "BV1return"
        const val CID = 7L
        const val EXPIRED_URL = "https://example.com/video.mp4?deadline=1"
    }
}
