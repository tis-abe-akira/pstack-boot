# TODO verification map

Maintained source for verifying what a user can do in the TODO app. Read this index, then the matching feature file.

## Baseline preconditions

- Instance started by `scripts/launch.sh`: frontend `http://127.0.0.1:15173`, backend `http://127.0.0.1:28180`, empty in-memory H2.
- `scripts/doctor.sh` exits 0.
- No seed data is needed. Every journey creates the todos it uses.
- Never drive an instance this run did not start.

## Driving conventions

- Run `scripts/drive.sh <journey>`. The journey name is in each feature file.
- Handles are ARIA roles and accessible names; the exact strings are in `SKILL.md` and each feature file.
- Checkboxes are controlled: the box changes only after the server answers. Use `click()`, then assert the new state. `check()` fails.
- `未完了` contains `完了`. Match filter links with `exact=True`.
- Every mutation is confirmed with a second view, `GET /api/todos`.

## Proof and skip reporting

- Each journey writes `steps.log`, a screenshot, an ARIA snapshot, and an API dump to `build/verify-todo/evidence/<journey>/`.
- Record the feature ID and entry point used with each artifact.
- Report an unreachable path with the command tried and the unmet precondition. Do not report it as verified through a different path.

## Feature entry contract

Each feature file has an H1, one paragraph of user-visible behaviour, then exactly four H2s in order: `Sub-features`, `How to get to it (user POV)`, `Driving it with drive.sh`, `Gotchas`.

## Features

- [Add and list](./add-list.md): add with trimming, empty and invalid titles, list display.
- [Complete, filter, edit, delete](./complete-edit-delete.md): status toggle, filters, title edit, delete.
- [Stale tab conflict](./stale-tab-conflict.md): a second tab acts on an old version and is told to retry.
- [Done title lock](./done-title-lock.md): a done todo's title cannot change (TODO-R15): disabled `編集`, dropped edit form, server 409.

## Not in the map yet

- Concurrent requests at the same instant (TODO-R6 under a race). That belongs to TLC and the integration tests, not a browser.
