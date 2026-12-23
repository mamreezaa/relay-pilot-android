# S1: See the tasks from the server when the Android app opens. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A new Android app that loads `GET /todos` at launch and shows the tasks as a read-only list, with emulator tests that each run against their own copy of the real server.

**Architecture:** One `ComponentActivity` with one Compose screen, one `ViewModel` that loads once when it is created, one small HTTP client on `HttpURLConnection`. A Go helper in `testserver/` starts a fresh `relay-pilot-backend` process per test and points `adb reverse` at it; Gradle starts and stops the helper around `connectedDebugAndroidTest`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), Gradle, JUnit 4, androidx.test, Go (test helper only).

**Spec:** `specs/30-todo-list-for-android/spec.md` (plan: `specs/30-todo-list-for-android/plan.md`, slice S1: AC1, AC2, AC3, AC4, AC5, AC6, AC7, AC10, AC39, AC40)

## Global Constraints

- Pinned: Gradle 9.6.0; plugins `com.android.application` 9.4.1 and `org.jetbrains.kotlin.plugin.compose` 2.5.0, without `org.jetbrains.kotlin.android`; `androidx.compose:compose-bom` 2026.12.00; `androidx.activity:activity-compose` 1.13.1; `androidx.test:core` and `androidx.test:runner` 1.7.0; `androidx.test.ext:junit` 1.3.0.
- `compileSdk { version = release(37) { minorApiLevel = 2 } }`, `targetSdk = 37`, `minSdk = 29`, `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`.
- `applicationId` and `namespace`: `com.relaypilot.todo`. Activity: `com.relaypilot.todo.MainActivity`. App label: `To-do`.
- Server address: Gradle property `serverUrl`, default `http://localhost:8090`. A debug build also takes it from the string extra `serverUrl` of its start intent; a release build ignores the extra.
- Plain HTTP is allowed for `localhost` and `127.0.0.1` in a network security config in `src/debug` only.
- All colours and text styles live in one file, `Theme.kt`. The app has one look, also in the phone's dark mode.
- Every test carries its AC as a token in its name: `fun testAC4…` in `src/androidTest`, `` fun `AC2 …`() `` in `src/test`.
- An emulator test takes `takeScreenshot().writeToTestStorage("qa-AC<n>")` when the state that proves the AC is on screen.
- Compose test rules come from `androidx.compose.ui.test.junit4.v2`.
- Not in this slice: the field, Add, the spinner, the empty text, the server-down screen, the time limit, Inter, the icon (S2 to S4). Until then loading and an empty list show nothing below the title, and a failed load shows the plain text `Can't reach the server`.
- `relay-pilot-backend` is only read. Nothing is written into its folder.

## Review Focus

- A title with emoji, quotes or `<&>`: shows exactly as the server has it (Task 3, `parseTodos` test).
- The server is down or answers something unreadable at launch: the app shows the plain text and doesn't crash (Task 3, view model test).
- More tasks than fit on the screen: the list scrolls to the last one (Task 3, emulator test).
- A server restarted between two loads: no kept-alive connection is reused (Task 3, `Connection: close`; every emulator test starts a new server under the same address).
- The backend folder is missing, or several devices are connected: the test command stops with a message that says what to set (Task 2, checked by hand).

## File Structure

| File | Responsibility |
|---|---|
| `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradlew*`, `gradle/wrapper/*`, `.gitignore` | Project setup |
| `app/build.gradle.kts` | App module, build setting `serverUrl`, start and stop of the test helper |
| `app/src/main/AndroidManifest.xml`, `app/src/main/res/values/themes.xml` | Activity, label, light window |
| `app/src/debug/AndroidManifest.xml`, `app/src/debug/res/xml/network_security_config.xml` | Plain HTTP to this machine |
| `app/src/main/kotlin/com/relaypilot/todo/MainActivity.kt` | Start, server address, view model |
| `…/ServerAddress.kt` | Which address the app uses |
| `…/TodoClient.kt` | `Todo`, `GET /todos`, JSON |
| `…/TodoViewModel.kt` | List state |
| `…/TodoScreen.kt` | Screen, list, row, circle |
| `…/Theme.kt` | Colours and text styles |
| `app/src/androidTest/kotlin/com/relaypilot/todo/TestServer.kt` | Talks to the helper, fills the server through its API |
| `testserver/go.mod`, `testserver/main.go` | Helper: fresh server per test, `adb reverse`, counting proxy |
| `ci/test.sh`, `README.md` | Commands |

---

### Task 1: Project that builds, opens and has a server address

