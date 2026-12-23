# Plan: todo-list-for-android

- Status: approved
- Spec: `specs/todo-list-for-android/spec.md`
- Branch: `feature/todo-list-for-android` in `relay-pilot-android`. Each slice is a PR stacked on it; the branch merges to `main` when the last slice is in.

## Approach

| Option | How | Trade-off |
|---|---|---|
| **A. Behaviour in three steps, then the exact look** | First the list at launch with the whole test setup, then Add, then server failures, then exact sizes, Inter, accessibility and the icon. | Every slice can be shown working and stays at or under about 1500 lines. Some layout values are touched twice. |
| B. Finished look in every slice | Each slice delivers its part of the screen with its final look. | No rework. But the look criteria cover several states at once (AC27, AC30, AC31), so they can only be proven at the end anyway, and the first slice gets too big. |
| C. The whole app in one slice | One PR with everything. | Lowest fixed cost. It would be about 5000 lines, so a setup problem, a keyboard bug and a colour error would all land in the same PR. |

**Choice: A.** `relay-pilot-android` holds only a README, so the project, the emulator setup and the path to the real server are the biggest unknowns. They come first, with little behaviour on top.

**Effect on slices:**
- All four slices change `relay-pilot-android` and run one after another.
- `relay-pilot-backend` has no slice, because the spec says it doesn't change (R1, AC1).
- S1 to S3 already take placement and colours from the design, with all colours and text styles in one file. S4 sets the exact values and proves them.
- Until S3, a failed load only shows the plain text 'Can't reach the server'. Users never see this, because the branch merges after S4.
- The README's test command and `ci/test.sh` arrive in S1 (AC40). Every later slice must keep both passing and add its tests to them.

**Design:** the app follows `To-do app design web- iOS and Android (1).html`. Its boards 'Android: list', 'Android: no tasks', 'Android: title refused', 'Android: server down' and 'iPhone: app icon' can all be read. It has no loading state, no focused field and no landscape; the spec covers those. Where they differ, the spec wins: the app doesn't check the title length itself, and the message disappears on an edit.

**App design:**
- One screen in Kotlin and Compose, one `ViewModel`, one small HTTP client. The `ViewModel` loads once when it is created and holds the list, the typed text and the message, so turning the phone neither loses nor reloads anything (AC10, AC11). The typed text is not saved beyond that: if Android has ended the app, opening it is a new launch.
- The part below the field has four states: loading, loaded, empty, server down. The message under the field is separate, because both can show at once.
- The client has three results: success, refused with the server's text, can't reach the server. Everything unexpected becomes the third (R18).
- The 10 seconds are a limit on the whole request, not on each read (AC26). The client must not resend a `POST` by itself and should not reuse connections, because a reused one can fail after a server restart.
- A task saved while the list isn't loaded cancels any running load and starts a new one (R17).
- During a save the field is read-only, not disabled. A disabled field loses focus and closes the keyboard, which would work against AC34.
- The message is cleared only when the text really changes, not when the cursor moves or the phone turns.
- The server address is a Gradle build setting. HTTP is allowed through a network security configuration file.
- The standard Material field draws an error outline 1 wide without focus. AC31 needs 2, so the outline is set explicitly.
- The iPhone icon's tick is too wide if the icon is mapped to Android's full 108: it reaches 38 from the centre, and only 33 is safe. Mapped to the visible 72 it reaches about 26, so AC37 holds and the proportions stay the same.

**Test design:**
- A device test can't start or stop a server on the computer. A small helper in the Android repo's test tooling does this: for each test it starts a fresh server process built from `relay-pilot-backend`, on a port other than 8090 (AC39). Go is the suggestion, because the server needs it anyway.
- For AC8, AC10, AC11, AC15, AC16 and AC24 to AC26 the helper can put a stand-in or a counting proxy on the same port. All other criteria use the real server. The app needs no test switch.
- The backend folder is a parameter of the test command, with `../relay-pilot-backend` as the default and a clear error when it is missing. The server is built outside that folder, so the backend repo stays untouched.
- The default build is tested in a short separate run (AC2, AC3): `adb reverse` maps the emulator's port 8090 to the test server's port, so a server already running on the computer's port 8090 is not touched. The smoke checklist covers the plain `tcp:8090 tcp:8090` case.
- Every test with a screen saves a picture named after its AC and the Android version. Test names carry their AC number.

