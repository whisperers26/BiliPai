package com.android.purebilibili.feature.video.state

import androidx.media3.common.Player

internal fun isPlaybackActiveForLifecycle(
    isPlaying: Boolean,
    playWhenReady: Boolean,
    playbackState: Int
): Boolean {
    return isPlaying || when (playbackState) {
        Player.STATE_READY,
        Player.STATE_BUFFERING -> playWhenReady
        else -> false
    }
}

/**
 * Whether the video should play on when the user comes back to the app. Unlike
 * [isPlaybackActiveForLifecycle] this also counts a player that should play but has nothing to play
 * yet: a returned video that waits for its new links, or a failed one that is about to be retried.
 * A player that was stopped (idle, with its media and without an error) stays stopped.
 */
internal fun shouldPlayOnAfterLeavingApp(
    isPlaying: Boolean,
    playWhenReady: Boolean,
    playbackState: Int,
    hasMediaItems: Boolean,
    hasPlaybackError: Boolean
): Boolean {
    val waitsForMedia = playbackState == Player.STATE_IDLE && (!hasMediaItems || hasPlaybackError)
    return isPlaybackActiveForLifecycle(
        isPlaying = isPlaying,
        playWhenReady = playWhenReady,
        playbackState = playbackState
    ) || (playWhenReady && waitsForMedia)
}

internal fun shouldResumeAfterLifecyclePause(
    wasPlaybackActive: Boolean,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    playbackState: Int
): Boolean {
    val currentlyActive = isPlaybackActiveForLifecycle(
        isPlaying = isPlaying,
        playWhenReady = playWhenReady,
        playbackState = playbackState
    )
    return wasPlaybackActive && !currentlyActive
}

internal fun shouldRememberResumeIntentForBuffering(
    hasPendingResumeIntent: Boolean,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    playbackState: Int
): Boolean {
    return (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_IDLE) &&
        (hasPendingResumeIntent || isPlaying || playWhenReady)
}

internal fun shouldClearResumeIntentForPlayWhenReadyChange(
    playWhenReady: Boolean,
    reason: Int
): Boolean {
    return !playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
}

internal fun shouldAutoResumeAfterBufferingRecovery(
    hasPendingResumeIntent: Boolean,
    isPlaying: Boolean,
    playWhenReady: Boolean,
    playbackState: Int
): Boolean {
    return hasPendingResumeIntent &&
        !isPlaying &&
        playbackState == Player.STATE_READY
}

internal fun shouldRestorePlayerVolumeOnResume(
    shouldResume: Boolean,
    currentVolume: Float,
    shouldEnsureAudible: Boolean = false
): Boolean {
    return currentVolume <= 0f && (shouldResume || shouldEnsureAudible)
}
