# pstack-boot

Spec-first template: business rules in `specs/`, complex rules proved with TLA+ and TLC, a Spring Boot + MyBatis backend in `backend/` guarded by ArchUnit, jqwik and PITest, a React frontend in `frontend/`.

## Flow

Every behaviour change starts in the spec and moves forward in this order. Each step has a project skill.

1. Rule in `specs/<feature>/requirements.md`, numbered (`TODO-R1`), with one home: invariant, temporal property, guard, or out of model with a reason. Skill: `write-business-spec`.
2. A rule about concurrency, ordering, retries, or a state machine with shared state gets a model in `specs/tla/` and green TLC gates. Skill: `formalize-spec`.
3. Code follows the model: pure operators in `todo.domain`, one PlusCal label per atomic unit (one SQL statement in `mapper/TodoMapper.xml`). Skill: `implement-from-spec`.

`specs/formal-binding.md` maps every model role to a file and every gate to a command.

## Backend rules

`ArchitectureTest` enforces these; its failure message names the fix.

- Errors: throw a `core.error.DomainException` subclass for an `ErrorCode` entry, with `.title` and `.detail` in `messages.properties`. `core.error.GlobalExceptionHandler` builds every problem response.
- Time: inject `java.time.Clock` and call `clock.instant()`.
- Transactions: `@Transactional` on service methods only. SQL lives in mapper XML.
- `todo.domain` stays plain Java.

## Gates

```sh
./gradlew :backend:check     # Spotless, ArchUnit, jqwik, unit and integration tests
./gradlew :backend:pitest    # mutation score >= 85
mise run tlc:safe            # TodoSafe: no violation
mise run tlc:bug             # TodoBug: NoLostUpdate violated (TLC exit 12)
mise run tlc:red-check       # each invariant goes red when its guard is broken
```

Run `./gradlew :backend:spotlessApply` before `check`. After a TLC run, commit the regenerated translation in `specs/tla/*.tla`.
