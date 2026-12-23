package com.android.purebilibili.feature.video.danmaku

import androidx.compose.runtime.Composable
import com.android.purebilibili.core.store.DanmakuFontScaleSlot
import com.android.purebilibili.core.store.DanmakuSettingsScope
import com.android.purebilibili.core.store.resolveDanmakuFontScaleSlot
import com.android.purebilibili.core.util.LocalAppWindowAdaptiveInfo

/** The stored danmaku size for a player in [scope] on the screen the app is showing on now. */
@Composable
internal fun currentDanmakuFontScaleSlot(scope: DanmakuSettingsScope): DanmakuFontScaleSlot =
    resolveDanmakuFontScaleSlot(
        scope = scope,
        isFoldableInnerScreen = LocalAppWindowAdaptiveInfo.current.displayContext.isFoldableInnerScreen,
    )
