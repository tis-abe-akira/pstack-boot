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
- **label** to its atomic unit: one statement in `backend/src/main/resources/mapper/*.xml`, called once from a `@Transactional` method in `todo.service`,
- **constant** to the property or field that carries it, or to nothing.

A label that needs two statements, or two labels in one statement, is a design mismatch. Change the code so the units match, or hand back to `formalize-spec`.

Done when every operator, label, and constant the change touches has one home.

### 2. Pure operators

Write each operator as plain Java in `todo.domain` (ArchUnit rejects Spring, MyBatis, and Jakarta there). Each rejection outcome throws its own `DomainException` subclass from `todo.exception`, registered in `core.error.ErrorCode` with `.title` and `.detail` in `messages.properties`. Give each outcome a unit test in a class named `*UnitTest`, so PITest runs it.

### 3. Steps

Write each label as one mapper method and one SQL statement. A guard against a race goes into the statement's `WHERE` clause (compare and set). A Java check before the write picks the error early but protects nothing: `specs/tla/README.md` shows TLC staying green without it. A compare-and-set that matches 0 rows maps to the rejection the model gives at that label. The service method calls the units in label order inside one `@Transactional` method.

### 4. Tests

- **Rules.** A unit test per rule in the ledger, named for the rule.
- **Model run in Java.** Extend `TodoWriteInterleavingPropertyTest`, or write the same kind of test for a new model. Clients step through the labels in a random jqwik schedule against the pure operators and `InMemoryTodoMapper`, and every invariant of the safe model is asserted after every step.
- **SQL agrees with the in-memory table.** Add every changed statement's behaviour to `TodoMapperContract`; it runs against H2 and against `InMemoryTodoMapper`.
- **The race.** Force the bug model's counterexample deterministically. `InMemoryTodoMapper.raceBeforeNextWrite` runs the competing request between Check and Write (see `TodoServiceUnitTest`).
- **HTTP.** Each endpoint and error code in `TodoApiIntegrationTest`.

Every test must go **red** when the code it guards is broken: break the guard once, see the test fail, revert.

### 5. Run the gates until green

1. `./gradlew :backend:spotlessApply`, then `./gradlew :backend:check`. Every check and test passes, `ArchitectureTest` included. Its failure message names the fix.
2. `./gradlew :backend:pitest`. The mutation score holds at 85% or more. When a mutant survives, add the test that kills it; do not lower the threshold.
3. When the model changed: `mise run tlc:safe`, `mise run tlc:bug`, `mise run tlc:red-check`.

Done when every gate holds with no edits after them.

## When a gate stays red

A failing invariant in the Java model run, or a contract test that passes on one table and fails on the other, means code and model disagree. Decide which one states the intended behaviour, fix that side, and say which in the report.

## Report

Tell the user the map from step 1, the gate results from step 5 with counts (tests, mutation score), every red check performed, any disagreement resolved and on which side, and every gate the binding marks `none` as **not covered**.
