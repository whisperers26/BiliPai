package com.android.purebilibili.feature.video.danmaku

import android.content.Context
import com.android.purebilibili.core.store.DanmakuSettings
import com.android.purebilibili.core.store.DanmakuSettingsScope
import com.android.purebilibili.core.store.SettingsManager
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

class DanmakuSettingsFlowTest {
    private val context = mockk<Context>()
    private val inline = DanmakuSettings(fontScale = 0.8f, opacity = 0.5f)
    private val fullscreen = DanmakuSettings(fontScale = 1.4f, opacity = 0.9f)

    @BeforeTest fun setup() {
        mockkObject(SettingsManager)
        mapOf(
            DanmakuSettingsScope.PORTRAIT to inline,
            DanmakuSettingsScope.LANDSCAPE to fullscreen,
        ).forEach { (scope, settings) ->
            every { SettingsManager.getDanmakuSettings(context, scope) } returns flowOf(settings)
            every { SettingsManager.getDanmakuFontScale(context, scope) } returns flowOf(settings.fontScale)
        }
    }

    @AfterTest fun teardown() { unmockkObject(SettingsManager) }

    @Test fun fullscreenTakesOnlyTheFontScaleFromTheInlinePlayer() = runTest {
        assertEquals(
            fullscreen.copy(fontScale = inline.fontScale),
            danmakuSettingsFlow(context, DanmakuSettingsScope.LANDSCAPE, keepInlineDanmakuSize = true).first(),
        )
    }

    @Test fun everyOtherCaseReadsItsOwnSettings() = runTest {
        assertEquals(
            fullscreen,
            danmakuSettingsFlow(context, DanmakuSettingsScope.LANDSCAPE, keepInlineDanmakuSize = false).first(),
        )
        listOf(true, false).forEach { keep ->
            assertEquals(
                inline,
                danmakuSettingsFlow(context, DanmakuSettingsScope.PORTRAIT, keepInlineDanmakuSize = keep).first(),
            )
        }
    }
}
