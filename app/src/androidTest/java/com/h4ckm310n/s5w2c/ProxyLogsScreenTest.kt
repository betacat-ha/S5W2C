package com.h4ckm310n.s5w2c

import android.content.Intent
import android.graphics.Rect
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProxyLogsScreenTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val ui get() = instrumentation.uiAutomation

    @Test
    fun followsNewLogsOnlyAtBottomAndSupportsFiltering() {
        val activity = instrumentation.startActivitySync(
            Intent(instrumentation.targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        try {
            instrumentation.runOnMainSync {
                Logger.clearLogs()
                repeat(60) { Logger.log("Test debug $it") }
            }
            tap(text = "日志")
            await("latest log on entry") { hasLog("Test debug 59") }
            assertFalse(hasBottomButton())

            val screen = Rect().also { ui.rootInActiveWindow.getBoundsInScreen(it) }
            val x = screen.centerX()
            val startY = screen.top + screen.height() / 3
            val endY = screen.top + screen.height() * 2 / 3
            shell("input swipe $x $startY $x $endY 650")
            await("return to bottom button") { hasBottomButton() }
            SystemClock.sleep(400)
            val history = historyPositions()
            assertTrue(history.isNotEmpty())

            instrumentation.runOnMainSync { Logger.log("Test debug appended") }
            instrumentation.waitForIdleSync()
            assertTrue(hasBottomButton())
            assertFalse(hasLog("Test debug appended"))
            assertEquals(history, historyPositions())

            tap(description = "回到底部")
            await("return to the latest debug entry") { hasLog("Test debug appended") && !hasBottomButton() }
            instrumentation.runOnMainSync { Logger.err("Test error appended at bottom") }
            await("automatically follow an incoming entry") { hasLog("Test error appended at bottom") }
            assertFalse(hasBottomButton())

            tap(text = "Error")
            await("Error filter") { hasLog("Test error appended at bottom") && !hasLog("Test debug appended") }
            tap(text = "Debug")
            await("Debug filter") { hasLog("Test debug appended") && !hasLog("Test error appended at bottom") }
        } finally {
            instrumentation.runOnMainSync {
                Logger.clearLogs()
                activity.finish()
            }
        }
    }

    private fun hasLog(text: String) = nodes().any { it.text?.toString() == text }

    private fun hasBottomButton() = nodes().any { it.contentDescription?.toString() == "回到底部" }

    private fun historyPositions() = nodes()
        .filter { it.text?.startsWith("Test debug ") == true }
        .associate { it.text.toString() to Rect().also(it::getBoundsInScreen) }

    private fun tap(text: String? = null, description: String? = null) {
        await(text ?: description.orEmpty()) {
            val node = nodes().firstOrNull {
                (text != null && it.text?.toString() == text ||
                    description != null && it.contentDescription?.toString() == description) &&
                    generateSequence(it) { node -> node.parent }.any { node -> node.isClickable && node.isEnabled }
            } ?: return@await false
            val bounds = Rect().also(node::getBoundsInScreen)
            shell("input tap ${bounds.centerX()} ${bounds.centerY()}")
            true
        }
    }

    private fun nodes(): List<AccessibilityNodeInfo> = buildList {
        fun visit(node: AccessibilityNodeInfo) {
            if (node.isVisibleToUser) add(node)
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let(::visit)
            }
        }
        ui.rootInActiveWindow?.let(::visit)
    }

    private fun shell(command: String) {
        ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(command)).use { it.readBytes() }
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(80)
        }
        assertTrue(description, condition())
    }
}
