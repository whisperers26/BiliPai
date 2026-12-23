package com.android.purebilibili.feature.video.screen

import com.android.purebilibili.core.store.TabletSecondaryDefaultTab
import com.android.purebilibili.core.util.AppFoldPosture
import com.android.purebilibili.core.util.AppHingeOrientation
import com.android.purebilibili.core.util.AppWindowAdaptiveInfo

/**
 * Large-screen video geometry for the current application window.
 * Landscape uses a left player column and a 280–425dp side pane.
 */
internal const val LARGE_SCREEN_VIDEO_LANDSCAPE_RATIO = 1.2f
internal const val LARGE_SCREEN_VIDEO_ASPECT_16_9 = 16f / 9f
internal const val PHONE_DETAIL_VIDEO_ASPECT_RATIO = 16f / 9f
internal const val LARGE_SCREEN_VIDEO_MIN_SIDE_PANE_DP = 280f
internal const val LARGE_SCREEN_VIDEO_MAX_SIDE_PANE_DP = 425f
internal const val LARGE_SCREEN_VIDEO_SIDE_PANE_BREAKPOINT_DP = 560f
internal const val LARGE_SCREEN_VIDEO_SQUARE_MIN_HEIGHT_FRACTION = 0.39f
internal const val FOLDABLE_COVER_COMPACT_PLAYER_HEIGHT_FRACTION = 0.5f
internal const val FOLDABLE_COVER_COLLAPSED_PLAYER_HEIGHT_FRACTION = 0.25f
internal const val FOLDABLE_COVER_COMPACT_HEIGHT_MAX_DP = 480f

internal enum class LargeScreenVideoLayoutMode {
    Phone,
    Landscape,
    Split,
    VerticalThreePane,
    AlmostSquare,
}

internal data class LargeScreenVideoMetrics(
    val mode: LargeScreenVideoLayoutMode,
    val playerWidthDp: Float,
    val playerHeightDp: Float,
    val sidePaneWidthDp: Float,
    val introBelowPlayer: Boolean,
)

/**
 * Phone-layout player height for the current window.
 *
 * Landscape-natural foldable cover displays can be physically held in portrait while Android
 * still reports a wide, compact-height window. A full-width player leaves almost no measured
 * height for the detail pager, so the comment LazyColumn cannot receive a useful scroll viewport.
 * Keep the single-column cover layout, but reserve half of a compact-height window for detail UI.
 */
internal fun resolvePhoneInlineVideoViewportHeightDp(
    windowWidthDp: Float,
    windowHeightDp: Float,
    isFoldableCoverWindow: Boolean,
): Float {
    val aspectHeight = windowWidthDp.coerceAtLeast(0f) / PHONE_DETAIL_VIDEO_ASPECT_RATIO
    if (!isFoldableCoverWindow || windowHeightDp <= 0f) return aspectHeight
    if (windowHeightDp >= FOLDABLE_COVER_COMPACT_HEIGHT_MAX_DP) return aspectHeight
    return minOf(
        aspectHeight,
        windowHeightDp * FOLDABLE_COVER_COMPACT_PLAYER_HEIGHT_FRACTION,
    )
}

internal fun shouldUseLargeScreenVideoLayout(
    windowWidthDp: Float,
    windowHeightDp: Float,
    horizontalAdaptationEnabled: Boolean,
    isFoldableCoverWindow: Boolean = false,
): Boolean {
    if (!horizontalAdaptationEnabled) return false
    if (isFoldableCoverWindow) return false
    if (windowWidthDp <= 0f || windowHeightDp <= 0f) return false
    if (windowWidthDp / windowHeightDp >= LARGE_SCREEN_VIDEO_LANDSCAPE_RATIO) return true
    val fullWidthPlayerHeight = windowWidthDp / LARGE_SCREEN_VIDEO_ASPECT_16_9
    return fullWidthPlayerHeight >= LARGE_SCREEN_VIDEO_SQUARE_MIN_HEIGHT_FRACTION * windowHeightDp
}

