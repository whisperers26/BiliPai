package com.android.purebilibili.feature.video.screen

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The entry cover hides the back and home buttons, so it may only stay while a frame is due. */
class VideoDetailEntryCoverReleaseTest {
    private fun overdueCandidate(
        isVisible: Boolean = true,
        isPortraitFullscreen: Boolean = false,
        entryTransitionFinished: Boolean = true,
        isLoading: Boolean = false,
        hasRenderedFirstFrame: Boolean = false,
    ) = isVideoDetailFirstFrameOverdueCandidate(
        isVisible, isPortraitFullscreen, entryTransitionFinished, isLoading, hasRenderedFirstFrame,
    )

    @Test
    fun settledPageWithoutAFrameReleasesItsCover() {
        assertTrue(overdueCandidate())
    }

    @Test
    fun coverStaysDuringEntryLoadingAndWhileCovered() {
        assertFalse(overdueCandidate(entryTransitionFinished = false))
        assertFalse(overdueCandidate(isLoading = true))
        assertFalse(overdueCandidate(isVisible = false))
        assertFalse(overdueCandidate(isPortraitFullscreen = true))
        assertFalse(overdueCandidate(hasRenderedFirstFrame = true))
    }

    @Test
    fun releasedCoverUncoversThePlayerAndReturnsForTheBackGesture() {
        fun frame(returning: Boolean) = resolveVideoDetailReturnMediaFrame(
            transitionProgress = 1f,
            isCommittedCardReturn = false,
            hasResidentCover = true,
            isReturnGestureInProgress = returning,
            showResidentCoverUntilFirstFrame = false,
            entryCoverAlpha = 0f,
        )
        assertEquals(VideoDetailReturnMediaFrame(coverAlpha = 0f, playerAlpha = 1f), frame(returning = false))
        assertEquals(VideoDetailReturnMediaFrame(coverAlpha = 1f, playerAlpha = 0f), frame(returning = true))
    }

    @Test
    fun bothLayoutsUseTheReleasedState() {
        val path = "src/main/java/com/android/purebilibili/feature/video/screen/VideoDetailScreenStateHolder.kt"
        val screen = listOf(File("app/$path"), File(path)).first(File::exists).readText()
        assertTrue(screen.contains("val entryCoverCanLeave = hasRenderedFirstFrameForReturn || isEntryCoverReleased"))
        // The fade, the large-screen host and the phone cover must all follow it.
        assertEquals(2, screen.split("hasRenderedFirstFrame = entryCoverCanLeave,").size - 1)
        assertTrue(screen.contains("!entryCoverCanLeave,"))
    }
}
