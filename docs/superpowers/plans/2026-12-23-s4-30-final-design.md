# S4: Use the Android app in its final design, with large text, a screen reader and its own icon. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The app looks as designed, in Inter, works with large text and a screen reader, has its own icon, and one command collects the test pictures of both Android versions.

**Architecture:** S1 to S3 already placed everything with the design's values, so most of the look only needs proof. New in the app: Inter as a font resource, a focused outline, a hint and a live region for screen readers, an adaptive icon. New next to it: `ci/emulator-tests.sh`.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3, ui 1.13.1), JUnit 4, androidx.test, bash.

**Spec:** `specs/30-todo-list-for-android/spec.md` (plan: `specs/30-todo-list-for-android/plan.md`, slice S4: AC27, AC28, AC29, AC30, AC31, AC32, AC33, AC35, AC36, AC37, AC38)

## Global Constraints

- Sizes in dp, text sizes in sp. Sizes are checked at the default text size, each within 1 dp of the stated value.
- The app has one look with the design's colours and no separate dark theme. All colours and text styles live in `Theme.kt`.
- All text uses the Inter font, packed into the app in the weights 400, 500, 600 and 700 with its licence file.
- Runs on Android 10 (API 29) and newer. Every shell command and API in app and tests must exist on API 29 too; only Android 17 is installed here.
- No new dependency. `relay-pilot-backend` is only read.
- Every test for an AC carries it as a token in its name: `fun testAC27…` in `src/androidTest`, `` fun `AC38 …`() `` in `src/test`. A test that proves none of this slice's ACs has no AC in its name.
- An emulator test takes `takeScreenshot().writeToTestStorage("qa-AC<n>")` when the state that proves the AC is on screen, before anything changes it, once per AC.
- Compose test rules come from `androidx.compose.ui.test.junit4.v2`.
- A test that changes a setting of the phone puts it back, also when it fails (`restoring` in the tests does this).
- Tests must be able to fail: expected values are literals from the spec, never read from `TodoColors` or `TodoText`.

## Review Focus

- Text size 200 % (Android 14 and newer offer it): nothing is cut off, Add works (Task 4).
- The typed text in a field with a name for screen readers is still read out (Task 4).
- The message appears while the focus is in the field: the outline is red, not blue (Task 3).
- A title of 200 characters without a space wraps too (Task 2).
- One Android version fails its tests: the other still runs, and the command fails at the end (Task 6).

## File Structure

| File | Responsibility |
|---|---|
| `app/src/main/res/font/inter_{regular,medium,semibold,bold}.ttf`, `app/src/main/res/raw/inter_license.txt` (new) | Inter 4.1 |
| `app/src/main/kotlin/com/relaypilot/todo/Theme.kt` | font family in every style |
| `app/src/main/kotlin/com/relaypilot/todo/AddTask.kt` | focused outline, hint, live region |
| `app/src/main/res/mipmap-anydpi/ic_launcher.xml`, `res/drawable/ic_launcher_foreground.xml`, `res/values/colors.xml` (new), `AndroidManifest.xml` | icon |
| `ci/emulator-tests.sh` (new), `README.md` | tests on several Android versions |
| `app/src/androidTest/kotlin/com/relaypilot/todo/LookTest.kt` (new) | AC27 to AC33 |
| `…/androidTest/…/AccessibilityTest.kt` (new) | AC35, AC36 |
| `…/androidTest/…/IconTest.kt` (new) | AC37 |
| `…/androidTest/…/AppTest.kt` | shared test helpers |
| `app/src/test/kotlin/com/relaypilot/todo/EmulatorTestsScriptTest.kt` (new) | AC38 |

---

### Task 1: Inter comes from the app

**Files:**
- Create: the four fonts, `app/src/main/res/raw/inter_license.txt`, `LookTest.kt`
- Modify: `Theme.kt`, `AppTest.kt`, `AddTest.kt`, `ListTest.kt`

**Interfaces:**
- Produces:
  - in `Theme.kt`: a private or internal `val Inter = FontFamily(…)` with the four weights, set as `fontFamily` in every style of `TodoText`
  - in `AppTest.kt`, moved from `AddTest` where they are private: `fun shell(command: String): String` and `fun restoring(setting: String, test: (setting: String) -> Unit)`
  - in `AppTest.kt`: `fun ComposeTestRule.textLayout(text: String): TextLayoutResult` (through `SemanticsActions.GetTextLayoutResult`; `ListTest.titleStyle` then uses it)
  - `LookTest` with the rules `server` and `compose` like the other test classes

