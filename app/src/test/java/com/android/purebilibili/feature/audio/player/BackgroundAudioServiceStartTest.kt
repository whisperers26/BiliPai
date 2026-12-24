package com.android.purebilibili.feature.audio.player

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.os.Looper
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.android.purebilibili.feature.video.player.PlayMode
import com.android.purebilibili.feature.video.player.PlaylistItem
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

/** Android kills the audio process when a foreground start is stopped or ignored before it is answered. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BackgroundAudioServiceStartTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val request = BackgroundAudioSnapshot(
        queue = listOf(PlaylistItem("BV1", 1, "Title", "", "Author")), index = 0,
        positionMs = 5000, playing = true, speed = 1f, accountMid = 10,
        playMode = PlayMode.SEQUENTIAL, audioUrl = "https://example.com/audio.m4s"
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val service = ComponentName(app, BackgroundAudioService::class.java)
        shadowOf(app.packageManager).apply {
            addServiceIfNotPresent(service)
            addIntentFilterForService(service, IntentFilter(MediaSessionService.SERVICE_INTERFACE))
        }
    }

    @After
    fun tearDown() {
        startedService?.destroy()
        Dispatchers.resetMain()
    }

    private var startedService: ServiceController<BackgroundAudioService>? = null

    private fun createService(): BackgroundAudioService =
        Robolectric.buildService(BackgroundAudioService::class.java).also { startedService = it }.create().get()

    @Test
    fun cancelledHandoffLetsTheStartingServiceCloseItself() = runTest {
        val connection = BackgroundAudioConnection(app) {}
        val handoff = launch(start = CoroutineStart.UNDISPATCHED) { connection.transfer(request) { 0L } }
        handoff.cancelAndJoin()
        connection.close()

        // The shadow lists the binding between the two starts.
        val started = generateSequence { shadowOf(app).nextStartedService }.map { it.action }.toList()
        assertEquals(BackgroundAudioService.ACTION_PROMOTE, started.first())
        assertEquals(BackgroundAudioService.ACTION_CLOSE, started.last())
        assertNull(shadowOf(app).nextStoppedService)
    }

    @Test
    fun idleConnectionStopsTheServiceDirectly() {
        BackgroundAudioConnection(app) {}.close()

        assertNull(shadowOf(app).nextStartedService)
        assertNotNull(shadowOf(app).nextStoppedService)
    }

    @Test
    fun startThatReachesARemovedServiceIsStillAnswered() {
        val service = createService()
        service.onTaskRemoved(null)
        assertEquals(0, shadowOf(service).lastForegroundNotificationId)

        service.onStartCommand(Intent(BackgroundAudioService.ACTION_PROMOTE), 0, 1)

        // The id stays when the close that is under way removes the notification again.
        assertNotEquals(0, shadowOf(service).lastForegroundNotificationId)
    }

    @Test
    fun closeRequestEndsAServiceThatWasJustPromoted() {
        val service = createService()
        service.onStartCommand(Intent(BackgroundAudioService.ACTION_PROMOTE), 0, 1)
        assertNotNull(shadowOf(service).lastForegroundNotification)

        service.onStartCommand(Intent(BackgroundAudioService.ACTION_CLOSE), 0, 2)
        awaitOnMainThread { shadowOf(service).isStoppedBySelf }

        assertTrue(shadowOf(service).isStoppedBySelf)
        assertTrue(shadowOf(service).isForegroundStopped)
        assertEquals(2, shadowOf(service).stopSelfId)
    }

    @Test
    fun closeCommandIsAnsweredBeforeTheSessionIsReleased() = assertAnswered(AUDIO_CLOSE, SessionResult.RESULT_SUCCESS)

    @Test
    fun failedCommandIsAnsweredBeforeTheSessionIsReleased() =
        assertAnswered(AUDIO_COMMIT, SessionResult.RESULT_ERROR_UNKNOWN)

    private fun assertAnswered(command: String, resultCode: Int) {
        // Only the real main dispatcher runs the command inside the media3 callback, as on a device.
        Dispatchers.resetMain()
        val session = createService().onGetSession(
            MediaSession.ControllerInfo.createTestOnlyControllerInfo(app.packageName, 0, 0, 0, 0, true, Bundle.EMPTY, false)
        )
        val connecting = MediaController.Builder(app, checkNotNull(session).token).buildAsync()
        awaitOnMainThread { connecting.isDone }

        val answer = connecting.get().sendCustomCommand(SessionCommand(command, Bundle.EMPTY), Bundle.EMPTY)
        awaitOnMainThread { answer.isDone }

        assertTrue(answer.isDone)
        assertEquals(resultCode, answer.get().resultCode)
        connecting.get().release()
    }

    private fun awaitOnMainThread(done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000L
        while (!done() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10L)
        }
    }
}
