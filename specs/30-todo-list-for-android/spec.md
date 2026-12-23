# Spec: To-do list for Android (#30)

## Intent
The to-do list works on the web and on the iPhone, but people with an Android phone can't use it. This delivery adds a small native Android app: a person opens it, sees the tasks on their to-do server and adds one. The app is built from scratch in `relay-pilot-android` and uses the existing server in `relay-pilot-backend`, which doesn't change. The work is done when the QA report shows every criterion passed, with an emulator picture for each one that has a screen, and the QA owner approves it. (source: `prd.md` Problem, Goal, Success measure)

## Design
- Files: To-do app design web- iOS and Android (1).html
- Claude artifact: https://claude.ai/artifact/7iUZCWuKoQ67wizassdQYc

## Requirements
In the sources, "design" means the file named above and "decision" means an entry in the delivery's list of decisions. Sizes are in dp, text sizes in sp.

**App and server**
- **R1:** A new native app in Kotlin with Jetpack Compose, in `relay-pilot-android`, runs on Android 10 (API 29) and newer. `relay-pilot-backend` is only read and doesn't change. (source: `prd.md` Requirement 1; answer on the API contract; `relay-pilot-android/README.md`)
- **R2:** The server address is a build setting, `http://localhost:8090` by default. A test version is built with another localhost or loopback address, and the app has no settings screen for it. The emulator reaches the computer's server through `adb reverse`. (source: `prd.md` Requirement 7; answer on reaching the server; `relay-pilot-backend/server.go`)
- **R3:** The app allows unencrypted HTTP to the configured server address. (source: decision from PRD)

**List**
- **R4:** At launch the app loads `GET /todos` and shows every task in the server's order, oldest first, one row per task with its title. (source: `prd.md` Requirement 2; `relay-pilot-backend/server.go`)
- **R5:** An open task has an empty circle. A done task has a tick and its title is struck through. (source: `prd.md` Requirement 2; design "Android: list")
- **R6:** Rows are read-only, and a task in a group is a normal row without its group's name. (source: `prd.md` Out of scope; decision from PRD)
- **R7:** While the tasks load, a small spinner shows where the list will be. (source: answer on the loading state)
- **R8:** Once the server has answered that there are no tasks, the app shows "Nothing to do. Add your first task." (source: `prd.md` Requirement 3; answer on the loading state; design "Android: no tasks")
- **R9:** The app loads the tasks only at launch, after Try again, and in the case of R17. Turning the phone keeps the list, the typed text and any message, without loading again. (source: decisions from PRD)

**Add**
- **R10:** A single-line field with the placeholder "New task" and an always enabled **Add** button send `POST /todos`. After the `201`, the returned task shows at the end of the list and the field is empty. The keyboard's Done key does the same as Add. (source: `prd.md` Requirement 4; design; decisions from `relay-pilot-backend/server.go` and `relay-pilot-backend/specs/8-todo-api-and-ios-app/spec.md`)
- **R11:** Spaces around the title are removed. An empty title does nothing. (source: `prd.md` Requirement 4)
- **R12:** A new task shows only after the server has saved it. While it is being saved, another tap on Add does nothing. (source: `prd.md` Requirement 4; decision from PRD)
- **R13:** When the server refuses a title (`400` with an `error` text), that text shows unchanged under the field, the typed text stays and the list is unchanged. The app doesn't check the length itself. (source: `prd.md` Requirement 5; design "Android: title refused"; decision from PRD)
- **R14:** The message under the field disappears when the text is edited or after the next successful Add. (source: decision from `relay-pilot-backend/specs/8-todo-api-and-ios-app/spec.md`)

**Server down**
- **R15:** When the tasks can't be loaded, a crossed-out cloud, "Can't reach the server" and a **Try again** button show in place of the list. The field and Add stay usable. Try again shows the spinner and loads the tasks again. (source: `prd.md` Requirement 6; design "Android: server down"; decision from PRD)
- **R16:** When adding fails because the server can't be reached, "Can't reach the server" shows under the field. The text and the list stay, and there is no Try again button for this case. (source: `prd.md` Requirement 6; decision from PRD)
- **R17:** If a task is saved while the list isn't loaded, the app then loads the whole list. If that load fails, the server-down screen shows and the field is empty. (source: decision from PRD)
- **R18:** Every failure other than a refused title counts as "Can't reach the server": no connection, no answer within 10 seconds, any other error status, or an answer that can't be read. (source: decisions from PRD and `relay-pilot-backend/server.go`)

