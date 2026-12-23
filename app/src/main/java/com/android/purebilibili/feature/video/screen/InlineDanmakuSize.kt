package com.android.purebilibili.feature.video.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.core.util.LocalAppWindowAdaptiveInfo
import com.android.purebilibili.core.util.LocalWindowSizeClass

/**
 * Whether every player in this window keeps the inline danmaku size in fullscreen; see
 * [shouldKeepInlineDanmakuSizeInFullscreen]. All player hosts read it here, so they always agree.
 */
@Composable
internal fun rememberKeepInlineDanmakuSize(): Boolean {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val windowSizeClass = LocalWindowSizeClass.current
    val adaptiveInfo = LocalAppWindowAdaptiveInfo.current
    val horizontalAdaptationEnabled by remember(context) { SettingsManager.getHorizontalAdaptationEnabled(context) }
        .collectAsStateWithLifecycle(
            initialValue = windowSizeClass.isTabletDevice || adaptiveInfo.displayContext.isKnownFoldableDevice,
        )
    val windowWidthDp = configuration.screenWidthDp.toFloat()
    val windowHeightDp = configuration.screenHeightDp.toFloat()
    val hold = remember { InlineDanmakuSizeHold() }
    return hold.resolve(
        keepsInThisWindow = shouldKeepInlineDanmakuSizeInFullscreen(
            useLargeScreenVideoLayout = shouldUseLargeScreenVideoLayout(
                windowWidthDp = windowWidthDp,
                windowHeightDp = windowHeightDp,
                horizontalAdaptationEnabled = horizontalAdaptationEnabled,
                isFoldableCoverWindow = adaptiveInfo.displayContext.isFoldableCoverWindow,
            ),
            // Half folded like a laptop, the player still spans the window above the fold.
            isSplitAroundHinge = adaptiveInfo.shouldAvoidHinge &&
                resolveLargeScreenTabletopFold(adaptiveInfo) == null,
            windowWidthDp = windowWidthDp,
            windowHeightDp = windowHeightDp,
        ),
        isInPictureInPicture = context.findActivity()?.isInPictureInPictureMode == true,
    )
}

/**
 * A picture-in-picture window has the video's shape, not the screen's, so it keeps the answer of the
 * full window it came from; otherwise danmaku would change size on the way into it.
 */
internal class InlineDanmakuSizeHold {
    private var lastFullWindow = false

    fun resolve(keepsInThisWindow: Boolean, isInPictureInPicture: Boolean): Boolean {
        if (!isInPictureInPicture) lastFullWindow = keepsInThisWindow
        return lastFullWindow
    }
}
