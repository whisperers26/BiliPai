package com.android.purebilibili.feature.video.state

import androidx.media3.common.Player
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerLifecyclePlaybackPolicyTest {

    @Test
    fun bufferingWithPlayWhenReadyIsTreatedAsActivePlayback() {
        assertTrue(
            isPlaybackActiveForLifecycle(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING
            )
        )
    }

    @Test
    fun readyWithPlayWhenReadyIsTreatedAsActivePlayback() {
        assertTrue(
            isPlaybackActiveForLifecycle(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_READY
            )
        )
    }

    @Test
    fun pausedReadyStateIsNotActivePlayback() {
        assertFalse(
            isPlaybackActiveForLifecycle(
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY
            )
        )
    }

    @Test
    fun endedWithPlayWhenReadyIsNotActivePlayback() {
        assertFalse(
            isPlaybackActiveForLifecycle(
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_ENDED
            )
        )
    }

    @Test
    fun resumeNeededWhenWasActiveButNowInactive() {
        assertTrue(
            shouldResumeAfterLifecyclePause(
                wasPlaybackActive = true,
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY
            )
        )
    }

    @Test
    fun resumeNotNeededWhenReadyPlaybackIntentStillExists() {
        assertFalse(
            shouldResumeAfterLifecyclePause(
                wasPlaybackActive = true,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_READY
            )
        )
    }

    @Test
    fun resumeNotNeededWhenStillBuffering() {
        assertFalse(
            shouldResumeAfterLifecyclePause(
                wasPlaybackActive = true,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING
            )
        )
    }

    @Test
    fun bufferingWithPlaybackIntentRemembersResumeIntent() {
        assertTrue(
            shouldRememberResumeIntentForBuffering(
                hasPendingResumeIntent = false,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_BUFFERING
            )
        )
    }

    @Test
    fun sourceReplacementIdleKeepsResumeIntentWhenPlaybackWasActive() {
        assertTrue(
            shouldRememberResumeIntentForBuffering(
                hasPendingResumeIntent = false,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_IDLE
            )
        )
    }

    @Test
    fun sourceReplacementIdleKeepsExistingResumeIntentEvenAfterPlayIntentDrops() {
        assertTrue(
            shouldRememberResumeIntentForBuffering(
                hasPendingResumeIntent = true,
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_IDLE
            )
        )
    }

    @Test
    fun pausedBufferingDoesNotCreateResumeIntent() {
        assertFalse(
            shouldRememberResumeIntentForBuffering(
                hasPendingResumeIntent = false,
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_BUFFERING
            )
        )
    }

    @Test
    fun userPauseClearsPendingResumeIntent() {
        assertTrue(
            shouldClearResumeIntentForPlayWhenReadyChange(
                playWhenReady = false,
                reason = Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST
            )
        )
    }

    @Test
    fun bufferingRecoveryAutoResumesOnlyWhenIntentWasLost() {
        assertTrue(
            shouldAutoResumeAfterBufferingRecovery(
                hasPendingResumeIntent = true,
                isPlaying = false,
                playWhenReady = false,
                playbackState = Player.STATE_READY
            )
        )
    }

    @Test
    fun bufferingRecoveryStillAutoResumesWhenReadyStateIsSilent() {
        assertTrue(
            shouldAutoResumeAfterBufferingRecovery(
                hasPendingResumeIntent = true,
                isPlaying = false,
                playWhenReady = true,
                playbackState = Player.STATE_READY
            )
        )
    }

    @Test
    fun volumeShouldRestoreWhenLifecycleResumesAndPlayerWasMutedByPauseFlow() {
        assertTrue(
            shouldRestorePlayerVolumeOnResume(
                shouldResume = true,
                currentVolume = 0f
            )
        )
    }

    @Test
    fun volumeShouldNotRestoreWhenLifecycleResumeIsNotNeeded() {
        assertFalse(
            shouldRestorePlayerVolumeOnResume(
                shouldResume = false,
                currentVolume = 0f,
                shouldEnsureAudible = false
            )
        )
    }

    @Test
    fun volumeShouldRestoreWhenPlayerIsMutedButForegroundNeedsAudiblePlayback() {
        assertTrue(
            shouldRestorePlayerVolumeOnResume(
                shouldResume = false,
                currentVolume = 0f,
                shouldEnsureAudible = true
            )
        )
    }

    @Test
    fun videoWaitingForItsLinksPlaysOnAfterLeavingTheApp() {
        assertTrue(playsOn(Player.STATE_IDLE, hasMediaItems = false))
    }

    @Test
    fun failedVideoThatIsRetriedPlaysOnAfterLeavingTheApp() {
        assertTrue(playsOn(Player.STATE_IDLE, hasPlaybackError = true))
    }

    @Test
    fun videoPausedWhileWaitingForItsLinksStaysPaused() {
        assertFalse(playsOn(Player.STATE_IDLE, playWhenReady = false, hasMediaItems = false))
    }

    @Test
    fun stoppedOrEndedVideoDoesNotPlayOnAfterLeavingTheApp() {
        assertFalse(playsOn(Player.STATE_IDLE))
        assertFalse(playsOn(Player.STATE_ENDED))
    }

    @Test
    fun bufferingVideoPlaysOnAfterLeavingTheApp() {
        assertTrue(playsOn(Player.STATE_BUFFERING))
    }

    private fun playsOn(
        playbackState: Int,
        playWhenReady: Boolean = true,
        hasMediaItems: Boolean = true,
        hasPlaybackError: Boolean = false
    ) = shouldPlayOnAfterLeavingApp(
        isPlaying = false,
        playWhenReady = playWhenReady,
        playbackState = playbackState,
        hasMediaItems = hasMediaItems,
        hasPlaybackError = hasPlaybackError
    )
}