**Look**
- **R19:** All states keep the title "To-do", the field and Add at the top, with the design's sizes. (source: design, the four Android boards; decisions from PRD)
- **R20:** The app has one look with the design's colours and no separate dark theme. (source: design; decisions from PRD and `relay-pilot-backend/specs/17-edit-tasks-and-groups/spec.md`)
- **R21:** All text uses the Inter font, packed into the app in the weights 400, 500, 600 and 700 with its licence file. (source: `prd.md` Design; decisions from PRD and `relay-pilot-backend/specs/17-edit-tasks-and-groups/spec.md`)
- **R22:** Long titles wrap in the list and are never cut off. Only the list scrolls, and after an add it scrolls to the new row, also with the keyboard open. (source: design; decisions from PRD)
- **R23:** Text grows with the phone's text size setting. Screen readers hear "Done" or "Open" for a circle, "New task" for the field, and the message under the field when it appears. (source: design; decisions from `relay-pilot-backend/specs/17-edit-tasks-and-groups/spec.md` and PRD)
- **R24:** On the home screen the app is called "To-do" and has the iPhone app's icon, a white tick on #2F5BEA, fitted to Android's icon shapes. (source: answer on the icon; design "iPhone: app icon"; decision from PRD)

**Proof and scope**
- **R25:** Every criterion passes on phone-sized emulators with Android 10 and with the newest stable Android version, with a picture for each criterion that has a screen. (source: `prd.md` Success measure and Out of scope; answer on emulator versions)
- **R26:** Test data comes from a separate copy of the real to-do server with its own empty data, filled through its API before each test. (source: answer on test data)
- **R27:** `ci/test.sh` runs only the unit tests. The emulator tests run during QA with a command from the README, which also gives the `adb reverse` step. (source: decision from `relay-pilot-backend/specs/8-todo-api-and-ios-app/spec.md`; answer on reaching the server)
- **R28:** Out of scope: completing, editing and deleting tasks, groups, search, the share of tasks done, Google Play, tablets, real phones, notifications and offline use. (source: `prd.md` Out of scope)

## Acceptance criteria
Sizes are checked at the default text size, each within 1 dp of the stated value.

**App and server**
- **AC1 (R1):** The app builds from `relay-pilot-android` with API 29 as its lowest version, and starts on Android 10. The backend repo has no changes.
  - Example: the built app's manifest has `minSdkVersion` 29, the app opens on an Android 10 emulator, and no commit for #30 is in `relay-pilot-backend`.
- **AC2 (R2):** Without a setting the app uses `http://localhost:8090`. A test version uses the address it was built with.
  - Example: after `adb reverse tcp:8090 tcp:8090`, the default build shows "Buy milk" from the server on port 8090. A build with `http://localhost:9000`, with port 9000 forwarded, shows "Call mum" from the server on port 9000.
- **AC3 (R3):** Unencrypted HTTP to the configured address works on both Android versions.
  - Example: with "Buy milk" on `http://localhost:8090`, the app shows "Buy milk" and not "Can't reach the server", on Android 10 and on the newest version.

**List**
- **AC4 (R4):** At launch all tasks show, oldest first, one row each.
  - Example: "Buy milk", "Call mum" and "Eggs" are added to the server in that order. The app shows exactly these three rows from top to bottom.
- **AC5 (R5):** Open and done tasks look different.
  - Example: "Buy milk" is open and "Call mum" is done. "Buy milk" has an empty circle and plain text. "Call mum" has a white tick in a blue circle, and its title is struck through.
- **AC6 (R6):** A task in a group is a normal row at its place in the server's order.
  - Example: "Buy milk" has no group, then "Eggs" is added in the group "Groceries". The rows are "Buy milk" and "Eggs", and the word "Groceries" shows nowhere.
- **AC7 (R6):** Tapping a row does nothing.
  - Example: tap the circle and then the title of the open task "Buy milk". The row stays the same, and `GET /todos` still returns it with `"done":false`.
- **AC8 (R7):** The spinner shows until the server answers, without the empty text.
  - Example: the server answers `GET /todos` with `[]` after 3 seconds. During the wait a spinner shows below the field and "Nothing to do. Add your first task." doesn't. After the answer the text shows and the spinner is gone.
- **AC9 (R8):** An empty list shows its text.
  - Example: the server has no tasks. The app shows exactly "Nothing to do. Add your first task." in the middle of the space below the field, and no rows.
