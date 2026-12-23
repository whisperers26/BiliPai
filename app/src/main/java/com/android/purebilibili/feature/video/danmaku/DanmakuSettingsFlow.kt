package com.android.purebilibili.feature.video.danmaku

import android.content.Context
import com.android.purebilibili.core.store.DanmakuSettings
import com.android.purebilibili.core.store.DanmakuSettingsScope
import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.feature.video.ui.section.resolveDanmakuFontScaleScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** The danmaku settings of [scope], with the inline font scale where fullscreen keeps the inline size. */
internal fun danmakuSettingsFlow(
    context: Context,
    scope: DanmakuSettingsScope,
    keepInlineDanmakuSize: Boolean,
): Flow<DanmakuSettings> {
    val settings = SettingsManager.getDanmakuSettings(context, scope)
    val fontScaleScope = resolveDanmakuFontScaleScope(scope, keepInlineDanmakuSize)
    if (fontScaleScope == scope) return settings
    return settings.combine(SettingsManager.getDanmakuFontScale(context, fontScaleScope)) { scoped, fontScale ->
        scoped.copy(fontScale = fontScale)
    }
}
