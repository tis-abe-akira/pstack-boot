# Formal binding: Todo

`.claude/skills/formalize-spec` と `.claude/skills/implement-from-spec` は、パスやコマンドを役割の名前で呼ぶ。この表が、その役割がこのリポジトリで何を指すかを決める。役割が変わったらここを直す。

## Files

| Role | Here |
|---|---|
| memo (business rules) | `specs/todo/requirements.md` |
| safe model | `specs/tla/TodoSafe.tla`, `specs/tla/TodoSafe.cfg` |
| bug model | `specs/tla/TodoBug.tla`, `specs/tla/TodoBug.cfg` (the safe model with the version removed from the write's condition) |
| model run and numbers | `specs/tla/README.md` |
| red check script | `specs/tla/red-check.mjs` |
| TLC runner | `specs/tla/run-tlc.sh` |

## Labels (one atomic unit each)

| Label | Atomic unit in the implementation |
|---|---|
| `Pick` | none: the client decides what to ask for |
| `Read` | the client's `GET /api/todos` (`TodoMapper.findAll`); the client keeps the version it saw |
| `Check` | `TodoMapper.findById` (a SELECT without a lock), then the pure operators `Decide` and `Apply` in `TodoWritePolicy`, all inside `TodoService.update` / `TodoService.delete` |
| `Write` | one statement: `TodoMapper.updateIfVersion` (`UPDATE ... WHERE id = ? AND version = ?`) or `TodoMapper.deleteIfVersion` (`DELETE ... WHERE id = ? AND version = ?`), called once from the same `@Transactional` service method; 0 rows maps to `TodoVersionConflictException` (`TODO_VERSION_CONFLICT`) |
| `Finish` | the client reads the list again after a 409 (`frontend/`) |

The SELECT in `Check` takes no lock, so another request can commit between `Check` and `Write`. TLC tries every such order.

## Pure operators

| Operator in the model | Method in `todo.domain` |
|---|---|
| `Decide(r, q)` | `TodoWritePolicy.decide(Optional<Todo> current, long expectedVersion, TodoChange change)` for a change, and `decide(current, expectedVersion)` for a delete (no `locked`). Both return `WriteDecision` (`ACCEPT`, `NOT_FOUND`, `CONFLICT`, `LOCKED`); the service turns a rejection into `TodoNotFoundException`, `TodoVersionConflictException` or `TodoAlreadyDoneException` (`TODO_ALREADY_DONE`, 409). The order is the model's: not found, conflict, locked |
| `Apply(r, q)` | `TodoWritePolicy.apply(Todo current, TodoChange change, Instant now)` for a title or status change. A delete has no operator: `deleteIfVersion` removes the row and the version stays as it was |
| `CasMatches(r, q)` | the `WHERE` clause of the two write statements in `TodoMapper.xml` |

## Constants

| Constant | Here |
|---|---|
| `Clients` | the concurrent requests; `{c1, c2, c3}` in the `.cfg`. Nothing in the code; `TodoWriteInterleavingPropertyTest` runs 3 clients |
| `Row0` | the Todo the interleaving test inserts first (`t0`, `OPEN`, version 0) through `TodoMapper.insert` |

## Invariants and their Java checks

| Role | Here |
|---|---|
| model run in Java (random interleavings, same invariants) | `backend/src/test/java/com/example/todo/todo/domain/TodoWriteInterleavingPropertyTest.java` |
| in-memory table with the SQL's CAS semantics | `backend/src/test/java/com/example/todo/todo/mapper/InMemoryTodoMapper.java` |
| proof that the in-memory table and the SQL agree | `TodoMapperContract`, run by `TodoMapperIntegrationTest` (H2) and `InMemoryTodoMapperContractTest` |
| test seam for a race between Check and Write | `InMemoryTodoMapper.raceBeforeNextWrite`, used by `TodoServiceUnitTest` |

## Translator (pure operators to code)

This project has no translator. Pure operators are checked by unit tests and by `TodoWriteInterleavingPropertyTest`.

| Role | Here |
|---|---|
| rule table (translatable constructs) | none |
| operator list | none |
| conformance table source | none |
| conformance test | none |
| trace mapping (probe step to label, field to variable) | none |

## Gates

| Gate | Command | Green when |
|---|---|---|
| model check (safe) | `mise run tlc:safe` | no violation (TLC exit 0) |
| model check (bug) | `mise run tlc:bug` | `NoLostUpdate` violated (TLC exit 12; the task then exits 0) |
| red check | `mise run tlc:red-check` | every case prints `RED (ok)` |
| translation committed | `git diff --exit-code -- specs/tla/` after `tlc:safe` | no diff |
| build and tests | `./gradlew :backend:check` | all pass (Spotless, ArchUnit, jqwik, unit and integration tests) |
| mutation | `./gradlew :backend:pitest` | mutation score at least 85% |
| translator current | none | |
| regenerate translator output | none | |
| trace validation | none | |
| log verifier | none | |
| reader-facing spec freshness | none | |
