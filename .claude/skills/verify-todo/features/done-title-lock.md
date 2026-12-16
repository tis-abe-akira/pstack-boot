# Done todo title lock

A done todo's title cannot be changed (spec TODO-R15). On screen its `編集` button is disabled, and an edit form left open on a todo that becomes done is closed when the list reloads. Un-completing the todo unlocks it.

## Sub-features

- `lock-button` disables `編集` on a done todo, with the tooltip `完了したTODOのタイトルは変えられません`.
- `lock-drop-form` closes an open edit form when its todo becomes done.
- `lock-server` answers a title change on a done todo (current version) with 409 `TODO_ALREADY_DONE` and changes nothing.
- `lock-unlock` enables `編集` again after `…を未完了に戻す`.
- `lock-message` shows `完了したTODOのタイトルは変えられません。先に未完了に戻してください。` when the API returns `TODO_ALREADY_DONE`. Not reachable in the browser (see Gotchas).

## How to get to it (user POV)

- Checkbox `「<title>」を完了にする`, then look at the row's `編集` button.
- Open `編集` on an open todo in one tab while another tab completes it.

## Driving it with drive.sh

Preconditions:

- `doctor.sh` exits 0. The journey adds its own todos `lock <run id>` and `other <run id>`.

- **Open the form.** Run `drive.sh done-title-lock`. In tab A it clicks `編集`; textbox `タイトルを編集` appears. Artifacts: `form-open.*`.
- **Complete elsewhere.** Tab B clicks `「lock …」を完了にする`. API shows `status: DONE`, `version: 1`.
- **Form is dropped.** Tab A still shows the form. Adding `other …` in tab A reloads the list; textbox `タイトルを編集` count is 0.
- **Button locked.** The `lock …` row's `編集` is disabled and its `title` attribute is `完了したTODOのタイトルは変えられません`. Artifacts: `locked.*`.
- **Server lock.** The journey sends `PATCH {"version":1,"title":"sneaky"}`; it requires 409 `TODO_ALREADY_DONE` and version still 1.
- **Unlock.** Tab A clicks `…を未完了に戻す`; `編集` is enabled; API shows `OPEN`, `version: 2`. Artifacts: `unlocked.*`.

## Gotchas

- The `TODO_ALREADY_DONE` message cannot be produced by real clicks: the button is disabled for a done todo, and a stale form sends an old version, which returns `TODO_VERSION_CONFLICT` first (spec TODO-R13, decision 15). It is covered by `frontend/src/routes/index.test.tsx` (`cd frontend && npx vitest run src/routes/index.test.tsx`). Do not mock the API in the browser to fake it, and do not report `lock-message` as verified by this journey.
- The form is dropped because the row's React key includes the status. It only disappears after a list reload (any successful or conflicting write reloads), not the instant another tab completes the todo.
- A disabled button does not fire a click; assert `to_be_disabled()` instead of trying to click it.