**Files:**
- Create: the project files, manifests, resources, `MainActivity.kt`, `ServerAddress.kt`, `TodoScreen.kt`, `Theme.kt` from the plan's file table; `ci/test.sh`; `.gitignore`
- Modify: `README.md`
- Test: `app/src/test/kotlin/com/relaypilot/todo/ServerAddressTest.kt`, `app/src/test/kotlin/com/relaypilot/todo/CiScriptTest.kt`, `app/src/androidTest/kotlin/com/relaypilot/todo/AppStartTest.kt`

**Interfaces:**
- Produces: `BuildConfig.SERVER_URL: String`; `const val SERVER_URL_EXTRA = "serverUrl"`; `fun serverAddress(built: String, extra: String?, debug: Boolean): String`; `@Composable fun TodoScreen()` (Task 3 gives it a parameter); `object TodoColors`, `object TodoText` in `Theme.kt`.

- [ ] **Step 1:** Create the Gradle project and the wrapper (Gradle 9.6.0, SHA-256 of the download compared, jar committed). `.gitignore` holds `.gradle/`, `.kotlin/`, `build/`, `local.properties`, `tmp/`. `./gradlew help` succeeds.
- [ ] **Step 2: Write the failing unit tests**

```kotlin
class ServerAddressTest {
    @Test fun `AC2 without a setting the address is localhost 8090`() =
        assertEquals("http://localhost:8090", BuildConfig.SERVER_URL)
    @Test fun `AC2 a debug build takes the address from the start intent`() =
        assertEquals("http://localhost:18090", serverAddress("http://localhost:8090", "http://localhost:18090", debug = true))
    @Test fun `AC2 a release build ignores the start intent`() =
        assertEquals("http://localhost:8090", serverAddress("http://localhost:8090", "http://localhost:18090", debug = false))
    @Test fun `AC2 without an extra the built address counts`() =
        assertEquals("http://localhost:9000", serverAddress("http://localhost:9000", null, debug = true))
}
```

`CiScriptTest`, `` `AC40 ci script runs the unit tests and nothing that needs an emulator`() ``: `../ci/test.sh` is executable, contains `./gradlew testDebugUnitTest`, and contains neither `connected` nor `adb`.
- [ ] **Step 3:** Run both test classes by name. Expected: fails, `serverAddress` and `ci/test.sh` are missing.
- [ ] **Step 4:** Implement `serverAddress`, the build setting and `ci/test.sh` (`#!/usr/bin/env bash`, `set -euo pipefail`, change to the repo root, `./gradlew testDebugUnitTest`). The build stops with a clear message when `serverUrl` isn't `http://` with host `localhost` or `127.0.0.1`: the network security config allows only these.
- [ ] **Step 5:** Run both test classes by name again. Expected: PASS. Don't run `ci/test.sh` itself: the merge check does.
- [ ] **Step 6: Write the failing emulator test** `AppStartTest.testAC1AppOpensAndItsLowestVersionIsAndroid10`: launches `MainActivity`, asserts the text `To-do` is displayed and `applicationInfo.minSdkVersion == 29`, takes `qa-AC1`.
- [ ] **Step 7:** Implement `MainActivity` (edge to edge, dark status bar icons always), the light window theme with background `#F2F2F5`, and `TodoScreen` with the title `To-do` (32, bold, 16 from the left, below the status bar).
- [ ] **Step 8:** Run the emulator test. Expected: PASS, and `qa-AC1.png` in `app/build/outputs/connected_android_test_additional_output/`.
- [ ] **Step 9:** README: what is needed (JDK, SDK platform 37.2, no Android Studio), build, install and open, `adb reverse tcp:8090 tcp:8090`, the `serverUrl` property, the extra with application id and activity in an `adb shell am start` line, `ci/test.sh`. Commit.

### Task 2: A fresh copy of the real server for every emulator test

**Files:**
- Create: `testserver/go.mod`, `testserver/main.go`, `app/src/androidTest/kotlin/com/relaypilot/todo/TestServer.kt`
- Modify: `app/build.gradle.kts`, `README.md`
- Test: `app/src/androidTest/kotlin/com/relaypilot/todo/TestServerTest.kt`

**Interfaces:**
- Produces, helper process: `testserver -backend <dir> -adb <path>`. It builds the server into its own temporary folder, listens on a free port of `127.0.0.1`, maps the device's port 18091 to it, prints `ready`, and ends when its standard input closes. At the end it kills its servers, removes its `adb reverse` entries and puts back entries it replaced (such as `tcp:8090`).
- Produces, control API on the device's `http://localhost:18091`:
  - `POST /start?port=<device port>&count=<true|false>`: ends the server behind that device port, starts a new one on a free port, waits until it answers, maps the device port to it (with `count=true` to a proxy in front of it that counts requests) and answers `{"port":<server's port on the computer>}`.
  - `GET /count?port=<device port>&request=GET%20/todos`: answers the number as plain text.
  - `POST /reset`: ends all servers and undoes their mappings.
  - An error is `500` with the reason as plain text.