**Possible clash: AC1 and the delivery's own files**
- AC1 says no commit for #30 is in `relay-pilot-backend`. The specs and plans of earlier deliveries are stored in that repo under `specs/`.
- If this delivery's spec and plan are committed there too, AC1 fails as written, although no code changed. They should go only to `relay-pilot-android`, or QA must read AC1 as 'no code change'. No slice can solve this.

**Risks:**
- **Build machine:** it needs a JDK, the Android SDK, Go 1.27.5 and stable emulator images for API 29 and the newest version. Nothing in the repos shows that these are installed. Check this before S1 starts.
- **Newest Android version:** recent versions have become stricter about unencrypted HTTP and about connections between apps over localhost, and may need an extra permission. This was not checked against the documentation. S1 must prove AC3 on both versions before anything is built on it.
- **CI doesn't run emulator tests:** `ci/test.sh` runs unit tests only (R27), so a broken emulator test doesn't fail a PR. Run the README's command for every slice where an emulator is available; otherwise these criteria are first proven in QA.
- **Keyboard and screen edges:** Android 10 and the newest version handle them differently. Prove AC34 on both early in S2.
- **Announcement (AC36):** a test can check that the message is marked to be announced and the event is sent, but not what is spoken. QA should listen once with TalkBack, if the emulator image has it.
- **AC38** is about the QA report. S4 delivers the runs and pictures for both versions; only QA can confirm it.

## Slices

### S1: See the tasks from the server when the Android app opens
- ACs: AC1, AC2, AC3, AC4, AC5, AC6, AC7, AC10, AC39, AC40
- Repo: mamreezaa/relay-pilot-android
- Design: To-do app design web- iOS and Android (1).html
- Depends on: none
- Why here: walking skeleton for a new app, and risk. The project, the server address, unencrypted HTTP on both Android versions, the server copy per test and `ci/test.sh` are the unknowns everything else rests on.
- Size: L (~1500 lines: Gradle project and wrapper, build setting, HTTP client, view model, read-only list, test helper with counting proxy, picture capture, unit and emulator tests, `ci/test.sh`, README; generated wrapper files not counted)

### S2: Add a task on Android and see why a title is refused
- ACs: AC8, AC9, AC11, AC12, AC13, AC14, AC15, AC16, AC17, AC18, AC34, AC41
- Repo: mamreezaa/relay-pilot-android
- Design: To-do app design web- iOS and Android (1).html
- Depends on: S1
- Why here: dependency and value. It needs S1's list, client and test helper, and adding a task is the second half of the goal. The spinner and the empty text are here because AC8 and AC9 place them below the field. AC34 is here because scrolling to the new row belongs to adding, and the keyboard is a risk to settle early.
- Size: L (~1300 lines: field, Add and Done key, save rules, message under the field, spinner and empty text, scrolling with the keyboard, stand-in with delayed answers, unit and emulator tests)

### S3: Recover on Android when the server can't be reached
- ACs: AC19, AC20, AC21, AC22, AC23, AC24, AC25, AC26
- Repo: mamreezaa/relay-pilot-android
- Design: To-do app design web- iOS and Android (1).html
- Depends on: S1, S2
- Why here: dependency. It covers failures of both loading (S1) and adding (S2), and AC19 and AC22 to AC24 need the field. It comes before the look, because the server-down screen must exist before its sizes and colours can be checked.
- Size: M (~900 lines: server-down screen, Try again, load after an add, time limit and error mapping, stand-in answers for errors and silence, unit and emulator tests)

### S4: Use the Android app in its final design, with large text, a screen reader and its own icon
- ACs: AC27, AC28, AC29, AC30, AC31, AC32, AC33, AC35, AC36, AC37, AC38
- Repo: mamreezaa/relay-pilot-android
- Design: To-do app design web- iOS and Android (1).html
- Depends on: S1, S2, S3
- Why here: dependency. AC27, AC30 and AC31 check every state, so the list, the refused title and the server-down screen must exist. AC38 closes the delivery, because it needs all tests and pictures on both Android versions.
- Size: L (~1200 lines: exact sizes and colours, Inter files and licence, field outline states, text scaling, screen reader names and announcement, app name and icon, test run on both versions with collected pictures, emulator tests, README; font files not counted)
