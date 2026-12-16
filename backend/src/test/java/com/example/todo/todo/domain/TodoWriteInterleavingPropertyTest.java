package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.todo.todo.mapper.InMemoryTodoMapper;
import com.example.todo.todo.mapper.TodoRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.constraints.IntRange;
import net.jqwik.api.constraints.Size;

/**
 * Runs {@code specs/tla/TodoSafe.tla} in Java: three clients step through the labels Read, Check, Write and Finish
 * in a random order against the pure operators and {@link InMemoryTodoMapper}, and every invariant of the model is
 * asserted after every step. A client that gets a conflict starts again at Read; at the end every client is run to
 * the end (the property {@code Termination}).
 */
class TodoWriteInterleavingPropertyTest {

    private static final Instant NOW = Instant.parse("2026-05-06T07:08:09Z");
    private static final String PICK_TITLE = "title";
    private static final String PICK_STATUS = "status";
    private static final String PICK_DELETE = "delete";
    private static final List<String> KINDS = List.of(PICK_TITLE, PICK_STATUS, PICK_DELETE);

    @Property
    void everyInvariantOfTheModelHoldsAfterEveryStep(
            @ForAll @Size(3) List<@IntRange(min = 0, max = 2) Integer> kinds,
            @ForAll @Size(3) List<@IntRange(min = 0, max = 1) Integer> statuses,
            @ForAll @Size(max = 60) List<@IntRange(min = 0, max = 2) Integer> schedule) {
        World world = new World(kinds, statuses);

        for (int client : schedule) {
            world.step(client);
            world.assertInvariants();
        }
        for (int round = 0; round < 100 && !world.allDone(); round++) {
            for (int client = 0; client < 3; client++) {
                world.step(client);
                world.assertInvariants();
            }
        }

        assertThat(world.allDone()).as("Termination: every client ends").isTrue();
    }

    private record Write(long basedOn, String kind, TodoTitle title, TodoStatus status, TodoStatus before) {}

    private record Rejection(
            String reason, boolean exists, long version, long expected, TodoStatus status, String kind) {}

    private record Snapshot(boolean exists, String title, TodoStatus status, long version) {}

    private enum Pc {
        READ,
        CHECK,
        WRITE,
        FINISH,
        DONE
    }

    private static final class Client {
        final String kind;
        final TodoStatus picked;
        final int index;
        Pc pc = Pc.READ;
        long expected;
        WriteDecision decision;
        boolean conflict;
        Todo next;

        Client(int index, String kind, TodoStatus picked) {
            this.index = index;
            this.kind = kind;
            this.picked = picked;
        }

        TodoChange change() {
            return switch (kind) {
                case PICK_TITLE -> new TodoChange.Retitle(TodoTitle.of("c" + index));
                case PICK_STATUS -> new TodoChange.SetStatus(picked);
                default -> null;
            };
        }
    }

    private static final class World {
        final InMemoryTodoMapper mapper = new InMemoryTodoMapper();
        final List<Client> clients = new ArrayList<>();
        final List<Write> writes = new ArrayList<>();
        final Set<Rejection> rejections = new HashSet<>();
        final TodoId id;
        long lastVersion;

        World(List<Integer> kinds, List<Integer> statuses) {
            long rowId = mapper.nextId();
            mapper.insert(new TodoRow(rowId, "t0", "OPEN", 0, NOW, NOW));
            id = new TodoId(rowId);
            for (int i = 0; i < kinds.size(); i++) {
                clients.add(new Client(i, KINDS.get(kinds.get(i)), TodoStatus.values()[statuses.get(i)]));
            }
        }

        boolean allDone() {
            return clients.stream().allMatch(c -> c.pc == Pc.DONE);
        }

        Optional<Todo> row() {
            return mapper.findById(id.value())
                    .map(r -> new Todo(
                            id,
                            new TodoTitle(r.title()),
                            TodoStatus.valueOf(r.status()),
                            r.version(),
                            r.createdAt(),
                            r.updatedAt()));
        }

        void step(int index) {
            Client c = clients.get(index);
            switch (c.pc) {
                case READ -> read(c);
                case CHECK -> check(c);
                case WRITE -> write(c);
                case FINISH -> finish(c);
                case DONE -> {}
            }
        }

        // Read: GET /api/todos. A deleted row keeps the version it had, as in the model.
        void read(Client c) {
            row().ifPresent(t -> lastVersion = t.version());
            c.expected = lastVersion;
            c.pc = Pc.CHECK;
        }

