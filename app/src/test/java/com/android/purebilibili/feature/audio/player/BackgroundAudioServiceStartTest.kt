package com.android.purebilibili.feature.audio.player

import android.app.Application
import android.content.Intent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** Android kills the audio process when a foreground start is stopped or ignored before it is answered. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackgroundAudioServiceStartTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() {
        startedService?.destroy()
        Dispatchers.resetMain()
    }

    private var startedService: ServiceController<BackgroundAudioService>? = null

    private fun createService(): BackgroundAudioService =
        Robolectric.buildService(BackgroundAudioService::class.java).also { startedService = it }.create().get()

    @Test
    fun startThatReachesARemovedServiceIsStillAnswered() {
        val service = createService()
        service.onTaskRemoved(null)
        assertEquals(0, shadowOf(service).lastForegroundNotificationId)

        service.onStartCommand(Intent(BackgroundAudioService.ACTION_PROMOTE), 0, 1)

        // The id stays when the close that is under way removes the notification again.
        assertNotEquals(0, shadowOf(service).lastForegroundNotificationId)
    }
}
