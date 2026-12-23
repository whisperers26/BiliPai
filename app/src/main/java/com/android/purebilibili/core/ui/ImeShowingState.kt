package com.android.purebilibili.core.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

/**
 * Whether a back event belongs to the on-screen keyboard rather than to the page.
 *
 * Some keyboards' hide key also sends back to the app, often once the keyboard has begun to close,
 * so a keyboard that still takes up space counts even if the system already reports it as hidden.
 * A floating keyboard takes no space; it only counts while the field has focus, so a stale
 * "visible" report cannot swallow every later back.
 */
internal fun isImeShowing(
    fieldFocused: Boolean,
    imeVisible: Boolean,
    imeBottomPx: Int,
): Boolean = imeBottomPx > 0 || (fieldFocused && imeVisible)

/**
 * Reads the keyboard state when called, given whether the text field has focus. Use it inside a
 * back handler: the state at the event is what matters, and reading it there does not recompose.
 */
@Composable
internal fun rememberImeShowingReader(): (fieldFocused: Boolean) -> Boolean {
    val view = LocalView.current
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    return remember(view, density, imeInsets) {
        { fieldFocused ->
            isImeShowing(
                fieldFocused = fieldFocused,
                imeVisible = ViewCompat.getRootWindowInsets(view)
                    ?.isVisible(WindowInsetsCompat.Type.ime()) == true,
                imeBottomPx = imeInsets.getBottom(density),
            )
        }
    }
}
