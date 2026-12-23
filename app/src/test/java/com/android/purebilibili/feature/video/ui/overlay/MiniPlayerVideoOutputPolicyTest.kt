package com.android.purebilibili.feature.video.ui.overlay

import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * Two MainActivity instances can share one task (a video opened by link, then the launcher).
 * Both compose the mini player from the same manager, and the stopped one keeps recomposing.
 */
class MiniPlayerVideoOutputPolicyTest {

    private val player = mockk<Player>()
    private val output = SingleVideoOutput()
    private val hiddenHostView = output.createView()
    private val visibleHostView = output.createView()

    @Test
    fun stoppedHost_doesNotTakeTheOutputFromTheVisibleMiniPlayer() {
        bindMiniPlayerVideoOutput(visibleHostView, player, hostLifecycleStarted = true)
        bindMiniPlayerVideoOutput(hiddenHostView, player, hostLifecycleStarted = false)

        assertSame(visibleHostView, output.owner)
    }

    @Test
    fun hostThatStopsAfterTheNextOneStarted_leavesTheOutputAlone() {
        bindMiniPlayerVideoOutput(hiddenHostView, player, hostLifecycleStarted = true)
        bindMiniPlayerVideoOutput(visibleHostView, player, hostLifecycleStarted = true)
        bindMiniPlayerVideoOutput(hiddenHostView, player, hostLifecycleStarted = false)

        assertSame(visibleHostView, output.owner)
    }

    @Test
    fun hostThatReturnsToTheForeground_takesTheOutputBack() {
        bindMiniPlayerVideoOutput(hiddenHostView, player, hostLifecycleStarted = true)
        bindMiniPlayerVideoOutput(hiddenHostView, player, hostLifecycleStarted = false)
        assertNull(output.owner)

        bindMiniPlayerVideoOutput(hiddenHostView, player, hostLifecycleStarted = true)
        assertSame(hiddenHostView, output.owner)
    }

    @Test
    fun overlay_bindsItsPlayerViewOnlyThroughTheHostGate() {
        val source = listOf(
            File("src/main/java/com/android/purebilibili/feature/video/ui/overlay/MiniPlayerOverlay.kt"),
            File("app/src/main/java/com/android/purebilibili/feature/video/ui/overlay/MiniPlayerOverlay.kt"),
        ).first(File::exists).readText()

        assertEquals(2, Regex("bindMiniPlayerVideoOutput\\(").findAll(source).count())
        assertFalse(Regex("\\.player = exoPlayer").containsMatchIn(source))
    }

    /** ExoPlayer renders to one surface: the last view given the player owns it. */
    private class SingleVideoOutput {
        var owner: PlayerView? = null
            private set

        fun createView(): PlayerView {
            val view = mockk<PlayerView>()
            var bound: Player? = null
            every { view.player } answers { bound }
            every { view.player = any() } answers {
                val next = firstArg<Player?>()
                if (next !== bound) {
                    bound = next
                    if (next != null) owner = view else if (owner === view) owner = null
                }
            }
            return view
        }
    }
}
