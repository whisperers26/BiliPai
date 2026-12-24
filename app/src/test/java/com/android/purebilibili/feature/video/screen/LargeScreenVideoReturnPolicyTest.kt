package com.android.purebilibili.feature.video.screen

import com.android.purebilibili.core.ui.transition.VideoCardSourceLayout
import com.android.purebilibili.core.ui.transition.VideoCardTransitionBackgroundPhase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LargeScreenVideoReturnPolicyTest {
    @Test
    fun videoOpenedFromTheNowPlayingBarUncoversItsPlayer() {
        fun alpha(rendered: Boolean, chrome: Float = 0f, entryCover: Float = 0f) =
            resolveLargeScreenVideoCoverAlpha(true, rendered, false, chrome, entryCover)
        assertEquals(1f, alpha(rendered = false, entryCover = 1f))
        assertEquals(0.4f, alpha(rendered = true, entryCover = 0.4f))
        assertEquals(0f, alpha(rendered = true))
        // The bar snapshot fades in above the cover while the page opens.
        assertEquals(0.25f, alpha(rendered = false, chrome = 0.75f, entryCover = 1f))
    }

    @Test
    fun videoOpenedFromACardKeepsItsCoverHandoff() {
        fun alpha(rendered: Boolean, returning: Boolean, chrome: Float, entryCover: Float) =
            resolveLargeScreenVideoCoverAlpha(false, rendered, returning, chrome, entryCover)
        assertEquals(1f, alpha(rendered = false, returning = false, chrome = 0f, entryCover = 1f))
        assertEquals(0.6f, alpha(rendered = true, returning = false, chrome = 0f, entryCover = 0.6f))
        assertEquals(0.2f, alpha(rendered = true, returning = true, chrome = 0.2f, entryCover = 0.6f))
    }

    @Test
    fun sidePaneDragExpandsOnlyThePlayerViewportAtTheFingerProgress() {
        assertEquals(1200, resolveLargeScreenSidePanelRevealWidthPx(900, 1500, 0.5f))
        assertEquals(900, resolveLargeScreenSidePanelRevealWidthPx(900, 1500, 0f))
        assertEquals(1500, resolveLargeScreenSidePanelRevealWidthPx(900, 1500, 1f))
    }

    @Test
    fun openingStartsAtSourceAndReleasesIntoDetailViewport() {
        assertEquals(1f, progress(VideoCardTransitionBackgroundPhase.OPENING, depth = 0f))
        assertEquals(0f, progress(VideoCardTransitionBackgroundPhase.OPENING, depth = 1f))
    }

    @Test
    fun horizontalMediaUsesTheSameHandoffAsSourceInformation() {
        assertEquals(0.4f, resolveLargeScreenVideoReturnMediaProgress(
            hasLandingGeometry = true,
            phase = VideoCardTransitionBackgroundPhase.RETURNING,
            isReturning = true,
            isCommittedReturn = false,
            depth = 0.5f,
            sourceLayout = VideoCardSourceLayout.SIDE_BY_SIDE,
            sourceChromeAlpha = 0.4f,
        ))
    }

    @Test
    fun compactBarReachesItsGeometryBeforeTextAndControlsAppear() {
        val mediaProgress = resolveLargeScreenVideoReturnMediaProgress(
            hasLandingGeometry = true,
            phase = VideoCardTransitionBackgroundPhase.RETURNING,
            isReturning = true,
            isCommittedReturn = true,
            depth = 0.18f,
            sourceLayout = VideoCardSourceLayout.SIDE_BY_SIDE,
            sourceChromeAlpha = 0f,
            isNowPlayingBar = true,
        )
        assertEquals(1f, mediaProgress, 0.0001f)
    }

    @Test
    fun cancelledReturnRestoresTheDetailViewport() {
        val returning = progress(VideoCardTransitionBackgroundPhase.RETURNING, returning = true, depth = 0f)
        assertTrue(returning > 0f)
        assertEquals(0f, progress(VideoCardTransitionBackgroundPhase.HELD))
        assertFalse(shouldHideLargeScreenVideoAfterReturn(false, VideoCardTransitionBackgroundPhase.IDLE))
    }

    @Test
    fun committedReturnKeepsLandingGeometryAndYieldsDrawingToList() {
        assertEquals(1f, progress(VideoCardTransitionBackgroundPhase.IDLE, committed = true))
        assertTrue(shouldHideLargeScreenVideoAfterReturn(true, VideoCardTransitionBackgroundPhase.IDLE))
        assertFalse(shouldHideLargeScreenVideoAfterReturn(true, VideoCardTransitionBackgroundPhase.RETURNING))
    }

    @Test
    fun missingSourceGeometryLeavesPlayerUntouched() {
        assertEquals(0f, resolveLargeScreenVideoReturnMediaProgress(
            hasLandingGeometry = false,
            phase = VideoCardTransitionBackgroundPhase.RETURNING,
            isReturning = true,
            isCommittedReturn = true,
            depth = 0f,
            sourceLayout = VideoCardSourceLayout.SIDE_BY_SIDE,
        ))
    }

    private fun progress(
        phase: VideoCardTransitionBackgroundPhase,
        returning: Boolean = false,
        committed: Boolean = false,
        depth: Float = 1f,
    ) = resolveLargeScreenVideoReturnMediaProgress(
        hasLandingGeometry = true,
        phase = phase,
        isReturning = returning,
        isCommittedReturn = committed,
        depth = depth,
        sourceLayout = VideoCardSourceLayout.SIDE_BY_SIDE,
    )
}