internal fun shouldUseDedicatedCollectionColumn(
    availableWidthDp: Float,
    hasCollection: Boolean,
): Boolean {
    if (!hasCollection || availableWidthDp <= 0f) return false
    return availableWidthDp / 3f >= LARGE_SCREEN_VIDEO_MIN_SIDE_PANE_DP
}

internal fun resolveLargeScreenLandscapePlayerWidthDp(
    windowWidthDp: Float,
    windowHeightDp: Float,
): Float {
    var width = (windowHeightDp / windowWidthDp * 1.08f).coerceIn(0.5f, 0.7f) * windowWidthDp
    if (windowWidthDp >= LARGE_SCREEN_VIDEO_SIDE_PANE_BREAKPOINT_DP) {
        val side = (windowWidthDp - width).coerceIn(
            LARGE_SCREEN_VIDEO_MIN_SIDE_PANE_DP,
            LARGE_SCREEN_VIDEO_MAX_SIDE_PANE_DP,
        )
        width = windowWidthDp - side
    }
    return width
}

internal fun resolveLargeScreenVideoMetrics(
    windowWidthDp: Float,
    windowHeightDp: Float,
    isVerticalVideo: Boolean,
    enableVerticalExpand: Boolean = false,
): LargeScreenVideoMetrics {
    if (windowWidthDp <= 0f || windowHeightDp <= 0f) {
        return LargeScreenVideoMetrics(
            mode = LargeScreenVideoLayoutMode.Phone,
            playerWidthDp = windowWidthDp,
            playerHeightDp = windowHeightDp,
            sidePaneWidthDp = 0f,
            introBelowPlayer = true,
        )
    }
    val landscape = windowWidthDp / windowHeightDp >= LARGE_SCREEN_VIDEO_LANDSCAPE_RATIO
    if (enableVerticalExpand && isVerticalVideo && landscape) {
        val playerHeight = windowHeightDp
        val playerWidth = playerHeight / LARGE_SCREEN_VIDEO_ASPECT_16_9
        val side = ((windowWidthDp - playerWidth) / 2f).coerceAtLeast(0f)
        return LargeScreenVideoMetrics(
            mode = LargeScreenVideoLayoutMode.VerticalThreePane,
            playerWidthDp = playerWidth,
            playerHeightDp = playerHeight,
            sidePaneWidthDp = side,
            introBelowPlayer = false,
        )
    }
    if (landscape) {
        val playerWidth = resolveLargeScreenLandscapePlayerWidthDp(windowWidthDp, windowHeightDp)
        val playerHeight = playerWidth / LARGE_SCREEN_VIDEO_ASPECT_16_9
        if (playerHeight > windowHeightDp) {
            val splitHeight = windowHeightDp
            val splitWidth = splitHeight * LARGE_SCREEN_VIDEO_ASPECT_16_9
            return LargeScreenVideoMetrics(
                mode = LargeScreenVideoLayoutMode.Split,
                playerWidthDp = splitWidth.coerceAtMost(windowWidthDp),
                playerHeightDp = splitHeight,
                sidePaneWidthDp = (windowWidthDp - splitWidth).coerceAtLeast(0f),
                introBelowPlayer = false,
            )
        }
        return LargeScreenVideoMetrics(
            mode = LargeScreenVideoLayoutMode.Landscape,
            playerWidthDp = playerWidth,
            playerHeightDp = playerHeight,
            sidePaneWidthDp = (windowWidthDp - playerWidth).coerceAtLeast(0f),
            introBelowPlayer = true,
        )
    }
    val fullWidthPlayerHeight = windowWidthDp / LARGE_SCREEN_VIDEO_ASPECT_16_9
    if (fullWidthPlayerHeight < LARGE_SCREEN_VIDEO_SQUARE_MIN_HEIGHT_FRACTION * windowHeightDp) {
        return LargeScreenVideoMetrics(
            mode = LargeScreenVideoLayoutMode.Phone,
            playerWidthDp = windowWidthDp,
            playerHeightDp = fullWidthPlayerHeight,
            sidePaneWidthDp = 0f,
            introBelowPlayer = true,
        )
    }
    // The player takes the full-width 16:9 frame first; the detail panes share what is left.
    return LargeScreenVideoMetrics(
        mode = LargeScreenVideoLayoutMode.AlmostSquare,
        playerWidthDp = windowWidthDp,
        playerHeightDp = fullWidthPlayerHeight,
        sidePaneWidthDp = 0f,
        introBelowPlayer = true,
    )
}

