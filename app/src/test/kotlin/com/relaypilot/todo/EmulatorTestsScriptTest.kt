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

        // Like the real one, it leaves its pictures and results in app/build/outputs, also when a test fails.
        executable(
            "gradlew",
            """
            #!/usr/bin/env bash
            echo "${'$'}ANDROID_SERIAL ${'$'}*" >> gradlew.log
            pictures=app/build/outputs/connected_android_test_additional_output/debugAndroidTest/connected/device
            results=app/build/outputs/androidTest-results/connected/debug
            mkdir -p "${'$'}pictures" "${'$'}results"
            printf %s "${'$'}ANDROID_SERIAL" > "${'$'}pictures/qa-AC12.png"
            printf %s "${'$'}ANDROID_SERIAL" > "${'$'}results/TEST-device.xml"
            [ "${'$'}ANDROID_SERIAL" != "${'$'}FAILING" ]
            """,
        )
        executable(
            "bin/adb",
            """
            #!/usr/bin/env bash
            echo "${'$'}*" >> adb.log
            case "${'$'}*" in
                "-s emulator-1 shell getprop ro.build.version.release") echo 10 ;;
                "-s emulator-2 shell getprop ro.build.version.release") echo 17 ;;
                *) echo "adb: device not found" >&2; exit 1 ;;
            esac
            """,
        )
    }

    @Test
    fun `AC38 the pictures and results of both Android versions are kept`() {
        val (exitCode, output) = runScript("emulator-1", "emulator-2", "-PbackendDir=x")

        assertEquals(output, 0, exitCode)
        assertEquals("emulator-1", picture("android-10").readText())
        assertEquals("emulator-2", picture("android-17").readText())
        assertEquals("emulator-1", File(kept, "android-10/results/debug/TEST-device.xml").readText())
        assertEquals("emulator-2", File(kept, "android-17/results/debug/TEST-device.xml").readText())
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
        write("build/emulator-tests/android-10/pictures/old.png")
        write("app/build/outputs/connected_android_test_additional_output/old.png")

        val (exitCode, output) = runScript("emulator-1", "emulator-2", failing = "emulator-1")

        assertEquals(output, 1, exitCode)
        assertTrue(output, "Android 10 (emulator-1): failed, build/emulator-tests/android-10" in output)
        assertTrue(output, "Android 17 (emulator-2): passed, build/emulator-tests/android-17" in output)
        // What the failed run left is there, and nothing older.
        assertEquals("emulator-1", picture("android-10").readText())
        assertEquals("emulator-2", picture("android-17").readText())
        assertEquals(emptyList<File>(), kept.walk().filter { it.name == "old.png" }.toList())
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

    private fun picture(version: String) =
        File(kept, "$version/pictures/debugAndroidTest/connected/device/qa-AC12.png")

    private fun runScript(vararg arguments: String, failing: String = ""): Pair<Int, String> {
        // It is started from another folder on purpose: the script finds its repo itself.
        val process = ProcessBuilder(File(root, "ci/emulator-tests.sh").path, *arguments)
            .directory(File(root, "bin"))
            .redirectErrorStream(true)
            .apply {
                environment()["PATH"] = File(root, "bin").path + File.pathSeparator + System.getenv("PATH")
                environment()["FAILING"] = failing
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
