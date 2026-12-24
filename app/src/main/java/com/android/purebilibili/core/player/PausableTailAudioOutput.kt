package com.android.purebilibili.core.player

import android.content.Context
import android.media.AudioTrack
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioTrackAudioOutput
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.ForwardingAudioOutput
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import java.nio.ByteBuffer

/** The sound left when the track is stopped. Long enough to never run dry first, too short to notice. */
internal const val STOP_REMAINDER_MS = 100L

/**
 * A track that stands still this long is stopped so playback can end. Longer than a Bluetooth start (up to 4.5 s),
 * shorter than the 10 s after which Media3 reports a stuck player.
 */
internal const val STOP_STALL_MS = 5_000L

/**
 * Keeps play and pause working while the last sound of a stream plays.
 *
 * Media3 stops the [AudioTrack] as soon as everything is written. A stopped track ignores pause and plays its
 * whole buffer, and one that never started stays silent. That buffer holds 4 s of sound, because
 * [HiResCompatibleRenderersFactory] lets the track change the speed, up to 8x. So the stop waits here until the
 * buffer is nearly empty.
 *
 * Media3 issues: google/ExoPlayer#10844 (pause) and androidx/media#3610 (silence).
 */
@OptIn(UnstableApi::class)
internal class PausableTailAudioOutputProvider(
    provider: AudioOutputProvider
) : ForwardingAudioOutputProvider(provider) {

    constructor(context: Context) : this(AudioTrackAudioOutputProvider.Builder(context).build())

    override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput {
        val output = super.getAudioOutput(config)
        return if (output is AudioTrackAudioOutput && Util.isEncodingLinearPcm(config.encoding)) {
            PausableTailAudioOutput(
                output = output,
                track = output.audioTrack,
                frameSize = Util.getPcmFrameSize(config.encoding, Integer.bitCount(config.channelMask))
            )
        } else {
            output
        }
    }
}

@OptIn(UnstableApi::class)
internal class PausableTailAudioOutput(
    output: AudioOutput,
    private val track: AudioTrack,
    private val frameSize: Int,
    private val nowMs: () -> Long = SystemClock::elapsedRealtime
) : ForwardingAudioOutput(output) {

    private var writtenBytes = 0L
    private var stopPending = false
    private var headPosition = 0
    private var headMovedAtMs = 0L

    override fun play() {
        headMovedAtMs = nowMs()
        super.play()
    }

    override fun write(buffer: ByteBuffer, encodedAccessUnitCount: Int, presentationTimeUs: Long): Boolean {
        val before = buffer.remaining()
        return super.write(buffer, encodedAccessUnitCount, presentationTimeUs).also {
            writtenBytes += before - buffer.remaining()
        }
    }

    override fun stop() {
        stopPending = true
        headMovedAtMs = nowMs()
        // After play, a track waits until its buffer is full, which the end of a stream may never reach.
        // A small buffer also makes the renderer look at the position often enough for the stop to be in time.
        track.setBufferSizeInFrames(1)
        stopWhenNearlyEmpty()
    }

    // The check comes first, because the position runs on after a route change only if the track is stopped before.
    override fun getPositionUs(): Long {
        stopWhenNearlyEmpty()
        return super.getPositionUs()
    }

    override fun flush() {
        writtenBytes = 0L
        stopPending = false
        track.setBufferSizeInFrames(track.bufferCapacityInFrames)
        super.flush()
    }

    private fun stopWhenNearlyEmpty() {
        // Stopping a paused track would drop the sound it still holds.
        if (!stopPending || track.playState != AudioTrack.PLAYSTATE_PLAYING) return
        val head = track.playbackHeadPosition
        if (head != headPosition) {
            headPosition = head
            headMovedAtMs = nowMs()
        }
        // The head position wraps around at 32 bits, and so does this difference.
        val remainingFrames = (writtenBytes / frameSize).toInt() - head
        val remainingMs = remainingFrames * 1000L / sampleRate / playbackParameters.speed
        if (remainingMs <= STOP_REMAINDER_MS || nowMs() - headMovedAtMs >= STOP_STALL_MS) {
            stopPending = false
            super.stop()
        }
    }
}
