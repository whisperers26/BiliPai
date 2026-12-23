package com.android.purebilibili.feature.video.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.android.purebilibili.core.ui.motion.AppMotionEasing
import com.android.purebilibili.core.ui.motion.rememberSystemReduceMotion
import kotlinx.coroutines.delay

// Local effects budget, independent of navigation speed and material geometry.
// 150ms follows Material's short effects tier; this is not an Apple HIG constant.
internal const val VIDEO_DETAIL_ENTRY_REVEAL_DURATION_MS = 150
private const val VIDEO_DETAIL_REDUCED_REVEAL_DURATION_MS = 100
private const val VIDEO_DETAIL_FIRST_FRAME_GRACE_MS = 1_000L

/** Loading and the portrait pager keep the entry cover: there is no player chrome below it. */
internal fun isVideoDetailFirstFrameOverdueCandidate(
    isVisible: Boolean,
    isPortraitFullscreen: Boolean,
    entryTransitionFinished: Boolean,
    isLoading: Boolean,
    hasRenderedFirstFrame: Boolean,
): Boolean = isVisible && !isPortraitFullscreen && entryTransitionFinished &&
    !isLoading && !hasRenderedFirstFrame

/**
 * The entry cover is drawn above the whole player, its controls included. When a settled page
 * still has no frame after a short grace, release it: the player's own cover sits below the
 * controls and keeps the poster on screen, so back and home stay reachable.
 */
@Composable
internal fun rememberVideoDetailEntryCoverReleased(
    bvid: String,
    cid: Long,
    waitingForFirstFrame: Boolean,
): Boolean {
    var released by remember(bvid, cid) { mutableStateOf(false) }
    LaunchedEffect(bvid, cid, waitingForFirstFrame) {
        if (waitingForFirstFrame) {
            delay(VIDEO_DETAIL_FIRST_FRAME_GRACE_MS)
            released = true
        }
    }
    return released
}

/** Return State so animation ticks are consumed only by the media draw/layer providers. */
@Composable
internal fun rememberVideoDetailFirstFrameReveal(
    bvid: String,
    cid: Long,
    hasRenderedFirstFrame: Boolean,
    enabled: Boolean,
): State<Float> {
    val reduceMotion = rememberSystemReduceMotion()
    val reveal = remember(bvid, cid) {
        // Reused/live players already showing a frame must never acquire a new cover.
        Animatable(if (!enabled || hasRenderedFirstFrame) 1f else 0f)
    }
    LaunchedEffect(reveal, enabled, hasRenderedFirstFrame, reduceMotion) {
        when {
            !enabled -> reveal.snapTo(1f)
            !hasRenderedFirstFrame -> reveal.snapTo(0f)
            else -> reveal.animateTo(
                1f,
                tween(
                    durationMillis = if (reduceMotion) VIDEO_DETAIL_REDUCED_REVEAL_DURATION_MS
                    else VIDEO_DETAIL_ENTRY_REVEAL_DURATION_MS,
                    easing = AppMotionEasing.Md3StandardDecelerate,
                ),
            )
        }
    }
    return reveal.asState()
}

/**
 * Call inside the success-content identity. Decide once on mounting: early/cached content
 * continues to use the root morph; only content arriving after landing gets this fade.
 * [contentVisible] gates the animation start: content mounted while the entry transition
 * is still running (Loading skeleton already swapped out) holds at 0 and only fades in
 * once the gate opens, so the skeleton underlay bridges the whole wait without a black gap.
 * Refreshes and return-preview cancellation must not restart the reveal.
 */
@Composable
internal fun rememberVideoDetailLateContentReveal(
    animateOnMount: Boolean,
    contentVisible: Boolean = true,
): State<Float> {
    val reduceMotion = rememberSystemReduceMotion()
    val reveal = remember { Animatable(if (!animateOnMount && contentVisible) 1f else 0f) }
    LaunchedEffect(reveal, reduceMotion, contentVisible) {
        if (contentVisible && reveal.value < 1f) {
            reveal.animateTo(
                1f,
                tween(
                    durationMillis = if (reduceMotion) VIDEO_DETAIL_REDUCED_REVEAL_DURATION_MS
                    else VIDEO_DETAIL_ENTRY_REVEAL_DURATION_MS,
                    easing = AppMotionEasing.Md3StandardDecelerate,
                ),
            )
        }
    }
    return reveal.asState()
}