- Produces, Kotlin: `class TestServer : ExternalResource()` (JUnit rule, resets before and after each test) with
  - `fun start(devicePort: Int = 18090, count: Boolean = false): Running`
  - `class Running(val url: String, val hostPort: Int)` with `fun add(title: String, groupId: Int? = null): Int` (the new id), `fun addGroup(name: String): Int`, `fun complete(id: Int)`, `fun todos(): String` (body of `GET /todos`), `fun count(request: String): Int`.
- Produces, Gradle: property `backendDir`, default `../relay-pilot-backend` from the repo root. `connectedDebugAndroidTest` starts the helper before the tests and ends it with the build, also after a failure (a `BuildService` that is `AutoCloseable`).

- [ ] **Step 1: Write the failing emulator tests** in `TestServerTest`:

```kotlin
@get:Rule val server = TestServer()

@Test fun testAC39EveryStartGivesAnEmptyServerOnAPortOtherThan8090() {
    val first = server.start()
    assertNotEquals(8090, first.hostPort)
    assertEquals("[]", first.todos())
    first.add("Buy milk")
    assertEquals("[]", server.start().todos())
}

@Test fun testAC39TheProxyCountsRequests() {
    val running = server.start(count = true)
    running.todos()
    running.todos()
    running.add("Buy milk")
    assertEquals(2, running.count("GET /todos"))
    assertEquals(1, running.count("POST /todos"))
}
```
- [ ] **Step 2:** Run this class on the emulator, with `-PbackendDir=<dir>`. Expected: FAIL.
- [ ] **Step 3:** Implement the helper (standard library only), the Gradle service and `TestServer.kt`. A missing backend folder, a missing `go` and more than one device without `ANDROID_SERIAL` each stop the task with a message that names what to set.
- [ ] **Step 4:** Run the class again. Expected: PASS. Afterwards no helper or server process of this run is left, `adb reverse --list` is as before, and the backend folder is unchanged.
- [ ] **Step 5:** Run it once with `-PbackendDir=/nonexistent`. Expected: it stops before any test with the message.
- [ ] **Step 6:** README: the emulator test command, `backendDir`, what the helper does, that it never touches the computer's port 8090. Commit.

### Task 3: The tasks show in the server's order

**Files:**
- Create: `TodoClient.kt`, `TodoViewModel.kt`
- Modify: `TodoScreen.kt`, `Theme.kt`, `MainActivity.kt`, `app/build.gradle.kts`, `README.md`
- Test: `app/src/test/…/TodoClientTest.kt`, `app/src/test/…/TodoViewModelTest.kt`, `app/src/androidTest/…/ServerTest.kt`, `app/src/androidTest/…/ListTest.kt`, `app/src/androidTest/…/AppTest.kt` (shared launch and wait helpers)

**Interfaces:**
- Consumes: `serverAddress`, `SERVER_URL_EXTRA`, `BuildConfig.SERVER_URL`, `TestServer`.
- Produces:
  - `data class Todo(val id: Int, val title: String, val done: Boolean)`
  - `fun parseTodos(json: String): List<Todo>`
  - `class TodoClient(serverUrl: String)` with `suspend fun todos(): List<Todo>`; throws `IOException` for any status other than 200, `JSONException` for an unreadable body; sends `Connection: close`
  - `sealed interface ListState { data object Loading; data class Loaded(val todos: List<Todo>); data object Failed }`
  - `class TodoViewModel(loadTodos: suspend () -> List<Todo>) : ViewModel()` with `val list: ListState` (Compose state); loads once in `init`
  - `@Composable fun TodoScreen(list: ListState)`; each row has the test tag `task`
  - in tests: `fun launchApp(serverUrl: String?): ActivityScenario<MainActivity>` (no extra for `null`), `fun ComposeTestRule.waitForText(text: String)`

