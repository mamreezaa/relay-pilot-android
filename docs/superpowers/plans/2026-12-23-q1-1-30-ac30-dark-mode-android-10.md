# QA fix Q1-1: AC30 on Android 10 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `testAC30TheColoursMatchAlsoInDarkMode` really tests dark mode on Android 10 and passes there and on the newest version.

**Architecture:** Only the emulator test changes. On Android 10 `cmd uimode night yes` run as the shell user is refused (logcat: "Night mode locked, requires MODIFY_DAY_NIGHT_MODE permission"), and the shell user doesn't have that permission. As root the same command works, so the test runs it through `su root` on Android 10 only.

**Tech Stack:** Kotlin, androidx.test, UiAutomation shell commands

**Spec:** `specs/30-todo-list-for-android/spec.md` (AC30, R20; both Android versions: R25)

## Global Constraints

- AC30 (R20): The colours match, also when the phone is in dark mode. With the phone's dark theme on, all colours are the same.
- R25: every criterion passes on emulators with Android 10 and with the newest stable Android version.
- R1: the app runs on Android 10 (API 29) and newer.
- The app itself doesn't change: it already has one look.
- The test keeps its name, its checks (also that the app's configuration is in night mode) and its picture `qa-AC30`, taken in dark mode.

## Review Focus

- The test fails half way: the phone's old night mode is put back (`finally`, already there; the Android 10 way must go through it too).
- An Android 10 image with Google Play has no `su`: the test must fail, not pass in light mode (the night mode check, already there), and the README says which image to take.

---

### Task 1: AC30 in dark mode on Android 10

**Files:**
- Test: `app/src/androidTest/kotlin/com/relaypilot/todo/LookTest.kt` (`withNightMode`, at the end of the class)
- Modify: `README.md` (section "Test")

**Interfaces:**
- Consumes: `shell(command: String): String` in `AppTest.kt`
- Produces: nothing for other tasks

- [ ] **Step 1: See the test fail on Android 10**

Run: `ANDROID_SERIAL=<android 10 emulator> ./gradlew connectedDebugAndroidTest -PbackendDir=../others/relay-pilot-backend '-Pandroid.testInstrumentationRunnerArguments.class=com.relaypilot.todo.LookTest#testAC30TheColoursMatchAlsoInDarkMode'`
Expected: FAIL with `the night mode expected:<32> but was:<16>`

- [ ] **Step 2: Set the night mode as root on Android 10**

In `withNightMode`, both commands that set the mode (the one before `test()` and the one in `finally`) start with `su root ` when `Build.VERSION.SDK_INT` is `Build.VERSION_CODES.Q`, and stay as they are on newer versions. Reading the mode needs no root. A short comment says why. Build the command in one place, not twice.

- [ ] **Step 3: Say it in the README**

One bullet in the list of the emulator tests, in its plain style: the Android 10 emulator needs an image without Google Play (such as `google_apis`), because the test for AC30 turns on dark mode as root there.

- [ ] **Step 4: See the test pass on Android 10 and on the newest version**

Run: the command of step 1, once per emulator.
Expected: PASS on both, with a `qa-AC30.png` in `app/build/outputs/connected_android_test_additional_output/`. After it, `adb -s <serial> shell cmd uimode night` prints the same as before the run.

- [ ] **Step 5: Commit**

```bash
git add app/src/androidTest/kotlin/com/relaypilot/todo/LookTest.kt README.md
git commit -m "fix(qa): test AC30's dark mode on Android 10 too"
```
