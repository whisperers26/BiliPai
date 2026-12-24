package com.android.purebilibili.feature.video.player

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.MutableState
import androidx.core.content.ContextCompat
import androidx.media3.exoplayer.ExoPlayer
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Live rooms and bangumi pages share the session with videos but have no BVID of their own. */
class MiniPlayerManagerPageSessionTest {
    private lateinit var manager: MiniPlayerManager

    @BeforeTest
    fun setUp() {
        mockkStatic(ContextCompat::class)
        every { ContextCompat.registerReceiver(any(), any(), any(), any()) } returns null
        val context = mockk<Context>(relaxed = true)
        every { context.getSystemService(Context.NOTIFICATION_SERVICE) } returns
            mockk<NotificationManager>(relaxed = true)
        every { context.startService(any()) } returns ComponentName("com.android.purebilibili", "PlaybackService")
        manager = MiniPlayerManager::class.java.getDeclaredConstructor(Context::class.java)
            .apply { isAccessible = true }.newInstance(context)
    }

    @AfterTest
    fun tearDown() {
        sessionPlayer.value = null
        miniMode.value = false
        manager.release()
        unmockkAll()
    }

    @Test
    fun `closing video leaves the live room or bangumi that took the session back alone`() {
        val page = playingPlayer()
        PagePlaybackSession(manager, page).onPageResumed()
        takeSession(page)

        manager.markLeavingByNavigation(expectedBvid = "BV_closing")

        verify(exactly = 0) { page.pause() }
        verify(exactly = 0) { page.volume = 0f }
        assertSame(page, manager.player)
    }

    @Test
    fun `closing video still stops a live room that has no page left to control it`() {
        val detached = playingPlayer()
        sessionPlayer.value = detached

        manager.markLeavingByNavigation(expectedBvid = "BV_closing")

        verify { detached.pause() }
        assertNull(manager.player)
    }

    @Test
    fun `video opened on top pauses the page player but never releases it`() {
        val page = playingPlayer()
        PagePlaybackSession(manager, page).onPageResumed()
        takeSession(page)

        takeSession(playingPlayer())

        verify(exactly = 1) { page.pause() }
        verify(exactly = 0) { page.stop() }
        verify(exactly = 0) { page.release() }
    }

    @Test
    fun `returning page asks for the session again and resumes what the video interrupted`() {
        val page = playingPlayer()
        val session = PagePlaybackSession(manager, page)
        session.onPageResumed()
        takeSession(page)
        session.onPagePaused()
        takeSession(playingPlayer())
        assertFalse(session.mayRegisterSession)
        val claims = session.claimGeneration

        session.onPageResumed()

        assertTrue(session.mayRegisterSession)
        assertEquals(claims + 1, session.claimGeneration)
        verify(exactly = 1) { page.play() }

        // Coming back from the background later is not another return from a video.
        takeSession(page)
        session.onPagePaused()
        session.onPageResumed()
        assertEquals(claims + 1, session.claimGeneration)
        verify(exactly = 1) { page.play() }
    }

    @Test
    fun `returning page stays paused when the user had paused it`() {
        val page = playingPlayer()
        val session = PagePlaybackSession(manager, page)
        session.onPageResumed()
        takeSession(page)
        every { page.playWhenReady } returns false
        session.onPagePaused()
        takeSession(playingPlayer())

        session.onPageResumed()

        verify(exactly = 0) { page.play() }
    }

    @Test
    fun `page rebuilt under another one neither plays nor takes the session until it is on top`() {
        val page = mockk<ExoPlayer>(relaxed = true)
        val session = PagePlaybackSession(manager, page)

        assertFalse(session.hasReachedTop)
        assertFalse(session.mayRegisterSession)
        assertEquals(0, session.claimGeneration)
        assertFalse(manager.isPlayerRetainedByPage(page))
        verify(exactly = 0) { page.playWhenReady = true }

        session.onPageResumed()

        assertTrue(session.hasReachedTop)
        assertTrue(session.mayRegisterSession)
        verify(exactly = 1) { page.playWhenReady = true }
    }

    @Test
    fun `page player is released exactly once when its page goes away`() {
        // Still under the page on top, holding the session, and after a video took the session.
        for (state in listOf("never on top", "holds session", "replaced")) {
            val page = playingPlayer()
            val session = PagePlaybackSession(manager, page)
            if (state != "never on top") {
                session.onPageResumed()
                takeSession(page)
            }
            if (state == "replaced") takeSession(playingPlayer())

            session.dispose()

            verify(exactly = 1) { page.release() }
            assertFalse(manager.isPlayerManaged(page), state)
            assertFalse(manager.isPlayerRetainedByPage(page), state)
            sessionPlayer.value = null
        }
    }

    @Test
    fun `mini window keeps the player of its closed live page`() {
        val page = playingPlayer()
        val session = PagePlaybackSession(manager, page)
        session.onPageResumed()
        takeSession(page)
        miniMode.value = true

        session.dispose()

        verify(exactly = 0) { page.release() }
        assertSame(page, manager.player)

        takeSession(playingPlayer())
        verify(exactly = 1) { page.release() }
    }

    private fun playingPlayer(): ExoPlayer = mockk(relaxed = true) { every { playWhenReady } returns true }

    /** The part of setVideoInfo/setLiveInfo that swaps players; the rest needs a real MediaSession. */
    private fun takeSession(player: ExoPlayer) {
        MiniPlayerManager::class.java.getDeclaredMethod("replaceExternalPlayer", ExoPlayer::class.java)
            .apply { isAccessible = true }.invoke(manager, player)
    }

    private val sessionPlayer: MutableState<ExoPlayer?> get() = managerState("_externalPlayer")
    private val miniMode: MutableState<Boolean> get() = managerState("isMiniMode")

    @Suppress("UNCHECKED_CAST")
    private fun <T> managerState(property: String): MutableState<T> =
        MiniPlayerManager::class.java.getDeclaredField("$property\$delegate")
            .apply { isAccessible = true }.get(manager) as MutableState<T>
}
