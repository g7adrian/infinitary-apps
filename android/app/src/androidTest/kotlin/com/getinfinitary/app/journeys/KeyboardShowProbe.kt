package com.getinfinitary.app.journeys

import android.app.Activity
import android.content.Intent
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.getinfinitary.app.PlainKeyboardActivity
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/** Throwaway: closes the keyboard, taps the field a stepped delay later, and reports which delays leave no keyboard. */
abstract class KeyboardDelays : KeyboardJourney() {
    private val table = mutableListOf<String>()
    private var stalls = 0

    private fun say(line: String) { Log.i("KBPROBE", line); table += line }

    protected fun activity(): Activity? {
        var found: Activity? = null
        instrumentation.runOnMainSync { found = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).firstOrNull() }
        return found
    }

    private fun up(): Boolean {
        var shown = false
        val on = activity() ?: return false
        instrumentation.runOnMainSync { shown = on.window.decorView.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == true }
        return shown
    }

    private fun waitUp(want: Boolean, millis: Long): Long? {
        val from = SystemClock.uptimeMillis()
        while (SystemClock.uptimeMillis() - from < millis) {
            if (up() == want) return SystemClock.uptimeMillis() - from
            SystemClock.sleep(25)
        }
        return null
    }

    private fun tapAt(x: Int, y: Int): Long {
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x.toFloat(), y.toFloat(), 0).apply { source = InputDevice.SOURCE_TOUCHSCREEN }
            instrumentation.uiAutomation.injectInputEvent(event, true)
            event.recycle()
        }
        return down
    }

    /** `field` and `hide` read where to press now. */
    protected fun sweep(name: String, field: () -> Rect?, hide: (() -> Rect?)?, delays: LongProgression, rounds: Int) {
        val start = field() ?: error("no field")
        tapAt(start.centerX(), start.centerY())
        check(waitUp(true, 15_000) != null) { "the first keyboard never came up\n${dump()}" }
        val remedies = listOf<Pair<String, () -> Unit>>(
            "wait 4 s" to { },
            "tap the field again" to { field()!!.let { tapAt(it.centerX(), it.centerY()) } },
            "insets show" to { on { it.window.insetsController!!.show(WindowInsets.Type.ime()) } },
            "showSoftInput" to { on { a -> a.getSystemService(InputMethodManager::class.java).showSoftInput(focused(a), 0) } },
            "insets hide then show" to { on { it.window.insetsController!!.hide(WindowInsets.Type.ime()); it.window.insetsController!!.show(WindowInsets.Type.ime()) } },
            "restartInput" to { on { a -> a.getSystemService(InputMethodManager::class.java).restartInput(focused(a)) } },
            "wait 8 s more" to { SystemClock.sleep(4_000) },
            "tap after 10 s" to { field()!!.let { tapAt(it.centerX(), it.centerY()) } },
        )
        for (round in 1..rounds) for (delay in delays) {
            SystemClock.sleep(700)
            val hid: Long
            if (hide == null) {
                hid = SystemClock.uptimeMillis()
                for (action in listOf(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.ACTION_UP))
                    instrumentation.uiAutomation.injectInputEvent(android.view.KeyEvent(hid, SystemClock.uptimeMillis(), action, android.view.KeyEvent.KEYCODE_BACK, 0), true)
            } else {
                var button = hide()
                val from = SystemClock.uptimeMillis()
                while (button == null && SystemClock.uptimeMillis() - from < 10_000) { SystemClock.sleep(50); button = hide() }
                if (button == null) error("no hide button\n${dump()}")
                hid = tapAt(button.centerX(), button.centerY())
            }
            SystemClock.sleep(maxOf(0, hid + delay - 120 - SystemClock.uptimeMillis()))
            val at = field() ?: error("no field after hide\n${dump()}")
            val stillUp = up()
            SystemClock.sleep(maxOf(0, hid + delay - SystemClock.uptimeMillis()))
            val tapped = tapAt(at.centerX(), at.centerY())
            val took = waitUp(true, 3_000)
            val line = "$name round $round asked $delay real ${tapped - hid} upBefore $stillUp"
            if (took != null) { say("$line SHOWN in $took"); continue }
            stalls += 1
            say("$line STALLED")
            // Each stall starts from another remedy, so each is tried on an untouched stall.
            val first = 4
            val order = listOf(first) + remedies.indices.filter { it != first }
            for (index in order) {
                val (what, act) = remedies[index]
                Log.i("KBPROBE", "trying $what")
                act()
                val back = waitUp(true, 4_000)
                say("   after '$what': " + if (back == null) "still no keyboard" else "keyboard in $back ms")
                if (back != null) break
            }
            if (!up()) error("nothing brought the keyboard back\n${table.joinToString("\n")}")
        }
    }

    private fun on(act: (Activity) -> Unit) { val a = activity()!!; instrumentation.runOnMainSync { act(a) } }
    private fun focused(a: Activity): View = a.currentFocus ?: a.window.decorView

    /** Always fails, so the run keeps its logs. */
    protected fun report(): Nothing { fail("PROBE $stalls stalls\n" + table.joinToString("\n")); error("unreachable") }
}

/** Main's app: its message box and its own keyboard-down button. */
@RunWith(AndroidJUnit4::class)
class KeyboardShowProbe : KeyboardDelays() {
    @Test fun app() {
        launchFresh()
        join()
        waitForLook("the message box") { it.part("message-input")?.shown?.isEmpty == false }
        SystemClock.sleep(3_000)
        try {
            val tablet = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("shape") == "tablet"
            val delays = if (tablet) 1000L..1260L step 10L else 820L..930L step 10L
            val field = { look()?.part("message-input")?.shown }
            sweep("button", field, { look()?.part("hide-keyboard")?.shown?.takeIf { !it.isEmpty } }, delays, if (tablet) 4 else 9)
            back(); SystemClock.sleep(1_500)
            sweep("back", field, null, if (tablet) 900L..1260L step 10L else 780L..930L step 10L, if (tablet) 2 else 5)
        } catch (error: IllegalStateException) { fail("PROBE ended early: ${error.message}") }
        report()
    }
}

/** No Compose and none of the app's code: a plain EditText, hidden and shown the same two ways. */
@RunWith(AndroidJUnit4::class)
class KeyboardPlainProbe : KeyboardDelays() {
    private fun where(id: Int): Rect? {
        var rect: Rect? = null
        val on = activity() ?: return null
        instrumentation.runOnMainSync {
            val view = on.findViewById<View>(id)
            val at = IntArray(2).also { view.getLocationOnScreen(it) }
            rect = Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
        }
        return rect
    }

    @Test fun plain() {
        for (scale in listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")) device.executeShellCommand("settings put global $scale 1")
        SystemClock.sleep(1_000)
        instrumentation.targetContext.startActivity(Intent(instrumentation.targetContext, PlainKeyboardActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        SystemClock.sleep(4_000)
        try {
            sweep("plain", { where(PlainKeyboardActivity.FIELD) }, { where(PlainKeyboardActivity.HIDE) }, 700L..1500L step 20L, 4)
        } catch (error: IllegalStateException) { fail("PROBE ended early: ${error.message}") }
        report()
    }
}