- **AC10 (R9):** The app doesn't load again by itself.
  - Example: the app shows "Buy milk". "Eggs" is added through the API and 30 seconds pass: the app still shows only "Buy milk", and the server has received one `GET /todos`.
- **AC11 (R9):** Turning the phone keeps everything on screen.
  - Example: "Buy milk" is listed, the field holds 201 x "a" and the refused message shows. After turning the phone to landscape and back, all three are still there, and the server has received one `GET /todos`.

**Add**
- **AC12 (R10):** An added task shows as the last row, is on the server, and the field is empty again.
  - Example: with "Buy milk" listed, type "Oat milk" and tap Add. The rows are "Buy milk", "Oat milk" (empty circle), the field shows the placeholder "New task", and `GET /todos` returns both in this order.
- **AC13 (R10):** The keyboard's Done key adds the task.
  - Example: type "Oat milk" and press Done on the keyboard. "Oat milk" is the last row and the field is empty.
- **AC14 (R11):** Spaces around the title are removed.
  - Example: type "  Oat milk  " and tap Add. The app sends `{"title":"Oat milk"}` and the new row is "Oat milk".
- **AC15 (R11):** An empty title or only spaces does nothing, while Add stays enabled.
  - Example: tap Add with an empty field, then with three spaces. No request is sent, no message shows and the list is unchanged.
- **AC16 (R12):** The task shows only after it is saved, and repeated taps add it once.
  - Example: the server answers `POST /todos` after 3 seconds. Type "Oat milk" and tap Add three times: no "Oat milk" row shows during the wait. Then exactly one shows, and the server has received one `POST /todos`.
- **AC17 (R13):** A refused title shows the server's message under the field, and the text stays.
  - Example: with "Buy milk" listed, type 201 x "a" and tap Add. The app sends the title, "title must be 1-200 characters" shows under the field, the field still holds 201 x "a", and "Buy milk" is the only row.
- **AC18 (R14):** The message disappears on an edit.
  - Example: after the refusal of 201 x "a", delete one character. The message is gone. Tap Add: the title with 200 x "a" is the last row and no message shows.

**Server down**
- **AC19 (R15):** If the tasks can't be loaded, the server-down screen shows, with the field and Add still usable.
  - Example: stop the server and open the app. A crossed-out cloud, "Can't reach the server" and "Try again" show below the field, with no rows. "Oat milk" can be typed into the field.
- **AC20 (R15):** Try again loads the tasks.
  - Example: from the server-down screen, start the server, add "Buy milk" and "Call mum" through its API and tap Try again. A spinner takes the place of the message until the server answers, and then both tasks show.
- **AC21 (R15):** Try again with the server still stopped shows the server-down screen again.
  - Example: the server is stopped. Tap Try again: "Can't reach the server" and "Try again" show again, and the button can be tapped once more.
- **AC22 (R16):** If adding can't reach the server, the message shows under the field and nothing is lost.
  - Example: load "Buy milk", stop the server, type "Oat milk" and tap Add. "Can't reach the server" shows under the field, "Oat milk" is still in the field, "Buy milk" is still listed, and there is no "Try again" button.
- **AC23 (R17):** A task added from the server-down screen brings up the real list.
  - Example: the server-down screen shows. Start the server and add "Buy milk" through its API. Type "Oat milk" in the app and tap Add, without Try again: the rows are "Buy milk", "Oat milk" and the field is empty.
- **AC24 (R17):** If the load after such an add fails, the server-down screen shows and the field is empty.
  - Example: from the server-down screen, the server answers `POST /todos` for "Oat milk" with `201` and the following `GET /todos` with `500`. The field is empty, and "Can't reach the server" and "Try again" show below it.
- **AC25 (R18):** Other error statuses and unreadable answers count as "Can't reach the server", for loading and for adding.
  - Example: `GET /todos` answered with `500`, with `403 {"error":"forbidden"}` or with `200` and the body `not json` each shows the server-down screen. `POST /todos` answered with `500` or with `400` and the body `not json` each shows "Can't reach the server" under the field.
- **AC26 (R18):** No answer within 10 seconds counts as "Can't reach the server".
  - Example: the server accepts `GET /todos` and never answers. The spinner still shows after 8 seconds, and the server-down screen shows at the latest 12 seconds after launch.

**Look**
- **AC27 (R19):** The top of the screen has the stated sizes in every state.
  - Example: "To-do" is 32 and bold (700), 16 from the left edge. The field is 56 high with 12 corners, a 1 wide outline and 16 text. Add is 8 to its right, 48 high with fully round ends and 15 semibold (600) text, and ends 16 from the right edge.