Decisions:
- The fonts come from the official release `Inter-4.1.zip` (SHA-256 `9883fdd4a49d4fb66bd8177ba6625ef9a64aa45899767dde3d36aa425756b11e`), already downloaded to `../tmp/inter/`: `extras/ttf/Inter-{Regular,Medium,SemiBold,Bold}.ttf` and `LICENSE.txt`. Copy them unchanged.
- Android allows only font files in `res/font`, so the licence is in the folder next to it, `res/raw`. It ships with the app, as the licence asks.

- [ ] **Step 1: Write the failing test** `testAC32InterComesFromTheAppItself` in `LookTest`: "Buy milk" on the server.
  - `android.graphics.fonts.Font.Builder(resources, R.font.inter_…).build().style.weight` is 400, 500, 600 and 700 for the four files.
  - `R.raw.inter_license` contains `SIL OPEN FONT LICENSE Version 1.1`.
  - Without internet: `svc wifi disable` and `svc data disable`, wait until `ConnectivityManager.activeNetwork` is null, open the app, and switch both on again at the end, also after a failure. If the emulator can't do this without losing `adb` or the test server, leave this part out and say so in the report: a font resource never needs the network.
  - "Buy milk" and "To-do" are laid out in Inter: the width of each text on the screen (`TextLayoutResult.getLineRight(0)`) equals, within 1 px, the advance that `android.graphics.Paint` measures with the typeface of `R.font.inter_regular` (16 sp) or `R.font.inter_bold` (32 sp, letter spacing -0.02), and differs from the one with `Typeface.DEFAULT` or `Typeface.DEFAULT_BOLD` by more than that. Picture.
