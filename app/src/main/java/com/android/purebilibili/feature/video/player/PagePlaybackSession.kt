package com.android.purebilibili.feature.video.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.exoplayer.ExoPlayer

/**
 * Player ownership of a live room or bangumi page.
 *
 * The page stays composed while another page covers it, and is rebuilt under that page on the way
 * back. So a covering video must not release its player, and it must not play or take the media
 * session before it is on top.
 */
internal class PagePlaybackSession(
    private val manager: MiniPlayerManager,
    private val player: ExoPlayer,
) {
    /** False for a page rebuilt under another one, until the user returns to it. */
    var hasReachedTop by mutableStateOf(false)
        private set

    /** Changes whenever the page is on top without holding the media session. */
    var claimGeneration by mutableIntStateOf(0)
        private set

    private var isOnTop = false

    /** A covered page may refresh the session it still holds, but never take one over. */
    val mayRegisterSession: Boolean
        get() = isOnTop || manager.isPlayerManaged(player)

    fun onPageResumed() {
        isOnTop = true
        if (!hasReachedTop) {
            hasReachedTop = true
            // Not earlier: retaining cancels an audio handoff still running for the page on top.
            manager.retainPlayerForPage(player)
            player.playWhenReady = true
        } else if (manager.consumeInterruptedPlayback(player)) {
            player.play()
        }
        if (!manager.isPlayerManaged(player)) claimGeneration++
    }

    fun onPagePaused() {
        isOnTop = false
    }

    fun dispose() {
        if (hasReachedTop) manager.releasePlayerFromPage(player)
        manager.releasePagePlayer(player)
    }
}

/** Call right after creating [player], so that it is released after every other effect using it. */
@Composable
internal fun rememberPagePlaybackSession(
    manager: MiniPlayerManager,
    player: ExoPlayer,
): PagePlaybackSession {
    val session = remember(manager, player) { PagePlaybackSession(manager, player) }
    DisposableEffect(session) {
        onDispose { session.dispose() }
    }
    LifecycleResumeEffect(session) {
        session.onPageResumed()
        onPauseOrDispose { session.onPagePaused() }
    }
    return session
}
