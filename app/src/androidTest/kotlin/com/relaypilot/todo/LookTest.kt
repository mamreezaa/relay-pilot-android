package com.relaypilot.todo

import android.Manifest
import android.content.res.Resources
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.net.ConnectivityManager
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.test.core.app.takeScreenshot
import androidx.test.core.graphics.writeToTestStorage
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LookTest {
    @get:Rule
    val server = TestServer()

    @get:Rule
    val compose = createEmptyComposeRule()

    private val resources: Resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun testAC32InterComesFromTheAppItself() {
        val fonts = listOf(R.font.inter_regular, R.font.inter_medium, R.font.inter_semibold, R.font.inter_bold)
        assertEquals(listOf(400, 500, 600, 700), fonts.map { Font.Builder(resources, it).build().style.weight })
        val licence = resources.openRawResource(R.raw.inter_license).bufferedReader().use { it.readText() }
        assertTrue(licence, "SIL OPEN FONT LICENSE Version 1.1" in licence)

        val running = server.start()
        running.add("Buy milk")
        withoutInternet {
            launchApp(running.url).use {
                compose.waitForText("Buy milk")
                assertShowsIn(R.font.inter_regular, "Buy milk", 16.sp, letterSpacing = 0f, notIn = Typeface.DEFAULT)
                assertShowsIn(R.font.inter_bold, "To-do", 32.sp, letterSpacing = -0.02f, notIn = Typeface.DEFAULT_BOLD)
                takeScreenshot().writeToTestStorage("qa-AC32")
            }
        }
    }

    /** The [text] on the screen is as wide as Android itself draws it in [font], and not as wide as in [notIn]. */
    private fun assertShowsIn(font: Int, text: String, size: TextUnit, letterSpacing: Float, notIn: Typeface) {
        fun widthIn(typeface: Typeface): Float {
            val paint = Paint()
            paint.typeface = typeface
            paint.textSize = with(compose.density) { size.toPx() }
            paint.letterSpacing = letterSpacing
            return paint.measureText(text)
        }
        val shown = compose.textLayout(text).getLineRight(0)
        assertEquals("\"$text\" isn't in Inter", widthIn(resources.getFont(font)), shown, 1f)
        assertNotEquals("\"$text\" could be in the phone's font", widthIn(notIn), shown, 1f)
    }

    /** Runs [test] with wifi and mobile data off and switches both on again, also when the test fails. */
    private fun withoutInternet(test: () -> Unit) {
        try {
            shell("svc wifi disable")
            shell("svc data disable")
            compose.waitUntil("the emulator is offline", timeoutMillis = 10_000) { !isOnline() }
            test()
        } finally {
            shell("svc wifi enable")
            shell("svc data enable")
        }
    }

    private fun isOnline(): Boolean {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // The app itself has no permission to ask for the network.
        automation.adoptShellPermissionIdentity(Manifest.permission.ACCESS_NETWORK_STATE)
        try {
            return context.getSystemService(ConnectivityManager::class.java).activeNetwork != null
        } finally {
            automation.dropShellPermissionIdentity()
        }
    }
}
