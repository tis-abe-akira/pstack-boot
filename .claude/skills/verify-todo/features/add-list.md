# Add and list

A user types a title, adds it, and sees it in the list as open. Titles are trimmed. A blank or over-long title cannot be added.

## Sub-features

- `add-trim` saves the title without surrounding spaces, status open, version 0.
- `add-invalid-client` disables `追加` and shows a field error for a title over 100 characters.
- `add-invalid-server` answers a blank title with 400 `TODO_TITLE_INVALID` when sent to the API directly.
- `list-empty` shows `表示するTODOはありません。` on an empty instance.

## How to get to it (user POV)

- Open `http://127.0.0.1:15173/`. The heading `TODO` and the textbox `新しいTODOのタイトル` are the only entry point.

## Driving it with drive.sh

Preconditions:

- `doctor.sh` exits 0.

- **Add.** Run `drive.sh add-list`. It fills `新しいTODOのタイトル` with `   牛乳を買う <run id>  ` and clicks `追加`. A list item whose title is `牛乳を買う <run id>` (no spaces) appears.
- **Second view.** The journey reads `GET /api/todos` and requires `status: OPEN`, `version: 0` for that title. Artifacts: `added.png`, `added.aria.txt`, `api-added.json`.
- **Invalid title.** The journey fills 101 `あ`. `追加` is disabled and `.field-error` is visible. It then POSTs `{"title":"   "}` and requires 400 with code `TODO_TITLE_INVALID`. Artifacts: `invalid-title.*`.
- **Empty list.** Only on a fresh instance (before any journey ran): open the page and read `表示するTODOはありません。`. Not asserted by the journey, because journeys share an instance.

## Gotchas

- The title is trimmed by both client and server; assert the rendered title, not the typed one.
- A blank title never reaches the server from the UI, so server-side `TODO_TITLE_INVALID` is only reachable through the API.
- The empty state is only visible before the first todo exists on the instance. Relaunch to see it again.
