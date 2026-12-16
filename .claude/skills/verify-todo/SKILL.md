---
name: verify-todo
description: Drive the real TODO app (React frontend on vite + Spring Boot backend with in-memory H2) in a headless browser to prove a change works the way a user sees it. Use after changing anything under frontend/ or backend/, or when asked to run the app, take screenshots, or confirm add, complete, edit, delete, filter, or stale-tab conflict behaviour end to end.
---

# Verify the TODO app

Surface: a browser UI (`frontend/`, React + TanStack Router) calling `/api/todos` on the backend (`backend/`). Tests prove the code; this skill proves the running app. It runs a second instance on its own ports, so a dev server on 8080/5173 stays untouched.

Read `features/README.md` first, then the feature file that matches the change. Behaviour comes from `specs/todo/requirements.md`; the map lists what the running app does today, which can lag the spec while a change is in flight.

## Launch

```sh
.claude/skills/verify-todo/scripts/launch.sh
```

It builds the boot jar, starts the backend on `28180` (empty in-memory H2: no migrations to wait for, and every run starts with zero todos), then starts vite on `15173` with `/api` proxied to the backend. It prints `READY frontend=… backend=…` only once `GET /api/todos` answers 200 through the frontend proxy. The first run takes 20-60 s. It refuses to start when a pid file exists or a port is owned by someone else. Override ports with `VERIFY_BACKEND_PORT` / `VERIFY_FRONTEND_PORT`.

Vite is started with `--bypass-lock` because vite otherwise refuses a second dev server for the same project. That is also why this skill can run beside the user's own `npm run dev`.

## Doctor

```sh
.claude/skills/verify-todo/scripts/doctor.sh
```

Read-only. Exit 0 means both processes are the ones this run started, each owns its port, the proxy path answers, and `$PYTHON` can import Playwright. Run it first whenever anything looks off. If it says Playwright is missing, install it (`pip install playwright && playwright install chromium`) or point `PYTHON` at an interpreter that has it, for example `PYTHON=$HOME/.pyenv/versions/3.11.6/bin/python` on the author's machine.

## Drive

```sh
.claude/skills/verify-todo/scripts/drive.sh <journey>
```

Journeys: `add-list`, `complete-edit-delete`, `stale-tab-conflict`, `done-title-lock`. Each launches headless Chromium, performs the user actions through ARIA roles and accessible names, asserts the visible result, then asserts the same fact through `GET /api/todos` as a second view. Exit 0 means every assertion held; any failure writes `failure.png` and prints the error.

Journeys create their own uniquely named todos, so they run in any order on one instance. Ids are not reset between journeys; do not assert on ids.

Stable handles (copied from `frontend/src/routes/index.tsx`):

- textbox `新しいTODOのタイトル` and button `追加` (exact) add a todo.
- checkbox `「<title>」を完了にする` / `「<title>」を未完了に戻す` toggles status.
- buttons `編集` and `削除` per row. Edit mode: textbox `タイトルを編集`, buttons `保存` and `キャンセル`.
- navigation `表示の絞り込み` with links `すべて`, `未完了`, `完了` (use `exact=True`: `未完了` contains `完了`).
- `role=alert` carries conflict and server errors; `.field-error` carries the client-side title error.

To check something no journey covers, write a short Playwright script the same way and add it to `drive.py` and the feature file. Do not use coordinates or tab order.

## Evidence

Everything lands in `build/verify-todo/evidence/<journey>/` (`build/` is git-ignored): `steps.log` (each action and the state observed), `<name>.png`, `<name>.aria.txt`, and `api-<name>.json` (the stored todos at that moment). Backend and frontend logs are copied to `build/verify-todo/evidence/` at cleanup.

Proof standards:

- Exercise the real path: click and type in the browser. Use the API only for the second view and for fixtures that the UI cannot build (a second stale tab is built with a second browser page, not an API call).
- Capture the action and the resulting state, not only the final screen. `steps.log` plus the three artifacts do that.
- Check the side effect (stored `status`, `version`, `title`) next to what is visible. The journeys do both.
- No mocks. The database is a real in-memory H2 behind the real backend.
- Report an unreachable path with the command tried and the unmet precondition. Do not call it verified through another path.

## Cleanup

```sh
.claude/skills/verify-todo/scripts/cleanup.sh
```

Stops only the pids `launch.sh` recorded, never by process name, and deletes the state dir. Evidence survives. Run it after a failed attempt too. In-memory H2 means stopping the backend discards all data; there is nothing else to restore.

## Isolation

Two verification runs cannot share the default ports or the `build/verify-todo/state` dir; `launch.sh` refuses the second one. For a parallel run set distinct `VERIFY_BACKEND_PORT`, `VERIFY_FRONTEND_PORT`, and `VERIFY_STATE`. Never drive an instance this run did not start.

## Maintenance

Keep the map honest with `/pstack:maintain-verification-skill`.
