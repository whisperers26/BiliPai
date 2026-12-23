package com.android.purebilibili.feature.video.ui.overlay

import androidx.media3.common.Player
import androidx.media3.ui.PlayerView

/**
 * Gives the mini player's view the video output only while its activity is started.
 *
 * Several MainActivity instances can be alive at once, and each composes the mini player from
 * the same MiniPlayerManager. Compose keeps recomposing a stopped activity, so without this
 * gate the hidden instance also binds the player and takes its single video output, leaving
 * the visible mini player black while playback continues.
 */
internal fun bindMiniPlayerVideoOutput(
    playerView: PlayerView,
    player: Player,
    hostLifecycleStarted: Boolean,
) {
    playerView.player = if (hostLifecycleStarted) player else null
}
