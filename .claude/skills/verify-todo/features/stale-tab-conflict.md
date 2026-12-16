# Stale tab conflict

When two tabs show the same todo and one changes it, the other tab's next action is refused with a message, the list reloads, and a retry succeeds without losing the first tab's change.

## Sub-features

- `conflict-refused` shows `他の人がこのTODOを先に変更しました…` in a `role=alert` and changes nothing on the server.
- `conflict-reload` refreshes the stale tab to the latest title and version.
- `conflict-retry` accepts the same action on the reloaded list.

## How to get to it (user POV)

- Open the app in two browser tabs. Change a todo in one tab. Act on the same todo in the other without reloading.

## Driving it with drive.sh

Preconditions:

- `doctor.sh` exits 0. The journey adds its own todo `conflict <run id>`.

- **Two tabs.** Run `drive.sh stale-tab-conflict`. It opens the app in two pages of one browser context; both show the todo at version 0.
- **Tab A changes it.** In tab A: `編集`, fill `タイトルを編集` with `… A`, `保存`. API shows `version: 1`.
- **Tab B acts on the old version.** In tab B, click the checkbox `「conflict …」を完了にする`. A `role=alert` contains `他の人がこのTODOを先に変更しました`. The row now shows the title with ` A`. API still shows `status: OPEN`, `version: 1`. Artifacts: `conflict.*`.
- **Retry.** In tab B click `「conflict … A」を完了にする`. The box becomes checked; API shows `status: DONE`, `version: 2`, title still ending ` A`. Artifacts: `retried.*`.

## Gotchas

- Both pages must be opened before tab A changes anything, or tab B will already hold the new version and no conflict happens.
- The alert text is a user-facing Japanese string; if the copy changes, update this file and `drive.py` together.
- The conflict path is the UI face of spec rules TODO-R5 and TODO-R6. It does not prove the race inside the server (two requests at the same instant); `mise run tlc:safe` and `./gradlew :backend:check` cover that.
