package com.example.todo.todo.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.todo.todo.exception.TodoNotFoundException;
import com.example.todo.todo.exception.TodoVersionConflictException;
import com.example.todo.todo.mapper.InMemoryTodoMapper;
import com.example.todo.todo.mapper.TodoRow;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.From;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.constraints.Size;

/**
 * specs/tla/TodoSafe.tla run in Java. Three clients step through Read, Check and Write in a random schedule against
 * the pure policy ({@link TodoWritePolicy}, {@link Todo#apply}) and the in-memory todo table, and after every step
 * the TodoSafe invariants must hold. TLC covers every interleaving of a tiny model; this covers long random ones.
 */
class TodoWriteInterleavingPropertyTest {

    enum Op {
        RETITLE,
        TOGGLE,
        DELETE
    }

    enum Phase {
        READ,
        CHECK,
        WRITE,
        DONE
    }

    enum Outcome {
        PENDING,
        ACCEPTED,
        CONFLICT,
        NOT_FOUND,
        GONE
    }

    /** One scheduler step: which client moves, and the operation it picks if it is at Read. */
    record Step(int client, Op op) {}

    record Request(Op op, long expected, Optional<TodoChange> change) {}

    record AcceptedWrite(Request request, long basedOn, Instant at) {}

    private static final int CLIENTS = 3;
    private static final TodoId ID = new TodoId(1);
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Todo INITIAL = Todo.create(ID, new TodoTitle("t0"), T0);

    @Provide
    Arbitrary<Step> steps() {
        return Combinators.combine(Arbitraries.integers().between(0, CLIENTS - 1), Arbitraries.of(Op.class))
                .as(Step::new);
    }

    @Property(tries = 2000)
    void interleavedClientsKeepTheTodoSafeInvariants(@ForAll @Size(max = 40) List<@From("steps") Step> schedule) {
        World world = new World();
        for (int i = 0; i < schedule.size(); i++) {
            Step step = schedule.get(i);
            world.clients.get(step.client()).step(step.op(), T0.plusSeconds(i + 1));
            world.assertInvariants();
        }
    }

    private static final class World {
        final InMemoryTodoMapper table = new InMemoryTodoMapper();
        final List<AcceptedWrite> writes = new ArrayList<>();
        final List<Client> clients;

        World() {
            table.nextId();
            table.insert(TodoRow.of(INITIAL));
            clients = IntStream.range(0, CLIENTS)
                    .mapToObj(i -> new Client("c" + i, this))
                    .toList();
        }

        Optional<Todo> row() {
            return table.findById(ID.value()).map(TodoRow::toTodo);
        }

        void assertInvariants() {
            Optional<Todo> row = row();
            // NoLostUpdate: the i-th accepted write was computed from version i - 1.
            for (int i = 0; i < writes.size(); i++) {
                assertThat(writes.get(i).basedOn())
                        .as("NoLostUpdate, write %d", i + 1)
                        .isEqualTo(i);
            }
            // VersionCountsAcceptedWrites
            long updates =
                    writes.stream().filter(w -> w.request().op() != Op.DELETE).count();
            row.ifPresent(todo ->
                    assertThat(todo.version()).as("VersionCountsAcceptedWrites").isEqualTo(updates));
            // DeletedIsFinal
            boolean deleted = writes.stream().anyMatch(w -> w.request().op() == Op.DELETE);
            assertThat(row.isEmpty())
                    .as("DeletedIsFinal: row gone iff a delete was accepted")
                    .isEqualTo(deleted);
            if (deleted) {
                assertThat(writes.getLast().request().op())
                        .as("DeletedIsFinal: delete is last")
                        .isEqualTo(Op.DELETE);
            }
            // RejectedChangesNothing: the row is the initial row with only the accepted writes applied.
            assertThat(row).as("RejectedChangesNothing").isEqualTo(replay());
            // RejectionIsGenuine
            for (Client client : clients) {
                if (client.outcome == Outcome.NOT_FOUND) {
                    assertThat(row).as("RejectionIsGenuine: 404 only when gone").isEmpty();
                }
                if (client.outcome == Outcome.CONFLICT) {
                    assertThat(row.map(Todo::version))
                            .as("RejectionIsGenuine: 409 only when stale or gone")
                            .isNotEqualTo(Optional.of(client.request.expected()));
                }
            }
        }

        private Optional<Todo> replay() {
            Optional<Todo> row = Optional.of(INITIAL);
            for (AcceptedWrite write : writes) {
                row = write.request().change().isEmpty()
                        ? Optional.empty()
                        : row.map(todo -> todo.apply(write.request().change().get(), write.at()));
            }
            return row;
        }
    }

    private static final class Client {
        final String name;
        final World world;
        Phase phase = Phase.READ;
        Outcome outcome = Outcome.PENDING;
        Request request;
        TodoRow next;
        long base;

        Client(String name, World world) {
            this.name = name;
            this.world = world;
        }

        void step(Op op, Instant now) {
            switch (phase) {
                case READ -> read(op);
                case CHECK -> check(now);
                case WRITE -> write();
                case DONE -> {}
            }
        }

        /** Read: GET /api/todos, then build the request from what was seen. */
        private void read(Op op) {
            Optional<Todo> seen = world.row();
            if (seen.isEmpty()) {
                outcome = Outcome.GONE;
                phase = Phase.DONE;
                return;
            }
            Todo todo = seen.get();
            Optional<TodoChange> change = switch (op) {
                case RETITLE -> Optional.of(new TodoChange(Optional.of(new TodoTitle(name)), Optional.empty()));
                case TOGGLE -> Optional.of(new TodoChange(Optional.empty(), Optional.of(flip(todo.status()))));
                case DELETE -> Optional.empty();
            };
            request = new Request(op, todo.version(), change);
            outcome = Outcome.PENDING;
            phase = Phase.CHECK;
        }

        /** Check: findById, then the pure policy, as TodoService does. */
        private void check(Instant now) {
            try {
                Todo current = TodoWritePolicy.requireWritable(world.row(), ID, request.expected());
                next = request.change()
                        .map(change -> TodoRow.of(current.apply(change, now)))
                        .orElse(null);
                base = current.version();
                phase = Phase.WRITE;
            } catch (TodoNotFoundException e) {
                outcome = Outcome.NOT_FOUND;
                phase = Phase.DONE;
            } catch (TodoVersionConflictException e) {
                outcome = Outcome.CONFLICT;
                phase = Phase.READ;
            }
        }

        /** Write: one CAS statement; on a conflict the client reads again and retries. */
        private void write() {
            int rows = next == null
                    ? world.table.deleteIfVersion(ID.value(), request.expected())
                    : world.table.updateIfVersion(next, request.expected());
            if (rows == 1) {
                Instant at = next == null ? null : next.updatedAt();
                world.writes.add(new AcceptedWrite(request, base, at));
                outcome = Outcome.ACCEPTED;
                phase = Phase.DONE;
            } else {
                outcome = Outcome.CONFLICT;
                phase = Phase.READ;
            }
            next = null;
        }

        private static TodoStatus flip(TodoStatus status) {
            return status == TodoStatus.OPEN ? TodoStatus.DONE : TodoStatus.OPEN;
        }
    }
}