- **AC28 (R19):** The list is one card with the stated sizes.
  - Example: "Buy milk", "Call mum" and "Eggs" are in one card with 16 corners, 16 from both screen edges and 16 below the field. Each row is at least 56 high, with a 24 wide circle, a gap of 16 and a 16 title. A 1 high line separates the rows, with none above the first.
- **AC29 (R19):** The server-down content has the stated sizes and order.
  - Example: from top to bottom, centred: a 40 wide cloud in #5F5F66, "Can't reach the server" in 16 #1A1A1A, and "Try again", 48 high with fully round ends, a 1 wide #2F5BEA outline, no fill and 15 semibold #2F5BEA text.
- **AC30 (R20):** The colours match, also when the phone is in dark mode.
  - Example: the background is #F2F2F5, the card and the field are white, and the lines are #E8E8EC. Add and the done circle are #2F5BEA, Add's text is white and the open circle is #8A8A90. An open title is #1A1A1A, a done title #6B6B70 and the placeholder #76766F. With the phone's dark theme on, all of these are the same.
- **AC31 (R20):** The field's outline shows its state.
  - Example: without focus the outline is 1 wide #8A8A90, and while typing 2 wide #2F5BEA. While "title must be 1-200 characters" or "Can't reach the server" shows under the field, it is 2 wide #B3261E, also with focus, and the message is 13 #B3261E.
- **AC32 (R21):** Inter comes from the app itself.
  - Example: the installed app holds Inter in the weights 400, 500, 600 and 700, and the repo has the font's licence file next to them. On an emulator without internet access, "To-do" and "Buy milk" show in Inter.
- **AC33 (R22):** A long title wraps in the list and stays on one line in the field.
  - Example: a task with a title of 200 characters shows completely over several lines, without "…". The same text typed in the field stays on one line, and the field stays 56 high.
- **AC34 (R22):** Only the list scrolls, and a new task is scrolled into view.
  - Example: with 30 tasks, scroll the list: "To-do", the field and Add stay in place. Type "Oat milk" and tap Add with the keyboard open: the row "Oat milk" is visible above the keyboard.
- **AC35 (R23):** Text follows the phone's text size.
  - Example: with the largest font size in Android 10's settings, "Buy milk" is taller than at the default size, no text is cut off, and Add can still be tapped.
- **AC36 (R23):** Screen readers get the stated names, and the message is announced.
  - Example: with "Buy milk" open and "Call mum" done, the circles are described as "Open" and "Done" and the field as "New task". When "title must be 1-200 characters" appears, it is announced without moving the focus to it.
- **AC37 (R24):** The home screen shows the name and the icon, and no icon shape cuts the tick.
  - Example: the app list shows "To-do" with a white tick on #2F5BEA. With the round icon shape the whole tick is visible: it lies inside the middle circle of 66 of the 108 wide icon.

**Proof and scope**
- **AC38 (R25):** The QA report covers both Android versions.
  - Example: for AC12 the report shows a pass and a picture from the Android 10 emulator, and a pass and a picture from the emulator with the newest stable version. The report names that version.
- **AC39 (R26):** Each emulator test starts from its own data on a separate copy of the server.
  - Example: the test for AC5 starts with an empty server on another port than 8090, adds "Buy milk" and "Call mum" and completes "Call mum" through the API. A task on the server on port 8090 never shows in the test.
- **AC40 (R27):** `ci/test.sh` passes without an emulator, and the README's command runs the emulator tests.
  - Example: with no emulator running, `ci/test.sh` runs the unit tests and exits with code 0. With an emulator running, the README's steps, including `adb reverse`, run the emulator tests and they pass.
- **AC41 (R28):** The app has no out-of-scope controls.
  - Example: with "Buy milk" and the done task "Call mum" listed, the only controls are the field and Add. A swipe or a long press on a row reveals nothing, and no text such as "1 of 2 tasks done" shows.

## Assumptions

