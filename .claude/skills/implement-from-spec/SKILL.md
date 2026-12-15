---
name: implement-from-spec
description: Implement or change backend code from the TLA+ model in specs/tla/ and prove the two agree with tests and gates. Use after formalize-spec changed the model, or when backend code changes in a way a model or a numbered rule in specs/ covers.
---

# Implement a TLA+ model

The model is the authority. The backend is written from it by hand, so their agreement is checked by tests and gates instead of trusted. This skill ends when every gate in step 5 is **green**. When the model itself must change, stop and run `formalize-spec` first.

`specs/formal-binding.md` is the **binding**: it maps each label to an atomic unit, each pure operator to a method, and each gate to a command. Read it before step 1.

This repository has no translator, step probe, trace validation, or decision log. Step 4 replaces them: a Java run of the model checks the invariants, and a contract test ties the in-memory table to the SQL.

## Steps

### 1. Map the model to code

Write the map before editing code, one line per item, into the binding's tables:

- **pure operator** to the method in `todo.domain` that implements it,
- **label** to its atomic unit: one statement in `backend/src/main/resources/mapper/*.xml`, called once from a `@Transactional` method in `todo.service`. A statement outside the model (a new id, an insert) may have its own mapper method; say so in the map,
- **constant** to the property or field that carries it, or to nothing.

A label that needs two statements, or two labels in one statement, is a design mismatch. Change the code so the units match, or hand back to `formalize-spec`.

Done when every operator, label, and constant the change touches has one home.

### 2. Pure operators

Write each operator as plain Java in `todo.domain` (ArchUnit rejects Spring, MyBatis, and Jakarta there). Each rejection outcome throws its own `DomainException` subclass from `todo.exception`, registered in `core.error.ErrorCode` with `.title` and `.detail` in `messages.properties`. Give each outcome a unit test in a class named `*UnitTest`, so PITest runs it.

### 3. Steps

Write each label as one mapper method and one SQL statement. A guard against a race goes into the statement's `WHERE` clause (compare and set). A Java check before the write picks the error early but protects nothing: `specs/tla/README.md` shows TLC staying green without it. A compare-and-set that matches 0 rows maps to the rejection the model gives at that label. The service method calls the units in label order inside one `@Transactional` method.

### 4. Tests

- **Rules.** A unit test per rule in the ledger, named for the rule.
- **Model run in Java.** Extend `TodoWriteInterleavingPropertyTest`, or write the same kind of test for a new model; when it does not exist, build it like this. A jqwik `@Property` takes the choice each client makes (`Pick`) and a random schedule of client indices. A `World` holds the `InMemoryTodoMapper`, one state machine per client (`READ`, `CHECK`, `WRITE`, `FINISH`, `DONE`), and the same history the model keeps (`writes`, `rejections`). Each label is one method that calls the pure operators and one mapper method. After every step it asserts every invariant of the safe model against that history. When the schedule ends, run every client round-robin to `DONE` and assert they all finished (the model's `Termination`).
- **SQL agrees with the in-memory table.** Add every changed statement's behaviour to `TodoMapperContract`; it runs against H2 and against `InMemoryTodoMapper`. Put `@Transactional` on the abstract contract class itself: on the `@MybatisTest` subclass it does not roll the inherited tests back, and rows leak between tests. `InMemoryTodoMapper` copies the SQL's compare-and-set (a missing row or another version returns 0) and offers `raceBeforeNextWrite`.
- **The race.** Force the bug model's counterexample deterministically. `InMemoryTodoMapper.raceBeforeNextWrite` runs the competing request between Check and Write (see `TodoServiceUnitTest`).
- **HTTP.** Each endpoint and error code in `TodoApiIntegrationTest`.

Every test must go **red** when the code it guards is broken: break the guard once, see the test fail, revert (`git checkout -- <file>` after committing, so nothing else is lost). Do it for: the version in each write statement's `WHERE`, `decide` accepting everything or nothing, `apply` not raising the version, and the in-memory table's compare-and-set. Record each result. Breaking only the pre-check in `decide` stays green in the Java model run, because the compare-and-set still protects: that is the model's own finding, and a unit test must catch that edit.

**Gotchas.**
- A MyBatis `<select>` is cached for the life of the transaction's session. A call that must run again in the same transaction (the next id from a sequence) needs `flushCache="true"`.
- H2 2.4.240: a `CHECK` that compares strings fails with "The database has been closed" once the connection that ran `schema.sql` closes. Constrain the status in Java.
- Spring Boot 4 package names: `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`; `@MybatisTest` brings its own `SpringExtension`, so do not add another.

### 5. Run the gates until green

1. `./gradlew :backend:spotlessApply`, then `./gradlew :backend:check`. Every check and test passes, `ArchitectureTest` included. Its failure message names the fix.
2. `./gradlew :backend:pitest`. The mutation score holds at 85% or more. When a mutant survives, add the test that kills it; do not lower the threshold.
3. When the model changed: `mise run tlc:safe`, `mise run tlc:bug`, `mise run tlc:red-check`.
4. Smoke test the running application once: start `./gradlew :backend:bootRun --args='--server.port=<free port>'` (port 8080 is often taken by another project; check with `lsof -ti tcp:<port>` and answer with the app's own JSON before trusting the result), call each endpoint with `curl` including one 409, then stop only the process you started.

Done when every gate holds with no edits after them.

## When a gate stays red

A failing invariant in the Java model run, or a contract test that passes on one table and fails on the other, means code and model disagree. Decide which one states the intended behaviour, fix that side, and say which in the report.

## Report

Tell the user the map from step 1, the gate results from step 5 with counts (tests, mutation score), every red check performed, any disagreement resolved and on which side, and every gate the binding marks `none` as **not covered**.
