package com.relaypilot.todo

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CiScriptTest {
    @Test
    fun `AC40 ci script runs the unit tests and nothing that needs an emulator`() {
        val script = File("../ci/test.sh")
        assertTrue("ci/test.sh is missing or not executable", script.canExecute())
        val text = script.readText()
        assertTrue("./gradlew testDebugUnitTest" in text)
        assertFalse("connected" in text)
        assertFalse("adb" in text)
    }
}