**Open points and conflicts**
- No question is left without an answer. The three design questions were answered with an upload, and all four Android boards and the board "iPhone: app icon" can be read in it.
- **Design and PRD, title length:** the design's prototype checks the 200 characters itself. The PRD says the server refuses the title, so the app sends it and shows the server's message.
- **Design and decisions, message under the field:** in the prototype the message stays while the text is edited. The decision is followed: it disappears on an edit.
- **Restarted server:** the PRD's example says "the tasks show" after a restart, but the server keeps tasks in memory only. As answered, the test adds the tasks again before Try again (AC20).
- **States the real server can't produce:** the answer asks for a copy of the real server. It can't answer slowly, with `500` or with unreadable text, and it doesn't count requests. The criteria that need this (AC8, AC10, AC11, AC15, AC16, AC24, AC25, AC26) may use a small stand-in server or a counting proxy in the test code. All others use the real server.
- **Backend repo:** it is in the delivery to read only, so there is no backend work and no merge order.

**Behaviour chosen here**
- If an add gets no answer in time, the server may still have saved the task. Tapping Add again can then create it twice. The server has no way to prevent this and doesn't change, so it is accepted.
- While a task is being saved, the text in the field can't be changed, like the iPhone app's edit field during a save. So no text is lost when the field empties.
- The field and Add also work while the spinner shows. A task saved then follows R17, and the result of the earlier load is ignored.
- On the server-down screen, a refused title or a failed add shows its message under the field, and the server-down content stays below it. Both can say "Can't reach the server" at the same time.
- Try again doesn't change the typed text or a message under the field.
- Coming back from the background doesn't load again. If Android has ended the app in the meantime, opening it is a new launch.
- An answer of `400` without a readable `error` text counts as "Can't reach the server".
- The spinner is #2F5BEA, because the design has no loading state.
- The clock and icons in the phone's status bar stay dark in the phone's dark mode too, because the app's background is always light.
- In landscape or with very large text, content that doesn't fit below the field can be scrolled.

**Build and proof**
- "Newest stable Android version" means the newest one with a stable emulator image when QA starts.
- The look is proven by the stated values, and QA compares the pictures with the design by eye. There is no pixel-by-pixel comparison.
- Repo and build criteria (AC1, AC32 in part, AC39, AC40) are checked from the repo, the built app and the logs. They have no picture where there is no screen.
- Test names carry their AC number, like in the other repos.
- The builder chooses the package name, the libraries, the file layout, the name of the build setting and the README's exact commands.
- `relay-pilot-backend` has no workflow file next to its `ci/test.sh`, so none is asked for here.

## Smoke checklist
"The server" is `go run .` in `relay-pilot-backend`; restarting it empties it. "Open the app" means a new start: swipe it away from the recent apps first. The default build is installed.

- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090`, `curl -d '{"title":"Buy milk"}' localhost:8090/todos`, `curl -d '{"title":"Call mum"}' localhost:8090/todos` and `curl -X POST localhost:8090/todos/2/complete`, then open the app. "Buy milk" shows with an empty circle, and below it "Call mum" with a tick, struck through.
- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090` and open the app. "Nothing to do. Add your first task." shows and there are no rows.
- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090`, open the app, type "  Oat milk  " and tap Add. "Oat milk" is the last row, the field is empty, and `curl localhost:8090/todos` shows `"title":"Oat milk"`.
- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090`, open the app, type three spaces and tap Add. Nothing changes, no message shows, and `curl localhost:8090/todos` prints `[]`.
- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090`, open the app, put 201 letters in the field, tap Add, and then delete one letter. After Add, "title must be 1-200 characters" shows in red under the field and the text is still there; after the deletion the message is gone.
- [ ] Android: stop the server and open the app; then start the server, run `adb reverse tcp:8090 tcp:8090` and `curl -d '{"title":"Buy milk"}' localhost:8090/todos`, and tap Try again. First "Can't reach the server" shows with a crossed-out cloud and Try again, and after the tap "Buy milk" shows.
- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090` and `curl -d '{"title":"Buy milk"}' localhost:8090/todos`, open the app, stop the server, type "Oat milk" and tap Add. "Can't reach the server" shows in red under the field, "Oat milk" is still in the field and "Buy milk" is still listed.
- [ ] Android: stop the server and open the app; then start the server, run `adb reverse tcp:8090 tcp:8090` and `curl -d '{"title":"Buy milk"}' localhost:8090/todos`, type "Oat milk" in the app and tap Add. "Buy milk" and "Oat milk" show in this order and the server-down message is gone.
- [ ] Android: restart the server, run `adb reverse tcp:8090 tcp:8090` and `curl -d '{"title":"Buy milk"}' localhost:8090/todos`, open the app, type "Eggs" without adding it, and turn the emulator to landscape. "Buy milk" is still listed and "Eggs" is still in the field.
- [ ] Android: open the list of all apps on the phone. The app is called "To-do" and its icon is a complete white tick on blue.