/**
 * The near-square layout stacks the player at the top of the window, so it starts below the
 * status bar; the other modes keep the player column edge-to-edge and pad the side pane instead.
 */
internal fun shouldReserveStatusBarAbovePlayer(mode: LargeScreenVideoLayoutMode): Boolean {
    return mode == LargeScreenVideoLayoutMode.AlmostSquare
}

/**
 * The near-square layout leaves a short, wide area under the full-width player. A vertical rail on
 * its left holds the page toggle and that page's buttons, and the rest shows one page at a time.
 * The danmaku toggle and send button sit in the info page's header, so the rail leaves them out.
 */
internal fun shouldUseLargeScreenDetailRail(mode: LargeScreenVideoLayoutMode): Boolean {
    return mode == LargeScreenVideoLayoutMode.AlmostSquare
}

/**
 * The near-square layout's inline player is already as wide as the window, so fullscreen adds height
 * but no width. Danmaku therefore keep the inline text size there instead of the larger fullscreen
 * one. Fullscreen may turn the window on its side, so that has to stay near-square too. A page split around a half-open or physical hinge has a narrower inline player.
 */
internal fun shouldKeepInlineDanmakuSizeInFullscreen(
    useLargeScreenVideoLayout: Boolean,
    isSplitAroundHinge: Boolean,
    windowWidthDp: Float,
    windowHeightDp: Float,
): Boolean {
    fun isNearSquare(widthDp: Float, heightDp: Float) = resolveLargeScreenVideoMetrics(
        windowWidthDp = widthDp,
        windowHeightDp = heightDp,
        isVerticalVideo = false,
    ).mode == LargeScreenVideoLayoutMode.AlmostSquare
    return useLargeScreenVideoLayout && !isSplitAroundHinge &&
        isNearSquare(windowWidthDp, windowHeightDp) &&
        isNearSquare(windowHeightDp, windowWidthDp)
}

/**
 * A paused or finished player gives its height to the lists, as on the phone layout. Only the
 * near-square layout stacks the player above them; in the other modes the player has its own
 * column or sits across a fold, so shrinking it would not give the lists any room.
 */
internal fun shouldCollapseLargeScreenPlayerOnScroll(
    mode: LargeScreenVideoLayoutMode,
    hasTabletopFold: Boolean,
    isPlaybackPaused: Boolean,
    isPortraitFullscreen: Boolean,
): Boolean = mode == LargeScreenVideoLayoutMode.AlmostSquare &&
    !hasTabletopFold &&
    isPlaybackPaused &&
    !isPortraitFullscreen

/**
 * Pull-to-refresh sits closer to the comment list than the player's collapse handler, so while
 * the stacked player is collapsed it must stay off or it takes the drag that should expand it.
 * Layouts that never collapse ignore any offset left from a stacked layout.
 */
internal fun shouldEnableLargeScreenCommentPullToRefresh(
    mode: LargeScreenVideoLayoutMode,
    hasTabletopFold: Boolean,
    playerCollapseOffsetPx: Float,
): Boolean {
    val playerCanCollapse = mode == LargeScreenVideoLayoutMode.AlmostSquare && !hasTabletopFold
    return !playerCanCollapse || playerCollapseOffsetPx >= 0f
}

internal const val LARGE_SCREEN_DETAIL_RAIL_WIDTH_DP = 104f
internal const val LARGE_SCREEN_DETAIL_RAIL_ACTION_COLUMNS = 2

/**
 * Most of the info page's height the closed video info header may take, so a tall header
 * cannot push the recommendations out of view. Open details take the whole page instead.
 */
internal const val LARGE_SCREEN_DETAIL_RAIL_HEADER_MAX_HEIGHT_FRACTION = 0.5f

/**
 * Widest the owner block gets beside the title in the header info layout: it takes the compact owner
 * layout (name over follow and stats) and leaves the title the rest of the row.
 */
