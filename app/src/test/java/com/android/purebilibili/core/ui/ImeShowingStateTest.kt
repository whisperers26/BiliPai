package com.android.purebilibili.core.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ImeShowingStateTest {
    @Test
    fun aKeyboardThatStillTakesSpaceIsShowingEvenOnceItStartedToClose() {
        assertTrue(isImeShowing(fieldFocused = true, imeVisible = true, imeBottomPx = 800))
        assertTrue(isImeShowing(fieldFocused = true, imeVisible = false, imeBottomPx = 300))
        assertTrue(isImeShowing(fieldFocused = false, imeVisible = false, imeBottomPx = 300))
    }

    @Test
    fun aFloatingKeyboardCountsOnlyWhileTheFieldHasFocus() {
        assertTrue(isImeShowing(fieldFocused = true, imeVisible = true, imeBottomPx = 0))
        assertFalse(isImeShowing(fieldFocused = false, imeVisible = true, imeBottomPx = 0))
    }

    @Test
    fun focusAloneNeverHoldsBack() {
        assertFalse(isImeShowing(fieldFocused = true, imeVisible = false, imeBottomPx = 0))
    }
}
