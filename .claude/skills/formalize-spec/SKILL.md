---
name: formalize-spec
description: Model a business rule from specs/ in TLA+ (PlusCal) and prove it with TLC before any code is written. Use when a rule about concurrency, ordering, retries, or a state machine with shared state is added or changed, or when a file in specs/tla/ changes.
---

# Formalize a business rule in TLA+

The **memo** (`specs/<feature>/requirements.md`) is the source. The **model** in `specs/tla/` is what TLC checks. Code is written from the model afterwards with `implement-from-spec`. This skill ends when the model is **green** on every gate in step 6; implementation is out of scope.

`specs/formal-binding.md` is the **binding**: it names the file or command for every role used below (memo, safe model, bug model, atomic unit, red check, gate). Read it before step 1 and update it whenever a role changes. When it does not exist yet, create it with these sections: Files, Labels (one atomic unit each), Pure operators, Constants, Invariants and their Java checks, Translator, Gates. Mark every gate this repository does not have as `none`.

## Steps

### 1. Check the rule is in the memo

The rule must be in the memo in plain Japanese, with the numbers it depends on. When it is missing or ambiguous, write it first with `write-business-spec`. When one input alone decides the rule (length, format, a required field), it is validation: record it as out of model with the reason and stop here; the criteria are in `specs/README.md`.

Done when a reader of the memo alone could say which requests the rule accepts and rejects.

### 2. Make a rule ledger

List every rule the change touches, old and new, and give each exactly one home:

- an **invariant** in the safe model (added to `INVARIANTS` in its `.cfg`),
- a **temporal property** (added to `PROPERTIES`),
- a **guard** inside an action, or
- **out of model**, with the reason.

Write each home into the 置き場所 column of the memo's rule table. Include one invariant that a reject-everything implementation would break (`RejectionIsGenuine` in `TodoSafe`): every other safety invariant holds for a system that accepts nothing.

Done when every rule in the ledger has a home.

**State an invariant against a log, not against the code's own answer.** Keep history variables in the model (`writes`: every accepted request with the version it was computed from; `rejections`: every rejection with the row as it was) and write each invariant over them. An invariant that calls `Decide` to judge `Decide` cannot fail. `RejectedChangesNothing` compares the row with the accepted requests replayed on the first row; `RejectionIsGenuine` checks each logged rejection against the row it was made on.

### 3. Model decisions as pure operators

Put every decision (accept or reject, which error, the next row) in a pure operator in the `define` block: arguments in, value out, no variable written. Steps call these operators. Each one gets a Java twin in `todo.domain` that `implement-from-spec` tests input by input. This repository has no translator, so keep operators small enough to mirror by hand.

### 4. Cut steps at the implementation's atomic units

Each PlusCal label is one **atomic unit** of the implementation: one SQL statement, one lock hold, or one transaction that holds a row lock for its whole length. A `SELECT` without `FOR UPDATE` takes no lock, so code after it is a new label and other clients can commit in between. Before writing labels, write in the binding's label table which unit each label is.

A mismatch is invisible to TLC: the model then proves a system more atomic than the code. The project this template comes from found four such gaps only later: a check and a write merged in one label but split in code, one read done as two queries, a check order that differed, and a release-then-requeue split over two lock holds. The last one was a real bug.

PlusCal assigns each variable at most once per label; `pcal.trans` reports `Missing label` when a label assigns one twice.

**Fairness and `Termination`.** Write `(*--fair algorithm <Model>` and a plain `process`, not `fair process`: a `fair process` stays fair even after the red check removes `fair` from the algorithm line. `pcal.trans` generates `Termination == <>(\A self \in ProcSet : pc[self] = "Done")` itself; do not define a `Termination` in the `define` block (TLC reports a duplicate definition). List `Termination` under `PROPERTIES` in the `.cfg`.

Done when every label has its named unit in the binding.

### 5. Keep the bug model honest

The bug model (`TodoBug`) is the safe model with the guard removed and nothing else changed. When the rule protects against a race, the bug model must still show the race. When the guarded invariant is new, point `tlc:bug` in `mise.toml` at it (`expect-violation.sh <Model> <Invariant>`). List only that invariant in the bug model's `.cfg`, so TLC cannot report another one first. Keep the module and algorithm names equal to the file name.

### 6. Run the gates until green

1. **Model check (safe).** `mise run tlc:safe` ends with `No error has been found`. Record states generated, distinct states, and depth.
2. **Red check.** For every new invariant or property, add a case to `specs/tla/red-check.mjs` (its `cases` array may be empty on a fresh start; each case is `{ target, property?, edit, from, to }`): the one edit that breaks the place keeping it true (usually a guard; for a temporal property, the `fair` on the algorithm line). The `from` text must occur exactly once in the model's PlusCal source. Run `mise run tlc:red-check`; every case prints `RED (ok)`. An invariant that stays green after its edit checks nothing: strengthen it, or find the second place that also keeps it true and break that as well.
3. **Model check (bug).** `mise run tlc:bug` reports the expected invariant violated (TLC exit 12).
4. **Translation committed.** `git diff --exit-code -- specs/tla/` after the safe run.
5. Write the numbers and the red-check table into `specs/tla/README.md` (create it when it does not exist). The bug model stops at the first violation, so its state count varies from run to run with the number of workers; record only the counterexample length.

Done when every gate holds in one run with no edits after it.

## Hand-off

Report to the user and to `implement-from-spec`:

- the rule ledger (rule, home, invariant or operator name),
- each new or changed label with its atomic unit,
- the TLC numbers from step 6 and the red-check results,
- every gate the binding marks `none` (translator, trace validation, log verifier, reader-facing spec freshness), as **not covered**.
