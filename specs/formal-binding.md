# Formal binding: Todo

`.claude/skills/formalize-spec` と `.claude/skills/implement-from-spec` は、パスやコマンドを役割の名前 (memo、safe model、atomic unit、gate など) で呼ぶ。この文書は、各役割がこのリポジトリのどのファイルとコマンドに当たるかを決める。役割がないものは `none` と書き、ゲートが `none` の項目はレポートで **not covered** として報告する。

## Specification

| Role | Here |
|---|---|
| memo (natural-language rules, the source) | `specs/todo/requirements.md` (流れと判定基準は `specs/README.md`) |
| safe model | `specs/tla/TodoSafe.tla`, config `specs/tla/TodoSafe.cfg` |
| bug model (the race without the guard) | `specs/tla/TodoBug.tla`, config `specs/tla/TodoBug.cfg` |
| model folder (for the committed-translation check) | `specs/tla/` |
| red check (one breaking edit per invariant) | `specs/tla/red-check.mjs` |

## Implementation

| Role | Here |
|---|---|
| implementation module | `backend` (Java 25, Spring Boot 4.1.2, MyBatis 3.5, H2) |
| pure-operator home | `backend/src/main/java/com/example/todo/todo/domain/` |
| atomic units | SQL statements in `backend/src/main/resources/mapper/TodoMapper.xml`, one transaction per method of `todo/service/TodoService` |
| constants | `Clients` is the number of concurrent browser tabs; no configuration property carries it |
| step probe | none |
| decision log | none |
| unit / property tests | JUnit 5, jqwik |

### Labels and their atomic units

`findById` は行ロックを取らない。そのため Check と Write は同じトランザクションの中でも別の原子単位であり、その間にほかのクライアントの書き込みがコミットできる。

| Label | Atomic unit |
|---|---|
| `Read` | the client's `GET /api/todos`, which runs `TodoMapper.findAll` (`SELECT ... ORDER BY id`) |
| `Check` | `TodoMapper.findById` (`SELECT ... WHERE id = ?`), then `TodoWritePolicy.requireWritable` and `Todo.apply` in `TodoService.update` or `TodoService.delete` |
| `Write` | one CAS statement: `TodoMapper.updateIfVersion` (`UPDATE ... WHERE id = ? AND version = ?`) or `TodoMapper.deleteIfVersion` (`DELETE ... WHERE id = ? AND version = ?`). 0 rows means 409 |
| `Finish` | the client's reaction to 409 (read again and retry). No server unit |

### Pure operators and their code

| Operator | Code |
|---|---|
| `MakeRequest` | the PATCH or DELETE request the frontend builds from the row it read |
| `Decide` | `TodoWritePolicy.requireWritable` (`accept` returns the todo, `notfound` throws `TodoNotFoundException`, `conflict` throws `TodoVersionConflictException`) |
| `CasMatches` | `WHERE id = ... AND version = #{expectedVersion}` in `mapper/TodoMapper.xml`. A deleted row matches no `WHERE id = ?`, which is the `r.exists` conjunct |
| `Apply` | `Todo.apply` for retitle and toggle, `TodoMapper.deleteIfVersion` for delete |

### Java stand-ins for the model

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
| reader-facing spec fresh | none | |
