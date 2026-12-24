package com.android.purebilibili.core.player

import android.content.Context
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import kotlin.test.assertIs
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class PausableTailAudioSinkTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun `every video player can pause its last sound`() {
        assertIs<PausableTailAudioOutputProvider>(audioOutputProvider(HiResCompatibleRenderersFactory(context)))
        assertIs<PausableTailAudioOutputProvider>(audioOutputProvider(LoudnessAwareRenderersFactory(context)))
    }

    private fun audioOutputProvider(factory: DefaultRenderersFactory): Any? {
        val build = generateSequence<Class<*>>(factory.javaClass) { it.superclass }
            .firstNotNullOf { type -> type.declaredMethods.firstOrNull { it.name == "buildAudioSink" } }
            .apply { isAccessible = true }
        val sink = build.invoke(factory, context, false, true) as AudioSink
        return DefaultAudioSink::class.java.getDeclaredField("audioOutputProvider")
            .apply { isAccessible = true }
            .get(sink)
    }
}