internal const val VIDEO_INFO_HEADER_OWNER_WIDTH_DP = 280f

/**
 * Side of each of the two danmaku buttons stacked beside the owner: a full touch target, and the
 * pair still fits the height the owner block already gives the closed header.
 */
internal const val VIDEO_INFO_HEADER_DANMAKU_ACTION_SIZE_DP = 48f

/** Gap between the title and the owner block beside it. */
internal const val VIDEO_INFO_HEADER_OWNER_GAP_DP = 12f

/**
 * Owner block width in a header row of [rowWidthDp]: narrow near-square windows shrink it so the
 * title never gets less room than the owner, once the danmaku buttons have theirs.
 */
internal fun resolveVideoInfoHeaderOwnerWidthDp(rowWidthDp: Float): Float {
    val sharedWidthDp = rowWidthDp - VIDEO_INFO_HEADER_OWNER_GAP_DP - VIDEO_INFO_HEADER_DANMAKU_ACTION_SIZE_DP
    return (sharedWidthDp / 2f).coerceIn(0f, VIDEO_INFO_HEADER_OWNER_WIDTH_DP)
}

/** What the area beside the detail rail shows, switched by the rail's toggle. */
internal enum class LargeScreenDetailRailPage(val label: String) {
    /** Video info beside the recommendations; the rail holds the like/coin/favorite actions. */
    INFO("简介"),

    /** Comments across the whole area; the rail holds sort, search and compose. */
    COMMENTS("评论"),
}

internal val DEFAULT_LARGE_SCREEN_DETAIL_RAIL_PAGE = LargeScreenDetailRailPage.INFO

internal fun resolveIncludeRelatedTabInSecondary(mode: LargeScreenVideoLayoutMode): Boolean {
    return mode != LargeScreenVideoLayoutMode.AlmostSquare
}

internal fun resolveRelatedTabFirstInSecondary(
    mode: LargeScreenVideoLayoutMode,
    defaultTab: TabletSecondaryDefaultTab,
): Boolean = resolveIncludeRelatedTabInSecondary(mode) &&
    defaultTab == TabletSecondaryDefaultTab.RELATED

/**
 * A half-opened horizontal fold, in window pixels. The large-screen layout keeps its unfolded
 * arrangement for everything but the player: the player sits above [topPx] and the unfolded
 * detail panes sit below [bottomPx].
 */
internal data class LargeScreenTabletopFold(
    val topPx: Int,
    val bottomPx: Int,
)

internal fun resolveLargeScreenTabletopFold(
    adaptiveInfo: AppWindowAdaptiveInfo,
): LargeScreenTabletopFold? {
    if (adaptiveInfo.posture != AppFoldPosture.Tabletop) return null
    if (adaptiveInfo.foldingFeature.hingeOrientation != AppHingeOrientation.Horizontal) return null
    val bounds = adaptiveInfo.foldingFeature.hingeBounds ?: return null
    if (bounds.top <= 0) return null
    return LargeScreenTabletopFold(topPx = bounds.top, bottomPx = maxOf(bounds.top, bounds.bottom))
}

/** Largest 16:9 player that fits the area above the fold. */
internal fun resolveLargeScreenTabletopPlayerWidthDp(
    areaWidthDp: Float,
    areaHeightDp: Float,
): Float = minOf(
    areaWidthDp.coerceAtLeast(0f),
    areaHeightDp.coerceAtLeast(0f) * LARGE_SCREEN_VIDEO_ASPECT_16_9,
)

/**
 * Fullscreen while half folded fills only the area above the fold: the player goes edge to edge
 * there with the status bar hidden, and the unfolded panes stay below the fold. Unfolding again
 * returns to whole-window fullscreen, and folding a whole-window fullscreen comes back here.
 */
internal fun shouldUseTabletopHalfFullscreen(
    isFullscreenMode: Boolean,
    tabletopFold: LargeScreenTabletopFold?,
    isInPipMode: Boolean,
    isPortraitFullscreen: Boolean,
): Boolean = isFullscreenMode && tabletopFold != null && !isInPipMode && !isPortraitFullscreen
