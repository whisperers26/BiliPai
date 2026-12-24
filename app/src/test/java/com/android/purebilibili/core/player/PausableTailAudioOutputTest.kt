package com.android.purebilibili.core.player

import android.media.AudioTrack
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.audio.AudioOutput
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.nio.ByteBuffer
import kotlin.test.Test

class PausableTailAudioOutputTest {
    private var playedMs = 0L
    private var playState = AudioTrack.PLAYSTATE_PLAYING
    private var speed = 1f
    private var nowMs = 0L

    private val track = mockk<AudioTrack>(relaxed = true) {
        every { playState } answers { this@PausableTailAudioOutputTest.playState }
        every { playbackHeadPosition } answers { (playedMs * SAMPLE_RATE / 1000).toInt() }
        every { bufferCapacityInFrames } returns CAPACITY_FRAMES
    }
    private val media3Output = mockk<AudioOutput>(relaxed = true) {
        every { sampleRate } returns SAMPLE_RATE
        every { playbackParameters } answers { PlaybackParameters(speed) }
        every { write(any(), any(), any()) } answers {
            firstArg<ByteBuffer>().run { position(limit()) }
            true
        }
    }
    private val output = PausableTailAudioOutput(media3Output, track, FRAME_SIZE) { nowMs }

    @Test
    fun `the last sound can still be paused`() {
        writeMs(4_000)
        output.stop()

        positionAt(1_000)
        output.pause()

        verify(exactly = 0) { media3Output.stop() }
        verify(exactly = 1) { media3Output.pause() }
    }

    @Test
    fun `the track is stopped once it is nearly empty`() {
        writeMs(2_000)
        writeMs(2_000)
        output.stop()

        positionAt(3_899)
        verify(exactly = 0) { media3Output.stop() }
        positionAt(3_900)
        positionAt(3_950)
        verify(exactly = 1) { media3Output.stop() }
    }

    @Test
    fun `a faster track is stopped earlier`() {
        speed = 2f
        writeMs(4_000)
        output.stop()

        positionAt(3_799)
        verify(exactly = 0) { media3Output.stop() }
        positionAt(3_800)
        verify(exactly = 1) { media3Output.stop() }
    }

    @Test
    fun `a paused track is stopped only after it plays again`() {
        playState = AudioTrack.PLAYSTATE_PAUSED
        writeMs(50)
        output.stop()
        positionAt(0)
        verify(exactly = 0) { media3Output.stop() }

        output.play()
        playState = AudioTrack.PLAYSTATE_PLAYING
        positionAt(0)
        verify(exactly = 1) { media3Output.stop() }
    }

    @Test
    fun `a track that stands still is stopped so that playback ends`() {
        writeMs(4_000)
        output.stop()

        positionAt(500)
        nowMs = STOP_STALL_MS - 1
        positionAt(500)
        verify(exactly = 0) { media3Output.stop() }
        nowMs = STOP_STALL_MS
        positionAt(500)
        verify(exactly = 1) { media3Output.stop() }
    }

    @Test
    fun `a long pause does not count as standing still`() {
        writeMs(4_000)
        output.stop()
        positionAt(500)
        playState = AudioTrack.PLAYSTATE_PAUSED
        nowMs = 60_000
        positionAt(500)

        output.play()
        playState = AudioTrack.PLAYSTATE_PLAYING
        positionAt(500)
        verify(exactly = 0) { media3Output.stop() }
    }

    @Test
    fun `sound that does not fill the buffer still starts`() {
        writeMs(500)
        verify(exactly = 0) { track.setBufferSizeInFrames(any()) }

        output.stop()

        verify(exactly = 1) { track.setBufferSizeInFrames(1) }
    }

    @Test
    fun `a flushed track starts over`() {
        writeMs(4_000)
        output.stop()
        output.flush()

        verify(exactly = 1) { track.setBufferSizeInFrames(CAPACITY_FRAMES) }
        positionAt(0)
        verify(exactly = 0) { media3Output.stop() }
    }

    private fun writeMs(durationMs: Int) {
        output.write(ByteBuffer.allocate(durationMs * SAMPLE_RATE / 1000 * FRAME_SIZE), 1, 0L)
    }

    private fun positionAt(ms: Long) {
        playedMs = ms
        output.positionUs
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        const val FRAME_SIZE = 4
        const val CAPACITY_FRAMES = 192_000
    }
}
