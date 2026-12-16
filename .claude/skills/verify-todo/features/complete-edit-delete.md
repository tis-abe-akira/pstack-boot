# Complete, filter, edit, delete

A user marks a todo done and open again, narrows the list with filters, renames a todo, and deletes it.

## Sub-features

- `status-toggle` completes a todo and restores it to open.
- `filter` shows done todos under `完了`, open ones under `未完了`, all under `すべて`.
- `edit-title` renames an open todo.
- `delete` removes a todo for good.

## How to get to it (user POV)

- Checkbox `「<title>」を完了にする` (or `を未完了に戻す` once done) on a row.
- Navigation `表示の絞り込み`, links `すべて`, `未完了`, `完了`; the URL gains `?filter=open|done|all`.
- Button `編集` on a row, then textbox `タイトルを編集`, `保存` or `キャンセル` (or Escape).
- Button `削除` on a row.

## Driving it with drive.sh

Preconditions:

- `doctor.sh` exits 0. The journey adds its own todo `ced <run id>`.

- **Complete.** Run `drive.sh complete-edit-delete`. It clicks the checkbox `「ced …」を完了にする`. The same checkbox is now named `…を未完了に戻す` and checked. API shows `status: DONE`, `version: 1`.
- **Filters.** It clicks `完了` (URL contains `filter=done`, row visible), then `未完了` (row gone), then `すべて`.
- **Restore.** It clicks `…を未完了に戻す`; the box is unchecked and the version is 2.
- **Edit.** It clicks `編集`, fills `タイトルを編集` with the old title plus ` (edited)`, clicks `保存`. The row shows the new title; API shows `version: 3`. Artifacts: `edited.*`.
- **Delete.** It clicks `削除`. The row is gone and `GET /api/todos` no longer lists it. A second `DELETE /api/todos/<id>?version=3` returns 404 `TODO_NOT_FOUND`. Artifacts: `deleted.*`.

## Gotchas

- Checkboxes are controlled. Use `click()`, not `check()`; the box flips only after the server responds.
- `未完了` contains `完了`. Use `exact=True` for filter links.
- Saving an unchanged title closes the editor without a request, so the version does not move.
- A done todo's `編集` is disabled (TODO-R15). The journey renames only after restoring to open. See [Done title lock](./done-title-lock.md).
- Each accepted change adds 1 to the version; delete adds 0. Count them when asserting versions.
