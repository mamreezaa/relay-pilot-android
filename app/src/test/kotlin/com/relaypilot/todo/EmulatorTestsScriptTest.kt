package com.relaypilot.todo

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Runs a copy of ci/emulator-tests.sh with a fake gradlew and a fake adb: no emulator, no Gradle. */
class EmulatorTestsScriptTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root get() = folder.root
    private val kept get() = File(root, "build/emulator-tests")

    @Before
    fun copyScriptAndAddFakes() {
        val script = File("../ci/emulator-tests.sh")
        assertTrue("ci/emulator-tests.sh is missing or not executable", script.canExecute())
        script.copyTo(File(root, "ci/emulator-tests.sh")).setExecutable(true)

        // Like the real one, it makes its output folders first and keeps what it has when a test fails.
        executable(
            "gradlew",
            """
            #!/usr/bin/env bash
            echo "${'$'}ANDROID_SERIAL ${'$'}*" >> gradlew.log
            run="${'$'}ANDROID_SERIAL full"
            case "${'$'}*" in *serverUrl*) run="${'$'}ANDROID_SERIAL other-address" ;; esac
            pictures=app/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected/device
            results=app/build/outputs/androidTest-results/connected/debug
            mkdir -p "${'$'}pictures" "${'$'}results"
            [ "${'$'}run pictures" = "${'$'}MISSING" ] || printf %s "${'$'}run" > "${'$'}pictures/qa-AC12.png"
            [ "${'$'}run results" = "${'$'}MISSING" ] || printf %s "${'$'}run" > "${'$'}results/TEST-device.xml"
            [ "${'$'}run" != "${'$'}FAILING" ]
            """,
        )
        executable(
            "bin/adb",
            """
            #!/usr/bin/env bash
            case "${'$'}*" in
                "-s emulator-1 shell getprop ro.build.version.release") echo 10 ;;
                "-s emulator-2 shell getprop ro.build.version.release") echo 17 ;;
                "-s emulator-4 shell getprop ro.build.version.release") echo 17 ;;
                *) echo "adb: device not found" >&2; exit 1 ;;
            esac
            """,
        )
    }

    @Test
    fun `AC38 the pictures and results of both Android versions are kept`() {
        val (exitCode, output) = runScript("emulator-1", "emulator-2", "-PbackendDir=x")

        assertEquals(output, 0, exitCode)
        assertAllKept("android-10", "emulator-1")
        assertAllKept("android-17", "emulator-2")
        assertTrue(output, "Android 10 (emulator-1): passed, build/emulator-tests/android-10" in output)
        assertTrue(output, "Android 17 (emulator-2): passed, build/emulator-tests/android-17" in output)

        // The README's two commands, in its order.
        val otherAddress = "connectedDebugAndroidTest -PbackendDir=x -PserverUrl=http://localhost:9000 " +
            "-Pandroid.testInstrumentationRunnerArguments.class=" +
            "com.relaypilot.todo.ServerTest#testAC2AppUsesTheAddressItWasBuiltWith"
        val allTests = "connectedDebugAndroidTest -PbackendDir=x"
        assertEquals(
            listOf(
                "emulator-1 $otherAddress", "emulator-1 $allTests",
                "emulator-2 $otherAddress", "emulator-2 $allTests",
            ),
            File(root, "gradlew.log").readLines(),
        )
    }

    @Test
    fun `AC38 a failure on one version doesn't stop the other`() {
        for (command in listOf("other-address", "full")) {
            write("build/emulator-tests/android-10/pictures/old.png")
            write("app/build/outputs/connected_android_test_additional_output/old.png")

            val (exitCode, output) = runScript("emulator-1", "emulator-2", failing = "emulator-1 $command")

            assertEquals(output, 1, exitCode)
            assertTrue(output, "Android 10 (emulator-1): failed, build/emulator-tests/android-10" in output)
            assertTrue(output, "Android 17 (emulator-2): passed, build/emulator-tests/android-17" in output)
            // Both commands ran and left what they had, and nothing older is there.
            assertAllKept("android-10", "emulator-1")
            assertAllKept("android-17", "emulator-2")
            assertEquals(emptyList<File>(), kept.walk().filter { it.name == "old.png" }.toList())
        }
    }

    @Test
    fun `AC38 a command without pictures or results counts as failed`() {
        for (command in listOf("other-address", "full")) {
            for (missing in listOf("pictures", "results")) {
                val (exitCode, output) = runScript("emulator-1", missing = "emulator-1 $command $missing")

                assertEquals("$command $missing: $output", 1, exitCode)
                assertTrue(output, "Android 10 (emulator-1): failed" in output)
            }
        }
    }

    @Test
    fun `a second emulator with the same version counts as failed and leaves the first one's folder`() {
        val (exitCode, output) = runScript("emulator-2", "emulator-4")

        assertEquals(output, 1, exitCode)
        assertTrue(output, "Android 17 (emulator-2): passed" in output)
        assertTrue(output, "Android 17 (emulator-4): failed, another emulator has this version" in output)
        assertAllKept("android-17", "emulator-2")
    }

    @Test
    fun `an emulator that adb can't reach counts as failed and leaves no folder`() {
        val (exitCode, output) = runScript("emulator-3", "emulator-2")

        assertEquals(output, 1, exitCode)
        assertTrue(output, "emulator-3: failed, adb can't reach it" in output)
        assertTrue(output, "Android 17 (emulator-2): passed" in output)
        assertEquals(listOf("android-17"), kept.list()?.toList())
    }

    @Test
    fun `without an emulator the script says how to use it`() {
        val (exitCode, output) = runScript("-PbackendDir=x")

        assertEquals(output, 2, exitCode)
        assertTrue(output, "Usage: ci/emulator-tests.sh <serial>... [-P...]" in output)
        assertTrue("Gradle ran", !File(root, "gradlew.log").exists())
    }

    /** Each command's picture and result are in their place and come from this emulator. */
    private fun assertAllKept(version: String, serial: String) {
        for ((place, command) in listOf("." to "full", "other-address" to "other-address")) {
            for (file in listOf(
                "pictures/debugAndroidTest/connected/device/qa-AC12.png",
                "results/debug/TEST-device.xml",
            )) {
                val copy = File(kept, "$version/$place/$file")
                assertTrue("$copy is missing", copy.exists())
                assertEquals("$serial $command", copy.readText())
            }
        }
    }

    private fun runScript(
        vararg arguments: String,
        failing: String = "",
        missing: String = "",
    ): Pair<Int, String> {
        // It is started from another folder on purpose: the script finds its repo itself.
        val process = ProcessBuilder(File(root, "ci/emulator-tests.sh").path, *arguments)
            .directory(File(root, "bin"))
            .redirectErrorStream(true)
            .apply {
                environment()["PATH"] = File(root, "bin").path + File.pathSeparator + System.getenv("PATH")
                environment()["FAILING"] = failing
                environment()["MISSING"] = missing
            }
            .start()
        val output = process.inputStream.bufferedReader().readText()
        return process.waitFor() to output
    }

    private fun executable(path: String, text: String) =
        write(path, text.trimIndent() + "\n").setExecutable(true)

    private fun write(path: String, text: String = "") =
        File(root, path).apply {
            parentFile?.mkdirs()
            writeText(text)
        }
}
