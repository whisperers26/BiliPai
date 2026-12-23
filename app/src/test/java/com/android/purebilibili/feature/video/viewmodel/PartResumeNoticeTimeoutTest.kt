package com.android.purebilibili.feature.video.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.android.purebilibili.core.plugin.PluginManager
import com.android.purebilibili.core.store.SettingsManager
import com.android.purebilibili.data.model.response.Page
import com.android.purebilibili.data.model.response.ViewInfo
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.unmockkObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class PartResumeNoticeTimeoutTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setup() { Dispatchers.setMain(dispatcher) }
    @AfterTest fun teardown() { Dispatchers.resetMain() }

    @Test fun noticeLeavesByItselfOnceItsTimeIsUp() = withOwner { _, state ->
        state.value = success(notice(token = 0L))
        elapse(PART_RESUME_NOTICE_VISIBLE_MS - 1L)
        assertEquals(notice(token = 0L), state.notice)
        elapse(2L)
        assertNull(state.notice)
    }

    @Test fun otherPlaybackUpdatesDoNotKeepTheNoticeUpLonger() = withOwner { _, state ->
        state.value = success(notice(token = 0L))
        elapse(PART_RESUME_NOTICE_VISIBLE_MS / 2)
        // The player info result publishes an equal notice, and quality changes copy the state.
        state.value = success(notice(token = 0L)).copy(currentQuality = 80)
        elapse(PART_RESUME_NOTICE_VISIBLE_MS / 2 + 1L)
        assertNull(state.notice)
    }

    @Test fun aNewerNoticeGetsItsOwnFullTime() = withOwner { _, state ->
        state.value = success(notice(token = 0L))
        elapse(PART_RESUME_NOTICE_VISIBLE_MS / 2)
        state.value = success(notice(token = 1L))
        elapse(PART_RESUME_NOTICE_VISIBLE_MS - 1L)
        assertEquals(notice(token = 1L), state.notice)
        elapse(2L)
        assertNull(state.notice)
    }

    @Test fun aNoticeTheScreenCannotDrawYetKeepsItsFullTime() = withOwner { owner, state ->
        owner.setPartResumeNoticeHeld(true)
        state.value = success(notice(token = 0L))
        elapse(PART_RESUME_NOTICE_VISIBLE_MS * 3)
        assertEquals(notice(token = 0L), state.notice)
        owner.setPartResumeNoticeHeld(false)
        elapse(PART_RESUME_NOTICE_VISIBLE_MS - 1L)
        assertEquals(notice(token = 0L), state.notice)
        elapse(2L)
        assertNull(state.notice)
    }

    @Test fun aStateCopiedBeforeTheNoticeLeftCannotBringItBack() = withOwner { _, state ->
        val copiedEarlier = success(notice(token = 0L))
        state.value = copiedEarlier
        elapse(PART_RESUME_NOTICE_VISIBLE_MS + 1L)
        state.value = copiedEarlier.copy(currentQuality = 80)
        elapse(1L)
        assertNull(state.notice)
    }

    @Test fun aStateRestoredFromTheMiniPlayerCarriesNoNotice() = withOwner { owner, state ->
        owner.restoreUiState(success(notice(token = 0L)))
        assertNull(state.notice)
    }

    private fun TestScope.elapse(millis: Long) {
        runCurrent()
        advanceTimeBy(millis)
        runCurrent()
    }

    private val MutableStateFlow<VideoPlaybackUiState>.notice: PartResumeNotice?
        get() = (value as VideoPlaybackUiState.Success).partResumeNotice

    private fun notice(token: Long) = PartResumeNotice(
        requestToken = token,
        bvid = "BVmulti",
        currentCid = 101L,
        targetCid = 202L,
        partIndex = 1,
    )

    private fun success(notice: PartResumeNotice?) = VideoPlaybackUiState.Success(
        info = ViewInfo(
            bvid = "BVmulti",
            cid = 101L,
            pages = listOf(Page(cid = 101L, page = 1), Page(cid = 202L, page = 2)),
        ),
        playUrl = "https://example.invalid/video.mp4",
        partResumeNotice = notice,
    )

    private fun withOwner(
        block: suspend TestScope.(VideoPlaybackViewModel, MutableStateFlow<VideoPlaybackUiState>) -> Unit,
    ) = runTest(dispatcher) {
        mockkObject(SettingsManager, PluginManager)
        val application = mockk<Application>(relaxed = true)
        every { application.applicationContext } returns application
        every { SettingsManager.getPlaybackCdnPreference(application) } returns flowOf("base_url")
        every { PluginManager.pluginsFlow } returns MutableStateFlow(emptyList())
        every { PluginManager.getEnabledPlayerPlugins() } returns emptyList()
        every { PluginManager.isEnabled(any()) } returns false
        val owner = VideoPlaybackViewModel(application)
        try {
            @Suppress("UNCHECKED_CAST")
            val state = VideoPlaybackViewModel::class.java.getDeclaredField("_uiState")
                .apply { isAccessible = true }
                .get(owner) as MutableStateFlow<VideoPlaybackUiState>
            runCurrent()
            block(owner, state)
        } finally {
            owner.viewModelScope.cancel()
            unmockkObject(SettingsManager, PluginManager)
        }
    }
}
