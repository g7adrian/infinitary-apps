package com.getinfinitary.app

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.platform.PlatformTextInputSession
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.core.view.SoftwareKeyboardControllerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * How long a field waits for the keyboard it asked for before the app asks again. A keyboard that comes shows within about
 * 0.2 s on the small phone's emulator and mostly within 0.6 s on the tablet's; asking again while a slow one is still on its
 * way only brings it up.
 */
internal const val KEYBOARD_ASKED_AGAIN_MS = 700L

private const val KEYBOARD_LOOK_MS = 50L

/** The software keyboard as a window's view reaches it. */
internal interface SoftKeyboard {
    fun up(view: View): Boolean
    fun hide(view: View)
    fun show(view: View)
}

private object SystemSoftKeyboard : SoftKeyboard {
    override fun up(view: View) = ViewCompat.getRootWindowInsets(view)?.isVisible(WindowInsetsCompat.Type.ime()) == true
    override fun hide(view: View) = SoftwareKeyboardControllerCompat(view).hide()
    override fun show(view: View) = SoftwareKeyboardControllerCompat(view).show()
}

private val LocalKeyboardAsks = staticCompositionLocalOf<KeyboardAsks?> { null }

/**
 * Brings up the keyboard a text field under `content` asked for and Android lost (INF-14080). Android 16 removes a closed
 * keyboard's surface half a second after it closed, and a field that asks for the keyboard about a quarter of a second
 * after that can start the keyboard's input with the keyboard never drawn. Android then holds the ask as granted, so
 * another tap or another show changes nothing; only a hide lets the next show through.
 *
 * The app's root mounts it once, for every field's first ask in any window. A window of its own, such as a sheet, gets
 * its own keyboard controller from Compose, so it mounts this again for a tap on a field that already holds the focus.
 */
@Composable
internal fun KeyboardComesUp(keyboard: SoftKeyboard = SystemSoftKeyboard, content: @Composable () -> Unit) {
    val view = LocalView.current
    val controller = LocalSoftwareKeyboardController.current
    val mounted = LocalKeyboardAsks.current
    val scope = rememberCoroutineScope()
    val asks = mounted ?: remember(keyboard, scope) { KeyboardAsks(keyboard, scope) }
    val asking = remember(controller, asks, view) { controller?.let { AskingController(it, asks, view) } }
    val fields = @Composable {
        CompositionLocalProvider(LocalKeyboardAsks provides asks, LocalSoftwareKeyboardController provides asking, content = content)
    }
    if (mounted == null) InterceptPlatformTextInput(asks, fields) else fields()
}

/** Watches each ask for the keyboard until it is up, the field lets go of it or the app has asked again, once. */
private class KeyboardAsks(private val keyboard: SoftKeyboard, private val scope: CoroutineScope) : PlatformTextInputInterceptor {
    private var watch: Job? = null

    fun asked(view: View) {
        watch?.cancel()
        watch = scope.launch {
            // Seen up at any moment is enough: a keyboard the person closes meanwhile stays closed.
            val came = withTimeoutOrNull(KEYBOARD_ASKED_AGAIN_MS) { while (!keyboard.up(view)) delay(KEYBOARD_LOOK_MS) }
            if (came != null || !view.hasWindowFocus()) return@launch
            android.util.Log.i("KBPROBE", "asked again")
            keyboard.hide(view)
            keyboard.show(view)
        }
    }

    fun over() {
        watch?.cancel()
        watch = null
    }

    override suspend fun interceptStartInputMethod(request: PlatformTextInputMethodRequest, nextHandler: PlatformTextInputSession): Nothing {
        asked(nextHandler.view)
        try {
            nextHandler.startInputMethod(request)
        } finally {
            over()
        }
    }
}

/** The window's own controller, whose shows are watched: a tap on a field that holds the focus asks through it alone. */
private class AskingController(private val window: SoftwareKeyboardController, private val asks: KeyboardAsks, private val view: View) : SoftwareKeyboardController {
    override fun show() {
        window.show()
        asks.asked(view)
    }

    override fun hide() {
        asks.over()
        window.hide()
    }
}
