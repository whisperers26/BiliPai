package com.android.purebilibili.feature.video.screen

import java.io.File
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InlineDanmakuSizeTest {
    @Test
    fun pictureInPictureKeepsTheAnswerOfTheWindowItCameFrom() {
        val hold = InlineDanmakuSizeHold()
        assertTrue(hold.resolve(keepsInThisWindow = true, isInPictureInPicture = false))
        assertTrue(hold.resolve(keepsInThisWindow = false, isInPictureInPicture = true))
        // Back on a phone-shaped window, and picture-in-picture from there.
        assertFalse(hold.resolve(keepsInThisWindow = false, isInPictureInPicture = false))
        assertFalse(hold.resolve(keepsInThisWindow = true, isInPictureInPicture = true))
    }

    @Test
    fun everyScreenThatHostsAPlayerAsksTheSameHelper() {
        val features = "src/main/java/com/android/purebilibili/feature"
        listOf(
            "video/screen/VideoDetailScreenStateHolder.kt",
            "bangumi/BangumiPlayerScreen.kt",
            "story/StoryScreen.kt",
        ).forEach { path ->
            assertTrue(File("$features/$path").readText().contains("rememberKeepInlineDanmakuSize()"), path)
        }
    }
}