        // Check: findById (no lock), then Decide and Apply.
        void check(Client c) {
            Optional<Todo> current = row();
            c.decision = c.change() == null
                    ? TodoWritePolicy.decide(current, c.expected)
                    : TodoWritePolicy.decide(current, c.expected, c.change());
            c.conflict = false;
            if (c.decision == WriteDecision.ACCEPT) {
                c.next = c.change() == null ? null : TodoWritePolicy.apply(current.orElseThrow(), c.change(), NOW);
            } else {
                rejections.add(new Rejection(
                        switch (c.decision) {
                            case NOT_FOUND -> "notfound";
                            case CONFLICT -> "conflict";
                            default -> "locked";
                        },
                        current.isPresent(),
                        current.map(Todo::version).orElse(lastVersion),
                        c.expected,
                        current.map(Todo::status).orElse(null),
                        c.kind));
            }
            c.pc = Pc.WRITE;
        }

        // Write: one compare-and-set statement.
        void write(Client c) {
            if (c.decision == WriteDecision.ACCEPT) {
                TodoStatus before = row().map(Todo::status).orElse(null);
                int touched = c.next == null
                        ? mapper.deleteIfVersion(id.value(), c.expected)
                        : mapper.updateIfVersion(toRow(c.next), c.expected);
                if (touched == 1) {
                    if (c.next == null) {
                        lastVersion = c.expected;
                    }
                    TodoChange change = c.change();
                    writes.add(new Write(
                            c.expected,
                            c.kind,
                            change instanceof TodoChange.Retitle r ? r.title() : null,
                            change instanceof TodoChange.SetStatus s ? s.status() : null,
                            before));
                } else {
                    Optional<Todo> now = row();
                    c.conflict = true;
                    rejections.add(new Rejection(
                            "conflict",
                            now.isPresent(),
                            now.map(Todo::version).orElse(lastVersion),
                            c.expected,
                            now.map(Todo::status).orElse(null),
                            c.kind));
                }
            } else {
                c.conflict = c.decision == WriteDecision.CONFLICT;
            }
            c.pc = Pc.FINISH;
        }

        // Finish: a conflict sends the client back to read the list again.
        void finish(Client c) {
            c.pc = c.conflict ? Pc.READ : Pc.DONE;
        }

        static TodoRow toRow(Todo t) {
            return new TodoRow(
                    t.id().value(), t.title().value(), t.status().name(), t.version(), t.createdAt(), t.updatedAt());
        }

        Snapshot snapshot() {
            return row().map(t -> new Snapshot(true, t.title().value(), t.status(), t.version()))
                    .orElse(new Snapshot(false, null, null, lastVersion));
        }

        long changeCount(int upTo) {
            return writes.subList(0, upTo).stream()
                    .filter(w -> !w.kind().equals(PICK_DELETE))
                    .count();
        }

        void assertInvariants() {
            // NoLostUpdate (TODO-R6)
            for (int i = 0; i < writes.size(); i++) {
                assertThat(writes.get(i).basedOn())
                        .as("NoLostUpdate at %d", i + 1)
                        .isEqualTo(changeCount(i));
            }
            // VersionCountsAcceptedWrites (TODO-R7)
            long version = row().map(Todo::version).orElse(lastVersion);
            assertThat(version).as("VersionCountsAcceptedWrites").isEqualTo(changeCount(writes.size()));
            // DeletedIsFinal (TODO-R9)
            for (int i = 0; i < writes.size(); i++) {
                if (writes.get(i).kind().equals(PICK_DELETE)) {
                    assertThat(i).as("DeletedIsFinal").isEqualTo(writes.size() - 1);
                }
            }
            // RejectedChangesNothing (TODO-R8): the row is the accepted writes replayed on the first row
            Snapshot replayed = new Snapshot(true, "t0", TodoStatus.OPEN, 0);
            for (Write w : writes) {
                replayed = switch (w.kind()) {
                    case PICK_TITLE -> new Snapshot(true, w.title().value(), replayed.status(), replayed.version() + 1);
                    case PICK_STATUS -> new Snapshot(true, replayed.title(), w.status(), replayed.version() + 1);
                    default -> new Snapshot(false, null, null, replayed.version());
                };
            }
            assertThat(snapshot()).as("RejectedChangesNothing").isEqualTo(replayed);
            // NoTitleChangeWhenDone (TODO-R15)
            for (Write w : writes) {
                if (w.kind().equals(PICK_TITLE)) {
                    assertThat(w.before()).as("NoTitleChangeWhenDone").isEqualTo(TodoStatus.OPEN);
                }
            }
            // RejectionIsGenuine (TODO-R10)
            for (Rejection r : rejections) {
                if (r.reason().equals("notfound")) {
                    assertThat(r.exists()).as("notfound only for a missing row").isFalse();
                } else if (r.reason().equals("locked")) {
                    assertThat(r.exists()
                                    && r.version() == r.expected()
                                    && r.kind().equals(PICK_TITLE)
                                    && r.status() == TodoStatus.DONE)
                            .as("locked only for a title change on a done row")
                            .isTrue();
                } else {
                    assertThat(!r.exists() || r.version() != r.expected())
                            .as("conflict only for a changed or missing row")
                            .isTrue();
                }
            }
        }
    }
}