- [ ] **Step 2:** Run it. Expected: FAIL (doesn't compile without the fonts; then, with the fonts but without `Theme.kt`, the width differs: show that this part can fail).
- [ ] **Step 3:** Implement. Run again: PASS. Also run `ListTest#testAC5DoneTasksHaveATickAndAreStruckThrough` and `AddTest#testInLandscapeTheFieldStaysAboveTheKeyboard`, whose helpers moved. Commit.

### Task 2: The sizes of the design

**Files:**
- Modify: `LookTest.kt`, `AppTest.kt`, `AddTest.kt`; app files only where a test finds a wrong value

**Interfaces:**
- Consumes: Task 1's `textLayout`.
- Produces in `AppTest.kt`: `const val REFUSED = "title must be 1-200 characters"` (moved from `AddTest`).

Decisions:
- The screen's width is the root's. A node's edges come from `getUnclippedBoundsInRoot()`. Edges that no node has (corners, the outline, the line between rows) are read from a picture of the node or the root. The tests need a helper that gives the pixel at a position in dp.
- Fully round ends and corners of 12 or 16: on the diagonal of the corner, a pixel 1 dp outside the arc has the colour around the shape, and one 2 dp inside (past the outline: 3 dp) the shape's. The arc is `r × (1 − 1/√2)` from the corner in x and y.
- The behaviour is there since S2 and S3, so tests may pass at once. Then prove once per test, with a temporary change of the app, that it can fail, and say so in the report.

- [ ] **Step 1: Write the tests** in `LookTest`:
  - `testAC27TheTopHasItsSizesInEveryState`: one helper `assertTopHasItsSizes()` checks: "To-do" 32 sp, weight 700, left edge 16. Field: left 16, 56 high, corners 12, outline 1 wide (without focus and message), text 16 sp (placeholder or typed). Add: 8 to the field's right, 48 high, fully round ends, text 15 sp, weight 600, ends 16 before the right edge. The bounds of title, field and Add are equal in all states: loading (`slow = "GET /todos"`), no tasks, a list, a refused title, server down, and a failed add. Picture in the list state.
  - `testAC28TheListIsOneCard`: "Buy milk", "Call mum", "Eggs": card corners 16 at all four corners of the rows together, 16 from both screen edges, 16 below the field; each row at least 56 high; circle 24 wide, 16 from the card's edge; 16 between circle and title; title 16 sp, weight 400. Between two rows exactly 1 dp of #E8E8EC (within 1 px) from edge to edge, none above the first or below the last. Picture.
  - `testAC29TheServerDownContentHasItsSizes`: cloud 40 wide, `Can't reach the server` 16 sp #1A1A1A, `Try again` 48 high, fully round, outline 1 wide #2F5BEA, inside the background's #F2F2F5, text 15 sp 600 #2F5BEA; in this order from top to bottom, 16 apart, each centred on the screen; the cloud's colour is #5F5F66. Picture.
  - `testAC33ALongTitleWrapsInTheListOnly`: a title of 200 characters made of words and one of 200 x "a": more than one line each, `hasVisualOverflow` false, no ellipsis, the layout's height fits in the row. Type the first one in the field: one line, field 56 high. Picture with the wrapped title and the text in the field.
- [ ] **Step 2:** Run them by name. Fix the app where a value is wrong. Expected: PASS. Compare the pictures with the design's boards. Commit.

### Task 3: The colours, and the outline shows the field's state

**Files:**
- Modify: `AddTask.kt`, `LookTest.kt`

**Interfaces:**
- Consumes: Task 2's picture helpers in `LookTest`.

Decisions:
- Error wins over focus. The outline is 1 wide #8A8A90 without focus, 2 wide #2F5BEA with focus, 2 wide #B3261E while a message shows. The text doesn't move when the outline changes (the padding of 15 stays).

- [ ] **Step 1: Write the failing test** `testAC31TheOutlineShowsTheFieldsState`: a helper measures at the middle of the field's left edge how many pixels in a row have the outline's colour. Without focus: 1 dp #8A8A90. After a tap and typing: 2 dp #2F5BEA. After the refusal of 201 x "a", with the focus still in the field: 2 dp #B3261E, and the message is 13 sp #B3261E, picture. After an edit: blue again. Then the focus is cleared with a message showing (for example after a failed add): still 2 dp #B3261E for `Can't reach the server`.
- [ ] **Step 2:** Run it: FAIL (grey 1 dp while typing). Implement. Run again: PASS.
- [ ] **Step 3: Write** `testAC30TheColoursMatchAlsoInDarkMode`: "Buy milk" open, "Call mum" done. Run the same checks in light mode and with `cmd uimode night yes` (restore what `cmd uimode night` printed before; check that the app's `Configuration` really is in night mode): background #F2F2F5 at several places including behind the status bar and the navigation bar; card and field white; line #E8E8EC; Add and the done circle #2F5BEA, Add's text white; open circle #8A8A90; "Buy milk" #1A1A1A, "Call mum" #6B6B70, placeholder #76766F. Picture in dark mode.
- [ ] **Step 4:** Run it. Prove once that it can fail. Commit.

### Task 4: Large text and screen readers

**Files:**
- Create: `AccessibilityTest.kt`
- Modify: `AddTask.kt`

**Interfaces:**
- Consumes: `shell`, `restoring`, `textLayout`, `REFUSED`.

Decisions:
- The field's name is `semantics { hintText = "New task" }` (compose ui 1.13), not a content description: Android lets a content description replace the typed text in what is read out.
- Compose reports a new node as a change of the closest ancestor that merges its descendants. So the live region must be there before the message: an always composed `Box(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite })` around the optional message. Without a message it takes no space and no focus.

- [ ] **Step 1: Write the failing test** `testAC36ScreenReadersGetTheNamesAndTheMessage`: "Buy milk" open, "Call mum" done.
  - The circles are described as "Open" and "Done".
  - In the real accessibility tree (`UiAutomation.rootInActiveWindow`), the only editable node has the hint "New task", and after typing it has the hint and the typed text.
  - Put the accessibility focus on the field (`ACTION_ACCESSIBILITY_FOCUS`). When the refused title's message appears, a `TYPE_WINDOW_CONTENT_CHANGED` event arrives whose source is a polite live region that holds `title must be 1-200 characters` (listen with `UiAutomation.setOnAccessibilityEventListener` or `executeAndWaitForEvent`). The field still has the input focus and the accessibility focus. Picture.
- [ ] **Step 2:** Run it: FAIL. Implement. Run again: PASS. Run `AddTest#testAC17ARefusedTitleShowsTheServersMessage` and `AddTest#testAC17InLandscapeTheMessageStaysAboveTheKeyboard` again.
- [ ] **Step 3: Write** `testAC35TextFollowsThePhonesTextSize`: height of "Buy milk" at the default size; then with `system font_scale` 1.3 (the largest in Android 10's settings) and 2.0 (the largest since Android 14) the app is opened again: "Buy milk" is taller than before; no text on the screen has a visual overflow or is higher than its node, including "To-do", the placeholder, Add and a title of 200 characters; the whole text of the button lies inside it; "Oat milk" can be added with a tap on Add. Also at 2.0, server down: `Try again` isn't cut off and can be tapped. Picture at 1.3.
- [ ] **Step 4:** Run it, fix what it finds. Prove once that it can fail. Commit.
- [ ] **Step 5:** TalkBack is installed on the emulator. Spend at most 10 minutes on a check by hand that it announces the message (for example through its logcat output or its setting that shows speech on the screen). Switch it off again. Write the result in the report; a failure to find out isn't a blocker.

### Task 5: The name and the icon on the home screen

**Files:**
- Create: `app/src/main/res/mipmap-anydpi/ic_launcher.xml`, `app/src/main/res/drawable/ic_launcher_foreground.xml`, `app/src/main/res/values/colors.xml`, `IconTest.kt`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `shell`.

Decisions:
- The iPhone icon is a box of 1024 with the path `M268 536L440 708L764 336`, stroke 112, round caps and joins, white on #2F5BEA. It maps to the visible 72 × 72 in the middle of Android's 108 × 108: scale 72/1024, moved by 18. The tick then reaches about 26 from the centre; 33 is safe.
- An adaptive icon is enough, because the lowest version is Android 10. No bitmaps, no round icon, no monochrome layer: the spec asks for white on blue.

- [ ] **Step 1: Write the failing test** `testAC37TheHomeScreenShowsNameAndIcon`:
  - The launcher entry of the app (`PackageManager.queryIntentActivities` for `MAIN`/`LAUNCHER`, or `LauncherApps`) has the label "To-do", and its icon is an `AdaptiveIconDrawable`.
  - Both layers drawn at 108 × 108 with 10 px per unit: the background is #2F5BEA everywhere. The foreground's drawn pixels are white and all within 33 of the centre; the tick's box is, within 0.5, left 32.9, top 37.7, right 75.7, bottom 71.7.
  - Drawn with a round mask of radius 36 the icon shows as many white pixels as without a mask.
  - Open the list of all apps on the phone: "To-do" shows. Picture `qa-AC37` with the icon in view. Return to a state in which later tests work.
- [ ] **Step 2:** Run it: FAIL. Implement. Run again: PASS. Look at the picture. Commit.

### Task 6: One command tests several Android versions and keeps their pictures

**Files:**
- Create: `ci/emulator-tests.sh` (executable), `EmulatorTestsScriptTest.kt` (`src/test`)
- Modify: `README.md`, `app/build.gradle.kts` (the unit tests' input files)

**Interfaces:**
- Produces: `ci/emulator-tests.sh <serial>... [-P...]`: arguments that start with `-` go to Gradle, the others are emulators. For each emulator, one after another, it runs the README's two commands (the one build with another address, then all tests) with `ANDROID_SERIAL` set, then copies `app/build/outputs/connected_android_test_additional_output` and `app/build/outputs/androidTest-results/connected` to `build/emulator-tests/android-<version>/pictures` and `…/results`. `<version>` is `adb -s <serial> shell getprop ro.build.version.release`.

Decisions:
- The emulator tests on several devices at once don't work here: the test server helper serves one device. So the script runs them one after another.
- It deletes the version's old folder first, goes on with the next emulator after a failure, copies what there is also then, prints a line per version with passed or failed and its folder, and ends with 1 if one failed. Without an emulator it prints its usage and ends with 2. An emulator that `adb` can't reach counts as failed and doesn't leave a folder without a version.
- It must work with the Mac's bash 3.2: an empty array under `set -u` is an error there.
- `ci/test.sh` stays as it is.

- [ ] **Step 1: Write the failing tests.** They run the real script, copied into a temporary folder, with a fake `gradlew` and a fake `adb` first in the `PATH` that log their calls. The fake `gradlew` writes a picture `qa-AC12.png` whose content is `ANDROID_SERIAL`.
  - `` `AC38 the pictures and results of both Android versions are kept`() ``: emulators with the versions 10 and 17: `build/emulator-tests/android-10/pictures/…/qa-AC12.png` and the one of `android-17` hold their own emulator's picture, results are there, `gradlew` ran twice per emulator in the README's order, `-PbackendDir=x` reached each run, exit code 0.
  - `` `AC38 a failure on one version doesn't stop the other`() ``: `gradlew` fails for the first: the second still runs, exit code 1, the output names the failed version, an old picture in the failed version's folder is gone.
  - `` `without an emulator the script says how to use it`() ``: exit code 2, no Gradle run.
- [ ] **Step 2:** Run the class `com.relaypilot.todo.EmulatorTestsScriptTest` by name: FAIL. Implement. Run again: PASS.
- [ ] **Step 3:** README, section Test: the command with an Android 10 emulator and one with the newest version, where pictures and results are, and that both versions are needed for a QA report. Keep it short and keep the single commands. Commit.