- [ ] **Step 1: Write the failing unit tests**
  - `TodoClientTest`, `` `AC4 tasks keep the server's order`() ``: `parseTodos` of a body with ids 1, 2, 3 (`Buy milk`, `Call mum` done, `Eggs` with `"groupId":1`) equals the three `Todo`s in that order.
  - `TodoClientTest`, `` `AC4 titles stay exactly as the server has them`() ``: a body with the title `<b>"Käse" & 🥛</b>` gives that title.
  - `TodoViewModelTest`, `` `AC4 the tasks are loaded once at launch`() ``: `Loading` before the answer, `Loaded(todos)` after it, the loader was called once.
  - `TodoViewModelTest`, `` `a failed load is not a crash`() ``: a loader that throws `IOException`, and one that throws `JSONException`, each end in `Failed`.
- [ ] **Step 2:** Run both classes. Expected: FAIL (missing types). Implement client and view model. Run again. Expected: PASS.
- [ ] **Step 3: Write the failing emulator tests**
  - `ServerTest.testAC2AppUsesTheAddressItWasBuiltWith`: the address comes from the instrumentation argument `serverUrl`, which Gradle fills from the build setting. Start a server on that device port, add `Buy milk` (default build) or `Call mum` (any other), launch without the extra, the title shows. Picture `qa-AC2`.
  - `ServerTest.testAC3PlainHttpToTheServerWorks`: server on device port 8090 (the built address), `Buy milk`, launch without the extra; `Buy milk` shows and `Can't reach the server` doesn't. Picture `qa-AC3`.
  - `ServerTest.testAC39ATaskOnPort8090NeverShows`: a server on device port 8090 with `Not from this test`, one on 18090 with `Buy milk`; launch with the extra `http://localhost:18090`; exactly one row, `Buy milk`. Picture `qa-AC39`.
  - `ListTest.testAC4TasksShowOldestFirst`: `Buy milk`, `Call mum`, `Eggs` added in that order; exactly three rows, their titles from top to bottom by position on screen are these. Picture `qa-AC4`.
  - `ListTest.testAC4ALongListScrollsToItsLastTask`: 30 tasks; after scrolling to it, `Task 30` is displayed and `To-do` still is.
- [ ] **Step 4:** Run both classes. Expected: FAIL. Implement the list: one white card with 16 corners, 16 from both edges, rows at least 56 high with a `#E8E8EC` line between them, title 16 in `#1A1A1A`; only the list scrolls. Run again. Expected: PASS.
- [ ] **Step 5:** Run `testAC2AppUsesTheAddressItWasBuiltWith` once more with `-PserverUrl=http://localhost:9000`. Expected: PASS with `Call mum`.
- [ ] **Step 6:** README: the run with another address, before the full run, so that the full run's pictures are the ones that stay. Commit.

### Task 4: Open and done tasks, groups, read-only rows, one load

**Files:**
- Modify: `TodoScreen.kt`, `Theme.kt`, `app/src/androidTest/…/ListTest.kt`

**Interfaces:**
- Consumes: `Todo.done`, `TestServer.Running`, `launchApp`, the row tag `task`.
- Produces: the circle is an image with the content description `Done` or `Open`.

- [ ] **Step 1: Write the failing emulator tests** in `ListTest`
  - `testAC5DoneTasksHaveATickAndAreStruckThrough`: `Buy milk` open, `Call mum` completed through the API. `Buy milk`: circle `Open`, no `#2F5BEA` pixel in it, no `TextDecoration.LineThrough` in its text style. `Call mum`: circle `Done` with `#2F5BEA` and white pixels, text style with `LineThrough`. Picture `qa-AC5`.
  - `testAC6ATaskInAGroupIsANormalRow`: `Buy milk`, then the group `Groceries` with `Eggs`. The rows are exactly `Buy milk`, `Eggs`; no text contains `Groceries`. Picture `qa-AC6`.
  - `testAC7TappingARowDoesNothing`: tap the circle, then the title of `Buy milk`. The row still has the circle `Open` and plain text, it has no click action, and `todos()` contains `"done":false` and not `"done":true`. Picture `qa-AC7`.
  - `testAC10TheAppDoesNotLoadAgainByItself`: `start(count = true)`, `Buy milk`, launch, wait for it, add `Eggs` through the API, wait 30 seconds. The only row is `Buy milk`, `count("GET /todos") == 1`. Picture `qa-AC10`.
- [ ] **Step 2:** Run the four tests. Expected: `testAC5…` and `testAC7…` FAIL (no circle). AC6 and AC10 pass already: Task 3 built what they check.
- [ ] **Step 3:** Implement the circle, 24 wide with a gap of 16 to the title: open an outline in `#8A8A90`, done a white tick on `#2F5BEA`; a done title is `#6B6B70` and struck through. Tick and line widths come from the design.
- [ ] **Step 4:** Run the four tests again. Expected: PASS. Commit.
