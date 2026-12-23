# relay-pilot-android

An Android to-do app (Kotlin, Jetpack Compose) for the Relay pilot, built by Relay's dev agent.
The backend is `mamreezaa/relay-pilot-backend`. The issue and the spec wiki live on `mamreezaa/relay-pilot`.

## What you need

- JDK 17 or newer
- The Android SDK with platform 37.2, build tools 36.0.0 and platform tools (`adb`), and `ANDROID_HOME` set to its folder
- An emulator with Android 10 or newer

Android Studio isn't needed.

## Build and open

```
./gradlew installDebug
adb reverse tcp:8090 tcp:8090
adb shell am start -S -n com.relaypilot.todo/.MainActivity
```

`adb reverse` lets the emulator reach the to-do server on port 8090 of your computer. Repeat it after a restart of the emulator.

## Use another server address

The address is a build setting, `http://localhost:8090` by default:

```
./gradlew installDebug -PserverUrl=http://localhost:9000
adb reverse tcp:9000 tcp:9000
```

The host must be `localhost` or `127.0.0.1`. The build stops with a message for any other.

A debug build also takes the address when it is started, without a new build:

```
adb shell am start -S -n com.relaypilot.todo/.MainActivity --es serverUrl http://localhost:9000
```

A release build ignores this. Use a debug build: only that one is set up for plain HTTP.

## Test

```
ci/test.sh
```

This runs the unit tests. They need no emulator.

The emulator tests need a running emulator, Go 1.27 or newer and the folder of `relay-pilot-backend`. First check that a build with another address uses it, then run all tests:

```
./gradlew connectedDebugAndroidTest -PserverUrl=http://localhost:9000 "-Pandroid.testInstrumentationRunnerArguments.class=com.relaypilot.todo.ServerTest#testAC2AppUsesTheAddressItWasBuiltWith"
./gradlew connectedDebugAndroidTest
```

Keep this order: each run replaces the pictures of the one before. They are in `app/build/outputs/connected_android_test_additional_output/`.

- The backend folder is expected at `../relay-pilot-backend`. For another place add `-PbackendDir=<folder>`; a relative path starts at this repo's folder. The folder is only read.
- With more than one device, name the one to test on: `ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest`. `adb devices` lists them.
- For a single class add `-Pandroid.testInstrumentationRunnerArguments.class=com.relaypilot.todo.TestServerTest`.
- The Android 10 emulator needs an image without Google Play, such as `google_apis`: the test for AC30 turns on dark mode as root there.

To test several Android versions, start an emulator for each and name them all:

```
ci/emulator-tests.sh emulator-5554 emulator-5556
```

This runs the two commands above on one emulator after another and passes on arguments like `-PbackendDir=<folder>`. The pictures and results of each version are then in `build/emulator-tests/android-<version>/`, those of the first command in `other-address/` there. A version without pictures or results counts as failed. A QA report needs both versions: Android 10, the oldest the app supports, and the newest one.

Gradle starts the helper in `testserver/` for these tests. It builds the real server and gives each test a new, empty copy on a free port of your computer. It sets up the `adb reverse` entries itself. When the tests end it stops its servers and puts the entries back as they were. It never touches port 8090 of your computer, so your own server can keep running.
