import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import java.util.concurrent.TimeUnit

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val serverUrl = providers.gradleProperty("serverUrl").getOrElse("http://localhost:8090")
// The network security config allows plain HTTP only to these two hosts.
require(Regex("""http://(localhost|127\.0\.0\.1)(:\d{1,5})?""").matches(serverUrl)) {
    "serverUrl is \"$serverUrl\", but it must be http://localhost or http://127.0.0.1, with or without a port, " +
        "for example http://localhost:9000"
}

android {
    namespace = "com.relaypilot.todo"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.relaypilot.todo"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["serverUrl"] = serverUrl
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.material3:material3")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    // Android's own org.json only throws in unit tests.
    testImplementation("org.json:json:20260814")

    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

// CiScriptTest and EmulatorTestsScriptTest use these scripts, so an edit to one must run the unit tests again.
tasks.withType<Test>().configureEach { inputs.files(rootProject.files("ci/test.sh", "ci/emulator-tests.sh")) }

/** Runs testserver/ on this computer during the emulator tests. It gives every test a fresh copy of the real server. */
abstract class TestServerHelper : BuildService<TestServerHelper.Params>, AutoCloseable {
    interface Params : BuildServiceParameters {
        val source: DirectoryProperty
        val backend: DirectoryProperty
        val adb: RegularFileProperty
        val binary: RegularFileProperty
        val environment: MapProperty<String, String>
    }

    private var helper: Process? = null

    fun start() {
        val binary = parameters.binary.get().asFile.path
        val go = parameters.environment.get()["PATH"].orEmpty().split(File.pathSeparator)
            .map { File(it, "go") }.firstOrNull { it.canExecute() }
            ?: throw GradleException("The emulator tests need Go: install Go 1.27 or newer and add `go` to your PATH.")
        val build = run(go.path, "build", "-buildvcs=false", "-o", binary, ".")
        val buildOutput = build.inputStream.bufferedReader().readText()
        if (build.waitFor() != 0) throw GradleException("Can't build testserver/:\n$buildOutput")

        val started = run(
            binary,
            "-backend", parameters.backend.get().asFile.path,
            "-adb", parameters.adb.get().asFile.path,
        )
        helper = started
        val lines = generateSequence { started.inputReader().readLine() }
        val error = mutableListOf<String>()
        if (lines.onEach { error += it }.none { it == "ready" }) {
            throw GradleException("The test server helper can't start:\n" + error.joinToString("\n"))
        }
    }

    override fun close() {
        val helper = helper ?: return
        helper.outputStream.close() // its standard input: the helper cleans up and ends
        if (!helper.waitFor(60, TimeUnit.SECONDS)) {
            helper.descendants().forEach { it.destroyForcibly() }
            helper.destroyForcibly()
        }
        val problems = helper.inputReader().readText()
        if (problems.isNotBlank()) Logging.getLogger("testserver").warn("Test server helper: $problems")
    }

    // Gradle's daemon outlives a call, so the environment of this call is passed on explicitly.
    private fun run(vararg command: String): Process = ProcessBuilder(*command)
        .directory(parameters.source.get().asFile)
        .redirectErrorStream(true)
        .apply { environment().run { clear(); putAll(parameters.environment.get()) } }
        .start()
}

val testServerHelper = gradle.sharedServices.registerIfAbsent("testServerHelper", TestServerHelper::class) {
    parameters {
        source = rootProject.layout.projectDirectory.dir("testserver")
        backend = rootProject.layout.projectDirectory
            .dir(providers.gradleProperty("backendDir").orElse("../relay-pilot-backend"))
        adb = androidComponents.sdkComponents.adb
        binary = layout.buildDirectory.file("testserver/testserver")
        environment = providers.environmentVariablesPrefixedBy("")
    }
}

tasks.named { it == "connectedDebugAndroidTest" }.configureEach {
    usesService(testServerHelper)
    doFirst { testServerHelper.get().start() }
}
