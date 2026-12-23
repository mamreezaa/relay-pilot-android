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
